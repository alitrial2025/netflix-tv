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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.clipPath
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
internal enum class HomeFocus { Reel, Actions, Header }

// The slot, artwork and focus outline share one set of stage coordinates.
private val BannerHeight = 296.dp
private val WheelTop = 56.dp + BannerHeight + 2.dp
private val CardTop = 20.dp
private val CardHeight = 540.dp - WheelTop - CardTop - 29.dp
private val CardWidth = 244.dp
private val PosterWidth = 92.dp
private val CardCenter = WheelTop + CardTop + CardHeight / 2
private val SideStep = PosterWidth + 20.dp
private val Opening = (CardWidth - PosterWidth) / 2 + 12.dp


@Composable
internal fun ReelHome(
    vm: NetflixViewModel, profile: Profile?, shelves: List<Shelf>, enabled: Boolean,
    saved: Set<String>, reminders: Set<String>, progress: Map<String, Float>, lowMemory: Boolean,
    onSelection: (Movie) -> Unit, onReady: () -> Unit, onPlay: (Movie) -> Unit,
    onDetails: (Movie) -> Unit, onPage: (String) -> Unit, onMenu: () -> Unit, category: String? = null,
    section: String = "Home",
    focusState: MutableState<HomeFocus> = rememberSaveable { mutableStateOf(HomeFocus.Reel) }
) {
    var level by focusState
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
        val current = shelf.coerceIn(0, shelves.lastIndex.coerceAtLeast(0))
        if ((shelves.getOrNull(current)?.second?.size ?: 0) > 1) {
            positions = positions.copyOf(shelves.size).also { it[current] += delta }
        }
    }
    fun changeRow(delta: Int) {
        val last = shelves.lastIndex.coerceAtLeast(0)
        val current = shelf.coerceIn(0, last)
        if (delta < 0 && current == 0) { level = HomeFocus.Header; return }
        shelf = (current + delta).coerceIn(0, last)
    }
    // Events from a fast remote can arrive before the next composition.
    fun currentMovie(): Movie? {
        val items = shelves.getOrNull(shelf)?.second
        if (items.isNullOrEmpty()) return movie
        return items[Math.floorMod(positions.getOrNull(shelf) ?: 0, items.size)]
    }
    fun activateHeader(i: Int) {
        if (category != null) { onMenu(); return }
        level = HomeFocus.Header
        header = i
        when (i) {
            0, 1 -> {
                currentMovie()?.let(onSelection)
                onPage(if (i == 0) "Explore" else "Browse")
            }
            2 -> onMenu()
            3 -> onPage("Search")
            4 -> onPage("My Netflix")
            5 -> onPage("Profile")
        }
    }
    fun activate(i: Int) {
        val movie = currentMovie() ?: return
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
    BackHandler(enabled && (level != HomeFocus.Reel || row != 0)) {
        if (level != HomeFocus.Reel) level = HomeFocus.Reel else shelf = 0
    }
    val horizontal = remember { mutableFloatStateOf(0f) }
    val vertical = remember { mutableFloatStateOf(0f) }
    val drag by rememberUpdatedState<(Float, Float) -> Unit> { x, y ->
        level = HomeFocus.Reel
        if (abs(x) > abs(y)) turn(if (x < 0) 1 else -1) else changeRow(if (y < 0) 1 else -1)
    }
    Box(Modifier.fillMaxSize().reelInput(vm, enabled) { code, event ->
        when {
            movie == null && code.isOk() -> onPage("Search")
            code == KEYCODE_DPAD_UP -> when (level) {
                HomeFocus.Reel -> changeRow(-1)
                HomeFocus.Actions -> level = HomeFocus.Header
                // Holding Up through a long list must stop at the header.
                else -> Unit
            }
            code == KEYCODE_DPAD_DOWN -> if (level == HomeFocus.Reel) changeRow(1) else level = HomeFocus.Reel
            code == KEYCODE_DPAD_LEFT || code == KEYCODE_DPAD_RIGHT -> {
                val sign = if (code == KEYCODE_DPAD_LEFT) -1 else 1
                when (level) {
                    HomeFocus.Reel -> turn(sign)
                    HomeFocus.Actions -> button = Math.floorMod(button + sign, 3)
                    else -> if (category == null) header = Math.floorMod(header + sign, 6)
                }
            }
            code.isOk() -> when (level) {
                HomeFocus.Reel -> { level = HomeFocus.Actions; button = 0 }
                HomeFocus.Actions -> activate(button)
                else -> activateHeader(header)
            }
            code == KEYCODE_MENU -> if (event.repeatCount == 0) activateHeader(2)
            code == KEYCODE_PAGE_DOWN -> { level = HomeFocus.Reel; changeRow(1) }
            code == KEYCODE_PAGE_UP -> { level = HomeFocus.Reel; changeRow(-1) }
            code == KEYCODE_BOOKMARK -> if (event.repeatCount == 0) activate(1)
            code == KEYCODE_SEARCH && category == null -> onPage("Search")
            code == KEYCODE_INFO -> activate(2)
            code == KEYCODE_MEDIA_PLAY || code == KEYCODE_MEDIA_PLAY_PAUSE -> if (event.repeatCount == 0) activate(0)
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
            NightSky(landscape = false)
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Wordmark()
                Label(section, 24)
                Label("Press OK to search for a title", 15, color = Mist)
            }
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
                Row(Modifier.height(36.dp).clip(CircleShape).background(if (level == HomeFocus.Header) Color.White else Frost)
                    .selectableTile("Back", level == HomeFocus.Header, onMenu).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ChevronLeft, null, Modifier.size(20.dp), if (level == HomeFocus.Header) Night else ink)
                    Label("Back", 14, color = if (level == HomeFocus.Header) Night else ink)
                }
                Label(category, 19, Modifier.padding(start = 18.dp).weight(1f), ink)
                Label(shelves[row].first, 15, Modifier.widthIn(max = 300.dp), ink)
                Label("${row + 1} / ${shelves.size}", 13, Modifier.padding(start = 14.dp), ink)
                return@Row
            }
            val shelfName = shelves[row].first
            val heading = when {
                section == "Home" -> shelfName
                row == 0 || section == shelfName -> section
                else -> "$section · $shelfName"
            }
            val choices = listOf("Explore", "Browse", heading, "Search", "My Netflix", "Profile")
            val symbols = listOf(Icons.Default.Share, Icons.Default.GridView, Icons.Default.Menu,
                Icons.Default.Search, Icons.Default.BookmarkBorder, Icons.Default.Person)
            choices.forEachIndexed { i, label ->
                val active = level == HomeFocus.Header && header == i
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
                            Label(label, 16, Modifier.weight(1f, fill = false), fg)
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
        ReelBanner(movie, vm, enabled && level != HomeFocus.Header && profile?.autoplayPreviews != false, lowMemory, accent, ink,
            enabled && level == HomeFocus.Reel && row == 0 && shelves[row].first == "Featured", { turn(1) },
            if (level == HomeFocus.Actions) button else -1, index, movies.size, movie.id in saved, movie.recommendationTitle().key in reminders,
            (progress[movie.id] ?: 0f) > 0, onReady, ::activate)
        val travel = key(row) { reelPosition(raw) }
        Box(Modifier.offset(y = WheelTop).size(960.dp, 540.dp - WheelTop).clip(RectangleShape)) {
            ReelTrack(raw, travel, level == HomeFocus.Reel)
            SlidingShelf(row to 0, Modifier.fillMaxSize().wheelViewport(), travelFraction = .18f) { (page, _) ->
                val items = shelves.getOrNull(page)?.second.orEmpty()
                if (items.isNotEmpty()) {
                    val pageRaw = positions.getOrNull(page) ?: 0
                    val here = page == row
                    val position = if (here) travel else rememberUpdatedState(pageRaw.toFloat())
                    ReelWheel(vm, items, pageRaw, position, here && level == HomeFocus.Reel, progress, lowMemory) {
                        if (here) {
                            if (it == 0) { level = HomeFocus.Actions; button = 0 }
                            else { level = HomeFocus.Reel; turn(it) }
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.TopCenter).offset(y = WheelTop + CardTop).size(CardWidth, CardHeight)
            .border(if (level == HomeFocus.Reel) 3.dp else 1.dp, Color.White, RoundedCornerShape(10.dp)))
        // A quiet, actionable preview of what Down will reveal.
        if (level == HomeFocus.Reel && row < shelves.lastIndex) {
            val next = shelves[row + 1].first
            Row(Modifier.align(Alignment.BottomCenter).height(29.dp)
                .selectableTile("Next row: $next", false) { changeRow(1) },
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(17.dp), Cream)
                Label(next, 12, Modifier.padding(start = 3.dp).widthIn(max = CardWidth - 24.dp), Mist)
            }
        }
        if (movies.size > 1) for (sign in listOf(-1, 1)) {
            Box(Modifier.offset(464.dp + (CardWidth / 2 + 23.dp) * sign, CardCenter - 16.dp).size(32.dp).zIndex(3f).background(Color.Black.copy(.72f), CircleShape)
                .selectableTile(if (sign < 0) "Previous" else "Next", false) { level = HomeFocus.Reel; turn(sign) }, contentAlignment = Alignment.Center) {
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
    Box(Modifier.offset(102.dp, 56.dp).size(756.dp, BannerHeight).clip(shape).background(tone)
        .border(1.dp, Color.White.copy(.22f), shape)) {
        val drift = remember(movie.identity) { Animatable(1.04f) }
        if (!lowMemory && !preview.firstFrameReady) LaunchedEffect(drift) {
            delay(220)
            drift.animateTo(1f, tween(6200, easing = LinearOutSlowInEasing))
        }
        val artwork = Modifier.align(Alignment.CenterEnd).size(564.dp, BannerHeight)
        ReadyArtwork(request, movie.title, if (lowMemory) artwork else artwork.graphicsLayer {
            scaleX = drift.value
            scaleY = drift.value
        }, animateReplacement = !lowMemory, onReady = onReady)
        if (preview.player != null) HomePreviewSurface(vm.homePreviewController, preview, Modifier.fillMaxSize(),
            placeholderRequest = request, captionBottomInset = 12.dp, captionMaxWidth = 360.dp)
        if (!preview.firstFrameReady) {
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                0f to tone, .265f to tone, .62f to Color.Transparent)))
            TitleArt(movie, vm, Modifier.offset(41.dp, 36.dp).size(239.dp, 117.dp), ink = ink, tint = ink.takeIf { it != Color.White })
            Box(Modifier.offset(42.dp, 164.dp).width(300.dp)) { Metadata(movie, vm, ink) }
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
        Row(Modifier.offset(40.dp, 215.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            controls.forEachIndexed { i, icon ->
                val active = button == i
                val color = if (preview.firstFrameReady) Color.White else ink
                val fill = when {
                    active -> Cream
                    i == 0 && button == -1 -> color
                    else -> Color.Black.copy(if (preview.firstFrameReady) .58f else .08f)
                }
                val fg = when {
                    active -> Night
                    fill != color -> color
                    color == Color.White -> Night
                    else -> Color.White
                }
                val scale = animateFloatAsState(if (active) 1.09f else 1f, tween(135), label = "Action focus")
                val title = listOf(play, if (saved) "Remove from My List" else "My List", "Details")[i]
                Row(Modifier.height(40.dp).then(if (i == 0) Modifier.widthIn(min = 96.dp) else Modifier.width(40.dp))
                    .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                    .background(fill, CircleShape).border(if (active) 2.dp else 1.dp, if (active) Night else color, CircleShape)
                    .selectableTile(title, active) { activate(i) }.padding(horizontal = if (i == 0) 14.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(icon, title, Modifier.size(21.dp), fg)
                    if (i == 0) Label(play, 16, Modifier.padding(start = 4.dp), fg)
                }
            }
        }
    }
}

// Keep the track and the row hint outside the moving artwork. The side posters
// can run off the bottom of the stage while the center stays inside its ring.
private fun Modifier.wheelViewport() = drawWithCache {
    val bottom = (CardTop + CardHeight).toPx()
    val left = (size.width - CardWidth.toPx()) / 2
    val right = size.width - left
    val mask = Path().apply {
        moveTo(0f, CardTop.toPx())
        lineTo(size.width, CardTop.toPx())
        lineTo(size.width, size.height)
        lineTo(right, size.height)
        lineTo(right, bottom)
        lineTo(left, bottom)
        lineTo(left, size.height)
        lineTo(0f, size.height)
        close()
    }
    onDrawWithContent { clipPath(mask) { this@onDrawWithContent.drawContent() } }
}

@Composable
private fun ReelTrack(raw: Int, position: State<Float>, focused: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val pivot = Offset(size.width / 2, 958.dp.toPx())
        val r = 948.dp.toPx()
        // The highlight follows the incoming card on the same spring, then rests at twelve o'clock.
        val travel = (raw - position.value).coerceIn(-1f, 1f)
        val bearing = travel * (SideStep + Opening).toPx() / r
        val marker = pivot + Offset(sin(bearing), -cos(bearing)) * (r - 4.dp.toPx())
        val gold = Cream.copy(if (focused) 1f else .55f)
        drawCircle(Brush.radialGradient(listOf(gold.copy(.32f), Color.Transparent), marker, 25.dp.toPx()),
            25.dp.toPx(), marker)
        for (j in -65..65) {
            val theta = j * .008f
            val ray = Offset(sin(theta), -cos(theta))
            val distance = abs(theta - bearing)
            if (distance < .006f) continue
            val shine = (1f - distance / .056f).coerceAtLeast(0f)
            val length = (if (j % 5 == 0) 8 else 4).dp + 3.dp * shine
            drawLine(lerp(Color.White.copy(.45f), gold, shine), pivot + ray * r, pivot + ray * (r - length.toPx()), 1.dp.toPx())
        }
        val tip = 5.dp.toPx()
        drawPath(Path().apply {
            moveTo(marker.x, marker.y - tip)
            lineTo(marker.x + tip * .75f, marker.y)
            lineTo(marker.x, marker.y + tip)
            lineTo(marker.x - tip * .75f, marker.y)
            close()
        }, gold)
    }
}

@Composable
private fun ReelWheel(vm: NetflixViewModel, movies: List<Movie>, raw: Int, position: State<Float>, focused: Boolean,
                      progress: Map<String, Float>, lowMemory: Boolean, select: (Int) -> Unit) {
    val anchor = visibleAnchor(position)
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
            Box(Modifier.offset(y = CardTop).layout { measurable, constraints ->
                val w = androidx.compose.ui.unit.lerp(PosterWidth, CardWidth, expansion(n - position.value)).roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                layout(constraints.maxWidth, placeable.height) {
                    placeable.place((constraints.maxWidth - w) / 2, 0)
                }
            }.height(CardHeight).graphicsLayer {
                val a = n - position.value
                val t = (a * SideStep.value + a.coerceIn(-1f, 1f) * Opening.value) / 948f
                translationX = (948f * sin(t)).dp.toPx()
                translationY = (948f * (1f - cos(t)) + (1 - expansion(a)) * 17f).dp.toPx()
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
                    ReelImage(alternate ?: movie.backdropUrl, Modifier.requiredSize(CardWidth, CardHeight)
                        .graphicsLayer { alpha = expansion(n - position.value) }, 500)
                }
                Box(Modifier.fillMaxWidth().height(60.dp).graphicsLayer {
                    alpha = 1f - expansion(n - position.value)
                }.background(Brush.verticalGradient(listOf(Color.Black, Color.Transparent)))) {
                    TitleArt(movie, vm, Modifier.offset(5.dp, 6.dp).size(PosterWidth - 10.dp, 30.dp), 11, center = true)
                }
                progress[movie.id]?.takeIf { it > 0f }?.let {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(it.coerceIn(0f, 1f)).height(4.dp).background(Cream))
                }
            }
        }
    }
}
