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

private val Night = Color(0xFF090A10)
private val Glass = Color(0x22FFFFFF)
private val Muted = Color(0xFFAAAAB8)
private val Accent = Color(0xFFFF4778)
private val BorderGlass = Color(0x33FFFFFF)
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

private enum class Tab(val title: String) {
    HOME("Главная"), SEARCH("Поиск"), LIBRARY("Моя музыка"), PLAYER("Плеер"), SETTINGS("Настройки")
}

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

@Composable
private fun NexuraMusicApp(authStatus: String, currentTrackId: String, onLoadLyrics: suspend (String) -> MusicLyricsResult, musicTokenStatus: String, onSaveMusicToken: (String) -> Unit, onRemoveMusicToken: () -> Unit, onSearch: suspend (String, Int) -> MusicResult, onLoadLibrary: suspend () -> MusicResult, onRefreshLibrary: suspend () -> Unit, onLoadPlaylists: suspend () -> MusicResult, onLoadPlaylistTracks: suspend (String) -> MusicResult, onToggleLike: suspend (MusicTrack, Boolean) -> MusicResult, playbackState: PlaybackUiState, onPlayTrack: (List<MusicTrack>, Int) -> Unit, onTogglePlayback: () -> Unit, onSkipNext: () -> Unit, onSkipPrevious: () -> Unit, onSeekTo: (Long) -> Unit, onDisconnect: () -> Unit, onConnect: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf(Tab.HOME) }
    var query by rememberSaveable { mutableStateOf("") }

    Box(Modifier.fillMaxSize().background(Night)) {
        Box(Modifier.size(280.dp).align(Alignment.TopEnd).blur(90.dp)
            .background(Brush.radialGradient(listOf(Color(0x885B35A8), Color.Transparent))))
        Box(Modifier.size(240.dp).align(Alignment.BottomStart).blur(90.dp)
            .background(Brush.radialGradient(listOf(Color(0x886E1C48), Color.Transparent))))

        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 22.dp)) {
            Header()
            Spacer(Modifier.height(24.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (selected) {
                    Tab.HOME -> HomeScreen(onSearch = { selected = Tab.SEARCH }, onLibrary = { selected = Tab.LIBRARY })
                    Tab.SEARCH -> SearchScreen(query = query, onQuery = { query = it }, onSearch = onSearch, onPlayTrack = onPlayTrack, onToggleLike = onToggleLike)
                    Tab.LIBRARY -> LibraryScreen(onLoad = onLoadLibrary, onRefresh = onRefreshLibrary, onLoadPlaylists = onLoadPlaylists, onLoadPlaylistTracks = onLoadPlaylistTracks, onPlayTrack = onPlayTrack, onToggleLike = onToggleLike)
                    Tab.PLAYER -> PlayerScreen(playbackState, currentTrackId, onLoadLyrics, onTogglePlayback, onSkipPrevious, onSkipNext, onSeekTo)
                    Tab.SETTINGS -> SettingsScreen(authStatus = authStatus, musicTokenStatus = musicTokenStatus, onSaveMusicToken = onSaveMusicToken, onRemoveMusicToken = onRemoveMusicToken, onConnect = onConnect, onDisconnect = onDisconnect)
                }
            }
            MiniPlayer(playbackState, onClick = { selected = Tab.PLAYER }, onTogglePlayback = onTogglePlayback)
            Spacer(Modifier.height(12.dp))
            BottomBar(selected = selected, onSelect = { selected = it })
        }
    }
}

@Composable
private fun Header() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text("NEXURA", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("MUSIC", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 4.sp)
        }
        Surface(shape = CircleShape, color = Glass, modifier = Modifier.border(1.dp, BorderGlass, CircleShape)) {
            Icon(Icons.Rounded.Headphones, contentDescription = "Nexura Music", tint = Color.White, modifier = Modifier.padding(12.dp))
        }
    }
}

