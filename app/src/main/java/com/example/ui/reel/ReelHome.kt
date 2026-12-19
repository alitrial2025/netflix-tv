package com.example.ui.reel

import android.view.KeyEvent.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.layout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.TmdbRepository
import com.example.discovery.recommendationTitle
import com.example.model.Movie
import com.example.model.Profile
import com.example.model.isSeriesContent
import com.example.ui.NetflixViewModel
import com.example.ui.components.*
import kotlin.math.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

internal typealias Shelf = Pair<String, List<Movie>>

@Composable
internal fun ReelHome(
    vm: NetflixViewModel, profile: Profile?, shelves: List<Shelf>, enabled: Boolean,
    saved: Set<String>, reminders: Set<String>, progress: Map<String, Float>, lowMemory: Boolean,
    onSelection: (Movie) -> Unit, onReady: () -> Unit, onPlay: (Movie) -> Unit,
    onDetails: (Movie) -> Unit, onPage: (String) -> Unit, onMenu: () -> Unit, category: String? = null
) {
    var level by rememberSaveable { mutableIntStateOf(0) } // reel, banner actions, header
    var button by rememberSaveable { mutableIntStateOf(0) }
    var header by rememberSaveable { mutableIntStateOf(2) }
    var shelf by rememberSaveable { mutableIntStateOf(0) }
    var positions by rememberSaveable { mutableStateOf(intArrayOf()) }
    val row = shelf.coerceIn(0, shelves.lastIndex.coerceAtLeast(0))
    val movies = shelves.getOrNull(row)?.second.orEmpty()
    val raw = positions.getOrNull(row) ?: 0
    val index = Math.floorMod(raw, movies.size.coerceAtLeast(1))
    val movie = movies.getOrNull(index)
    fun turn(delta: Int) {
        if (movies.size > 1) positions = positions.copyOf(shelves.size).also { it[row] = raw + delta }
    }
    fun changeRow(delta: Int) {
        if (delta < 0 && row == 0) { level = 2; return }
        shelf = (row + delta).coerceIn(0, shelves.lastIndex.coerceAtLeast(0))
    }
    fun activateHeader(i: Int) {
        if (category != null) { onMenu(); return }
        header = i
        when (i) {
            0 -> onPage("Explore")
            1 -> onPage("Browse")
            2 -> onMenu()
            3 -> onPage("Search")
            4 -> onPage("My Netflix")
            5 -> onPage("Profile")
        }
    }
    fun activate(i: Int) {
        if (movie == null) return
        button = i
        when (i) {
            0 -> when {
                movie.isComingSoon -> vm.toggleReminder(movie)
                vm.isMovieLocked(movie) && vm.isUserLoggedIn() -> onDetails(movie)
                else -> onPlay(movie)
            }
            1 -> { vm.cacheMovie(movie); vm.toggleMyList(movie.id) }
            2 -> onDetails(movie)
        }
    }
    BackHandler(enabled && (level != 0 || row != 0)) {
        if (level != 0) level = 0 else shelf = 0
    }
    val horizontal = remember { mutableFloatStateOf(0f) }
    val vertical = remember { mutableFloatStateOf(0f) }
    val drag by rememberUpdatedState<(Float, Float) -> Unit> { x, y ->
        if (abs(x) > abs(y)) turn(if (x < 0) 1 else -1) else changeRow(if (y < 0) 1 else -1)
    }
    Box(Modifier.fillMaxSize().reelInput(vm, enabled) { code, _ ->
        when {
            code == KEYCODE_DPAD_UP -> when (level) {
                0 -> changeRow(-1)
                1 -> level = 2
                else -> onMenu()
            }
            code == KEYCODE_DPAD_DOWN -> if (level == 0) changeRow(1) else level = 0
            code == KEYCODE_DPAD_LEFT || code == KEYCODE_DPAD_RIGHT -> {
                val sign = if (code == KEYCODE_DPAD_LEFT) -1 else 1
                when (level) {
                    0 -> turn(sign)
                    1 -> button = Math.floorMod(button + sign, 3)
                    else -> if (category == null) header = Math.floorMod(header + sign, 6)
                }
            }
            code.isOk() -> when (level) {
                0 -> { level = 1; button = 0 }
                1 -> activate(button)
                else -> activateHeader(header)
            }
            code == KEYCODE_MENU -> onMenu()
            code == KEYCODE_SEARCH && category == null -> onPage("Search")
            code == KEYCODE_INFO -> activate(2)
            code == KEYCODE_MEDIA_PLAY -> activate(0)
            else -> return@reelInput false
        }
        true
    }.pointerInput(enabled) {
        if (enabled) detectDragGestures(onDragStart = { horizontal.floatValue = 0f; vertical.floatValue = 0f },
            onDragEnd = { drag(horizontal.floatValue, vertical.floatValue) }) { change, delta ->
            change.consume()
            horizontal.floatValue += delta.x
            vertical.floatValue += delta.y
        }
    }) {
        if (movie == null) {
            Label("Netflix Pro", 24, Modifier.align(Alignment.Center))
            return@Box
        }
        LaunchedEffect(movie.identity) {
            delay(170)
            onSelection(movie)
        }
        val accent = reelAccent(movie)
        val light = accent.luminance() > .33f
        val ink = if (light) Color(0xFF160F09) else Color.White
        Surroundings(movie, accent)
        Row(Modifier.offset(102.dp, 6.dp).size(756.dp, 43.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Wordmark(ink)
            if (category != null) {
                Row(Modifier.height(36.dp).clip(CircleShape).background(if (level == 2) Color.White else Frost)
                    .selectableTile("Back", level == 2, onMenu).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ChevronLeft, null, Modifier.size(20.dp), if (level == 2) Night else ink)
                    Label("Back", 14, color = if (level == 2) Night else ink)
                }
                Label(category, 19, Modifier.padding(start = 18.dp).weight(1f), ink)
                Label(shelves[row].first, 15, Modifier.widthIn(max = 300.dp), ink)
                Label("${row + 1} / ${shelves.size}", 13, Modifier.padding(start = 14.dp), ink)
                return@Row
            }
            val choices = listOf("Explore", "Browse", shelves[row].first, "Search", "My Netflix", "Profile")
            val symbols = listOf(Icons.Default.Share, Icons.Default.GridView, Icons.Default.Menu,
                Icons.Default.Search, Icons.Default.BookmarkBorder, Icons.Default.Person)
            choices.forEachIndexed { i, label ->
                val active = level == 2 && header == i
                val fg = if (active) Night else ink
                val space = when (i) {
                    2 -> Modifier.weight(1f).padding(end = 115.dp)
                    0, 1 -> Modifier.width(100.dp)
                    else -> Modifier.width(40.dp)
                }
                Row(space.height(37.dp).clip(CircleShape).background(if (active) Color.White else Color.Transparent)
                    .selectableTile(label, active) { activateHeader(i) }.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    when {
                        i == 5 && profile != null -> ProfileAvatar(profile, size = 26.dp, modifier = Modifier.clip(CircleShape))
                        i == 2 -> {
                            Label(label, 16, Modifier.widthIn(max = 245.dp), fg)
                            Icon(Icons.Default.UnfoldMore, null, tint = fg, modifier = Modifier.size(19.dp))
                        }
                        else -> {
                            Icon(symbols[i], null, tint = fg, modifier = Modifier.size(20.dp))
                            if (i < 2) Label(label, 13, Modifier.padding(start = 7.dp), fg)
                        }
                    }
                }
            }
        }
        ReelBanner(movie, vm, enabled && level != 2 && profile?.autoplayPreviews != false, lowMemory, accent, ink,
            enabled && level == 0 && row == 0 && shelves[row].first == "Featured", { turn(1) },
            if (level == 1) button else -1, index, movies.size, movie.id in saved, movie.recommendationTitle().key in reminders,
            (progress[movie.id] ?: 0f) > 0, onReady, ::activate)
        SlidingShelf(row to 0, Modifier.offset(y = 332.dp).size(960.dp, 208.dp).clip(RectangleShape)) { (page, _) ->
            val items = shelves.getOrNull(page)?.second.orEmpty()
            if (items.isNotEmpty()) {
                ReelWheel(vm, items, positions.getOrNull(page) ?: 0, level == 0, progress, lowMemory) {
                    if (page == row) {
                        if (it == 0) { level = 1; button = 0 } else { level = 0; turn(it) }
                    }
                }
            }
        }
        Box(Modifier.offset(341.dp, 352.dp).size(278.dp, 159.dp)
            .border(if (level == 0) 3.dp else 1.dp, Color.White, RoundedCornerShape(10.dp)))
        if (movies.size > 1) for (sign in listOf(-1, 1)) {
            Box(Modifier.offset((464 + sign * 166).dp, 413.dp).size(32.dp).zIndex(3f).background(Color.Black.copy(.72f), CircleShape)
                .selectableTile(if (sign < 0) "Previous" else "Next", false) { level = 0; turn(sign) }, contentAlignment = Alignment.Center) {
                Icon(if (sign < 0) Icons.Default.ChevronLeft else Icons.Default.ChevronRight, null, tint = Color.White)
            }
        }
    }
}

