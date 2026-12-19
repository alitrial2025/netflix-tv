package com.example.ui.reel

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.Movie
import com.example.model.catalogMediaKind
import com.example.ui.NetflixViewModel
import com.example.ui.components.NetflixNLogo
import com.example.ui.screens.PaletteExtractor
import com.example.ui.util.*
import kotlinx.coroutines.delay

internal val Night = Color(0xFF090B11)
internal val Cream = Color(0xFFFFE2AA)
internal val Frost = Color.White.copy(.11f)
internal val Mist = Color(0xFFBBC1CE)
internal val Movie.identity get() = catalogMediaKind() + ":" + id

/** The SVG designs use a 16:9 stage. Scale both drawing and input in Compose layout space. */
@Composable
internal fun ReelStage(modifier: Modifier = Modifier, background: Color = Night, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize().background(background), contentAlignment = Alignment.Center) {
        val scale = minOf(constraints.maxWidth / 960f, constraints.maxHeight / 540f)
        if (scale > 0f) CompositionLocalProvider(LocalDensity provides Density(scale, LocalDensity.current.fontScale)) {
            Box(Modifier.size(960.dp, 540.dp).clip(androidx.compose.ui.graphics.RectangleShape), content = content)
        }
    }
}

@Composable
internal fun Label(value: String, size: Int, modifier: Modifier = Modifier, color: Color = Color.White,
                   bold: Boolean = true, lines: Int = 1) {
    Text(value, modifier, color, size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        lineHeight = (size * 1.29f).sp, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun Wordmark(color: Color = Color.White) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(15.dp, 24.dp).clip(RectangleShape)) {
            NetflixNLogo(Modifier.requiredSize(25.dp, 24.dp).offset(x = 5.dp), size = 24.dp)
        }
        Label("PRO", 15, color = color)
    }
}

