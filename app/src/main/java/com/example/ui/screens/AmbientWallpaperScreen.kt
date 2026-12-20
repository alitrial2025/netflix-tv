@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class, androidx.tv.foundation.ExperimentalTvFoundationApi::class)
package com.example.ui.screens

import com.example.ui.reel.*
import com.example.ui.components.ReadyArtwork
import com.example.ui.util.TvImagePolicy
import androidx.compose.ui.text.style.TextOverflow

import android.app.Activity
import android.content.Context
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Size
import com.example.model.Movie
import com.example.ui.theme.NetflixBlack
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.*

/**
 * Ambient Wallpaper / Screensaver for Netflix Pro.
 * Features:
 * - OLED-friendly power-saving dark ambient mode
 * - Active Window & PowerManager Wake Lock so TV OS does not switch to system screensaver
 * - Smooth 4K cinematic backdrop crossfade (Ken Burns slow drift)
 * - Burn-in safe dynamic floating clock & weather/date indicator
 * - Dismisses instantly on any user interaction or D-pad key press
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AmbientWallpaperScreen(
    movies: List<Movie>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity

    // 1. Manage WakeLock & KeepScreenOn while wallpaper is active
    DisposableEffect(Unit) {
        // Keep screen alive on TV window level
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Acquire CPU partial wake lock
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "NetflixPro:AmbientWallpaperWakeLock"
        )
        try {
            wakeLock?.acquire(3 * 60 * 60 * 1000L) // 3 hours safety max
        } catch (_: Exception) {}

        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            try {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            } catch (_: Exception) {}
        }
    }

    // perf: Back press should dismiss the ambient screen so the user can return
    // to whatever was on screen before the screensaver kicked in.
    BackHandler(enabled = true) { onDismiss() }

    // perf: Pause infinite animations + timer loops when the screen is in the
    // background. Without this, the Ken Burns + clock loops keep the CPU/GPU
    // active even after the user has left the app, draining battery.
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE -> isResumed = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // perf: log ambient screen entry so we can correlate battery drain with
    // how long the screensaver actually ran.
    LaunchedEffect(Unit) {
        android.util.Log.i("Ambient", "wallpaper shown")
    }

    // perf: cap decoded backdrop to the actual screen size so we never blow 16MB
    // of RAM decoding a 4K image for a 1080p TV. We take the *minimum* of the
    // measured screen size and a 1920x1080 ceiling — the screensaver never
    // benefits from decoding at 4K, and most TVs are 1080p.
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val measuredWidthPx = with(density) { configuration.screenWidthDp.dp.roundToPx() }
    val measuredHeightPx = with(density) { configuration.screenHeightDp.dp.roundToPx() }
    val maxDecodeWidth = 1920
    val maxDecodeHeight = 1080
    val screenWidthPx = if (measuredWidthPx > 0) measuredWidthPx.coerceAtMost(maxDecodeWidth) else maxDecodeWidth
    val screenHeightPx = if (measuredHeightPx > 0) measuredHeightPx.coerceAtMost(maxDecodeHeight) else maxDecodeHeight

    // Wallpaper items source
    val wallpaperMovies = remember(movies) {
        movies.filter { it.backdropUrl.isNotBlank() }.ifEmpty { movies }.shuffled()
    }

    val tmdbRepo = remember { com.example.data.TmdbRepository() }

    var currentIndex by remember { mutableIntStateOf(0) }
    val currentMovie = wallpaperMovies.getOrNull(if (wallpaperMovies.isNotEmpty()) currentIndex % wallpaperMovies.size else 0)
    if (currentMovie == null) {
        Box(modifier = Modifier.fillMaxSize().background(NetflixBlack))
        return
    }

    // Dynamic TMDB Logo state
    var currentLogoUrl by remember(currentMovie.id) {
        mutableStateOf(currentMovie.logoUrl ?: tmdbRepo.getCachedLogo(currentMovie.id))
    }

    LaunchedEffect(currentMovie.id, isResumed) {
        if (!isResumed) return@LaunchedEffect
        if (currentLogoUrl.isNullOrBlank()) {
            val isTv = currentMovie.type.equals("Series", ignoreCase = true)
            val fetched = tmdbRepo.fetchLogoUrl(currentMovie.id.toLongOrNull() ?: 0L, isTv)
            if (!fetched.isNullOrBlank()) {
                currentLogoUrl = fetched
            }
        }
        // Prefetch next movie's logo for instant display
        val nextMovie = wallpaperMovies.getOrNull((currentIndex + 1) % wallpaperMovies.size)
        if (nextMovie != null && nextMovie.logoUrl.isNullOrBlank() && tmdbRepo.getCachedLogo(nextMovie.id).isNullOrBlank()) {
            val isTvNext = nextMovie.type.equals("Series", ignoreCase = true)
            tmdbRepo.fetchLogoUrl(nextMovie.id.toLongOrNull() ?: 0L, isTvNext)
        }
    }

    // Staggered sequence animation triggers on every movie change
    var isAnimationActive by remember(currentIndex) { mutableStateOf(false) }
    LaunchedEffect(currentIndex) {
        isAnimationActive = false
        delay(50L)
        isAnimationActive = true
    }

    // Stagger 1: Logo
    val logoAlpha by animateFloatAsState(
        targetValue = if (isAnimationActive) 1f else 0f,
        animationSpec = tween(durationMillis = 650, delayMillis = 100, easing = FastOutSlowInEasing),
        label = "logoAlpha"
    )
    val logoOffsetY by animateFloatAsState(
        targetValue = if (isAnimationActive) 0f else 28f,
        animationSpec = tween(durationMillis = 650, delayMillis = 100, easing = FastOutSlowInEasing),
        label = "logoOffsetY"
    )

    // Stagger 2: Second row (Metadata / Badges)
    val secondRowAlpha by animateFloatAsState(
        targetValue = if (isAnimationActive) 1f else 0f,
        animationSpec = tween(durationMillis = 650, delayMillis = 350, easing = FastOutSlowInEasing),
        label = "secondRowAlpha"
    )
    val secondRowOffsetY by animateFloatAsState(
        targetValue = if (isAnimationActive) 0f else 28f,
        animationSpec = tween(durationMillis = 650, delayMillis = 350, easing = FastOutSlowInEasing),
        label = "secondRowOffsetY"
    )

    // Stagger 3: Description
    val descAlpha by animateFloatAsState(
        targetValue = if (isAnimationActive) 1f else 0f,
        animationSpec = tween(durationMillis = 650, delayMillis = 600, easing = FastOutSlowInEasing),
        label = "descAlpha"
    )
    val descOffsetY by animateFloatAsState(
        targetValue = if (isAnimationActive) 0f else 28f,
        animationSpec = tween(durationMillis = 650, delayMillis = 600, easing = FastOutSlowInEasing),
        label = "descOffsetY"
    )

    // Slow ambient rotation every 14 seconds — gated by lifecycle so we don't
    // wake the CPU when the screensaver is hidden behind another activity.
    LaunchedEffect(wallpaperMovies, isResumed) {
        if (!isResumed) return@LaunchedEffect
        while (isActive && isResumed) {
            delay(14000L)
            if (!isResumed) break
            currentIndex++
        }
    }

    // Dynamic Time & Date for ambient clock — same lifecycle gating as above.
    var currentTimeString by remember { mutableStateOf("") }
    var currentDateString by remember { mutableStateOf("") }
    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault())
        while (isActive && isResumed) {
            val now = Date()
            currentTimeString = timeFormat.format(now).uppercase()
            currentDateString = dateFormat.format(now)
            delay(10000L)
        }
    }

    // Subtle Ken Burns slow zoom + OLED anti-burn-in drift. We drive these
    // manually so they can be paused when the screen is hidden — using
    // rememberInfiniteTransition would keep ticking even when the screensaver
    // is in the background, which is a real battery cost.
    var kenBurnsPhase by remember { mutableFloatStateOf(1.05f) }
    var driftPhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        val startNanos = androidx.compose.runtime.withFrameNanos { it }
        // 28s round-trip Ken Burns zoom (14s up + 14s down).
        // 60s round-trip drift for anti-burn-in.
        while (isActive && isResumed) {
            val nowNanos = androidx.compose.runtime.withFrameNanos { it }
            val totalSeconds = ((nowNanos - startNanos) / 1_000_000_000.0)
            // Leave enough image beyond the viewport for the lateral drift.
            kenBurnsPhase = (1.05 + 0.028 * kotlin.math.sin(
                (totalSeconds / 14.0) * kotlin.math.PI
            )).toFloat()
            driftPhase = (screenWidthPx * .006 * kotlin.math.sin(
                (totalSeconds / 30.0) * kotlin.math.PI
            )).toFloat()
        }
    }

    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(100)
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    onDismiss()
                    true
                } else false
            }
            .focusable()
            .zIndex(9999f)
    ) {
        // Keep the previous image until the new one is decoded. A single crossfade
        // avoids fading through black and keeps the number of live textures bounded.
        val backdropUrl = currentMovie.backdropUrl.ifBlank { currentMovie.posterUrl }
        val lowMemory = remember(context) { TvImagePolicy.isLowMemoryDevice(context) }
        val backdropRequest = remember(backdropUrl, screenWidthPx, screenHeightPx, lowMemory) {
            ImageRequest.Builder(context).data(backdropUrl)
                .size(Size(screenWidthPx, screenHeightPx))
                .allowRgb565(lowMemory)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }
        ReadyArtwork(backdropRequest, null, Modifier.fillMaxSize().graphicsLayer {
            scaleX = kenBurnsPhase
            scaleY = kenBurnsPhase
            translationX = driftPhase
            translationY = driftPhase * .5f
        }, animateReplacement = !lowMemory)

        ReelStage(background = Color.Transparent) {
            Box(Modifier.fillMaxSize()
                .background(Brush.verticalGradient(0f to Night.copy(.68f), .38f to Color.Transparent, 1f to Night.copy(.9f)))
                .background(Brush.horizontalGradient(0f to Night.copy(.70f), .72f to Color.Transparent)))
            Box(Modifier.offset(48.dp, 34.dp).graphicsLayer { translationY = driftPhase }) { Wordmark() }
            Box(Modifier.align(Alignment.TopEnd).offset((-32).dp, 15.dp).size(170.dp)
                .graphicsLayer { translationX = -driftPhase; translationY = driftPhase }
                .background(Brush.radialGradient(listOf(Night.copy(.83f), Color.Transparent)))) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val radius = size.width * .46f
                    drawCircle(Color.White.copy(.22f), radius, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                    repeat(60) { i ->
                        val a = i * Math.PI / 30
                        val ray = androidx.compose.ui.geometry.Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
                        val major = i % 5 == 0
                        drawLine(if (major) Ice else Color.White.copy(.58f), center + ray * radius,
                            center + ray * (radius - if (major) 7.dp.toPx() else 3.dp.toPx()), 1.dp.toPx())
                    }
                }
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(currentTimeString, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text(currentDateString, color = Color.White, fontSize = 10.sp)
                }
            }
            Column(Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 44.dp).width(444.dp)
                .graphicsLayer { translationX = driftPhase; translationY = -driftPhase }) {
                Box(Modifier.width(325.dp).height(98.dp).graphicsLayer {
                    alpha = logoAlpha
                    translationY = logoOffsetY
                }, contentAlignment = Alignment.BottomStart) {
                    var ready by remember(currentMovie.id, currentLogoUrl) { mutableStateOf(false) }
                    if (!ready) Heading(currentMovie.title, 34)
                    if (!currentLogoUrl.isNullOrBlank()) {
                        val request = remember(currentLogoUrl) {
                            ImageRequest.Builder(context).data(currentLogoUrl).size(720, 230).build()
                        }
                        AsyncImage(request, currentMovie.title, Modifier.fillMaxSize(),
                            alignment = Alignment.BottomStart, contentScale = ContentScale.Fit,
                            onSuccess = { ready = true }, onError = { ready = false })
                    }
                }
                Spacer(Modifier.height(19.dp))
                Kicker(listOf(currentMovie.type, currentMovie.year, currentMovie.rating, currentMovie.duration)
                    .filter(String::isNotBlank).joinToString("    •    "), Ice, Modifier.graphicsLayer {
                        alpha = secondRowAlpha
                        translationY = secondRowOffsetY
                    })
                Spacer(Modifier.height(9.dp))
                Text(currentMovie.description, color = Color.White.copy(.88f), fontSize = 14.sp,
                    lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = descAlpha; translationY = descOffsetY })
            }
        }
    }
}
