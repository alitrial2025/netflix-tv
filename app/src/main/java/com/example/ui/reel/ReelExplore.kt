package com.example.ui.reel

import android.view.KeyEvent.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import com.example.model.Movie
import com.example.ui.NetflixViewModel
import com.example.ui.components.ReadyArtwork
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

// Coprime row spacing lets a held arrow traverse the catalog even on the vertical axis.
internal fun exploreStride(count: Int): Int {
    if (count < 5 || count == 6) return 1
    for (step in sqrt(count.toDouble()).toInt().coerceAtLeast(2)..count / 2) {
        var a = count
        var b = step
        while (b != 0) {
            val remainder = a % b
            a = b
            b = remainder
        }
        if (a == 1) return step
    }
    return 1
}

internal fun exploreIndex(x: Int, y: Int, stride: Int, count: Int): Int =
    Math.floorMod(x.toLong() + y.toLong() * stride, count.toLong()).toInt()

// Keep the four directional neighbors on short lists. If a vertical step is
// identical to a horizontal one, show that neighbor just once at rest.
internal fun exploreVisibility(dx: Float, dy: Float, count: Int, stride: Int): Float {
    val ax = abs(dx)
    val ay = abs(dy)
    val edge = ((1.86f - maxOf(ax, ay)) / .7f).coerceIn(0f, 1f)
    if (count >= 13) return edge
    val mask = when {
        count == 1 -> expansion(ax + ay)
        count == 2 -> expansion(ay) * expansion((-dx).coerceAtLeast(0f))
        stride == 1 -> expansion(ay)
        else -> expansion(minOf(ax, ay))
    }
    return edge * mask
}

@Composable
internal fun ReelExplore(vm: NetflixViewModel, seed: Movie, catalog: List<Movie>, lowMemory: Boolean,
                         back: () -> Unit, details: (Movie) -> Unit) {
    // Start with the selected title. Preserve ranking within each genre group.
    val movies = remember(seed.identity, catalog) {
        val entries = (listOf(seed) + catalog).distinctBy { it.identity }
        val (related, rest) = entries.drop(1).partition { item -> item.genreIds.any { it in seed.genreIds } }
        listOf(seed) + related + rest
    }
    val stride = remember(movies.size) { exploreStride(movies.size) }
    var x by rememberSaveable(seed.identity) { mutableIntStateOf(0) }
    var y by rememberSaveable(seed.identity) { mutableIntStateOf(0) }
    fun at(col: Int, row: Int) = movies[exploreIndex(col, row, stride, movies.size)]
    val selected = at(x, y)
    val travelX = reelPosition(x)
    val travelY = reelPosition(y)
    val left = visibleAnchor(travelX)
    val top = visibleAnchor(travelY)
    BackHandler(onBack = back)
    Box(Modifier.fillMaxSize().reelInput(vm) { code, _ ->
        when {
            code.isOk() -> details(at(x, y))
            code !in KEYCODE_DPAD_UP..KEYCODE_DPAD_RIGHT -> return@reelInput false
            movies.size == 1 -> return@reelInput true
            code == KEYCODE_DPAD_LEFT -> x--
            code == KEYCODE_DPAD_RIGHT -> x++
            code == KEYCODE_DPAD_UP -> y--
            code == KEYCODE_DPAD_DOWN -> y++
        }
        true
    }) {
        ExploreBackdrop(selected, lowMemory, travelX, travelY)
        // Key by world coordinate, not movie. The same tile travels across the focus
        // ring even at the catalog seam, and changes of direction keep its velocity.
        val single = movies.size == 1
        val cols = if (single) 0..0 else left - 1..left + 2
        val rows = if (single) 0..0 else top - 1..top + 2
        for (row in rows) for (col in cols) {
            val visible = exploreVisibility((col - x).toFloat(), (row - y).toFloat(), movies.size, stride) > 0f
            val item = at(col, row)
            val active = col == x && row == y
            key(col, row, item.identity) {
                ExploreTile(item, vm, col, row, travelX, travelY, movies.size, stride, visible, active) {
                    if (col == x && row == y) details(item)
                    else { x = col; y = row }
                }
            }
        }
        Box(Modifier.align(Alignment.Center).size(322.dp, 184.dp)
            .border(3.dp, Color.White, RoundedCornerShape(19.dp)))
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(46.dp)
            .background(Brush.verticalGradient(listOf(Night, Color.Transparent))).padding(horizontal = 41.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Wordmark()
            Label("‹   Explore", 17, Modifier.padding(start = 23.dp).selectableTile("Back", false, back))
            Spacer(Modifier.weight(1f))
            if (!single) Kicker("Move in any direction", Color.White)
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(45.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Night))).padding(horizontal = 41.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Label(selected.title, 16, Modifier.weight(1f))
            Label(listOf(selected.year, selected.type, selected.rating).filter(String::isNotBlank)
                .joinToString("   ·   "), 13, color = Mist)
            Label(if (selected.isComingSoon) "OK   Reminder" else "OK   Details", 14, Modifier.padding(start = 28.dp), Cream)
        }
    }
}

@Composable
private fun ExploreBackdrop(movie: Movie, lowMemory: Boolean, x: State<Float>, y: State<Float>) {
    var settled by remember { mutableStateOf(movie) }
    LaunchedEffect(movie.identity) {
        delay(230)
        settled = movie
    }
    if (!lowMemory) {
        ReadyArtwork(heroRequest(settled), null, Modifier.fillMaxSize().graphicsLayer {
            scaleX = 1.09f
            scaleY = scaleX
            translationX = -size.width * .028f * kotlin.math.sin(x.value * .73f)
            translationY = -size.height * .025f * kotlin.math.sin(y.value * .73f)
        })
    }
    val tone = reelAccent(settled)
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(tone.copy(.56f), Night.copy(.94f)))))
}

@Composable
private fun ExploreTile(movie: Movie, vm: NetflixViewModel, col: Int, row: Int,
                        x: State<Float>, y: State<Float>, count: Int, stride: Int,
                        visible: Boolean, active: Boolean, click: () -> Unit) {
    val shape = RoundedCornerShape(15.dp)
    Box(Modifier.offset(324.dp, 183.dp).size(312.dp, 174.dp).graphicsLayer {
        val dx = col - x.value
        val dy = row - y.value
        val focus = expansion(hypot(dx, dy))
        translationX = dx * 303f * density
        translationY = dy * 162f * density
        rotationZ = -dx * dy * 2.4f
        scaleX = .74f + .26f * focus
        scaleY = scaleX
        alpha = exploreVisibility(dx, dy, count, stride) * (.78f + .22f * focus)
    }.clip(shape).background(Night).border(1.dp, Frost, shape)
        .then(if (visible) Modifier.selectableTile(movie.title, active, click) else Modifier)) {
        ReelImage(movie.backdropUrl.ifBlank { movie.posterUrl }, Modifier.fillMaxSize(), 480)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Transparent, .45f to Color.Transparent, 1f to Color.Black.copy(.86f))))
        TitleArt(movie, vm, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).size(188.dp, 52.dp),
            18, center = true)
    }
}
