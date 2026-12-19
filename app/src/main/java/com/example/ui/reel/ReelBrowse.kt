package com.example.ui.reel

import android.view.KeyEvent.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import com.example.model.Movie
import com.example.ui.NetflixViewModel

internal data class FilmSlot(val col: Int, val row: Int)

/** Row-major order across two four-frame strips and a three-frame center strip. */
internal fun filmSlots(count: Int): List<FilmSlot> = buildList {
    for (row in 0..3) for (col in 0..2) {
        if (size == count) return@buildList
        if (row != 3 || col != 1) add(FilmSlot(col, row))
    }
}

internal fun filmWindowStart(index: Int, count: Int) =
    minOf(index / 11 * 11, (count - 11).coerceAtLeast(0))

internal fun moveFilm(index: Int, count: Int, dx: Int, dy: Int): Int {
    val page = filmWindowStart(index, count)
    val slots = filmSlots(minOf(11, count - page))
    val current = slots[index - page]
    val dest = slots.indexOfFirst {
        if (dx == 0) it.col == current.col && it.row == current.row + dy
        else it.row == current.row && it.col == current.col + dx
    }
    if (dest >= 0) return page + dest
    if (dx != 0) return (index + dx).coerceIn(0, count - 1)
    if (dy > 0 && page + 11 < count) return minOf(page + 11 + current.col, count - 1)
    if (dy < 0 && page > 0) return (page - listOf(2, 4, 1)[current.col]).coerceAtLeast(0)
    return index
}

