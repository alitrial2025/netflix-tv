package com.example.ui.reel

import android.view.KeyEvent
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
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.unit.*
import com.example.api.TmdbPerson
import com.example.data.ContinueWatchingEntity
import com.example.model.Episode
import com.example.model.Movie
import com.example.model.isSeriesContent
import com.example.ui.NetflixViewModel
import com.example.ui.screens.details.MovieExtraInfo
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun ReelDetails(
    vm: NetflixViewModel, movie: Movie, logo: String?, info: MovieExtraInfo,
    credits: com.example.api.TmdbTitleCredits?,
    progress: ContinueWatchingEntity?, saved: Boolean, liked: Boolean,
    season: Int, episode: Int, episodes: List<Episode>, loading: Boolean,
    recommendations: List<Movie>, playFocus: FocusRequester, tabsFocus: FocusRequester,
    onBack: () -> Unit, onHomePage: (String) -> Unit, onOpen: (String) -> Unit,
    onPlay: (Int, String, Boolean) -> Unit, onUpgrade: () -> Unit, onClear: () -> Unit,
    onRelated: (Movie) -> Unit, onRetry: () -> Unit, onTopic: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val series = movie.isSeriesContent()
    val topics = if (series) listOf("Episodes", "Cast", "More like this", "Audio & Subtitles", "Details")
        else listOf("Cast", "More like this", "Audio & Subtitles", "Details")
    var topic by rememberSaveable(movie.identity) { mutableStateOf(topics.first()) }
    val cast = credits?.credits?.cast.orEmpty().take(12)
    val director = if (series) credits?.creators.orEmpty().joinToString { it.name }
        else credits?.credits?.crew.orEmpty().filter { it.job == "Director" }.joinToString { it.name }
    val cw = progress?.takeIf { !series || it.season == season }
    val resume = cw != null && cw.playbackPositionMs > 0 && cw.durationMs > 0
    val playEpisode = cw?.episode ?: episode
    val playName = cw?.episodeName?.takeIf { it.isNotBlank() }
        ?: episodes.firstOrNull { it.episodeNumber == playEpisode }?.title.orEmpty()
    val loggedIn = vm.isUserLoggedIn()
    val locked = vm.isMovieLocked(movie)
    val title = when {
        !loggedIn -> "Play trailer"
        locked -> "Unlock"
        series && resume -> "Resume S$season E$playEpisode"
        resume -> "Resume"
        series -> "Play S$season E$playEpisode"
        else -> "Play"
    }
    fun play(number: Int, name: String, trailer: Boolean = false) {
        if (loggedIn && locked && !trailer) onUpgrade()
        else onPlay(number, name, trailer || !loggedIn)
    }
    val tone = reelAccent(movie)
    val accent = if (movie.id == "335984") Color(0xFF74F4E5) else lerp(tone, Color.White, .45f)
    val base = lerp(Night, tone, .065f)
    var focusedEpisode by remember(episodes) { mutableStateOf<Episode?>(null) }
    val selected = focusedEpisode
    val shown = cw?.takeIf { selected == null || selected.episodeNumber == it.episode }
    val tabRequesters = remember(movie.identity) { topics.associateWith { FocusRequester() } }
    LaunchedEffect(topic) { onTopic(if (topic == "Cast") "Details" else topic) }

    ReelStage(modifier, background = Color.Transparent) {
        if (selected != null && selected.stillUrl.isNotBlank()) {
            ReelImage(selected.stillUrl, Modifier.align(Alignment.TopEnd).size(674.dp, 380.dp), 780)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            0f to base, .33f to base, .43f to base.copy(.93f), .64f to Color.Transparent))
            .background(Brush.verticalGradient(0f to Color.Transparent, .4f to Color.Transparent,
                .63f to base.copy(.87f), .76f to base, 1f to base)))
        WatchArc(accent, shown, selected, series, movie.duration)
        Row(Modifier.offset(42.dp, 23.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(15.dp)) {
            DetailButton(Icons.Default.ChevronLeft, "Back", onClick = onBack)
            Wordmark()
            DetailButton(Icons.Default.GridView, "Browse", showText = true) { onHomePage("Browse") }
            DetailButton(Icons.Default.Search, "Search") { onHomePage("Search") }
        }
        TitleArt(movie, vm, Modifier.offset(43.dp, 79.dp).size(312.dp, 98.dp), known = logo)
        Row(Modifier.offset(43.dp, 195.dp).width(374.dp), verticalAlignment = Alignment.CenterVertically) {
            Label(movie.rating, 12, Modifier.border(1.dp, Mist, RoundedCornerShape(4.dp)).padding(7.dp, 2.dp))
            val genre = info.genre.substringBefore(" • ")
            Label(listOf(movie.year, movie.duration, genre).filter { it.isNotBlank() }.joinToString(" · "),
                14, Modifier.padding(start = 11.dp))
        }
        Label(movie.description, 15, Modifier.offset(43.dp, 227.dp).width(353.dp), Color(0xFFE4E7EA), false, 3)
        val byline = when {
            director.isNotBlank() -> (if (series) "Created by   " else "Directed by   ") + director
            movie.quality.isNotEmpty() -> movie.quality.joinToString("    ")
            else -> movie.releaseDateBadge.orEmpty()
        }
        Label(byline, 13, Modifier.offset(43.dp, 297.dp).width(377.dp), Mist)
        Row(Modifier.offset(42.dp, 329.dp).focusProperties { down = tabRequesters.getValue(topic) }.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            DetailButton(if (locked && loggedIn) Icons.Default.Lock else Icons.Default.PlayArrow, title,
                Modifier.focusRequester(playFocus), true) { play(playEpisode, playName) }
            if (loggedIn) DetailButton(Icons.Default.OndemandVideo, "Trailer", showText = true) {
                play(playEpisode, playName, true)
            }
            DetailButton(if (saved) Icons.Default.Check else Icons.Default.Add, if (saved) "Remove from My List" else "My List") {
                vm.cacheMovie(movie)
                vm.toggleMyList(movie.id)
            }
            DetailButton(if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Like") { vm.toggleLike(movie.id) }
            if (progress != null) DetailButton(Icons.Default.Close, "Remove from Continue Watching") {
                playFocus.requestFocus()
                onClear()
            }
        }
        Row(Modifier.offset(42.dp, 382.dp).width(876.dp).height(38.dp)
            .focusProperties { up = playFocus }.focusGroup(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(29.dp)) {
            topics.forEach { item ->
                var focused by remember { mutableStateOf(false) }
                val enabled = item == topic
                val mod = if (enabled) Modifier.focusRequester(tabsFocus) else Modifier
                Column(mod.focusRequester(tabRequesters.getValue(item)).onFocusChanged {
                    focused = it.isFocused
                    if (focused) topic = item
                }.detailInput(item, focused) {
                    topic = item
                    onOpen(if (item == "Cast") "Details" else item)
                }) {
                    Label(item, 15, color = if (focused) accent else if (enabled) Color.White else Mist)
                    Spacer(Modifier.height(7.dp))
                    if (enabled) Box(Modifier.width(38.dp).height(if (focused) 4.dp else 2.dp).background(accent, CircleShape))
                }
            }
            if (series) {
                Spacer(Modifier.weight(1f))
                DetailButton(Icons.Default.ExpandMore, "Season $season", showText = true) { onOpen("Episodes") }
            }
        }
        Box(Modifier.offset(42.dp, 420.dp).size(875.dp, 1.dp).background(Frost))
        Box(Modifier.offset(42.dp, 430.dp).size(876.dp, 97.dp).focusProperties {
            up = tabRequesters.getValue(topic)
        }.focusGroup(), contentAlignment = Alignment.CenterStart) {
            when (topic) {
                "Episodes" -> if (episodes.isNotEmpty()) {
                    key(season) {
                        DetailStrip(episodes.size, accent, { focusedEpisode = it?.let(episodes::getOrNull) },
                            { play(episodes[it].episodeNumber, episodes[it].title) },
                            start = episodes.indexOfFirst { it.episodeNumber == playEpisode }.coerceAtLeast(0)) { i, selected, click ->
                            val ep = episodes[i]
                            val isPlaying = cw != null && cw.episode == ep.episodeNumber
                            DetailTile(ep.title, ep.stillUrl, selected, click) {
                                Label(ep.episodeNumber.toString().padStart(2, '0'), 18, Modifier.offset(8.dp, 4.dp))
                                Label(ep.runtime, 11, Modifier.align(Alignment.TopEnd).padding(7.dp))
                                Label(ep.title, 12, Modifier.align(Alignment.BottomStart).padding(8.dp), lines = 2)
                                if (isPlaying) Box(Modifier.align(Alignment.BottomStart)
                                    .fillMaxWidth(watchFraction(cw.playbackPositionMs, cw.durationMs)).height(3.dp).background(accent))
                            }
                        }
                    }
                } else if (loading) Label("Loading episodes…", 15, color = Mist)
                else DetailButton(Icons.Default.Refresh, "Retry episodes", showText = true, onClick = onRetry)
                "Cast" -> CastStrip(cast, accent) { onOpen("Details") }
                "More like this" -> if (recommendations.isNotEmpty()) {
                    DetailStrip(recommendations.size, accent, {}, { onRelated(recommendations[it]) }) { i, selected, click ->
                        val item = recommendations[i]
                        DetailTile(item.title, item.backdropUrl.ifBlank { item.posterUrl }, selected, click) {
                            TitleArt(item, vm, Modifier.align(Alignment.BottomCenter).padding(7.dp).size(125.dp, 36.dp), 13, center = true)
                        }
                    }
                } else Label("No recommendations yet", 15, color = Mist)
                "Audio & Subtitles" -> DetailButton(Icons.Default.Subtitles, "Choose audio and subtitles", showText = true) { onOpen(topic) }
                else -> Label(movie.description, 15, Modifier.width(795.dp), Mist, false, 4)
            }
        }
    }
}

@Composable
private fun Modifier.detailInput(label: String, focused: Boolean, action: () -> Unit): Modifier =
    selectableTile(label, focused, action).onKeyEvent { event ->
        val key = event.nativeKeyEvent
        if (!key.keyCode.isOk()) return@onKeyEvent false
        if (key.action == KeyEvent.ACTION_DOWN && key.repeatCount == 0) action()
        true
    }.focusable()

@Composable
private fun DetailButton(icon: ImageVector, label: String, modifier: Modifier = Modifier,
                         showText: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val ink = if (focused) Night else Color.White
    Row(modifier.height(40.dp).clip(CircleShape).background(if (focused) Color.White else Frost)
        .onFocusChanged { focused = it.isFocused }.detailInput(label, focused, onClick)
        .padding(horizontal = if (showText) 14.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, label, Modifier.size(20.dp), ink)
        if (showText) Label(label, 14, Modifier.padding(start = 5.dp), ink)
    }
}

@Composable
private fun DetailStrip(count: Int, accent: Color, focus: (Int?) -> Unit, select: (Int) -> Unit,
                        cast: Boolean = false, start: Int = 0, content: @Composable (Int, Boolean, () -> Unit) -> Unit) {
    var cursor by rememberSaveable { mutableIntStateOf(start) }
    val index = cursor.coerceIn(0, count - 1)
    val pacer = remember { com.example.ui.util.TvKeyPacer() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused, index) { focus(if (focused) index else null) }
    Box(Modifier.onFocusChanged { focused = it.isFocused }.onKeyEvent {
        val event = it.nativeKeyEvent
        val code = event.keyCode
        val step = when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -1
            KeyEvent.KEYCODE_DPAD_RIGHT -> 1
            else -> 0
        }
        if (step == 0 && !code.isOk()) return@onKeyEvent false
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (step == 0 && event.repeatCount == 0) select(index)
            else if (step != 0 && pacer.accept(code, repeatCount = event.repeatCount))
                cursor = (index + step).coerceIn(0, count - 1)
        }
        true
    }.focusable()) {
        SlidingStrip(count, index, if (cast) 6 else 5, if (cast) 138 else 168, 9, 91,
            if (focused) accent else Color.Transparent) { i ->
            content(i, focused && i == index) { cursor = i; select(i) }
        }
    }
}

