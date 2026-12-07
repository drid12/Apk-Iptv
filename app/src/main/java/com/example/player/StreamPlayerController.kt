package com.example.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.data.local.ChannelEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AspectResizeMode {
    FIT,
    ZOOM,
    FILL
}

data class PlaybackUiState(
    val currentChannel: ChannelEntity? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isMuted: Boolean = false,
    val isLiveStream: Boolean = false,
    val resolutionLabel: String? = null,
    val aspectMode: AspectResizeMode = AspectResizeMode.FIT,
    val errorMessage: String? = null
)

@OptIn(UnstableApi::class)
class StreamPlayerController(context: Context) {

    private val appContext = context.applicationContext
    private var currentUserAgent: String = "StreamPulse/1.0"

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var _exoPlayer: ExoPlayer? = null

    val player: ExoPlayer
        get() = _exoPlayer ?: buildPlayer(currentUserAgent).also { _exoPlayer = it }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val isBuffering = playbackState == Player.STATE_BUFFERING
            val isLive = _exoPlayer?.isCurrentMediaItemLive == true
            _state.update {
                it.copy(
                    isBuffering = isBuffering,
                    isLiveStream = isLive,
                    errorMessage = if (playbackState == Player.STATE_READY) null else it.errorMessage
                )
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            val label = if (videoSize.height > 0) "${videoSize.height}p" else null
            _state.update { it.copy(resolutionLabel = label) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = error.localizedMessage ?: "Playback error (${error.errorCodeName})"
                )
            }
        }
    }

    private fun buildPlayer(userAgent: String): ExoPlayer {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)

        val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        return ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                addListener(playerListener)
            }
    }

    fun playChannel(
        channel: ChannelEntity,
        autoPlay: Boolean,
        userAgent: String
    ) {
        if (userAgent != currentUserAgent && _exoPlayer != null) {
            _exoPlayer?.removeListener(playerListener)
            _exoPlayer?.release()
            _exoPlayer = null
        }
        currentUserAgent = userAgent

        val activePlayer = player
        _state.update {
            it.copy(
                currentChannel = channel,
                isBuffering = true,
                errorMessage = null,
                resolutionLabel = null
            )
        }

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(channel.streamUrl))
            .setMediaId(channel.id.toString())
            .build()

        activePlayer.setMediaItem(mediaItem)
        activePlayer.prepare()
        activePlayer.playWhenReady = autoPlay
    }

    fun updateFavoriteState(isFavorite: Boolean) {
        _state.update { current ->
            val ch = current.currentChannel ?: return@update current
            current.copy(currentChannel = ch.copy(isFavorite = isFavorite))
        }
    }

    fun togglePlayPause() {
        val activePlayer = _exoPlayer ?: return
        if (activePlayer.isPlaying) {
            activePlayer.pause()
        } else {
            activePlayer.play()
        }
    }

    fun toggleMute() {
        val activePlayer = _exoPlayer ?: return
        val newMuted = !_state.value.isMuted
        activePlayer.volume = if (newMuted) 0f else 1f
        _state.update { it.copy(isMuted = newMuted) }
    }

    fun cycleAspectMode() {
        val next = when (_state.value.aspectMode) {
            AspectResizeMode.FIT -> AspectResizeMode.ZOOM
            AspectResizeMode.ZOOM -> AspectResizeMode.FILL
            AspectResizeMode.FILL -> AspectResizeMode.FIT
        }
        _state.update { it.copy(aspectMode = next) }
    }

    fun retry() {
        val channel = _state.value.currentChannel ?: return
        playChannel(channel, autoPlay = true, userAgent = currentUserAgent)
    }

    fun pause() {
        _exoPlayer?.pause()
    }

    fun release() {
        _exoPlayer?.removeListener(playerListener)
        _exoPlayer?.release()
        _exoPlayer = null
    }
}
