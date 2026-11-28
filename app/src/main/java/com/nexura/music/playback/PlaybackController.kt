package com.nexura.music.playback

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.nexura.music.playback.NexuraPlaybackService

data class PlaybackUiState(
    val title: String = "Трек пока не выбран",
    val artist: String = "Подключите каталог Яндекс Музыки",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val artworkUrl: String? = null,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null
)

class PlaybackController(
    context: Context,
    private val onStateChanged: (PlaybackUiState) -> Unit,
    private val onTrackEnded: () -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)
    private val sessionToken = SessionToken(
        appContext,
        ComponentName(appContext, NexuraPlaybackService::class.java)
    )
    private val controllerFuture = MediaController.Builder(appContext, sessionToken).buildAsync()
    private var controller: MediaController? = null
    @Volatile private var currentArtworkUrl: String? = null
    private var lastPlaybackError: String? = null
    private val progressHandler = Handler(Looper.getMainLooper())
    private val progressRunnable = object : Runnable {
        override fun run() {
            publish()
            if (controller?.isPlaying == true) progressHandler.postDelayed(this, 500L)
        }
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            progressHandler.removeCallbacks(progressRunnable)
            publish()
            if (isPlaying) progressHandler.postDelayed(progressRunnable, 500L)
        }
        override fun onPlaybackStateChanged(playbackState: Int) {
            publish()
            if (playbackState == Player.STATE_ENDED) {
                progressHandler.removeCallbacks(progressRunnable)
                onTrackEnded()
            }
        }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = publish()
        override fun onPlayerError(error: PlaybackException) {
            lastPlaybackError = error.message ?: "Ошибка воспроизведения"
            publish()
        }
    }

    init {
        controllerFuture.addListener({
            try {
                controller = controllerFuture.get().also { it.addListener(listener) }
                publish()
            } catch (error: Exception) {
                lastPlaybackError = error.message ?: "Не удалось подключить системный плеер"
                publish()
            }
        }, mainExecutor)
    }

    fun play(url: String, title: String, artist: String, artworkUrl: String? = null) {
        lastPlaybackError = null
        currentArtworkUrl = artworkUrl?.takeIf { it.isNotBlank() }
        controllerFuture.addListener({
            try {
                val player = controller ?: controllerFuture.get().also {
                    controller = it
                    it.addListener(listener)
                }
                // Do not pass artworkUri to Media3's legacy MediaSession bridge.
                // Some Android builds recycle the decoded bitmap while scaling metadata,
                // causing Bitmap.createScaledBitmap() to crash the playback process.
                // Keep artwork in the app UI; title/artist remain available to system controls.
                val metadata = MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .build()
                player.setMediaItem(MediaItem.Builder().setUri(url).setMediaMetadata(metadata).build())
                player.prepare()
                player.play()
                publish()
            } catch (error: Exception) {
                lastPlaybackError = error.message ?: "Не удалось начать воспроизведение"
                publish()
            }
        }, mainExecutor)
    }

    fun stop() {
        lastPlaybackError = null
        currentArtworkUrl = null
        controller?.stop()
        controller?.clearMediaItems()
        publish()
    }

    fun togglePlayback() {
        controller?.let { player ->
            if (player.isPlaying) player.pause() else player.play()
            publish()
        }
    }

    fun skipNext() {
        controller?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        controller?.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        publish()
    }

    fun release() {
        progressHandler.removeCallbacks(progressRunnable)
        controller?.removeListener(listener)
        controller = null
        MediaController.releaseFuture(controllerFuture)
    }

    private fun publish() = onStateChanged(snapshot())

    private fun snapshot(): PlaybackUiState {
        val player = controller
        val metadata = player?.currentMediaItem?.mediaMetadata
        return PlaybackUiState(
            title = metadata?.title?.toString()?.takeIf { it.isNotBlank() } ?: "Трек пока не выбран",
            artist = metadata?.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Nexura Music",
            isPlaying = player?.isPlaying == true,
            isBuffering = player?.playbackState == Player.STATE_BUFFERING,
            artworkUrl = currentArtworkUrl,
            currentPositionMs = player?.currentPosition?.coerceAtLeast(0L) ?: 0L,
            durationMs = player?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L,
            error = lastPlaybackError
        )
    }
}
