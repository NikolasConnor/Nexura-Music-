package com.nexura.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.lifecycle.lifecycleScope
import com.nexura.music.data.TokenVault
import com.nexura.music.data.MusicRepository
import com.nexura.music.data.MusicCache
import com.nexura.music.data.MusicLyricsResult
import com.nexura.music.data.LyricLine
import com.nexura.music.data.LyricsParser
import com.nexura.music.data.MusicServiceFactory
import com.nexura.music.data.MusicResult
import com.nexura.music.data.MusicJsonParser
import com.nexura.music.data.MusicTrack
import com.nexura.music.playback.PlaybackController
import com.nexura.music.playback.PlaybackUiState
import coil.compose.AsyncImage
import com.yandex.authsdk.YandexAuthSdk
import com.yandex.authsdk.YandexAuthOptions
import com.yandex.authsdk.YandexAuthLoginOptions
import com.yandex.authsdk.YandexAuthResult
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Night = Color(0xFF090A10)
internal val Glass = Color(0x22FFFFFF)
internal val Muted = Color(0xFFAAAAB8)
internal val Accent = Color(0xFFFF4778)
internal val BorderGlass = Color(0x33FFFFFF)
private val NexuraColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    secondary = Color(0xFFB36CFF),
    background = Night,
    onBackground = Color.White,
    surface = Color(0xFF171923),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF252331),
    onSurfaceVariant = Muted
)