@Composable
private fun ReelBanner(movie: Movie, vm: NetflixViewModel, enabled: Boolean, lowMemory: Boolean,
                       accent: Color, ink: Color, autoRotate: Boolean, rotate: () -> Unit, button: Int, index: Int, count: Int, saved: Boolean,
                       reminded: Boolean, resume: Boolean, onReady: () -> Unit, activate: (Int) -> Unit) {
    val owner = remember { "billboard:" + java.util.UUID.randomUUID() }
    val preview by rememberHomePreview(owner, movie, enabled, vm,
        audible = true, startupTimeoutMs = 45_000L)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val next by rememberUpdatedState(rotate)
    LaunchedEffect(lifecycle, autoRotate, movie.identity, count) {
        if (autoRotate && count > 1) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(60_000L)
            snapshotFlow { preview.player == null }.first { it }
            next()
        }
    }
    val request = heroRequest(movie)
    val tone = if (ink == Color.White) lerp(accent, Night, .62f) else accent
    val shape = RoundedCornerShape(19.dp)
    Box(Modifier.offset(102.dp, 56.dp).size(756.dp, 274.dp).clip(shape).background(tone)
        .border(1.dp, Color.White.copy(.22f), shape)) {
        ReadyArtwork(request, movie.title, Modifier.align(Alignment.CenterEnd).size(564.dp, 274.dp),
            animateReplacement = !lowMemory, onReady = onReady)
        if (preview.player != null) HomePreviewSurface(vm.homePreviewController, preview, Modifier.fillMaxSize(),
            placeholderRequest = request, captionBottomInset = 12.dp, captionMaxWidth = 360.dp)
        if (!preview.firstFrameReady) {
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                0f to tone, .265f to tone, .62f to Color.Transparent)))
            TitleArt(movie, vm, Modifier.offset(41.dp, 29.dp).size(239.dp, 112.dp), ink = ink, tint = ink.takeIf { it != Color.White })
            Box(Modifier.offset(42.dp, 151.dp).width(300.dp)) { Metadata(movie, vm, ink) }
            Label("${(index + 1).toString().padStart(2, '0')}   ─   $count", 13, Modifier.align(Alignment.BottomEnd)
                .padding(22.dp).background(Color.Black.copy(.45f), CircleShape).padding(10.dp, 3.dp))
        }
        val play = when {
            movie.isComingSoon -> if (reminded) "Reminded" else "Remind me"
            !vm.isUserLoggedIn() -> "Trailer"
            vm.isMovieLocked(movie) -> "Unlock"
            resume -> "Resume"
            else -> "Play"
        }
        val controls = listOf(if (movie.isComingSoon) Icons.Default.Notifications else Icons.Default.PlayArrow,
            if (saved) Icons.Default.Check else Icons.Default.Add, Icons.Default.Info)
        Row(Modifier.offset(40.dp, 197.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            controls.forEachIndexed { i, icon ->
                val active = button == i
                val color = if (preview.firstFrameReady) Color.White else ink
                val fill = if (active || i == 0 && button == -1) color else Color.Black.copy(if (preview.firstFrameReady) .58f else .08f)
                val fg = if (fill == color) { if (color == Color.White) Night else Color.White } else color
                val title = listOf(play, if (saved) "Remove from My List" else "My List", "Details")[i]
                Row(Modifier.height(40.dp).then(if (i == 0) Modifier.widthIn(min = 96.dp) else Modifier.width(40.dp))
                    .background(fill, CircleShape).border(if (active) 3.dp else 1.dp, if (active) Cream else color, CircleShape)
                    .selectableTile(title, active) { activate(i) }.padding(horizontal = if (i == 0) 14.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(icon, title, Modifier.size(21.dp), fg)
                    if (i == 0) Label(play, 16, Modifier.padding(start = 4.dp), fg)
                }
            }
        }
    }
}

