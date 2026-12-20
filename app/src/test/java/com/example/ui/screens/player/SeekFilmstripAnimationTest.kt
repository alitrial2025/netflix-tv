package com.example.ui.screens.player

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.NetMirrorStream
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
        rule.runOnUiThread {
            time.longValue = 10_000L
            Snapshot.sendApplyNotifications()
        }
        rule.mainClock.advanceTimeBy(80)
        val middle = bounds("seek_frame_1")
        assertEquals(initial, bounds("seek_thumbnail_ring"))
        rule.mainClock.advanceTimeBy(600)
        val end = bounds("seek_frame_1")
        assertEquals(initial, bounds("seek_thumbnail_ring"))
        assertTrue("incoming=$incoming middle=$middle end=$end", middle.center.x < incoming.center.x)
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

    private val stream = NetMirrorStream("https://cdn.example/stream.m3u8", emptyMap(), emptyList(),
        "Public HLS [NewTV]", Long.MAX_VALUE, "Fixture")

    private fun saveBitmap(name: String, bitmap: Bitmap): String {
        val file = File(rule.activity.cacheDir, name)
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
        return file.toURI().toString()
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun brokenTilesRecoverIndividuallyAndKeepTheHealthyNeighbor() {
        val sheet = Bitmap.createBitmap(320, 90, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLACK)
            android.graphics.Canvas(this).drawRect(0f, 0f, 160f, 90f, android.graphics.Paint().apply {
                color = 0xffb03030.toInt()
            })
        }
        val url = saveBitmap("mixed-sheet.png", sheet)
        val replacement = saveBitmap("recovered.png", Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
            .apply { eraseColor(0xff308050.toInt()) })
        val cues = listOf(
            ThumbnailCue(0, 5_000, url, 0, 0, 160, 90),
            ThumbnailCue(5_000, 10_000, url, 160, 0, 160, 90), // black padding
            ThumbnailCue(10_000, 15_000, url, 400, 0, 160, 90), // outside sheet
            ThumbnailCue(15_000, 20_000, File(rule.activity.cacheDir, "missing.png").toURI().toString(), 0, 0, 0, 0)
        )
        val requests = mutableListOf<Long>()
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                ThumbnailSeekingBand(5_000, 20, cues, stream) { _, time ->
                    requests.add(time)
                    if (time == 5_000L) ThumbnailCue(time, 10_000, replacement, 0, 0, 160, 90) else null
                }
            }
        }
        rule.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            rule.mainClock.advanceTimeBy(64)
            requests.size == 3 && rule.onAllNodes(hasTestTag("seek_image_1")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(listOf(5_000L, 10_000L, 15_000L), requests.sorted())
        rule.onNodeWithText("00:10").assertExists()
        rule.onNodeWithText("00:15").assertExists()
        val file = File("build/reports/tv-player-review/seek-recovery.png")
        rule.onRoot().captureRoboImage(file.path,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val pixels = requireNotNull(BitmapFactory.decodeFile(file.path))
        assertEquals(0xff9b2a2a.toInt(), pixels.getPixel(311, 270))
        assertEquals(0xff308050.toInt(), pixels.getPixel(480, 270))
        pixels.recycle()
    }

    @Test fun rapidRemoteStepsOnlyStartExtractionAtTheSettledPosition() {
        val cursor = mutableLongStateOf(0L)
        val requests = mutableListOf<Long>()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            ThumbnailSeekingBand(cursor.longValue, 300, emptyList(), stream) { _, time ->
                requests.add(time)
                null
            }
        }
        for (step in listOf(1, 1, 1, -1, 1, 1)) {
            rule.runOnUiThread {
                cursor.longValue = seekTarget(cursor.longValue, step, 300_000)
                Snapshot.sendApplyNotifications()
            }
            rule.mainClock.advanceTimeBy(64)
        }
        assertTrue("requests=$requests cursor=${cursor.longValue}", requests.isEmpty())
        rule.mainClock.advanceTimeBy(600)
        assertEquals(40_000L, requests.first())
        assertEquals(requests.distinct(), requests)
        assertTrue(requests.size <= 7)
        rule.onNodeWithText("00:40").assertExists()
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun playbackFramesShowImmediatelyWithoutAStoryboardOrSecondDownload() {
        val history = PlaybackSeekFrames()
        val colors = listOf(0xffb03030.toInt(), 0xff308050.toInt(), 0xff3060b0.toInt())
        colors.forEachIndexed { i, color ->
            history.sample(i * 10_000L + 1_000) {
                Bitmap.createBitmap(256, 144, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
            }
        }
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                ThumbnailSeekingBand(12_000, 30, emptyList(), stream, history) { _, _ ->
                    error("An already displayed scene must not download again")
                }
            }
        }
        rule.mainClock.advanceTimeBy(500)
        val file = File("build/reports/tv-player-review/seek-history.png")
        rule.onRoot().captureRoboImage(file.path,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val pixels = requireNotNull(BitmapFactory.decodeFile(file.path))
        assertEquals(0xff9b2a2a.toInt(), pixels.getPixel(311, 270))
        assertEquals(colors[1], pixels.getPixel(480, 270))
        assertEquals(0xff2a549b.toInt(), pixels.getPixel(649, 270))
        pixels.recycle()
    }

    @Test fun historyRejectsBlankFramesAndNeverRepeatsAPictureAtOtherTimes() {
        val history = PlaybackSeekFrames()
        val blank = Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLACK) }
        history.sample(0L) { blank }
        assertTrue(blank.isRecycled)
        assertNull(history.frame(0, 10_000))
        repeat(25) { i ->
            history.sample(i * 10_000L + 1000) {
                Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLUE) }
            }
        }
        history.sample(242_000L) { error("Only one capture per interval") }
        assertNull(history.frame(0, 10_000))
        assertNotNull(history.frame(240_000, 245_000))
        assertNull(history.frame(245_000, 250_000))
        assertNull(history.frame(250_000, 260_000))
    }
}