@Composable
private fun DetailTile(title: String, image: String, focused: Boolean, onClick: () -> Unit,
                       body: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().padding(4.dp).clip(RoundedCornerShape(8.dp)).background(Frost)
        .selectableTile(title, focused, onClick)) {
        ReelImage(image, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Night.copy(.48f), .33f to Color.Transparent, 1f to Night.copy(.94f))))
        body()
    }
}

@Composable
private fun CastStrip(cast: List<TmdbPerson>, accent: Color, onDetails: () -> Unit) {
    if (cast.isEmpty()) {
        DetailButton(Icons.Default.Info, "More details", showText = true, onClick = onDetails)
        return
    }
    DetailStrip(cast.size, accent, {}, { onDetails() }, cast = true) { i, focused, click ->
        val person = cast[i]
        Row(Modifier.fillMaxSize().selectableTile(person.name, focused, click).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(55.dp).clip(CircleShape).background(Frost)
                .border(2.dp, if (focused) accent else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                Label(person.name.take(1), 18)
                person.profilePath?.let { ReelImage("https://image.tmdb.org/t/p/w185$it", Modifier.fillMaxSize(), 154, true) }
            }
            Column(Modifier.padding(start = 6.dp)) {
                Label(person.name, 12, lines = 2)
                Label(person.character.orEmpty(), 11, color = Mist, bold = false, lines = 2)
            }
        }
    }
}