@Composable
private fun ReelWheel(vm: NetflixViewModel, movies: List<Movie>, raw: Int, focused: Boolean,
                      progress: Map<String, Float>, lowMemory: Boolean, select: (Int) -> Unit) {
    val position = reelPosition(raw)
    val anchor = visibleAnchor(position)
    Canvas(Modifier.fillMaxSize()) {
        val pivot = Offset(size.width / 2, 958.dp.toPx())
        val r = 948.dp.toPx()
        for (j in -65..65) {
            val theta = j * .008f
            val ray = Offset(sin(theta), -cos(theta))
            drawLine(Color.White.copy(.45f), pivot + ray * r, pivot + ray * (r - (if (j % 5 == 0) 8 else 4).dp.toPx()), 1.dp.toPx())
        }
    }
    val radius = if (lowMemory) 3 else 4
    val shape = RoundedCornerShape(10.dp)
    val count = movies.size
    val left = minOf(count / 2, radius)
    val right = minOf(count - 1 - left, radius)
    for (n in anchor - left..anchor + right + if (count > 1) 1 else 0) {
        val movie = movies[Math.floorMod(n, count)]
        key(n, movie.identity) {
            // Measure the artwork at a constant size. Only the viewport opens up,
            // so the poster keeps its aspect ratio throughout the transition.
            Box(Modifier.offset(y = 20.dp).layout { measurable, constraints ->
                val w = (106 + 172 * expansion(n - position.value)).dp.roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                layout(constraints.maxWidth, placeable.height) {
                    placeable.place((constraints.maxWidth - w) / 2, 0)
                }
            }.height(159.dp).graphicsLayer {
                val a = n - position.value
                val t = (a * 131f + a.coerceIn(-1f, 1f) * 96f) / 948f
                translationX = (948f * sin(t)).dp.toPx()
                translationY = (948f * (1f - cos(t)) + (1 - expansion(a)) * 22f).dp.toPx()
                rotationZ = t * 180f / PI.toFloat()
                alpha = minOf(1f, a + left + 1, right + 1 - a).coerceAtLeast(0f)
            }.clip(shape).background(Night).selectableTile(movie.title, n == raw && focused) { select(n - raw) }) {
                ReelImage(movie.posterUrl.ifBlank { movie.backdropUrl }, Modifier.fillMaxSize(), 185, true)
                if (abs(n - anchor) <= 1 || n == raw) {
                    val alternate = if (n == raw && !lowMemory) {
                        remember(movie.identity, movie.backdropUrl) {
                            TmdbRepository.otherBackdrop(movie, movie.isSeriesContent())
                        }.collectAsStateWithLifecycle(initialValue = null).value
                    } else null
                    ReelImage(alternate ?: movie.backdropUrl, Modifier.requiredSize(278.dp, 159.dp)
                        .graphicsLayer { alpha = expansion(n - position.value) }, 500)
                }
                Box(Modifier.fillMaxWidth().height(60.dp).graphicsLayer {
                    alpha = 1f - expansion(n - position.value)
                }.background(Brush.verticalGradient(listOf(Color.Black, Color.Transparent)))) {
                    TitleArt(movie, vm, Modifier.offset(5.dp, 6.dp).size(96.dp, 32.dp), 11, center = true)
                }
                progress[movie.id]?.takeIf { it > 0f }?.let {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(it.coerceIn(0f, 1f)).height(4.dp).background(Cream))
                }
            }
        }
    }
}
