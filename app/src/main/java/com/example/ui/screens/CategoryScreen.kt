package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.Movie
import com.example.ui.NetflixViewModel
import com.example.ui.reel.*
import com.example.ui.util.TvImagePolicy

@Composable
fun CategoryScreen(
    categoryName: String,
    viewModel: NetflixViewModel,
    onBack: () -> Unit,
    onPlayMovie: (Movie) -> Unit,
    onMovieClick: (Movie) -> Unit
) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    val categoryRows by viewModel.categoryRows.collectAsStateWithLifecycle()
    val continueWatchingList by viewModel.continueWatchingList.collectAsStateWithLifecycle()
    val selectedProfile by viewModel.selectedProfile.collectAsStateWithLifecycle()
    val isKidProfile = selectedProfile?.isKid == true

    val continueWatchingProgressMap = remember(continueWatchingList) {
        // perf: the previous code computed a ratio then checked `progress.isNaN()`
        // to defensively substitute 0f. A ratio of two finite Longs coerced into
        // [0,1] cannot be NaN — the check is dead code. Drop it for clarity.
        continueWatchingList.associate { entity ->
            val progress = if (entity.durationMs > 0L) {
                (entity.playbackPositionMs.toFloat() / entity.durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
            entity.movieId to progress
        }
    }

    val allMovies = remember(categoryRows, isKidProfile) {
        val raw = categoryRows.flatMap { it.second }.distinctBy { it.id }
        if (isKidProfile) {
            raw.filter { com.example.model.isKidSafeMovie(it) }
        } else {
            raw
        }
    }

    // Generate 5 distinct filtered rows based on active category
    val generatedFiveRows = remember(categoryName, allMovies, categoryRows, isKidProfile) {
        val rows = generateCategoryFilteredRows(categoryName, allMovies, categoryRows)
        if (isKidProfile) {
            rows.map { (cat, list) -> cat to list.filter { com.example.model.isKidSafeMovie(it) } }.filter { it.second.isNotEmpty() }
        } else {
            rows
        }
    }

    // Combine Continue Watching (if present) + 5 category rows matching HomeScreen structure exactly
    val displayedCategoryRows = remember(generatedFiveRows, continueWatchingList, isKidProfile) {
        if (continueWatchingList.isNotEmpty()) {
            val continueMovies = continueWatchingList.map { it.toMovie() }.filter { !isKidProfile || com.example.model.isKidSafeMovie(it) }.distinctBy { it.id }
            val list = mutableListOf<Pair<String, List<Movie>>>()
            if (continueMovies.isNotEmpty()) {
                list.add("Continue Watching Netflix Pro" to continueMovies)
            }
            list.addAll(generatedFiveRows)
            list
        } else {
            generatedFiveRows
        }
    }

    val saved by viewModel.myListMovieIds.collectAsStateWithLifecycle()
    val reminders by viewModel.remindedMovieIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lowMemory = remember(context) { TvImagePolicy.isLowMemoryDevice(context) }
    val rows = remember(displayedCategoryRows, allMovies, categoryName) {
        displayedCategoryRows.filter { it.second.isNotEmpty() }.ifEmpty {
            if (allMovies.isEmpty()) emptyList() else listOf(categoryName to allMovies)
        }
    }
    ReelStage {
        if (rows.isEmpty()) {
            NightSky()
            Column(Modifier.offset(64.dp, 181.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Heading(categoryName)
                Label("No titles available yet", 16, color = Mist)
                ActionPill("Back", Modifier.focusRequester(initialControl()), action = onBack)
            }
        } else {
            ReelHome(viewModel, selectedProfile, rows, true, saved, reminders, continueWatchingProgressMap,
                lowMemory, onSelection = { viewModel.updateCurrentMovie(it) }, onReady = {},
                onPlay = onPlayMovie, onDetails = onMovieClick, onPage = {}, onMenu = onBack,
                category = categoryName)
        }
    }
}

private fun generateCategoryFilteredRows(
    categoryName: String,
    allMovies: List<Movie>,
    categoryRows: List<Pair<String, List<Movie>>>
): List<Pair<String, List<Movie>>> {
    val lowerCat = categoryName.lowercase()

    val filteredMovies = when {
        lowerCat.contains("tv") || lowerCat.contains("series") || lowerCat.contains("show") -> {
            allMovies.filter { it.type.contains("Series", ignoreCase = true) }
        }
        lowerCat.contains("movie") || lowerCat.contains("film") || lowerCat.contains("theater") -> {
            allMovies.filter { it.type.contains("Movie", ignoreCase = true) }
        }
        lowerCat.contains("action") -> {
            allMovies.filter {
                it.description.contains("action|hero|battle|fight|mission|agent|war|danger|weapon|chase".toRegex(RegexOption.IGNORE_CASE)) ||
                it.title.contains("action|hero|battle|war".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        lowerCat.contains("comedy") || lowerCat.contains("comedies") -> {
            allMovies.filter {
                it.description.contains("comedy|funny|laugh|hilarious|humor|joke|sitcom|comic".toRegex(RegexOption.IGNORE_CASE)) ||
                it.title.contains("comedy|fun".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        lowerCat.contains("sci-fi") || lowerCat.contains("scifi") || lowerCat.contains("science") -> {
            allMovies.filter {
                it.description.contains("sci-fi|space|alien|future|galaxy|robot|star|tech|time|cyber|quantum".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        lowerCat.contains("romance") || lowerCat.contains("romantic") -> {
            allMovies.filter {
                it.description.contains("love|romance|romantic|heart|couple|kiss|wedding|passion".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        lowerCat.contains("animation") || lowerCat.contains("anime") -> {
            allMovies.filter {
                it.description.contains("animated|anime|cartoon|dragon|magic|pixar|disney".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        lowerCat.contains("drama") || lowerCat.contains("dramas") -> {
            allMovies.filter {
                it.description.contains("drama|story|family|life|truth|secret|struggle|deep|crime".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        lowerCat.contains("horror") -> {
            allMovies.filter {
                it.description.contains("horror|dark|fear|ghost|monster|dead|haunted|nightmare|zombie|evil".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        lowerCat.contains("doc") || lowerCat.contains("documentaries") -> {
            allMovies.filter {
                it.description.contains("doc|real|history|nature|planet|world|truth|life|science".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        lowerCat.contains("thriller") || lowerCat.contains("thrillers") -> {
            allMovies.filter {
                it.description.contains("thriller|mystery|suspense|crime|detective|kill|agent|secret".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        lowerCat.contains("kids") || lowerCat.contains("family") -> {
            allMovies.filter {
                it.description.contains("kids|family|fun|magic|adventure|friend|animal|journey".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        lowerCat.contains("fantasy") -> {
            allMovies.filter {
                it.description.contains("magic|fantasy|wizard|realm|kingdom|sword|dragon|myth|legend".toRegex(RegexOption.IGNORE_CASE))
            }
        }
        else -> {
            categoryRows.firstOrNull { it.first.equals(categoryName, ignoreCase = true) }?.second ?: emptyList()
        }
    }.ifEmpty { allMovies }

    fun getSubset(offset: Int, count: Int = 10): List<Movie> {
        val pool = if (filteredMovies.isNotEmpty()) filteredMovies else allMovies
        val size = pool.size
        if (size == 0) return emptyList()
        val result = mutableListOf<Movie>()
        for (i in 0 until count.coerceAtMost(size)) {
            val idx = (offset + i) % size
            result.add(pool[idx])
        }
        return result.distinctBy { it.id }.ifEmpty { allMovies.take(count) }
    }

    val row1Title = when {
        lowerCat.contains("tv") || lowerCat.contains("series") -> "Trending TV Series"
        lowerCat.contains("movie") || lowerCat.contains("film") -> "Trending Blockbuster Movies"
        else -> "Top Picks in $categoryName"
    }

    val row2Title = when {
        lowerCat.contains("tv") || lowerCat.contains("series") -> "Popular Binge-Worthy Shows"
        lowerCat.contains("movie") || lowerCat.contains("film") -> "Popular Movies for You"
        else -> "Popular $categoryName Titles"
    }

    val row3Title = when {
        lowerCat.contains("tv") || lowerCat.contains("series") -> "Critically Acclaimed TV Series"
        lowerCat.contains("movie") || lowerCat.contains("film") -> "Critically Acclaimed Movies"
        else -> "Critically Acclaimed $categoryName"
    }

    val row4Title = when {
        lowerCat.contains("tv") || lowerCat.contains("series") -> "Action & Drama Series"
        lowerCat.contains("movie") || lowerCat.contains("film") -> "New & Popular Releases"
        else -> "Trending & New Releases"
    }

    val row5Title = when {
        lowerCat.contains("tv") || lowerCat.contains("series") -> "Recommended TV Series"
        lowerCat.contains("movie") || lowerCat.contains("film") -> "Recommended Feature Films"
        else -> "Recommended in $categoryName"
    }

    return listOf(
        row1Title to getSubset(0, 10),
        row2Title to getSubset(2, 10),
        row3Title to getSubset(4, 10),
        row4Title to getSubset(1, 10),
        row5Title to getSubset(3, 10)
    )
}
