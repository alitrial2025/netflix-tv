@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ui.screens.player

import android.view.KeyEvent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsManifest
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.example.data.NetMirrorStream
import com.example.data.SeekFrameExtractor
import com.example.model.Movie
import com.example.ui.NetflixViewModel
import com.example.ui.reel.*
import com.example.ui.screens.SpriteThumbnail
import com.example.ui.screens.rememberSpriteSheet
import com.example.ui.screens.ThumbnailCue
import com.example.ui.util.TvKeyPacer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.*

internal fun seekTarget(position: Long, steps: Int, duration: Long): Long =
    (position + steps * 10_000L).coerceIn(0L, duration.coerceAtLeast(0))

internal fun Player.seekByStep(step: Int) {
    if (playbackState != Player.STATE_IDLE && isCurrentMediaItemSeekable) {
        seekTo(seekTarget(currentPosition, step, duration.takeIf { it > 0 } ?: Long.MAX_VALUE))
    }
}

@Composable
private fun Modifier.playerButton(title: String, enabled: Boolean = true, click: () -> Unit): Modifier {
    if (!enabled) return this
    var pressed by remember { mutableIntStateOf(KeyEvent.KEYCODE_UNKNOWN) }
    return selectableTile(title, false, click).onFocusChanged {
        if (!it.isFocused) pressed = KeyEvent.KEYCODE_UNKNOWN
    }.onKeyEvent {
        val e = it.nativeKeyEvent
        if (!e.keyCode.isOk() && e.keyCode != KeyEvent.KEYCODE_SPACE) return@onKeyEvent false
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) pressed = e.keyCode
        if (e.action == KeyEvent.ACTION_UP) {
            // A modal or scrubber can take focus between down and up.
            val activate = pressed == e.keyCode && !e.isCanceled
            pressed = KeyEvent.KEYCODE_UNKNOWN
            if (activate) click()
        }
        true
    }.focusable()
}

