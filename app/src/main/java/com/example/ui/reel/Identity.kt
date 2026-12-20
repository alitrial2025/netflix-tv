package com.example.ui.reel

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.example.ui.components.profileAvatarRequest
import kotlin.math.*
import kotlin.random.Random

internal val Ice = Color(0xFF8BF4E4)
internal val Lilac = Color(0xFFC3B0FF)
internal val Coral = Color(0xFFFFAA97)

@Composable
internal fun Heading(text: String, size: Int = 36, modifier: Modifier = Modifier, color: Color = Color.White) {
    Text(text, modifier, color, size.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.04f * size).sp,
        lineHeight = (size * 1.08f).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun Kicker(text: String, color: Color = Ice, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier, color, 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun initialControl(): FocusRequester {
    val first = remember { FocusRequester() }
    LaunchedEffect(first) { withFrameNanos { }; first.requestFocus() }
    return first
}

@Composable
internal fun Modifier.tvAction(label: String, selected: Boolean, action: () -> Unit): Modifier =
    selectableTile(label, selected, action).onKeyEvent {
        val event = it.nativeKeyEvent
        if (!event.keyCode.isOk()) return@onKeyEvent false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) action()
        true
    }.focusable()

@Composable
internal fun ActionPill(label: String, modifier: Modifier = Modifier, color: Color = Ice, action: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale = animateFloatAsState(if (focused) 1.04f else 1f, tween(135), label = "Action focus")
    Box(modifier.height(43.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .clip(CircleShape).background(if (focused) Color.White else color.copy(.16f))
        .onFocusChanged { focused = it.isFocused }.tvAction(label, focused, action)
        .padding(horizontal = 21.dp), contentAlignment = Alignment.Center) {
        Label(label, 15, color = if (focused) Night else color)
    }
}

@Composable
internal fun Setting(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier,
                     chosen: Boolean = false, accent: Color = Ice, action: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val travel = animateFloatAsState(if (focused) 5f else 0f, tween(160), label = "Setting focus")
    val ink = if (focused) Night else Color.White
    Row(modifier.height(48.dp).graphicsLayer { translationX = travel.value * density }
        .clip(RoundedCornerShape(13.dp))
        .background(if (focused) Color.White else if (chosen) accent.copy(.18f) else Color.White.copy(.075f))
        .onFocusChanged { focused = it.isFocused }.tvAction(label, chosen, action)
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), if (focused) Night else accent)
        Label(label, 15, Modifier.padding(start = 10.dp).weight(1f), ink)
        if (value.isNotBlank()) Label(value, 13, Modifier.widthIn(max = 131.dp), if (focused) Night else Mist, false)
        Icon(Icons.Default.ChevronRight, null, Modifier.size(18.dp), ink.copy(.7f))
    }
}

@Composable
internal fun Portrait(name: String, url: String?, color: Color, size: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Box(modifier.size(size.dp).clip(CircleShape).background(Brush.linearGradient(
        listOf(lerp(color, Color.White, .23f), lerp(color, Night, .46f)))), contentAlignment = Alignment.Center) {
        var loaded by remember(url) { mutableStateOf(false) }
        if (!loaded) Heading(name.trim().take(1).uppercase().ifBlank { "?" }, size * 2 / 5)
        if (!url.isNullOrBlank()) {
            val request = remember(context, url, size) {
                if (size <= 80) profileAvatarRequest(context, url)
                else profileAvatarRequest(context, url).newBuilder().size(320, 320).build()
            }
            AsyncImage(request, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                onSuccess = { loaded = true }, onError = { loaded = false })
        }
    }
}

