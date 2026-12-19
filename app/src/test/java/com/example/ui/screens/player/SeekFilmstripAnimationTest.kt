package com.example.ui.screens.player

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.example.ui.screens.ThumbnailCue
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-mdpi", sdk = [34], application = Application::class)
class SeekFilmstripAnimationTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun framesGlideBeneathStationaryRingAndLandOnTheNextScene() {
        val sprite = File(rule.activity.cacheDir, "seek-preview-test.png")
        val bitmap = Bitmap.createBitmap(960, 90, Bitmap.Config.ARGB_8888)
        val colors = intArrayOf(0xffb03030.toInt(), 0xff308050.toInt(), 0xff3060b0.toInt(), 0xffc09030.toInt(), 0xff8050b0.toInt(), 0xff309090.toInt())
        for (x in 0 until 960) for (y in 0 until 90) bitmap.setPixel(x, y, colors[x / 160])
        sprite.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val cues = (0..5).map { ThumbnailCue(it * 10_000L, (it + 1) * 10_000L, sprite.toURI().toString(), it * 160, 0, 160, 90) }
        val time = mutableLongStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                ThumbnailSeekingBand(time.longValue, 60, cues)
            }
        }
        rule.mainClock.advanceTimeBy(32)
        fun bounds(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val initial = bounds("seek_thumbnail_ring")
        val incoming = bounds("seek_frame_1")
        rule.runOnUiThread { time.longValue = 10_000L }
        rule.mainClock.advanceTimeBy(80)
        val middle = bounds("seek_frame_1")
        assertEquals(initial, bounds("seek_thumbnail_ring"))
        rule.mainClock.advanceTimeBy(600)
        val end = bounds("seek_frame_1")
        assertEquals(initial, bounds("seek_thumbnail_ring"))
        assertTrue(middle.center.x < incoming.center.x)
        assertTrue(middle.center.x > end.center.x)
        assertTrue(middle.width > incoming.width && middle.width < end.width)
        assertEquals(initial.center.x, end.center.x, 1f)
        rule.waitUntil(5_000L) {
            ShadowLooper.idleMainLooper()
            rule.mainClock.advanceTimeByFrame()
            rule.onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).fetchSemanticsNodes().isEmpty()
        }
        val output = File("build/reports/tv-player-review").apply { mkdirs() }
        val screenshot = File(output, "seek-filmstrip.png")
        if (screenshot.exists()) check(screenshot.delete())
        // Roborazzi renders Robolectric's native canvas; captureToImage requires a real window draw.
        // Record this generated fixture even in the normal unit-test task, which disables captures.
        rule.onRoot().captureRoboImage(screenshot.path,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        assertTrue("The current run must produce the preview image", screenshot.isFile)
        val pixels = requireNotNull(BitmapFactory.decodeFile(screenshot.path))
        assertEquals(0xff9b2a2a.toInt(), pixels.getPixel(311, 270))  // 88% opacity on black
        assertEquals(colors[1], pixels.getPixel(480, 270))
        assertEquals(0xff2a549b.toInt(), pixels.getPixel(649, 270))
        pixels.recycle()
    }
}
