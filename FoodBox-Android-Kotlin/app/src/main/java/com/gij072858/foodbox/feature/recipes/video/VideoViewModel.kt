package com.gij072858.foodbox.feature.recipes.video

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.gij072858.foodbox.FoodBoxApp
import com.gij072858.foodbox.core.service.video.BiliStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface InlineState {
    data object Idle : InlineState
    data object Resolving : InlineState
    data class Ready(val stream: BiliStream) : InlineState
}

/**
 * 详情页内嵌播放的唯一播放器。小窗与全屏共用同一个 ExoPlayer，切换时不重建、不重新缓冲。
 * DASH 的视频与音频各建一个 ProgressiveMediaSource，再用 MergingMediaSource 合并；单文件流只用一个源。
 * 所有请求带 BiliStream.headers（Referer / User-Agent / Origin）。在主线程使用。
 */
@Stable
class InlineVideoController(private val app: FoodBoxApp, private val scope: CoroutineScope) {
    var state by mutableStateOf<InlineState>(InlineState.Idle)
        private set
    var player by mutableStateOf<ExoPlayer?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var position by mutableLongStateOf(0L)
        private set
    var duration by mutableLongStateOf(0L)
        private set
    /** 画面宽高比；解析出真实尺寸前按 16:9 */
    var aspect by mutableFloatStateOf(16f / 9f)
        private set
    var title by mutableStateOf("")
        private set

    /** 由壳级弹层置位；为 true 时画面交给全屏层 */
    var fullscreen by mutableStateOf(false)

    /** 解析或播放失败；调用方交给浏览器 */
    var onFailure: (String) -> Unit = {}

    private var resolveJob: Job? = null
    private var ticker: Job? = null

    fun start(pageUrl: String, title: String) {
        if (state != InlineState.Idle) return
        this.title = title
        state = InlineState.Resolving
        resolveJob = scope.launch {
            val stream = try {
                withContext(Dispatchers.IO) { app.videoProxy.resolve(pageUrl) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state = InlineState.Idle
                onFailure(e.message ?: e.javaClass.simpleName)
                return@launch
            }
            duration = stream.durationMs
            player = build(stream)
            state = InlineState.Ready(stream)
            startTicker()
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun build(stream: BiliStream): ExoPlayer {
        val factory = OkHttpDataSource.Factory(app.http).setDefaultRequestProperties(stream.headers)
        val sources = buildList<MediaSource> {
            add(ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(stream.videoUrl)))
            if (stream.isSplit) {
                add(ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(stream.audioUrl)))
            }
        }
        return ExoPlayer.Builder(app).build().apply {
            setMediaSource(if (sources.size == 1) sources[0] else MergingMediaSource(true, *sources.toTypedArray()))
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    playing = isPlaying
                }

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val reason = error.errorCodeName
                    close()
                    onFailure(reason)
                }
            })
            playWhenReady = true
            prepare()
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val p = player ?: break
                position = p.currentPosition
                if (p.duration != C.TIME_UNSET && p.duration > 0) duration = p.duration
                delay(250)
            }
        }
    }

    fun toggle() {
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
        } else {
            if (p.playbackState == Player.STATE_ENDED) p.seekTo(0)
            p.play()
        }
    }

    fun pause() {
        player?.pause()
    }

    fun seekTo(ms: Long) {
        val p = player ?: return
        val target = if (duration > 0) ms.coerceIn(0, duration) else ms.coerceAtLeast(0)
        p.seekTo(target)
        position = target
    }

    fun seekBy(deltaMs: Long) = seekTo((player?.currentPosition ?: 0L) + deltaMs)

    /** 收起小窗并释放播放器 */
    fun close() {
        resolveJob?.cancel()
        ticker?.cancel()
        player?.release()
        player = null
        playing = false
        fullscreen = false
        position = 0L
        state = InlineState.Idle
    }
}

/** 随详情页的导航条目存活；离开详情即释放播放器 */
class InlineVideoViewModel(app: FoodBoxApp) : ViewModel() {
    val controller = InlineVideoController(app, viewModelScope)

    override fun onCleared() {
        controller.close()
    }
}