/** Cached night sky, orbital markings, layered ridges and lake reflections. */
@Composable
internal fun NightSky(accent: Color = Ice, centerX: Float = .75f, centerY: Float = .43f,
                      landscape: Boolean = true) {
    Box(Modifier.fillMaxSize().drawWithCache {
        val unit = size.width / 960f
        val center = Offset(size.width * centerX, size.height * centerY)
        val halo = Brush.radialGradient(listOf(lerp(Night, accent, .63f), lerp(Night, accent, .24f),
            Color(0xFF0A1122), Night), center, 498 * unit)
        val random = Random(753)
        val stars = List(150) { Offset(random.nextFloat() * size.width, random.nextFloat() * size.height * .79f) }
        val ticks = Path()
        for (i in 0 until 144) {
            val angle = (i * PI / 72).toFloat()
            val ray = Offset(cos(angle), sin(angle)) * unit
            val from = center + ray * 133f
            val to = center + ray * if (i % 12 == 0) 145f else 137f
            ticks.moveTo(from.x, from.y)
            ticks.lineTo(to.x, to.y)
        }
        val lake = 417 * unit
        val ridges = List(4) { depth ->
            Path().apply {
                moveTo(0f, lake)
                for (i in 0..160) {
                    val x = i * 6f
                    val axis = abs(x - center.x / unit)
                    val peak = (65 + 24 * sin(i * .13f + depth) + 8 * sin(i * .48f) + random.nextInt(10)) *
                        (.44f + min(1f, axis / 210f)) * (1f - depth * .21f)
                    lineTo(x * unit, lake - peak * unit)
                }
                lineTo(size.width, lake)
                close()
            }
        }
        val ripples = List(58) { i ->
            val x = center.x + (random.nextFloat() - .5f) * (82 + i * 2) * unit
            Offset(x, lake + (i * 2 + 1) * unit) to (random.nextFloat() * 46 + 6) * unit
        }
        val shade = Brush.horizontalGradient(0f to Night, .34f to Night.copy(.94f), .68f to Color.Transparent)
        onDrawBehind {
            drawRect(halo)
            stars.forEachIndexed { i, star ->
                drawCircle(Color.White.copy(if (i % 7 == 0) .85f else .42f), unit * (if (i % 7 == 0) 1f else .56f), star)
            }
            if (landscape) {
                for (r in listOf(117, 152, 209, 293, 397)) {
                    drawCircle(accent.copy(if (r < 200) .46f else .18f), r * unit, center, style = Stroke(.85f * unit))
                }
                drawPath(ticks, Color.White.copy(.64f), style = Stroke(unit))
                listOf(152 to .48f, 209 to 3.7f, 293 to 5.88f).forEach { (r, angle) ->
                    drawCircle(Cream, 3.2f * unit, center + Offset(cos(angle), sin(angle)) * (r * unit))
                }
                ridges.forEachIndexed { i, path -> drawPath(path, lerp(Night, accent, .30f - i * .094f)) }
                drawRect(lerp(Night, accent, .085f), Offset(0f, lake))
                ripples.forEachIndexed { i, (start, length) ->
                    drawLine(accent.copy(.47f * (1f - i / 58f)), start, start + Offset(length, 0f), unit)
                }
            }
            if (centerX > .6f) drawRect(shade)
        }
    })
}

@Composable
internal fun IdentityPage(name: String, url: String?, color: Color, accent: Color,
                          step: Int, title: String, caption: String, content: @Composable ColumnScope.() -> Unit) {
    ReelStage {
        val tone by animateColorAsState(accent, tween(280), label = "Identity tone")
        NightSky(tone)
        Row(Modifier.offset(54.dp, 29.dp), verticalAlignment = Alignment.CenterVertically) {
            Wordmark()
            if (step > 0) {
                Kicker("Profile setup", tone, Modifier.padding(start = 22.dp, end = 15.dp))
                repeat(3) { i ->
                    Box(Modifier.padding(end = 5.dp).size(if (i == step - 1) 38.dp else 17.dp, 4.dp)
                        .background(if (i < step) tone else Frost, CircleShape))
                }
            }
        }
        Box(Modifier.offset(619.dp, 131.dp).size(202.dp).border(3.dp, Color.White, CircleShape).padding(7.dp)) {
            Portrait(name, url, color, 188)
        }
        Column(Modifier.offset(540.dp, 431.dp).width(360.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Heading(name.ifBlank { "New profile" }, 24)
            Spacer(Modifier.height(6.dp))
            Kicker(caption, tone)
        }
        Column(Modifier.offset(54.dp, 88.dp).width(440.dp)) {
            Heading(title, 36)
            Spacer(Modifier.height(22.dp))
            content()
        }
    }
}