// One native focus owner per moving surface. A disappearing card cannot steal D-pad focus.
@Composable
internal fun Modifier.reelInput(vm: NetflixViewModel, enabled: Boolean = true,
                                onKey: (Int, KeyEvent) -> Boolean): Modifier {
    val requester = remember { FocusRequester() }
    val pacer = remember { TvKeyPacer() }
    LaunchedEffect(enabled) {
        if (enabled) {
            withFrameNanos { }
            requester.requestFocus()
        }
    }
    return focusRequester(requester).onPreviewKeyEvent {
        val e = it.nativeKeyEvent
        val code = e.keyCode
        if (!enabled || e.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
        if (code in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT &&
            !pacer.accept(code, repeatCount = e.repeatCount)) return@onPreviewKeyEvent true
        if (e.repeatCount > 0 && code.isOk()) return@onPreviewKeyEvent true
        vm.onHomeInteraction()
        onKey(code, e)
    }.focusable(enabled)
}

internal fun Int.isOk() = this == KeyEvent.KEYCODE_DPAD_CENTER || this == KeyEvent.KEYCODE_ENTER ||
    this == KeyEvent.KEYCODE_NUMPAD_ENTER || this == KeyEvent.KEYCODE_BUTTON_A

@Composable
internal fun Modifier.selectableTile(name: String, active: Boolean, click: () -> Unit): Modifier {
    val action by rememberUpdatedState(click)
    return semantics(mergeDescendants = true) {
        contentDescription = name
        selected = active
        role = Role.Button
        onClick { action(); true }
    }.pointerInput(Unit) { detectTapGestures { action() } }
}

@Composable
internal fun ReelImage(url: String, modifier: Modifier, width: Int = 300, portrait: Boolean = false) {
    if (url.isBlank()) return
    val ctx = LocalContext.current
    val model = remember(url, width, portrait, ctx) {
        val kind = if (portrait) TvArtworkKind.POSTER else TvArtworkKind.BACKDROP
        ImageRequest.Builder(ctx).data(TvImagePolicy.artworkUrl(url, width, kind))
            .size(width, if (portrait) width * 3 / 2 else width * 9 / 16)
            .bitmapConfig(android.graphics.Bitmap.Config.RGB_565).crossfade(false).build()
    }
    AsyncImage(model, null, modifier, contentScale = ContentScale.Crop)
}

@Composable
internal fun heroRequest(movie: Movie): ImageRequest {
    val context = LocalContext.current
    return remember(movie.backdropUrl, movie.posterUrl, context) {
        val width = if (TvImagePolicy.isLowMemoryDevice(context)) 780 else 1280
        val source = movie.backdropUrl.ifBlank { movie.posterUrl }
        ImageRequest.Builder(context).data(TvImagePolicy.artworkUrl(source, width, TvArtworkKind.BACKDROP))
            .size(width, width * 9 / 16).bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
            .crossfade(false).build()
    }
}

@Composable
internal fun TitleArt(movie: Movie, vm: NetflixViewModel, modifier: Modifier, size: Int = 26,
                      ink: Color = Color.White, center: Boolean = false, known: String? = null, tint: Color? = null) {
    var logo by remember(movie.identity, movie.logoUrl, known) {
        mutableStateOf(known ?: movie.logoUrl ?: vm.getCachedLogo(movie.id))
    }
    LaunchedEffect(movie.identity, known) {
        if (logo.isNullOrBlank() && movie.id.toLongOrNull() != null) {
            delay(if (center) 550L else 180L)
            vm.awaitBrowsingIdle()
            logo = vm.resolveMovieLogo(movie)
        }
    }
    val align = if (center) Alignment.Center else Alignment.CenterStart
    val ctx = LocalContext.current
    Box(modifier, contentAlignment = align) {
        var failed by remember(logo) { mutableStateOf(false) }
        if (logo.isNullOrBlank() || failed) Label(movie.title, size, color = ink, lines = if (center) 1 else 2)
        if (!logo.isNullOrBlank()) {
            val width = if (center) 185 else 500
            val model = remember(ctx, logo, width) {
                ImageRequest.Builder(ctx).data(TvImagePolicy.artworkUrl(logo.orEmpty(), width, TvArtworkKind.LOGO))
                    .size(width, width / 2).crossfade(false).build()
            }
            AsyncImage(model, movie.title, Modifier.fillMaxSize(), alignment = align, contentScale = ContentScale.Fit,
                colorFilter = tint?.let { ColorFilter.tint(it) },
                onSuccess = { failed = false }, onError = { failed = true })
        }
    }
}

@Composable
internal fun Metadata(movie: Movie, vm: NetflixViewModel, ink: Color = Color.White, size: Int = 15) {
    var meta by remember(movie.identity) { mutableStateOf(vm.getCachedBillboardMeta(movie.id)) }
    LaunchedEffect(movie.identity) {
        if (meta?.isEnriched != true && movie.id.toLongOrNull() != null) {
            delay(400)
            vm.awaitBrowsingIdle()
            meta = vm.fetchBillboardMeta(movie)
        }
    }
    val display = com.example.ui.components.BillboardCalloutGenerator.enrichMovieWithMeta(movie, meta)
    Label(listOfNotNull(display.year, meta?.genreNames?.firstOrNull() ?: display.type,
        display.releaseDateBadge ?: display.duration).filter { it.isNotBlank() }.joinToString(" · "), size, color = ink)
}

@Composable
internal fun reelAccent(movie: Movie): Color {
    val ctx = LocalContext.current
    var source by remember(movie.identity, movie.backdropUrl) {
        mutableStateOf(PaletteExtractor.cachedColorFromMovie(movie) ?: PaletteExtractor.extractMovieMoodFallback(movie))
    }
    LaunchedEffect(movie.identity, movie.backdropUrl) {
        if (!TvImagePolicy.isLowMemoryDevice(ctx)) {
            delay(540)
            source = PaletteExtractor.extractColorFromMovie(ctx, movie)
        }
    }
    val target = remember(source, movie.id) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(source.toArgb(), hsv)
        when (movie.id) {
            "335984" -> Color(0xFFFFA91C)
            "66732" -> Color(0xFFAC252C)
            else -> Color.hsv(hsv[0], hsv[1].coerceIn(.4f, .85f), .78f)
        }
    }
    return animateColorAsState(target, tween(TvMotion.duration(340)), label = "Reel accent").value
}