@Composable
private fun HomeScreen(onSearch: () -> Unit, onLibrary: () -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.fillMaxWidth()) {
        item {
            Text("Твоя музыка.\nТвой ритм.", color = Color.White, fontSize = 34.sp,
                lineHeight = 39.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Яндекс Музыка — в новом интерфейсе.", color = Muted, fontSize = 15.sp)
        }
        item {
            GlassCard {
                Text("Твоя коллекция", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                Text("Избранное и плейлисты всегда под рукой. Библиотека открывается из локального кэша и обновляется при необходимости.",
                    color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
        item {
            Text("БЫСТРЫЙ ДОСТУП", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile("Поиск", Icons.Rounded.Search, Modifier.weight(1f), onSearch)
                QuickTile("Избранное", Icons.Rounded.Favorite, Modifier.weight(1f), onLibrary)
                QuickTile("Коллекция", Icons.Rounded.LibraryMusic, Modifier.weight(1f), onLibrary)
            }
        }
        item {
            GlassCard {
                Text("Слушай без лишних ожиданий", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("Обложки и данные библиотеки сохраняются на устройстве, чтобы повторные открытия были быстрее.",
                    color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
    }
}

@Composable
private fun SearchScreen(query: String, onQuery: (String) -> Unit, onSearch: suspend (String, Int) -> MusicResult, onPlayTrack: (List<MusicTrack>, Int) -> Unit, onToggleLike: suspend (MusicTrack, Boolean) -> MusicResult) {
    var searchMessage by rememberSaveable { mutableStateOf("Введите запрос и выполните поиск по каталогу.") }
    var results by remember { mutableStateOf(emptyList<MusicTrack>()) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(0) }
    var likeMessage by rememberSaveable { mutableStateOf("") }
    val searchScope = androidx.compose.runtime.rememberCoroutineScope()
    fun loadPage(targetPage: Int) {
        searchScope.launch {
            searching = true
            searchMessage = "Ищем в каталоге Яндекс Музыки…"
            results = emptyList()
            when (val response = onSearch(query, targetPage)) {
                is MusicResult.Success -> {
                    results = MusicJsonParser.tracks(response.payload)
                    page = targetPage
                    searchMessage = if (results.isEmpty()) "На этой странице треки не найдены."
                        else "Найдено: ${results.size}"
                }
                is MusicResult.Failure -> searchMessage = response.message
            }
            searching = false
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("Поиск", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Surface(color = Glass, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().border(1.dp, BorderGlass, RoundedCornerShape(18.dp))) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Muted)
                Spacer(Modifier.width(10.dp))
                BasicTextField(value = query, onValueChange = onQuery, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = Brush.linearGradient(listOf(Accent, Color.White)),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) Text("Треки, альбомы, исполнители", color = Muted, fontSize = 15.sp)
                            inner()
                        }
                    })
            }
        }
        Button(onClick = { page = 0; loadPage(0) }, enabled = query.isNotBlank() && !searching) {
            Text(if (searching) "Поиск…" else "Искать")
        }
        GlassCard {
            Text(if (query.isBlank()) "Ищите любимую музыку" else "Запрос: $query",
                color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(searchMessage, color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            if (likeMessage.isNotBlank()) Text(likeMessage, color = Accent, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { loadPage(page - 1) }, enabled = page > 0 && !searching) { Text("Назад") }
                Text("Страница ${page + 1}", color = Muted, fontSize = 12.sp)
                Button(onClick = { loadPage(page + 1) }, enabled = results.size >= 20 && !searching) { Text("Дальше") }
            }
            results.forEachIndexed { index, track ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPlayTrack(results, index) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AsyncImage(
                        model = track.artworkUrl,
                        contentDescription = "Обложка ${track.title}",
                        modifier = Modifier.size(52.dp),
                        contentScale = ContentScale.Crop
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(track.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(track.artists.ifBlank { "Исполнитель не указан" }, color = Muted, fontSize = 12.sp)
                    }
                    IconButton(onClick = {
                        searchScope.launch {
                            likeMessage = "Сохраняем в избранное…"
                            likeMessage = when (val result = onToggleLike(track, true)) {
                                is MusicResult.Success -> "Добавлено в избранное"
                                is MusicResult.Failure -> result.message
                            }
                        }
                    }) {
                        Icon(Icons.Rounded.Favorite, contentDescription = "Добавить в избранное", tint = Accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    onLoad: suspend () -> MusicResult,
    onRefresh: suspend () -> Unit,
    onLoadPlaylists: suspend () -> MusicResult,
    onLoadPlaylistTracks: suspend (String) -> MusicResult,
    onPlayTrack: (List<MusicTrack>, Int) -> Unit,
    onToggleLike: suspend (MusicTrack, Boolean) -> MusicResult
) {
    var message by rememberSaveable { mutableStateOf("Загружаем избранное…") }
    var items by remember { mutableStateOf(emptyList<MusicTrack>()) }
    var loading by rememberSaveable { mutableStateOf(false) }
    var playlistMessage by rememberSaveable { mutableStateOf("Загружаем плейлисты…") }
    var playlists by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var selectedPlaylist by rememberSaveable { mutableStateOf("") }
    var playlistTracks by remember { mutableStateOf(emptyList<MusicTrack>()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    suspend fun refreshLibrary() {
        loading = true
        message = "Загружаем избранное…"
        when (val response = onLoad()) {
            is MusicResult.Success -> {
                items = MusicJsonParser.tracks(response.payload)
                message = if (items.isEmpty()) "В избранном пока нет треков."
                    else "Треки в избранном: ${items.size}"
            }
            is MusicResult.Failure -> message = response.message
        }
        playlistMessage = "Загружаем плейлисты…"
        when (val response = onLoadPlaylists()) {
            is MusicResult.Success -> {
                playlists = parsePlaylistResults(response.payload)
                playlistMessage = if (playlists.isEmpty()) "Плейлисты не найдены."
                    else "Плейлистов: ${playlists.size}"
            }
            is MusicResult.Failure -> playlistMessage = response.message
        }
        loading = false
    }

    LaunchedEffect(Unit) { refreshLibrary() }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("Моя музыка", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Button(onClick = { scope.launch { onRefresh(); refreshLibrary() } }, enabled = !loading) {
            Text(if (loading) "Обновляем…" else "Обновить библиотеку")
        }
        GlassCard {
            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Accent, modifier = Modifier.size(28.dp))
            Text("Избранные треки", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(message, color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            items.forEachIndexed { index, track ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPlayTrack(items, index) }.padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AsyncImage(model = track.artworkUrl, contentDescription = "Обложка ${track.title}",
                        modifier = Modifier.size(52.dp), contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(track.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(track.artists.ifBlank { "Исполнитель не указан" }, color = Muted, fontSize = 12.sp)
                    }
                    IconButton(onClick = {
                        scope.launch {
                            when (val result = onToggleLike(track, false)) {
                                is MusicResult.Success -> {
                                    items = items.filterNot { it.id == track.id }
                                    message = "Трек удалён из избранного"
                                }
                                is MusicResult.Failure -> message = result.message
                            }
                        }
                    }) {
                        Icon(Icons.Rounded.Favorite, contentDescription = "Убрать из избранного", tint = Accent)
                    }
                }
            }
        }
        GlassCard {
            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = Accent, modifier = Modifier.size(28.dp))
            Text("Плейлисты", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(playlistMessage, color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            playlists.forEach { entry ->
                val parts = entry.split("|", limit = 2)
                val kind = parts.getOrNull(0).orEmpty()
                val title = parts.getOrNull(1).orEmpty()
                Text(
                    "♫  $title",
                    color = if (selectedPlaylist == kind) Accent else Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (kind.isNotBlank()) {
                            scope.launch {
                                selectedPlaylist = kind
                                playlistTracks = emptyList()
                                playlistMessage = "Загружаем «$title»…"
                                when (val response = onLoadPlaylistTracks(kind)) {
                                    is MusicResult.Success -> {
                                        playlistTracks = MusicJsonParser.tracks(response.payload)
                                        playlistMessage = if (playlistTracks.isEmpty()) "В этом плейлисте пока нет доступных треков."
                                            else "Треков в «$title»: ${playlistTracks.size}"
                                    }
                                    is MusicResult.Failure -> playlistMessage = response.message
                                }
                            }
                        }
                    }.padding(vertical = 7.dp)
                )
            }
            playlistTracks.forEachIndexed { index, track ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPlayTrack(playlistTracks, index) }.padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AsyncImage(model = track.artworkUrl, contentDescription = "Обложка ${track.title}",
                        modifier = Modifier.size(52.dp), contentScale = ContentScale.Crop)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(track.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(track.artists.ifBlank { "Исполнитель не указан" }, color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(authStatus: String, musicTokenStatus: String, onSaveMusicToken: (String) -> Unit, onRemoveMusicToken: () -> Unit, onConnect: () -> Unit, onDisconnect: () -> Unit) {
    var musicTokenInput by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("Настройки", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        GlassCard {
            Text("Аккаунт Яндекса", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(authStatus, color = if (authStatus.startsWith("Яндекс ID подключён")) Color(0xFF75D6A0) else Muted, fontSize = 13.sp)
            Text("Войди через Яндекс — после подтверждения приложение откроется автоматически. Это подключает профиль; доступ к каталогу Музыки настраивается отдельно.",
                color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            if (authStatus.startsWith("Яндекс ID подключён")) {
                Button(onClick = onDisconnect) { Text("Выйти на этом устройстве") }
            } else {
                Button(onClick = onConnect) { Text("Подключить Яндекс ID") }
            }
        }
        GlassCard {
            Text("Доступ к Яндекс Музыке", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(musicTokenStatus, color = if (musicTokenStatus.contains("отвечает")) Color(0xFF75D6A0) else Muted, fontSize = 13.sp)
            Text("Музыкальный доступ отличается от входа в Яндекс ID. Токен хранится только на устройстве в защищённом хранилище. Никому его не отправляй.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            BasicTextField(
                value = musicTokenInput,
                onValueChange = { musicTokenInput = it },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp),
                cursorBrush = Brush.linearGradient(listOf(Accent, Color.White)),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().background(Color(0x33101018), RoundedCornerShape(12.dp)).padding(12.dp)) {
                        if (musicTokenInput.isEmpty()) Text("Вставьте токен Яндекс Музыки", color = Muted, fontSize = 13.sp)
                        inner()
                    }
                }
            )
            Button(onClick = { if (musicTokenInput.isNotBlank()) { onSaveMusicToken(musicTokenInput); musicTokenInput = "" } }, enabled = musicTokenInput.isNotBlank()) {
                Text("Сохранить и проверить")
            }
            Button(onClick = onRemoveMusicToken) { Text("Удалить музыкальный токен") }
        }
        GlassCard {
            Text("Внешний вид", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text("Liquid Glass · тёмная тема", color = Muted, fontSize = 13.sp)
            Text("Полупрозрачные поверхности, мягкое свечение и аккуратные блики. Библиотека и обложки сохраняются локально.",
                color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
        }
        Text("Nexura Music · личная сборка", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun MiniPlayer(
    playbackState: PlaybackUiState,
    onClick: () -> Unit,
    onTogglePlayback: () -> Unit
) {
    Surface(color = Color.Transparent, shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
            .background(Brush.linearGradient(listOf(Color(0x44FFFFFF), Color(0x1CFFFFFF), Color(0x263D315B))), RoundedCornerShape(18.dp))
            .border(1.dp, BorderGlass, RoundedCornerShape(18.dp)).clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = Color(0x553F3155), shape = RoundedCornerShape(12.dp)) {
                if (!playbackState.artworkUrl.isNullOrBlank()) {
                    AsyncImage(model = playbackState.artworkUrl, contentDescription = "Обложка трека",
                        modifier = Modifier.size(44.dp), contentScale = ContentScale.Crop)
                } else {
                    Icon(Icons.Rounded.Headphones, contentDescription = null, tint = Accent, modifier = Modifier.padding(10.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(playbackState.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                Text(
                    playbackState.error ?: playbackState.artist,
                    color = if (playbackState.error != null) Accent else Muted,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            IconButton(onClick = onTogglePlayback) {
                Icon(
                    if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playbackState.isPlaying) "Пауза" else "Воспроизвести",
                    tint = Color.White,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
    }
}

@Composable
private fun PlayerScreen(
    playbackState: PlaybackUiState,
    currentTrackId: String,
    onLoadLyrics: suspend (String) -> MusicLyricsResult,
    onTogglePlayback: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit
 ) {
    var lyricLines by remember { mutableStateOf(emptyList<LyricLine>()) }
    var lyricsMessage by rememberSaveable { mutableStateOf("Текст песни появится здесь.") }
    val lyricsScope = androidx.compose.runtime.rememberCoroutineScope()
    val lyricsListState = rememberLazyListState()
    LaunchedEffect(currentTrackId) {
        lyricLines = emptyList()
        if (currentTrackId.isBlank()) {
            lyricsMessage = "Запусти трек, чтобы найти его текст."
        } else {
            lyricsMessage = "Ищем текст песни…"
            when (val result = onLoadLyrics(currentTrackId)) {
                is MusicLyricsResult.Success -> {
                    lyricLines = result.lines
                    lyricsMessage = if (result.lines.any { it.timeMs != null }) "Текст синхронизирован с музыкой"
                        else "Текст без временных меток"
                }
                is MusicLyricsResult.Failure -> lyricsMessage = result.message
            }
        }
    }
    val activeLyric = LyricsParser.activeLine(lyricLines, playbackState.currentPositionMs)
    LaunchedEffect(activeLyric) {
        if (activeLyric >= 0) lyricsListState.animateScrollToItem(activeLyric)
    }
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("СЕЙЧАС ИГРАЕТ", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Box(
            modifier = Modifier.fillMaxWidth().height(270.dp)
                .background(
                    Brush.linearGradient(listOf(Color(0xFF44214F), Color(0xFF171A32), Color(0xFF7D294E))),
                    RoundedCornerShape(30.dp)
                )
                .border(1.dp, BorderGlass, RoundedCornerShape(30.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (!playbackState.artworkUrl.isNullOrBlank()) {
                AsyncImage(model = playbackState.artworkUrl, contentDescription = "Обложка текущего трека",
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(30.dp)), contentScale = ContentScale.Crop)
            } else {
                Icon(Icons.Rounded.Headphones, contentDescription = null, tint = Color(0xCCFFFFFF), modifier = Modifier.size(82.dp))
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(playbackState.title, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(playbackState.artist, color = Muted, fontSize = 14.sp)
            if (playbackState.error != null) {
                Text(playbackState.error, color = Accent, fontSize = 12.sp)
            }
        }
        Slider(
            value = if (playbackState.durationMs > 0L)
                (playbackState.currentPositionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
            else 0f,
            onValueChange = { fraction ->
                if (playbackState.durationMs > 0L) {
                    onSeekTo((fraction * playbackState.durationMs).toLong())
                }
            },
            enabled = playbackState.durationMs > 0L
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(playbackState.currentPositionMs), color = Muted, fontSize = 11.sp)
            Text(formatTime(playbackState.durationMs), color = Muted, fontSize = 11.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onSkipPrevious) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Предыдущий трек", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Surface(color = Color(0x44FF4778), shape = CircleShape, modifier = Modifier.size(68.dp).clickable(onClick = onTogglePlayback)) {
                Icon(
                    if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playbackState.isPlaying) "Пауза" else "Воспроизвести",
                    tint = Color.White,
                    modifier = Modifier.padding(16.dp).size(36.dp)
                )
            }
            IconButton(onClick = onSkipNext) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Следующий трек", tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
        GlassCard {
            Text("Текст песни", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(lyricsMessage, color = Muted, fontSize = 12.sp)
            if (lyricLines.isNotEmpty()) {
                LazyColumn(
                    state = lyricsListState,
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(lyricLines.size) { index ->
                        val line = lyricLines[index]
                        Text(
                            line.text,
                            color = if (index == activeLyric) Color.White else Muted,
                            fontSize = if (index == activeLyric) 17.sp else 14.sp,
                            fontWeight = if (index == activeLyric) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        GlassCard {
            Text(
                if (playbackState.isPlaying) "Воспроизведение активно"
                else if (playbackState.isBuffering) "Подключаем аудиопоток…"
                else "Готов к воспроизведению",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "Тексты доступны, когда Яндекс предоставляет их для выбранной композиции.",
                color = Muted,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Surface(color = Color.Transparent, shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth().navigationBarsPadding()
            .background(Brush.linearGradient(listOf(Color(0x3DFFFFFF), Color(0x171C1C2A), Color(0x2C513B6A))), RoundedCornerShape(24.dp))
            .border(1.dp, BorderGlass, RoundedCornerShape(24.dp))) {
        Row(Modifier.padding(vertical = 10.dp, horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            BottomItem(Tab.HOME, selected, Icons.Rounded.Home, onSelect)
            BottomItem(Tab.SEARCH, selected, Icons.Rounded.Search, onSelect)
            BottomItem(Tab.LIBRARY, selected, Icons.Rounded.LibraryMusic, onSelect)
            BottomItem(Tab.SETTINGS, selected, Icons.Rounded.Settings, onSelect)
        }
    }
}

@Composable
private fun BottomItem(tab: Tab, selected: Tab, icon: androidx.compose.ui.graphics.vector.ImageVector, onSelect: (Tab) -> Unit) {
    val active = tab == selected
    Column(Modifier.clickable { onSelect(tab) }.padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = tab.title, tint = if (active) Accent else Muted, modifier = Modifier.size(21.dp))
        Text(tab.title, color = if (active) Color.White else Muted, fontSize = 10.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Color.Transparent, shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth()
            .background(Brush.linearGradient(listOf(Color(0x35FFFFFF), Color(0x12FFFFFF), Color(0x1F8A69B5))), RoundedCornerShape(26.dp))
            .border(1.dp, BorderGlass, RoundedCornerShape(26.dp))) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun QuickTile(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.height(92.dp)
        .background(Brush.linearGradient(listOf(Color(0x35FFFFFF), Color(0x12FFFFFF), Color(0x254A3C68))), RoundedCornerShape(20.dp))
        .border(1.dp, BorderGlass, RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween) {
        Icon(icon, contentDescription = title, tint = Color.White, modifier = Modifier.size(21.dp))
        Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}


private fun formatTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

private fun parsePlaylistResults(payload: com.google.gson.JsonObject): List<String> =
    MusicJsonParser.playlists(payload).map { (kind, title) -> "$kind|$title" }

private fun parseTrackResults(payload: com.google.gson.JsonObject): List<String> =
    MusicJsonParser.tracks(payload).map { track ->
        if (track.artists.isBlank()) track.title else "${track.title} — ${track.artists}"
    }.take(8)