class MainActivity : ComponentActivity() {
    private lateinit var tokenVault: TokenVault
    private lateinit var musicRepository: MusicRepository
    private lateinit var musicCache: MusicCache
    private val currentTrackIdState = mutableStateOf("")
    private lateinit var playbackController: PlaybackController
    private val playbackUiState = mutableStateOf(PlaybackUiState())
    private var playbackQueue: List<MusicTrack> = emptyList()
    private var playbackQueueIndex: Int = -1
    private var playbackRequestId: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val yandexAuthSdk = YandexAuthSdk.create(YandexAuthOptions(this))
        tokenVault = TokenVault(applicationContext)
        musicCache = MusicCache(applicationContext)
        musicRepository = MusicRepository(MusicServiceFactory.create(), MusicServiceFactory.createIdentity(), tokenVault, musicCache)
        playbackController = PlaybackController(
            this,
            onStateChanged = { state -> playbackUiState.value = state },
            onTrackEnded = { playNextQueueTrack() }
        )
        setContent {
            MaterialTheme(colorScheme = NexuraColorScheme) {
                var authStatus by rememberSaveable { mutableStateOf("Не подключён") }
                var musicTokenStatus by rememberSaveable { mutableStateOf("Музыкальный доступ не подключён") }
                LaunchedEffect(Unit) {
                    if (tokenVault.readMusicToken() == null) {
                        musicTokenStatus = "Музыкальный токен не добавлен"
                    } else {
                        musicTokenStatus = "Музыкальный токен сохранён · проверяем…"
                        musicTokenStatus = when (val result = musicRepository.verifyMusicAccess()) {
                            is MusicResult.Success -> "Музыкальный API отвечает · доступ проверен"
                            is MusicResult.Failure -> result.message
                        }
                    }
                }
                LaunchedEffect(Unit) {
                    if (tokenVault.read() != null) {
                        authStatus = "Яндекс ID подключён · проверяем доступ к музыке…"
                        authStatus = musicConnectionLabel()
                    }
                }
                val authLauncher = rememberLauncherForActivityResult(yandexAuthSdk.contract) { result ->
                    when (result) {
                        is YandexAuthResult.Success -> {
                            lifecycleScope.launch {
                                try {
                                    tokenVault.save(result.token.value)
                                    authStatus = "Яндекс ID подключён · проверяем доступ к музыке…"
                                    authStatus = musicConnectionLabel()
                                } catch (_: Exception) {
                                    authStatus = "Вход выполнен, но не удалось безопасно сохранить токен"
                                }
                            }
                        }
                        is YandexAuthResult.Failure -> {
                            authStatus = result.exception.message ?: "Не удалось выполнить вход"
                        }
                        YandexAuthResult.Cancelled -> {
                            authStatus = "Авторизация отменена"
                        }
                    }
                }
                NexuraMusicApp(
                    authStatus = authStatus,
                    currentTrackId = currentTrackIdState.value,
                    onLoadLyrics = { trackId -> musicRepository.lyrics(trackId) },
                    musicTokenStatus = musicTokenStatus,
                    onSaveMusicToken = { rawToken ->
                        lifecycleScope.launch {
                            try {
                                musicCache.clear()
                                tokenVault.saveMusicToken(rawToken.trim())
                                musicTokenStatus = "Токен сохранён · проверяем доступ…"
                                musicTokenStatus = when (val result = musicRepository.verifyMusicAccess()) {
                                    is MusicResult.Success -> "Музыкальный API отвечает · доступ проверен"
                                    is MusicResult.Failure -> result.message
                                }
                            } catch (_: Exception) {
                                musicTokenStatus = "Не удалось безопасно сохранить музыкальный токен"
                            }
                        }
                    },
                    onRemoveMusicToken = {
                        lifecycleScope.launch {
                            tokenVault.clearMusicToken()
                            musicCache.clear()
                            musicTokenStatus = "Музыкальный токен удалён с устройства"
                        }
                    },
                    onSearch = { query, page -> musicRepository.search(query, page) },
                    onLoadLibrary = { musicRepository.likedTracks() },
                    onRefreshLibrary = { musicRepository.refreshLibraryCache() },
                    onLoadPlaylists = { musicRepository.playlists() },
                    onLoadPlaylistTracks = { kind -> musicRepository.playlistTracks(kind) },
                    onToggleLike = { track, liked -> musicRepository.setTrackLiked(track.id, liked) },
                    playbackState = playbackUiState.value,
                    onPlayTrack = { tracks, index -> playQueue(tracks, index) },
                    onTogglePlayback = { playbackController.togglePlayback() },
                    onSkipNext = { playNextQueueTrack() },
                    onSkipPrevious = { playPreviousQueueTrack() },
                    onSeekTo = { positionMs -> playbackController.seekTo(positionMs) },
                    onDisconnect = {
                        lifecycleScope.launch {
                            tokenVault.clear()
                            authStatus = "Не подключён"
                        }
                    },
                    onConnect = {
                        val clientId = BuildConfig.YANDEX_CLIENT_ID
                        if (clientId.isBlank()) {
                            authStatus = "Добавьте YANDEX_CLIENT_ID в local.properties"
                        } else {
                            authLauncher.launch(YandexAuthLoginOptions())
                        }
                    }
                )
            }
        }
    }

    private fun playQueue(tracks: List<MusicTrack>, startIndex: Int) {
        if (tracks.isEmpty() || startIndex !in tracks.indices) return
        playbackQueue = tracks
        playbackQueueIndex = startIndex
        playCurrentQueueTrack()
    }

    private fun playCurrentQueueTrack() {
        val track = playbackQueue.getOrNull(playbackQueueIndex) ?: return
        val requestId = ++playbackRequestId
        currentTrackIdState.value = track.id
        playbackController.stop()
        playbackUiState.value = PlaybackUiState(
            title = track.title,
            artist = track.artists.ifBlank { "Nexura Music" },
            isBuffering = true
        )
        lifecycleScope.launch {
            when (val stream = musicRepository.resolvePlayableUrl(track.id)) {
                is com.nexura.music.data.MusicStreamResult.Success -> {
                    if (requestId == playbackRequestId) {
                        playbackController.play(stream.url, track.title, track.artists, track.artworkUrl)
                    }
                }
                is com.nexura.music.data.MusicStreamResult.Failure -> {
                    if (requestId == playbackRequestId) {
                        playbackUiState.value = playbackUiState.value.copy(isBuffering = false, error = stream.message)
                    }
                }
            }
        }
    }

    private fun playNextQueueTrack() {
        if (playbackQueueIndex < playbackQueue.lastIndex) {
            playbackQueueIndex += 1
            playCurrentQueueTrack()
        }
    }

    private fun playPreviousQueueTrack() {
        if (playbackQueueIndex > 0) {
            playbackQueueIndex -= 1
            playCurrentQueueTrack()
        }
    }

    private suspend fun musicConnectionLabel(): String {
        return when (val result = musicRepository.verifyConnection()) {
            is MusicResult.Success -> {
                val login = result.payload.get("login")?.takeUnless { it.isJsonNull }?.asString
                if (login.isNullOrBlank()) "Яндекс ID подключён · профиль подтверждён, каталог Музыки отдельно не подключён"
                else "Яндекс ID подключён (@$login) · каталог Музыки отдельно не подключён"
            }
            is MusicResult.Failure -> "Яндекс ID подключён · ${result.message}"
        }
    }

    override fun onDestroy() {
        if (::playbackController.isInitialized) playbackController.release()
        super.onDestroy()
    }
}

