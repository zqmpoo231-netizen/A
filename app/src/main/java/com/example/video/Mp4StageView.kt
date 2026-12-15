package com.example.video

import android.net.Uri
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.VideoActionSegment
import kotlinx.coroutines.delay
import java.io.File

/**
 * Dual-ExoPlayer TextureView stage for zero-flicker crossfade between MP4 clips and sub-segments.
 * Always muted (volume = 0f) so Mira's voice never clashes with video audio.
 * Strictly zero manual sliders or drag gestures.
 */
@OptIn(UnstableApi::class)
@Composable
fun Mp4StageView(
    segment: VideoActionSegment?,
    videoFile: File?,
    totalVideoDurationMs: Long,
    onOneShotFinished: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val player0 = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            playWhenReady = true
        }
    }
    val player1 = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            playWhenReady = true
        }
    }

    var activeSlot by remember { mutableIntStateOf(0) }
    var pendingSlot by remember { mutableIntStateOf(-1) }
    var loadedKeySlot0 by remember { mutableStateOf("") }
    var loadedKeySlot1 by remember { mutableStateOf("") }
    var activeSegmentSlot0 by remember { mutableStateOf<VideoActionSegment?>(null) }
    var activeSegmentSlot1 by remember { mutableStateOf<VideoActionSegment?>(null) }

    // Attach listeners to handle instant first-frame crossfade & one-shot completion
    DisposableEffect(player0, player1) {
        val listener0 = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (pendingSlot == 0) {
                    activeSlot = 0
                    pendingSlot = -1
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && pendingSlot == 0) {
                    activeSlot = 0
                    pendingSlot = -1
                }
                if (playbackState == Player.STATE_ENDED) {
                    val seg = activeSegmentSlot0
                    if (seg != null && !seg.isLoop && activeSlot == 0) {
                        onOneShotFinished(seg.id)
                    }
                }
            }
        }
        val listener1 = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (pendingSlot == 1) {
                    activeSlot = 1
                    pendingSlot = -1
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && pendingSlot == 1) {
                    activeSlot = 1
                    pendingSlot = -1
                }
                if (playbackState == Player.STATE_ENDED) {
                    val seg = activeSegmentSlot1
                    if (seg != null && !seg.isLoop && activeSlot == 1) {
                        onOneShotFinished(seg.id)
                    }
                }
            }
        }

        player0.addListener(listener0)
        player1.addListener(listener1)

        onDispose {
            player0.removeListener(listener0)
            player1.removeListener(listener1)
            player0.release()
            player1.release()
        }
    }

    // Lifecycle pause/resume hygiene
    DisposableEffect(lifecycleOwner, player0, player1) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    player0.pause()
                    player1.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (activeSlot == 0) player0.play() else player1.play()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Load newly requested segment onto standby player and crossfade once ready
    LaunchedEffect(segment?.id, segment?.startMs, segment?.endMs, segment?.isLoop, videoFile?.absolutePath) {
        if (segment == null || videoFile == null || !videoFile.exists()) return@LaunchedEffect

        val targetKey = "${videoFile.absolutePath}|${segment.id}|${segment.startMs}|${segment.endMs}|${segment.isLoop}"
        val currentLoadedKey = if (activeSlot == 0) loadedKeySlot0 else loadedKeySlot1
        if (targetKey == currentLoadedKey) {
            val activePlayer = if (activeSlot == 0) player0 else player1
            if (!activePlayer.isPlaying && activePlayer.playbackState == Player.STATE_ENDED && !segment.isLoop) {
                activePlayer.seekTo(0L)
            }
            activePlayer.playWhenReady = true
            activePlayer.play()
            return@LaunchedEffect
        }

        val standbySlot = if (activeSlot == 0) 1 else 0
        val standbyPlayer = if (standbySlot == 0) player0 else player1

        val mediaBuilder = MediaItem.Builder().setUri(Uri.fromFile(videoFile))
        val useClipping = segment.startMs > 0L ||
            (segment.endMs > segment.startMs && totalVideoDurationMs > 0L && segment.endMs < totalVideoDurationMs - 150L)

        if (useClipping) {
            val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(segment.startMs.coerceAtLeast(0L))
            if (segment.endMs > segment.startMs) {
                clipBuilder.setEndPositionMs(segment.endMs)
            }
            mediaBuilder.setClippingConfiguration(clipBuilder.build())
        }

        if (standbySlot == 0) {
            loadedKeySlot0 = targetKey
            activeSegmentSlot0 = segment
        } else {
            loadedKeySlot1 = targetKey
            activeSegmentSlot1 = segment
        }

        pendingSlot = standbySlot
        standbyPlayer.apply {
            stop()
            clearMediaItems()
            setMediaItem(mediaBuilder.build())
            repeatMode = if (segment.isLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = 0f
            playWhenReady = true
            prepare()
        }
    }

    // Pause inactive outgoing player smoothly after crossfade completes
    LaunchedEffect(activeSlot) {
        delay(220)
        if (activeSlot == 0 && pendingSlot != 1) {
            player1.pause()
        } else if (activeSlot == 1 && pendingSlot != 0) {
            player0.pause()
        }
    }

    val alpha0 by animateFloatAsState(
        targetValue = if (activeSlot == 0) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "slot0Alpha"
    )
    val alpha1 by animateFloatAsState(
        targetValue = if (activeSlot == 1) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "slot1Alpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.mira_texture_player_view, null, false) as PlayerView).apply {
                    player = player0
                }
            },
            update = { view ->
                if (view.player !== player0) view.player = player0
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = alpha0 }
        )

        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.mira_texture_player_view, null, false) as PlayerView).apply {
                    player = player1
                }
            },
            update = { view ->
                if (view.player !== player1) view.player = player1
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = alpha1 }
        )
    }
}
