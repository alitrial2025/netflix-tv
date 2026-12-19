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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.Movie
import com.example.ui.NetflixViewModel
import com.example.ui.components.ReadyArtwork

private const val Letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890"

@Composable
internal fun ReelSearch(vm: NetflixViewModel, catalog: List<Movie>, back: () -> Unit, details: (Movie) -> Unit) {
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val matches by vm.searchResults.collectAsStateWithLifecycle()
    val loading by vm.isSearching.collectAsStateWithLifecycle()
    val remoteGenres by vm.genres.collectAsStateWithLifecycle()
    val genres = remember(remoteGenres) {
        remoteGenres.ifEmpty {
            listOf(28L to "Action", 12L to "Adventure", 16L to "Animation", 35L to "Comedy",
                99L to "Documentary", 18L to "Drama", 10751L to "Family", 14L to "Fantasy",
                27L to "Horror", 10749L to "Romance", 878L to "Science Fiction", 53L to "Thriller")
                .map { (id, name) -> com.example.api.TmdbGenreDto(id, name) }
        }
    }
    val selectedGenre by vm.selectedGenreId.collectAsStateWithLifecycle()
    val popular = query.isBlank() && selectedGenre == null
    val movies = when {
        popular -> catalog.take(20)
        loading -> emptyList()
        else -> matches
    }
    var pad by rememberSaveable { mutableIntStateOf(0) }
    var position by rememberSaveable { mutableIntStateOf(0) }
    var results by rememberSaveable { mutableStateOf(false) }
    var genreIndex by rememberSaveable { mutableIntStateOf(0) }
    val index = position.coerceIn(0, movies.lastIndex.coerceAtLeast(0))
    val movie = movies.getOrNull(index)
    val genre = genres.getOrNull(genreIndex.coerceIn(0, genres.lastIndex.coerceAtLeast(0)))
    LaunchedEffect(selectedGenre, genres) {
        genres.indexOfFirst { it.id == selectedGenre }.takeIf { it >= 0 }?.let { genreIndex = it }
    }
    val input = genres.find { it.id == selectedGenre }?.name ?: query
    fun type(value: String) {
        position = 0
        results = false
        vm.onSearchQueryChanged(value.take(80))
    }
    fun choose(k: Int) {
        pad = k
        results = false
        when (k) {
            36 -> type(query + " ")
            37 -> type(query.dropLast(1))
            38 -> type("")
            39 -> if (movie != null) results = true else if (!loading) type("")
            40 -> genre?.let { position = 0; vm.selectGenre(it.id) }
            else -> type(query + Letters[k])
        }
    }
    LaunchedEffect(movies.size, loading) {
        if (movies.isEmpty()) results = false
    }
    fun close() { if (results) results = false else back() }
    BackHandler { close() }
    Box(Modifier.fillMaxSize().reelInput(vm) { code, event ->
        val current = position.coerceIn(0, movies.lastIndex.coerceAtLeast(0))
        when {
            code == KEYCODE_SEARCH -> results = movie != null && !results
            code == KEYCODE_DEL -> type(query.dropLast(1))
            code.isOk() -> if (results && movie != null) details(movies[current]) else choose(pad)
            code == KEYCODE_DPAD_LEFT -> when {
                results && current > 0 -> position = current - 1
                results -> results = false
                pad == 40 -> genreIndex = Math.floorMod(genreIndex - 1, genres.size)
                pad < 36 && pad % 6 != 0 || pad in 37..38 -> pad--
            }
            code == KEYCODE_DPAD_RIGHT -> when {
                results -> position = minOf(current + 1, movies.lastIndex.coerceAtLeast(0))
                pad == 40 -> genreIndex = (genreIndex + 1) % genres.size
                pad < 36 && pad % 6 != 5 || pad in 36..37 -> pad++
                movie != null -> results = true
            }
            code == KEYCODE_DPAD_UP -> when {
                results -> results = false
                pad == 40 -> pad = 39
                pad == 39 -> pad = 37
                pad >= 36 -> pad = 30 + 2 * (pad - 36)
                pad >= 6 -> pad -= 6
                else -> Unit // A held Up on the first letter must never exit Search.
            }
            code == KEYCODE_DPAD_DOWN -> if (!results) pad = when (pad) {
                in 0..29 -> pad + 6
                in 30..35 -> 36 + (pad - 30) / 2
                in 36..38 -> 39
                39 -> 40
                else -> { if (movie != null) results = true; 40 }
            }
            event.unicodeChar in 32..65535 -> type(query + event.unicodeChar.toChar())
            else -> return@reelInput false
        }
        true
    }) {
        if (movie != null) {
            Box(Modifier.offset(285.dp).size(675.dp, 380.dp)) {
                ReadyArtwork(heroRequest(movie), movie.title, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Night, .28f to Night.copy(.48f), .8f to Color.Transparent))
                    .background(Brush.verticalGradient(0f to Night.copy(.18f), .35f to Color.Transparent, 1f to Night)))
            }
            TitleArt(movie, vm, Modifier.offset(390.dp, 105.dp).size(230.dp, 110.dp))
            Box(Modifier.offset(390.dp, 233.dp).width(395.dp)) { Metadata(movie, vm) }
            Label("View details   ›", 14, Modifier.offset(390.dp, 266.dp).background(Frost, CircleShape)
                .selectableTile("View details", false) { details(movie) }.padding(17.dp, 8.dp))
            Label(if (popular) "Popular searches" else "${movies.size} results", 18, Modifier.offset(390.dp, 323.dp))
            Label("${index + 1} / ${movies.size}", 13, Modifier.offset(857.dp, 328.dp))
            Box(Modifier.offset(387.dp, 356.dp)) {
                SlidingStrip(movies.size, index, 5, 102, 6, 150, if (results) Color.White else Cream) { i ->
                    val entry = movies[i]
                    Box(Modifier.fillMaxSize().selectableTile(entry.title, index == i && results) {
                        if (index == i && results) details(entry) else { position = i; results = true }
                    }.padding(3.dp).clip(RoundedCornerShape(8.dp))) {
                        ReelImage(entry.posterUrl.ifBlank { entry.backdropUrl }, Modifier.fillMaxSize(), 185, true)
                    }
                }
            }
        } else {
            Label(if (loading) "Searching…" else "No matches", 32, Modifier.offset(402.dp, 192.dp))
            if (!loading) Label("Try a different title or genre.", 17, Modifier.offset(403.dp, 253.dp), Mist)
        }
        Row(Modifier.offset(40.dp, 25.dp), verticalAlignment = Alignment.CenterVertically) {
            Wordmark()
            Label("Search", 22, Modifier.padding(start = 25.dp))
        }
        Label("‹   Back", 14, Modifier.offset(819.dp, 23.dp).background(Night.copy(.72f), CircleShape)
            .selectableTile("Back", false, back).padding(22.dp, 9.dp))
        Row(Modifier.offset(41.dp, 91.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, null, Modifier.size(23.dp), Cream)
            Label(input.takeLast(20).ifBlank { "Titles, people, genres" }, 19, Modifier.padding(start = 10.dp).width(250.dp),
                if (input.isBlank()) Mist else Color.White)
        }
        Box(Modifier.offset(41.dp, 131.dp).size(288.dp, 2.dp).background(Cream))
        for (i in 0..40) {
            val (x, y, w) = when {
                i < 36 -> Triple(42 + (i % 6) * 49, 150 + (i / 6) * 41, 42)
                i < 39 -> Triple(42 + (i - 36) * 98, 397, 91)
                else -> Triple(42, if (i == 39) 442 else 487, 287)
            }
            val title = when (i) {
                36 -> "Space"
                37 -> "Delete"
                38 -> "Clear"
                39 -> when {
                    loading -> "Searching…"
                    movie == null -> "Clear search"
                    else -> "Show results    ›"
                }
                40 -> "‹   ${genre?.name.orEmpty()}   ›"
                else -> Letters[i].toString()
            }
            val active = !results && pad == i
            Box(Modifier.offset(x.dp, y.dp).size(w.dp, 36.dp)
                .background(if (active) Cream else if (i == 39) Cream.copy(.14f) else Frost, RoundedCornerShape(if (i >= 39) 18.dp else 9.dp))
                .selectableTile(title, active) { choose(i) }, contentAlignment = Alignment.Center) {
                Label(title, if (i < 36) 17 else 14, color = if (active) Night else if (i == 39) Cream else Color.White)
            }
        }
    }
}