@Composable
private fun Transport(icon: ImageVector, title: String, modifier: Modifier, value: String? = null,
                      primary: Boolean = false, enabled: Boolean = true, click: () -> Unit) {
    var active by remember { mutableStateOf(false) }
    val focus = animateFloatAsState(if (active) 1f else 0f, tween(125), label = "Transport focus")
    val ink = if (active) Night else Color.White
    val diameter = if (primary) 56 else 48
    Row(modifier.height(diameter.dp).graphicsLayer {
        scaleX = 1f + focus.value * .055f
        scaleY = scaleX
        alpha = if (enabled) 1f else .64f
    }.clip(CircleShape).background(when {
        active -> Color.White
        primary -> Color.White.copy(.18f)
        else -> Color.Transparent
    }).onFocusChanged { active = it.isFocused }.playerButton(title, enabled, click)
        .padding(horizontal = if (value != null) 12.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(icon, title, Modifier.size(if (primary) 34.dp else if (value != null) 23.dp else 31.dp), ink)
        if (value != null) Column(Modifier.padding(start = 9.dp).widthIn(max = 85.dp)) {
            Label(title, 11, color = ink.copy(.78f))
            Label(value, 14, color = ink)
        }
    }
}

@Composable
internal fun ReelPlayerControls(
    exo: ExoPlayer, movie: Movie, vm: NetflixViewModel, logo: String?,
    episode: String, next: String?, trailer: Boolean, playing: Boolean, guest: Boolean,
    audio: String, captions: String, activeStream: NetMirrorStream?, cues: List<ThumbnailCue>,
    playFocus: FocusRequester, seekFocus: FocusRequester, cursor: Long?, onCursor: (Long?) -> Unit,
    onPlay: () -> Unit, onCommit: (Long) -> Unit, onNext: () -> Unit,
    onLanguages: (Boolean) -> Unit, onBack: () -> Unit, onParty: (() -> Unit)?, onInfo: () -> Unit,
    playbackFrames: PlaybackSeekFrames? = null
) {
    val tint = when (movie.id) {
        "335984" -> Color(0xFF60F4FF)
        "66732" -> Color(0xFFFF6154)
        else -> lerp(reelAccent(movie), Color.White, .38f)
    }
    val info = remember { FocusRequester() }
    val pacer = remember { TvKeyPacer() }
    val seeking = cursor != null
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000 - now % 60_000)
            now = System.currentTimeMillis()
        }
    }
    val context = LocalContext.current
    val clock = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
    var seekable by remember(exo) { mutableStateOf(exo.duration > 0 && exo.isCurrentMediaItemSeekable) }
    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                seekable = player.duration > 0 && player.isCurrentMediaItemSeekable
            }
        }
        exo.addListener(listener)
        onDispose { exo.removeListener(listener) }
    }
    val canSeek = !guest && seekable
    LaunchedEffect(canSeek) {
        if (!canSeek && cursor != null) {
            onCursor(null)
            playFocus.requestFocus()
        }
    }
    val aboveBar = if (canSeek) seekFocus else info
    ReelStage(background = Color.Transparent) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Night.copy(.70f), .21f to Night.copy(.06f), .34f to Color.Transparent,
            .53f to Night.copy(if (seeking) .65f else .34f), .76f to Night.copy(.88f), 1f to Night.copy(.98f))))
        Row(Modifier.offset(34.dp, 20.dp).size(892.dp, 50.dp).focusProperties { down = aboveBar }.focusGroup(),
            verticalAlignment = Alignment.CenterVertically) {
            Transport(Icons.Default.ChevronLeft, "Back", Modifier.width(48.dp), click = onBack)
            Spacer(Modifier.width(10.dp))
            Wordmark()
            Spacer(Modifier.weight(1f))
            Transport(Icons.Default.Info, "Information", Modifier.width(48.dp).focusRequester(info), click = onInfo)
            if (onParty != null) {
                var active by remember { mutableStateOf(false) }
                val color = if (active) Night else Color.White
                Row(Modifier.clip(CircleShape).background(if (active) Color.White else Color.Transparent)
                    .onFocusChanged { active = it.isFocused }.playerButton("Watch Together", click = onParty).padding(14.dp, 9.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PeopleOutline, null, Modifier.size(21.dp), color)
                    Label("Watch Together", 13, Modifier.padding(start = 8.dp), color)
                }
            }
            Spacer(Modifier.padding(horizontal = 14.dp).size(1.dp, 17.dp).background(Frost))
            Label(clock.format(java.util.Date(now)), 14, Modifier.padding(end = 10.dp))
        }
        if (!seeking) {
            TitleArt(movie, vm, Modifier.offset(45.dp, 250.dp)
                .size(if (episode.isEmpty()) 212.dp else 170.dp, if (episode.isEmpty()) 98.dp else 66.dp), known = logo)
            if (episode.isNotEmpty()) Label(episode, 14, Modifier.offset(46.dp, 327.dp).width(360.dp))
            if (trailer) Label("TRAILER", 12, Modifier.offset(46.dp, 224.dp), tint)
        }
        Timeline(exo, cursor, now, tint, cues, activeStream, playbackFrames)
        val seekButton = Modifier.focusRequester(seekFocus).focusProperties {
            down = playFocus
            up = info
            canFocus = canSeek
        }.onFocusChanged {
            if (it.isFocused && cursor == null) onCursor(exo.currentPosition.coerceAtLeast(0))
            if (!it.isFocused && cursor != null) onCursor(null)
        }.onPreviewKeyEvent {
            val event = it.nativeKeyEvent
            val code = event.keyCode
            val step = when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> -1
                KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                else -> return@onPreviewKeyEvent false
            }
            if (event.action == KeyEvent.ACTION_DOWN && pacer.accept(code, repeatCount = event.repeatCount)) {
                onCursor(seekTarget(cursor ?: exo.currentPosition, step, exo.duration))
            }
            true
        }.playerButton(if (seeking) "Play here" else "Scenes", canSeek) {
            if (cursor == null) seekFocus.requestFocus()
            else {
                onCommit(cursor)
                playFocus.requestFocus()
            }
        }
        if (canSeek) {
            // Keep the same focus target mounted while the filmstrip unfolds.
            Box(Modifier.zIndex(1f).offset(if (seeking) 409.dp else 421.dp, if (seeking) 456.dp else 318.dp)
                .size(if (seeking) 142.dp else 118.dp, 44.dp).clip(CircleShape)
                .background(if (seeking) Color.White else Color.Transparent).then(seekButton),
                contentAlignment = Alignment.Center) {
                if (seeking) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayArrow, null, Modifier.size(21.dp), Night)
                    Label("Play here", 15, Modifier.padding(start = 5.dp), Night)
                } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.KeyboardArrowUp, null, Modifier.size(20.dp), Color.White)
                    Label("Scenes", 13)
                }
            }
        }
        Box(Modifier.offset(y = 439.dp).fillMaxWidth().height(60.dp)
            .graphicsLayer { alpha = if (seeking) 0f else 1f }
            .focusProperties { this.up = aboveBar }.focusGroup()) {
            Transport(Icons.Default.GraphicEq, "Audio", Modifier.offset(30.dp, 4.dp), audio) { onLanguages(false) }
            Transport(Icons.Default.Replay10, "Rewind ten seconds", Modifier.offset(370.dp, 4.dp).width(48.dp),
                enabled = canSeek) { exo.seekByStep(-1) }
            Transport(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pause" else "Play",
                Modifier.offset(452.dp).width(56.dp).focusRequester(playFocus), primary = true, click = onPlay)
            Transport(Icons.Default.Forward10, "Forward ten seconds", Modifier.offset(542.dp, 4.dp).width(48.dp),
                enabled = canSeek) { exo.seekByStep(1) }
            Transport(Icons.Default.ClosedCaption, "Subtitles",
                Modifier.offset(if (next == null) 790.dp else 644.dp, 4.dp), captions) { onLanguages(true) }
            if (next != null) Transport(Icons.Default.SkipNext, "Up next", Modifier.offset(792.dp, 4.dp),
                next, enabled = !guest, click = onNext)
        }
    }
}
@Composable
fun PlayerPauseInfoCard(
    movie: Movie,
    currentSeason: Int,
    currentEpisode: Int,
    currentEpisodeName: String,
    logoUrl: String?,
    onUserActivity: () -> Unit
) {
    var rotateIndex by remember { mutableIntStateOf(0) }
    var selectedRating by remember { mutableIntStateOf(-1) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(4000)
            rotateIndex = (rotateIndex + 1) % 2
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.widthIn(max = 520.dp)
    ) {
        if (!logoUrl.isNullOrBlank()) {
            val ctx = LocalContext.current
            val density = LocalDensity.current
            val logoW = with(density) { 340.dp.roundToPx() }
            val logoH = with(density) { 95.dp.roundToPx() }
            val imageRequest = remember(logoUrl, logoW, logoH) {
                buildPlayerImageRequest(
                    context = ctx,
                    url = logoUrl,
                    widthPx = logoW,
                    heightPx = logoH,
                    memoryCacheKey = "player_pause_logo_$logoUrl",
                    artworkKind = com.example.ui.util.TvArtworkKind.LOGO
                )
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = movie.title,
                modifier = Modifier
                    .heightIn(max = 95.dp)
                    .widthIn(max = 340.dp),
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart
            )
        } else {
            Text(
                text = movie.title.uppercase(),
                color = Color.White,
                fontSize = 42.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp
            )
        }

        AnimatedContent(
            targetState = rotateIndex,
            transitionSpec = {
                (slideInVertically { height -> height } + fadeIn()) togetherWith
                        (slideOutVertically { height -> -height } + fadeOut())
            },
            label = "InfoRotation"
        ) { page ->
            if (page == 0) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val ratings = listOf(
                            Triple(0, "Not for me", Icons.Default.ThumbDown),
                            Triple(1, "I like this", Icons.Default.ThumbUp),
                            Triple(2, "Love this!", Icons.Default.Favorite)
                        )

                        ratings.forEach { (id, label, icon) ->
                            val isSelected = selectedRating == id
                            var isRatingFocused by remember { mutableStateOf(false) }

                            Surface(
                                onClick = {
                                    onUserActivity()
                                    selectedRating = if (isSelected) -1 else id
                                },
                                modifier = Modifier.onFocusChanged { isRatingFocused = it.isFocused },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(24.dp)),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(BorderStroke(1.dp, if (isSelected) Color.White else Color.White.copy(alpha = 0.3f))),
                                    focusedBorder = Border(BorderStroke(2.5.dp, Color.White))
                                ),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = if (isSelected) Color.White else Color.White.copy(alpha = 0.18f),
                                    focusedContainerColor = Color.White,
                                    focusedContentColor = Color.Black
                                ),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.10f)
                            ) {
                                val itemColor = if (isRatingFocused || isSelected) Color.Black else Color.White
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = itemColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = label,
                                        color = itemColor,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "Enjoying this? Rating helps us know if we should recommend more like this.",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = 18.sp
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (movie.type == "Series") "Season $currentSeason : Episode $currentEpisode" else movie.year,
                            color = Color(0xFF46D369),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "98% Match",
                            color = Color(0xFF46D369),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "HD",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "5.1",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (currentEpisodeName.isNotBlank()) {
                        Text(
                            text = "\"$currentEpisodeName\"",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = movie.description.take(130) + if (movie.description.length > 130) "..." else "",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun Timeline(exo: ExoPlayer, cursor: Long?, now: Long, tint: Color,
                     cues: List<ThumbnailCue>, stream: NetMirrorStream?, playbackFrames: PlaybackSeekFrames?) {
    var position by remember(exo) { mutableLongStateOf(exo.currentPosition.coerceAtLeast(0)) }
    var duration by remember(exo) { mutableLongStateOf(exo.duration.coerceAtLeast(0)) }
    LaunchedEffect(exo) {
        while (true) {
            duration = exo.duration.coerceAtLeast(0)
            position = exo.currentPosition.coerceAtLeast(0)
            delay(500)
        }
    }
    val progress = animateFloatAsState(watchFraction(cursor ?: position, duration),
        tween(if (cursor == null) 450 else 130, easing = LinearEasing), label = "Elapsed")
    val context = LocalContext.current
    if (duration > 0 && cursor == null) {
        val endMinute = (System.currentTimeMillis() + duration - position) / 60_000
        val end = remember(now, endMinute, context) {
            android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(endMinute * 60_000))
        }
        Box(Modifier.offset(742.dp, 326.dp).width(172.dp), contentAlignment = Alignment.CenterEnd) {
            Label("Ends at $end", 14)
        }
    }
    Label(watchTime(position), 15, Modifier.offset(45.dp, 387.dp))
    Box(Modifier.offset(820.dp, 387.dp).width(94.dp), contentAlignment = Alignment.CenterEnd) {
        Label(if (duration > 0) watchTime(duration) else "–:––", 15)
    }
    Box(Modifier.offset(45.dp, 381.dp).size(870.dp, 66.dp).drawWithCache {
        val depth = 40.dp.toPx()
        fun point(u: Float) = Offset(size.width * u, depth * (1 - 4 * u * (1 - u)) + 2.dp.toPx())
        fun arc(u: Float) = Path().apply {
            moveTo(0f, point(0f).y)
            quadraticTo(size.width * u / 2, point(0f).y - 2 * depth * u, point(u).x, point(u).y)
        }
        val rail = arc(1f)
        val path = Path()
        val dim = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
        val played = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
        val ticks = Path()
        for (i in 0..160) {
            val u = i / 160f
            val p = point(u)
            val h = (if (i % 10 == 0) 11 else if (i % 5 == 0) 7 else 4).dp.toPx()
            ticks.moveTo(p.x, p.y + 6.dp.toPx())
            ticks.lineTo(p.x + (.5f - u) * h * .36f, p.y + 6.dp.toPx() + h)
        }
        val tickStroke = Stroke(.9.dp.toPx())
        onDrawBehind {
            val u = progress.value
            val p = point(u)
            drawPath(rail, Color.White.copy(.36f), style = dim)
            path.rewind()
            path.moveTo(0f, point(0f).y)
            path.quadraticTo(size.width * u / 2, point(0f).y - 2 * depth * u, p.x, p.y)
            drawPath(path, tint, style = played)
            drawPath(ticks, Color.White.copy(.48f), style = tickStroke)
            drawCircle(tint.copy(.18f), 13.dp.toPx(), p)
            drawCircle(tint, 8.dp.toPx(), p, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White, 4.5.dp.toPx(), p)
        }
    })
    if (cursor != null) {
        val origin = remember { position }
        val delta = cursor - origin
        val difference = when {
            delta > 0 -> "+" + watchTime(delta)
            delta < 0 -> "−" + watchTime(-delta)
            else -> "Current position"
        }
        Box(Modifier.offset(y = 420.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Label(difference, 13, color = Mist)
        }
    }
    AnimatedVisibility(cursor != null, modifier = Modifier.offset(y = 208.dp).fillMaxWidth().height(172.dp),
        enter = slideInVertically(tween(200)) { it / 3 } + fadeIn(tween(165)),
        exit = slideOutVertically(tween(150)) { it / 3 } + fadeOut(tween(120))) {
        val lastTarget = remember { mutableLongStateOf(cursor ?: position) }
        SideEffect { if (cursor != null) lastTarget.longValue = cursor }
        val time = cursor ?: lastTarget.longValue
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val playlist = remember(exo, stream) {
                (exo.currentManifest as? HlsManifest)?.mediaPlaylist
            }
            ThumbnailSeekingBand(time, ((duration + 999) / 1000).toInt(), cues, stream, playbackFrames, playlist)
            Label(watchTime(time), 18, color = tint)
        }
    }
}
@Composable
internal fun ThumbnailSeekingBand(
    activeScrubTimeMs: Long,
    totalSeconds: Int,
    thumbnailCues: List<ThumbnailCue>,
    activeStream: NetMirrorStream? = null,
    playbackFrames: PlaybackSeekFrames? = null,
    playlist: HlsMediaPlaylist? = null,
    extractFrame: (suspend (NetMirrorStream, Long) -> ThumbnailCue?)? = null
) {
    val context = LocalContext.current.applicationContext
    val extractor = remember(activeStream) { lazy { SeekFrameExtractor(context) } }
    val extractedFrames = remember(activeStream, thumbnailCues) { mutableStateMapOf<Int, ThumbnailCue>() }
    val count = if (thumbnailCues.isEmpty()) ((totalSeconds.toLong() + 9) / 10).coerceIn(1, 8640).toInt()
        else thumbnailCues.size
    val selected = if (thumbnailCues.isEmpty()) (activeScrubTimeMs / 10_000L).toInt().coerceIn(0, count - 1)
        else seekPreviewIndex(thumbnailCues, activeScrubTimeMs)
    val position = reelPosition(selected)
    val window = sceneWindow(visibleAnchor(position), count)
    val headers = activeStream?.headers.orEmpty()
    // Adjacent cues often point to the same sheet. Load it just once per visible URL.
    val sheets = window.mapNotNull { thumbnailCues.getOrNull(it)?.imageUrl }.distinct().associateWith { url ->
        key(url) { rememberSpriteSheet(url, headers) }
    }
    val tiles = window.associateWith { index ->
        val cue = thumbnailCues.getOrNull(index)
        val sheet = sheets[cue?.imageUrl]
        val sprite = key(index) { remember(sheet, cue) { if (cue != null) sheet?.tile(cue) else null } }
        sprite ?: playbackFrames?.frame(cue?.startMs ?: index * 10_000L, cue?.endMs ?: (index + 1) * 10_000L)
    }
    fun frameTime(index: Int) = thumbnailCues.getOrNull(index)?.startMs ?: index * 10_000L
    val missing by rememberUpdatedState(window.filter { index ->
        val cue = thumbnailCues.getOrNull(index)
        val unavailable = tiles[index] == null && (cue == null || sheets[cue.imageUrl] != null)
        unavailable && abs(index - selected) <= 3
    }.sortedBy { abs(it - selected) })

    LaunchedEffect(activeStream, selected, count, thumbnailCues, playlist) {
        val stream = activeStream ?: return@LaunchedEffect
        delay(250L)
        extractedFrames.keys.filter { abs(it - selected) > 12 }.forEach(extractedFrames::remove)
        // Keep an in-flight decode alive when another tile finishes loading. A new
        // remote target cancels the queue and takes priority after it settles.
        val attempted = mutableSetOf<Int>()
        snapshotFlow { missing }.collect {
            while (true) {
                val index = missing.firstOrNull { it !in extractedFrames && it !in attempted } ?: break
                attempted.add(index)
                val time = frameTime(index)
                val frame = if (extractFrame != null) extractFrame(stream, time) else withContext(Dispatchers.IO) {
                    extractor.value.frame(stream, time, exactCueStart = thumbnailCues.isNotEmpty(), playbackPlaylist = playlist)
                }
                if (frame != null) extractedFrames[index] = frame
            }
        }
    }
    val shape = RoundedCornerShape(7.dp)
    Box(Modifier.fillMaxWidth().height(145.dp).testTag("seek_thumbnail_filmstrip")) {
        for (i in window) {
            key(i) {
                val cue = thumbnailCues.getOrNull(i)
                val frame = extractedFrames[i]
                val tile = tiles[i] ?: frame?.let {
                    val sheet = rememberSpriteSheet(it.imageUrl, emptyMap())
                    remember(sheet, it) { sheet?.tile(it) }
                }
                val offset = (activeScrubTimeMs - frameTime(selected)).coerceIn(0L,
                    if (cue == null) 9_999L else (cue.endMs - cue.startMs - 1).coerceAtLeast(0L))
                val timestamp = watchTime((frameTime(i) + offset).coerceAtMost(totalSeconds * 1000L))
                Box(Modifier.align(Alignment.Center).size(200.dp, 112.dp)
                    .graphicsLayer {
                        val d = i - position.value
                        val open = expansion(d)
                        translationX = (125f * d + 44f * d.coerceIn(-1f, 1f)) * density
                        translationY = min(100f, d * d * 5f) * density
                        rotationZ = 3.8f * d
                        scaleX = .59f + .41f * open
                        scaleY = scaleX
                        alpha = (1f - abs(d) * .12f).coerceIn(0f, 1f)
                    }.clip(shape).background(Color(0xFF17202A)).testTag("seek_frame_$i"),
                    contentAlignment = Alignment.Center) {
                    if (tile != null) SpriteThumbnail(tile, Modifier.fillMaxSize().testTag("seek_image_$i"))
                    else {
                        val loading = cue != null && sheets[cue.imageUrl] == null
                        Label(timestamp, 19, if (loading) Modifier.progressSemantics() else Modifier, color = Mist)
                    }
                }
                if (tile != null) Box(Modifier.align(Alignment.Center).width(100.dp)
                    .graphicsLayer {
                        val d = i - position.value
                        translationX = (125f * d + 44f * d.coerceIn(-1f, 1f)) * density
                        translationY = (d * d * 5f + 44f) * density
                        rotationZ = 3.8f * d
                        alpha = 1f - expansion(d)
                    }, contentAlignment = Alignment.Center) { Label(timestamp, 11, color = Mist) }
            }
        }
        Box(Modifier.align(Alignment.Center).size(206.dp, 118.dp)
            .border(3.dp, Color.White, shape).testTag("seek_thumbnail_ring"))
    }
}
