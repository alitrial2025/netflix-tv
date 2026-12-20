@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ui.screens.player

import android.graphics.Bitmap
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.SeekFrameExtractor.Companion.FRAME_INTERVAL_MS
import com.example.data.hasScenePixels
import kotlinx.coroutines.delay

/** Main-thread, media-scoped history. Only ever show a frame within its own interval. */
internal class PlaybackSeekFrames {
    private val frames = mutableStateMapOf<Long, Bitmap>()
    private val order = ArrayDeque<Long>()

    fun frame(startMs: Long, endMs: Long): Bitmap? =
        frames.entries.firstOrNull { it.key >= startMs && it.key < endMs }?.value

    fun sample(positionMs: Long, read: () -> Bitmap?) {
        if (positionMs < 0) return
        val start = positionMs / FRAME_INTERVAL_MS * FRAME_INTERVAL_MS
        if (frame(start, start + FRAME_INTERVAL_MS) != null) return
        val bitmap = read() ?: return
        if (!bitmap.hasScenePixels()) {
            bitmap.recycle()
            return
        }
        // 24 x 256 x 144 ARGB frames stay under 3.4 MiB. The renderer can
        // still hold an evicted frame during an animation, so don't recycle it.
        if (order.size == 24) frames.remove(order.removeFirst())
        order.addLast(positionMs)
        frames[positionMs] = bitmap
    }
}

@Composable
internal fun CapturePlaybackFrames(
    frames: PlaybackSeekFrames, player: ExoPlayer, texture: TextureView?, mediaId: String, enabled: Boolean
) {
    LaunchedEffect(frames, player, texture, enabled) {
        if (!enabled || texture == null) return@LaunchedEffect
        while (true) {
            val before = player.currentPosition
            // Don't label the last picture before a seek with the new position.
            delay(350)
            val position = player.currentPosition
            if (player.currentMediaItem?.mediaId == mediaId && player.playbackState == Player.STATE_READY &&
                position - before in 0L..1_500L && texture.isAvailable && !player.isPlayingAd &&
                player.videoFormat?.drmInitData == null && player.currentMediaItem?.localConfiguration?.drmConfiguration == null) {
                frames.sample(position) {
                    try { texture.getBitmap(256, 144) } catch (_: RuntimeException) { null }
                }
            }
            delay(650)
        }
    }
}