internal fun watchFraction(positionMs: Long, durationMs: Long): Float =
    if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

internal fun watchTime(ms: Long): String {
    val s = ms.coerceAtLeast(0L) / 1000
    val mins = (s / 60 % 60).toString().padStart(2, '0')
    val sec = (s % 60).toString().padStart(2, '0')
    return (if (s >= 3600) "${s / 3600}:" else "") + "$mins:$sec"
}

@Composable
private fun WatchArc(accent: Color, cw: ContinueWatchingEntity?, ep: Episode?, series: Boolean, runtime: String) {
    val ratio = if (cw == null) 0f else watchFraction(cw.playbackPositionMs, cw.durationMs)
    Canvas(Modifier.offset(463.dp, 74.dp).size(466.dp, 250.dp)) {
        val radius = size.width / 2f
        val center = Offset(radius, 0f)
        val origin = Offset(0f, -radius)
        val bounds = Size(size.width, size.width)
        fun point(i: Float, r: Float): Offset {
            val a = (PI * i).toFloat()
            return center + Offset(-cos(a) * r, sin(a) * r)
        }
        drawArc(Color.White.copy(.32f), 180f, -180f, false, origin, bounds, style = Stroke(1.dp.toPx()))
        for (i in 1 until 120) {
            val u = i / 120f
            drawLine(if (u < ratio) accent else Color.White.copy(.55f),
                point(u, radius + 4.dp.toPx()), point(u, radius + (if (i % 5 == 0) 11 else 7).dp.toPx()), 1.dp.toPx())
        }
        if (ratio > 0) {
            drawArc(accent, 180f, -180f * ratio, false, origin, bounds, style = Stroke(2.dp.toPx()))
            val p = point(ratio, radius)
            drawCircle(accent.copy(.23f), 10.dp.toPx(), p)
            drawCircle(Color.White, 4.dp.toPx(), p)
        }
    }
    val text = when {
        ep != null -> "S${ep.seasonNumber} E${ep.episodeNumber} · ${ep.title}"
        ratio > 0 && cw != null && series -> "S${cw.season} E${cw.episode} · ${(cw.durationMs - cw.playbackPositionMs).coerceAtLeast(0L) / 60000} min left"
        ratio > 0 && cw != null -> "${watchTime(cw.playbackPositionMs)}   /   ${watchTime(cw.durationMs)}"
        else -> runtime
    }
    Box(Modifier.offset(480.dp, 334.dp).width(432.dp), contentAlignment = Alignment.Center) {
        Label(text, 13)
    }
}