@Composable
internal fun ReelBrowse(vm: NetflixViewModel, shelves: List<Shelf>, selected: Movie?, saved: Set<String>,
                        back: () -> Unit, search: () -> Unit, details: (Movie) -> Unit) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var cursor by rememberSaveable { mutableIntStateOf(0) }
    var zone by rememberSaveable { mutableStateOf("wall") }
    if (shelves.isEmpty()) return
    val categoryIndex = filter.coerceIn(shelves.indices)
    val menuIndex = cursor.coerceIn(shelves.indices)
    val (title, movies) = shelves[categoryIndex]
    if (movies.isEmpty()) return
    var slot by rememberSaveable { mutableIntStateOf(movies.indexOfFirst { it.identity == selected?.identity }.coerceAtLeast(0)) }
    val index = slot.coerceIn(0, movies.lastIndex)
    val movie = movies[index]
    val page = filmWindowStart(index, movies.size)
    val tone = reelAccent(movie)
    fun applyFilter(i: Int) {
        if (filter != i) slot = 0
        filter = i
        zone = "wall"
    }
    fun openMenu() { cursor = filter.coerceIn(shelves.indices); zone = "menu" }
    fun select(i: Int) {
        if (i == index && zone == "wall") details(movie)
        else { slot = i; zone = "wall" }
    }
    fun close() { if (zone == "wall") back() else zone = "wall" }
    BackHandler { close() }
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(lerp(tone, Night, .72f), Night),
        androidx.compose.ui.geometry.Offset(0f, 420f), 1100f)).reelInput(vm) { code, event ->
        // Several remote events can be delivered before Compose redraws the grid.
        val entries = shelves[filter.coerceIn(shelves.indices)].second
        if (entries.isEmpty()) return@reelInput false
        val current = slot.coerceIn(entries.indices)
        val cursorIndex = cursor.coerceIn(shelves.indices)
        val dx = when (code) { KEYCODE_DPAD_LEFT -> -1; KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KEYCODE_DPAD_UP -> -1; KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        when {
            event.repeatCount > 0 && (code == KEYCODE_BOOKMARK || code == KEYCODE_MENU) -> Unit
            code == KEYCODE_SEARCH -> search()
            code == KEYCODE_MENU -> if (zone == "menu") close() else openMenu()
            code == KEYCODE_BOOKMARK -> { vm.cacheMovie(entries[current]); vm.toggleMyList(entries[current].id) }
            code == KEYCODE_PAGE_DOWN && zone == "menu" -> cursor = (cursorIndex + 8).coerceAtMost(shelves.lastIndex)
            code == KEYCODE_PAGE_UP && zone == "menu" -> cursor = (cursorIndex - 8).coerceAtLeast(0)
            code == KEYCODE_PAGE_DOWN -> slot = minOf(current + 11, entries.lastIndex)
            code == KEYCODE_PAGE_UP -> slot = maxOf(current - 11, 0)
            dx == 0 && dy == 0 && !code.isOk() -> return@reelInput false
            zone == "menu" -> when {
                code.isOk() -> applyFilter(cursorIndex)
                dx < 0 -> zone = "save"
                dx > 0 -> zone = "wall"
                dy < 0 && cursorIndex == 0 -> zone = "search"
                else -> cursor = (cursorIndex + dy).coerceIn(shelves.indices)
            }
            zone == "search" -> when {
                code.isOk() -> search()
                dx < 0 -> openMenu()
                else -> zone = "wall"
            }
            zone == "save" -> when {
                code.isOk() -> { vm.cacheMovie(entries[current]); vm.toggleMyList(entries[current].id) }
                dy < 0 -> openMenu()
                else -> zone = "wall"
            }
            code.isOk() -> details(entries[current])
            dy < 0 && current < 3 -> zone = "search"
            dx < 0 && current % 11 == 0 && current > 0 -> slot = current - 1
            dx < 0 && filmSlots(minOf(11, entries.size))[current - filmWindowStart(current, entries.size)].col == 0 -> openMenu()
            dx > 0 && current == entries.lastIndex -> zone = "save"
            else -> slot = moveFilm(current, entries.size, dx, dy)
        }
        true
    }) {
        SlidingShelf(categoryIndex to page, Modifier.offset(329.dp).width(600.dp).fillMaxHeight().rotate(-5f)) { (category, start) ->
            val entries = shelves.getOrNull(category)?.second.orEmpty()
            val cells = remember(entries.size, start) { filmSlots((entries.size - start).coerceIn(0, 11)) }
            val selected = cells.getOrNull(index - start)
            val target = selected ?: cells.firstOrNull() ?: return@SlidingShelf
            val rows = cells.count { it.col == target.col }
            val height = if (rows == 4) 106 else 131
            val cx = reelPosition(target.col * 200 + 10)
            val cy = reelPosition((270 - height / 2 + (target.row - (rows - 1) / 2f) * (height + 9)).toInt())
            val ringHeight = reelPosition(height)

            for (c in 0..2) {
                val frames = cells.count { it.col == c }
                val h = if (frames == 4) 106 else 131
                val x = c * 200
                Canvas(Modifier.offset(x.dp).width(193.dp).fillMaxHeight()) {
                    drawRect(Color(0xFF050507), androidx.compose.ui.geometry.Offset(0f, -50.dp.toPx()),
                        androidx.compose.ui.geometry.Size(size.width, size.height + 100.dp.toPx()))
                    for (hole in -3..41) for (edge in listOf(3, 185)) {
                        drawRect(Color.White.copy(.23f), androidx.compose.ui.geometry.Offset(edge.dp.toPx(), (hole * 14).dp.toPx()),
                            androidx.compose.ui.geometry.Size(4.dp.toPx(), 7.dp.toPx()))
                    }
                }
                cells.forEachIndexed { j, cell ->
                    if (cell.col != c) return@forEachIndexed
                    val entry = entries[start + j]
                    val active = start + j == index && zone == "wall"
                    val y = 270 - h / 2 + (cell.row - (frames - 1) / 2f) * (h + 9)
                    val shape = RoundedCornerShape(5.dp)
                    val scale = androidx.compose.animation.core.animateFloatAsState(if (active) 1.055f else 1f, label = "Film focus")
                    Box(Modifier.offset((x + 10).dp, y.dp).size(173.dp, h.dp).zIndex(if (active) 1f else 0f)
                        .graphicsLayer { scaleX = scale.value; scaleY = scale.value }.clip(shape).background(Night)
                        .selectableTile(entry.title, active) {
                            if (category == categoryIndex && start == page) select(start + j)
                        }) {
                        ReelImage(entry.backdropUrl.ifBlank { entry.posterUrl }, Modifier.fillMaxSize())
                        if (!active) {
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(.1f), Color.Black.copy(.7f)))))
                            TitleArt(entry, vm, Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp).size(117.dp, 31.dp),
                                size = 12, center = true)
                        }
                    }
                }
            }
            if (zone == "wall" && selected != null) {
                Box(Modifier.size(173.dp, 106.dp).zIndex(2f).graphicsLayer {
                    translationX = cx.value * density
                    translationY = (cy.value + (ringHeight.value - 106) / 2) * density
                    scaleX = 1.055f
                    scaleY = ringHeight.value / 106f * 1.055f
                }.border(3.dp, Color.White, RoundedCornerShape(5.dp)))
            }
        }
        Row(Modifier.offset(40.dp, 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Wordmark()
            Label("Browse", 22, Modifier.padding(start = 24.dp))
            Box(Modifier.padding(start = 42.dp).size(35.dp).background(if (zone == "search") Cream else Frost, CircleShape)
                .selectableTile("Search", zone == "search", search), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Search, null, tint = if (zone == "search") Night else Color.White)
            }
        }
        Row(Modifier.offset(40.dp, 91.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.background(Frost, CircleShape).selectableTile("Filter", zone == "menu", ::openMenu)
                .padding(15.dp, 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(title, 14, Modifier.widthIn(max = 123.dp))
                Icon(Icons.Default.ExpandMore, null, Modifier.size(19.dp), Color.White)
            }
            Label("${index + 1} / ${movies.size}", 12, Modifier.padding(start = 10.dp), Mist)
        }
        TitleArt(movie, vm, Modifier.offset(41.dp, 150.dp).size(228.dp, 108.dp))
        Box(Modifier.offset(42.dp, 278.dp).width(246.dp)) { Metadata(movie, vm, Cream, 14) }
        Label(movie.description, 14, Modifier.offset(42.dp, 313.dp).width(238.dp), Color.White, false, 5)
        Row(Modifier.offset(41.dp, 429.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Label("View details   ›", 14, Modifier.background(Color.White, CircleShape)
                .selectableTile("View details", false) { details(movie) }.padding(18.dp, 10.dp), Night)
            Box(Modifier.size(39.dp).background(if (zone == "save") Cream else Frost, CircleShape)
                .selectableTile("My List", zone == "save") { vm.cacheMovie(movie); vm.toggleMyList(movie.id) }, contentAlignment = Alignment.Center) {
                Icon(if (movie.id in saved) Icons.Default.Check else Icons.Default.Add, null, tint = if (zone == "save") Night else Color.White)
            }
        }
        Label("‹   Back to Reel", 13, Modifier.offset(42.dp, 494.dp).selectableTile("Back", false, back), Mist)
        if (zone == "menu") {
            val first = (menuIndex - 4).coerceIn(0, (shelves.size - 8).coerceAtLeast(0))
            Column(Modifier.offset(25.dp, 76.dp).size(275.dp, 416.dp).background(Night, RoundedCornerShape(14.dp)).padding(12.dp)) {
                Label("Collections", 19, Modifier.padding(10.dp))
                shelves.drop(first).take(8).forEachIndexed { j, item ->
                    val active = menuIndex == first + j
                    Label(item.first, 14, Modifier.fillMaxWidth().height(43.dp)
                        .background(if (active) Color.White else Color.Transparent, RoundedCornerShape(8.dp))
                        .selectableTile(item.first, active) { applyFilter(first + j) }.padding(11.dp),
                        if (active) Night else Color.White)
                }
            }
        }
    }
}
