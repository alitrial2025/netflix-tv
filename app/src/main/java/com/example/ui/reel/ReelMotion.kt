package com.example.ui.reel

import androidx.compose.animation.*
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs
import kotlin.math.floor

// A new D-pad event retargets the spring at its current velocity, including reversals.
@Composable
internal fun reelPosition(index: Int): State<Float> = animateFloatAsState(
    index.toFloat(), spring(dampingRatio = 1f, stiffness = 390f, visibilityThreshold = .002f),
    label = "Reel travel"
)

// Only change the composition window when a whole card passes. The actual motion
// is read in the graphics layer, so image requests don't restart on each frame.
@Composable
internal fun visibleAnchor(position: State<Float>): Int {
    val anchor by remember(position) { derivedStateOf { floor(position.value).toInt() } }
    return anchor
}

internal fun expansion(distance: Float): Float {
    val t = (1f - abs(distance)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

internal fun Modifier.slideSlot(index: Int, first: State<Float>, step: Int) = graphicsLayer {
    translationX = (index - first.value) * step * density
}

@Composable
internal fun SlidingShelf(index: Pair<Int, Int>, modifier: Modifier, travelFraction: Float = 1f,
                          content: @Composable (Pair<Int, Int>) -> Unit) {
    AnimatedContent(index, modifier, transitionSpec = {
        val sign = if (compareValuesBy(targetState, initialState, { it.first }, { it.second }) > 0) 1 else -1
        (slideInVertically(tween(285)) { (it * sign * travelFraction).toInt() } + fadeIn(tween(185))) togetherWith
            (slideOutVertically(tween(285)) { (-it * sign * travelFraction).toInt() } + fadeOut(tween(220)))
    }, label = "Vertical shelf", content = { page -> Box(Modifier.fillMaxSize()) { content(page) } })
}

@Composable
internal fun SlidingStrip(count: Int, index: Int, visible: Int, width: Int, gap: Int, height: Int,
                          ring: Color, content: @Composable (Int) -> Unit) {
    val start = (index - visible / 2).coerceIn(0, (count - visible).coerceAtLeast(0))
    val first = reelPosition(start)
    val slot = reelPosition(index - start)
    val anchor = visibleAnchor(first)
    val stride = width + gap
    Box(Modifier.size((visible * stride - gap).dp, height.dp).clipToBounds()) {
        for (i in maxOf(0, anchor - 1)..minOf(count - 1, anchor + visible + 1)) {
            key(i) {
                Box(Modifier.slideSlot(i, first, stride).size(width.dp, height.dp)) { content(i) }
            }
        }
        Box(Modifier.graphicsLayer { translationX = slot.value * stride * density }
            .size(width.dp, height.dp).border(3.dp, ring, RoundedCornerShape(8.dp)))
    }
}
