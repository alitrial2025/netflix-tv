package com.example.ui.screens

import com.example.ui.components.NetflixProLogoGeometry

import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.NetflixBlack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SplashScreen(
    isWarmupFinished: Boolean = false,
    startupError: String? = null,
    onRetryStartup: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onSplashComplete: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val currentIsWarmupFinished by rememberUpdatedState(isWarmupFinished)
    var logoSize by remember { mutableStateOf(IntSize.Zero) }
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(startupError) {
        if (startupError != null) runCatching { retryFocus.requestFocus() }
    }

    // Intercept back button during splash
    BackHandler(enabled = true) { /* no-op: splash in progress */ }

    // Pre-load tudum audio player off main thread
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    LaunchedEffect(Unit) {
        var prepared: MediaPlayer? = null
        try {
            val player = withContext(Dispatchers.IO) {
                try {
                    MediaPlayer.create(context, R.raw.netflix_tudum).also { prepared = it }
                } catch (_: Exception) {
                    null
                }
            }
            mediaPlayer = player
            prepared = null
        } finally {
            // Cancellation while create() is running must also release its result.
            runCatching { prepared?.release() }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (_: Exception) {}
            mediaPlayer = null
        }
    }

    // Mathematically calculated proportions of "N" within the NETFLIXPRO wordmark
    val nLeftPercent = 0f
    val nWidthPercent = NetflixProLogoGeometry.WordmarkNWidthFraction
    val nRightPercent = nLeftPercent + nWidthPercent
    val nCenterPercent = nLeftPercent + nWidthPercent / 2f

    // Animation states running strictly on GPU compositor
    val wipeProgress = remember { Animatable(1f) }
    val slideOffset = remember { Animatable(0f) }
    val crossfadeAlpha = remember { Animatable(0f) }
    val spinnerAlpha = remember { Animatable(0f) }
    val zoomAlpha = remember { Animatable(1f) }
    val tadumScale = remember { Animatable(1f) }

    // Single pre-allocated path to eliminate GC pressure and prevent frame drops
    val reusableWipePath = remember { Path() }

    val hasFinished = remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // 1. Pause briefly on the full logo
        delay(800)

        // 2. Wipe ETFLIX from right to left, leaving ONLY the N intact at the end
        wipeProgress.animateTo(
            targetValue = nRightPercent,
            animationSpec = tween(durationMillis = 1100, easing = LinearEasing)
        )

        // 3. Slide N to the exact center smoothly while crossfading/morphing to the standalone N logo
        val targetShift = if (logoSize.width > 0) (logoSize.width * (0.50f - nCenterPercent)) else 300f
        launch {
            crossfadeAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing)
            )
        }
        slideOffset.animateTo(
            targetValue = targetShift,
            animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing)
        )

        // Fade in the spinner below
        launch {
            spinnerAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 300)
            )
        }

        // Keep the N and loader visible until essential data and bounded warming settle.
        // The ViewModel owns the 45-second deadline; this wait never starts another handshake.
        delay(600)
        androidx.compose.runtime.snapshotFlow { currentIsWarmupFinished }.first { it }

        // 5. Play the dramatic Netflix "Tadum" sound & zoom effect!
        try {
            mediaPlayer?.start()
        } catch (_: Exception) {}

        launch {
            spinnerAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 200)
            )
        }

        // Rapid zoom in (scale up to 12x) to mimic zooming into the red ribbon portal
        launch {
            tadumScale.animateTo(
                targetValue = 12f,
                animationSpec = tween(durationMillis = 750, easing = CubicBezierEasing(0.5f, 0f, 0.1f, 1f))
            )
        }

        // Start fading out shortly after zoom starts
        delay(100)
        zoomAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing)
        )

        if (!hasFinished.value) {
            hasFinished.value = true
            onSplashComplete()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = zoomAlpha.value
            }
            .background(NetflixBlack),
        contentAlignment = Alignment.Center
    ) {
        com.example.ui.reel.NightSky(com.example.ui.reel.Lilac, .5f, .5f, false)
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension * .33f
            val ring = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
            drawCircle(Color.White.copy(.22f), radius, style = ring)
            drawCircle(Color.White.copy(.12f), radius * 1.38f, style = ring)
            val angle = Math.PI * (wipeProgress.value * 1.6 + .35)
            val radial = androidx.compose.ui.geometry.Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
            drawCircle(com.example.ui.reel.Ice, 4.dp.toPx(), center + radial * radius)
        }

        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = slideOffset.value
                    scaleX = tadumScale.value
                    scaleY = tadumScale.value
                    transformOrigin = TransformOrigin(nCenterPercent, 0.5f)
                },
            contentAlignment = Alignment.Center
        ) {
            // NETFLIXPRO wordmark with right-to-left Zigzag / Scissors wipe (Zero-allocation GPU path)
            Image(
                painter = painterResource(id = R.drawable.ic_netflix_logo),
                contentDescription = "NetflixPro logo",
                modifier = Modifier
                    .width(280.dp)
                    .height(76.dp)
                    .onSizeChanged { logoSize = it }
                    .graphicsLayer {
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                        alpha = (1f - crossfadeAlpha.value).coerceIn(0f, 1f)
                    }
                    .drawWithContent {
                        drawContent()
                        if (wipeProgress.value < 1f) {
                            val wipeX = size.width * wipeProgress.value

                            // Smoothly reduce zigzag tooth amplitude near the end for a sharp N boundary
                            val currentToothWidth = if (wipeProgress.value > 0.22f) {
                                32f
                            } else {
                                val ratio = (wipeProgress.value - nRightPercent) / (0.22f - nRightPercent)
                                32f * ratio.coerceIn(0f, 1f)
                            }

                            reusableWipePath.rewind()
                            val steps = 12
                            val stepHeight = size.height / steps
                            reusableWipePath.moveTo(size.width + 4f, -4f)
                            for (i in 0..steps) {
                                val y = i * stepHeight
                                val x = if (i % 2 == 0) wipeX + currentToothWidth else wipeX - currentToothWidth
                                reusableWipePath.lineTo(x, y)
                            }
                            reusableWipePath.lineTo(size.width + 4f, size.height + 4f)
                            reusableWipePath.close()

                            // Clear the letters inside the logo layer so the sky stays visible.
                            drawPath(reusableWipePath, Color.Transparent, blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
                        }
                    }
            )

            // Standalone N logo (GPU-composed alpha without relayout)
            Box(
                modifier = Modifier
                    .width(280.dp)
                    .height(76.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_netflix_n),
                    contentDescription = "Npro logo",
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (280f * nCenterPercent - 76f * NetflixProLogoGeometry.MarkAspectRatio / 2f).dp)
                        .width(76.dp * NetflixProLogoGeometry.MarkAspectRatio)
                        .height(76.dp)
                        .graphicsLayer {
                            alpha = crossfadeAlpha.value
                        },
                    contentScale = ContentScale.Fit
                )
            }
        }

        if (startupError != null) {
            Column(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = 48.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(startupError, color = Color.White, textAlign = TextAlign.Center)
                Button(onClick = onRetryStartup, modifier = Modifier.focusRequester(retryFocus)) {
                    Text("Try again")
                }
                TextButton(onClick = onSignOut) { Text("Sign out") }
            }
        }

        if (startupError == null) com.example.ui.components.NetflixSpinner(
            modifier = Modifier
                .offset(y = 100.dp)
                .graphicsLayer {
                    alpha = spinnerAlpha.value
                },
            size = 50.dp
        )
    }
}
