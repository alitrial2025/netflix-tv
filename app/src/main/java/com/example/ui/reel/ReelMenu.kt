package com.example.ui.reel

import android.view.KeyEvent.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.ui.NetflixViewModel
import com.example.ui.util.TvMotion

/** Keep the reel mounted and block taps behind the open panel. */
@Composable
internal fun ReelMenuLayer(anchor: Alignment, dismiss: () -> Unit, content: @Composable () -> Unit) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(TvMotion.duration(165))) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { dismiss() } }
            .padding(top = 50.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Night.copy(.52f)))))
        Box(Modifier.align(anchor).padding(top = 54.dp, end = if (anchor == Alignment.TopEnd) 102.dp else 0.dp)
            .graphicsLayer {
                alpha = reveal.value
                translationY = -9.dp.toPx() * (1 - reveal.value)
            }) { content() }
    }
}

@Composable
internal fun ReelSections(vm: NetflixViewModel, current: String, choose: (String) -> Unit, dismiss: () -> Unit) {
    val sections = remember { listOf("Home", "Series", "Films", "My Netflix") }
    val icons = listOf(Icons.Default.Home, Icons.Default.Tv, Icons.Default.Movie, Icons.Default.BookmarkBorder)
    var cursor by remember(current) { mutableIntStateOf(sections.indexOf(current).coerceAtLeast(0)) }
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.width(216.dp).shadow(12.dp, shape)
        .background(Brush.verticalGradient(listOf(Color(0xFF193144), Night)), shape)
        .border(1.dp, Color.White.copy(.18f), shape)
        .reelInput(vm) { code, _ ->
            when {
                code.isOk() -> choose(sections[cursor])
                code == KEYCODE_DPAD_UP -> if (cursor == 0) dismiss() else cursor--
                code == KEYCODE_DPAD_DOWN -> cursor = (cursor + 1).coerceAtMost(sections.lastIndex)
                code == KEYCODE_MENU || code == KEYCODE_ESCAPE -> dismiss()
                else -> return@reelInput false
            }
            true
        }.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        sections.forEachIndexed { i, name ->
            val focused = cursor == i
            val ink = if (focused) Night else Color.White
            Row(Modifier.fillMaxWidth().height(40.dp)
                .background(if (focused) Color.White else Color.Transparent, CircleShape)
                .selectableTile(name, focused) { choose(name) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icons[i], null, Modifier.size(20.dp), ink)
                Label(name, 15, Modifier.weight(1f), ink)
                if (name == current) Icon(Icons.Default.Check, "Current section", Modifier.size(17.dp), ink)
            }
        }
    }
}
