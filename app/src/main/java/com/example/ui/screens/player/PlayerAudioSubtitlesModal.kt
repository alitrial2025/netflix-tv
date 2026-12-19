package com.example.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.example.data.NetMirrorStream
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.reel.*

data class PlayerAudioTrackItem(
    val group: androidx.media3.common.TrackGroup,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val isSelected: Boolean
)

internal fun audioTracks(playerTracks: Tracks): List<PlayerAudioTrackItem> {
    val list = mutableListOf<PlayerAudioTrackItem>()
    for (group in playerTracks.groups) {
        if (group.type == C.TRACK_TYPE_AUDIO) {
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val lang = format.language ?: "und"
                val rawLabel = format.label?.ifBlank { null }
                val displayLabel = rawLabel ?: getLanguageDisplayName(lang)
                list.add(
                    PlayerAudioTrackItem(
                        group = group.mediaTrackGroup,
                        trackIndex = i,
                        label = displayLabel,
                        language = lang,
                        isSelected = group.isTrackSelected(i)
                    )
                )
            }
        }
    }
    return list
}

@Composable
fun AudioSubtitlesModal(
    exoPlayer: ExoPlayer,
    playerTracks: Tracks,
    activeStream: NetMirrorStream?,
    selectedSubLang: String,
    onSelectSubtitle: (String) -> Unit,
    onClose: () -> Unit,
    onUserActivity: () -> Unit,
    initialSubtitles: Boolean = true,
    subtitleOffsetMs: Int = 0, onSetSubtitleOffset: (Int) -> Unit = {}
) {
    val allSubtitleOptions = remember(activeStream) {
        availableSubtitleOptions(activeStream?.captions)
    }

    val actualSelectedSubOpt = remember(allSubtitleOptions, selectedSubLang) {
        resolveSelectedSubtitleOption(allSubtitleOptions, selectedSubLang)
    }

    val tracks = remember(playerTracks) { audioTracks(playerTracks) }
    var subtitles by remember { mutableStateOf(initialSubtitles) }
    val labels = if (subtitles) allSubtitleOptions else tracks.map { it.label }
    val selection = if (subtitles) labels.indexOf(actualSelectedSubOpt) else tracks.indexOfFirst { it.isSelected }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ReelStage(background = Color.Transparent) {
            val arrival = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(Unit) { arrival.animateTo(1f, androidx.compose.animation.core.tween(200)) }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                0f to Color.Transparent, .4f to Night.copy(.12f), .7f to Night.copy(.98f), 1f to Night)))
            Column(Modifier.align(Alignment.CenterEnd).padding(end = 54.dp).width(270.dp)
                .offset { androidx.compose.ui.unit.IntOffset(((1 - arrival.value) * 60.dp.toPx()).toInt(), 0) },
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Label(if (subtitles) "Subtitles" else "Audio", 30)
                val switch = remember { FocusRequester() }
                Surface(onClick = { subtitles = !subtitles }, modifier = Modifier.focusRequester(switch),
                    colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent,
                        contentColor = Mist, focusedContainerColor = Color.White, focusedContentColor = Night)) {
                    Text(if (subtitles) "‹   Switch to audio   ›" else "‹   Switch to subtitles   ›",
                        Modifier.padding(10.dp), fontSize = 15.sp)
                }
                if (labels.isEmpty()) Label("No alternate audio available", 14, color = Mist)
                if (subtitles && labels.size == 1) Label("No caption tracks available", 14, color = Mist)
                key(subtitles) {
                    val requester = remember { FocusRequester() }
                    val first = selection.coerceAtLeast(0)
                    val scroll = androidx.compose.foundation.lazy.rememberLazyListState(first)
                    LaunchedEffect(labels.isEmpty()) {
                        if (labels.isEmpty()) switch.requestFocus()
                        else {
                            scroll.scrollToItem(first)
                            withFrameNanos { }
                            if (scroll.layoutInfo.visibleItemsInfo.any { it.index == first }) requester.requestFocus()
                            else switch.requestFocus()
                        }
                    }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 235.dp)
                        .onPreviewKeyEvent {
                            val e = it.nativeKeyEvent
                            if (e.keyCode != android.view.KeyEvent.KEYCODE_DPAD_LEFT &&
                                e.keyCode != android.view.KeyEvent.KEYCODE_DPAD_RIGHT) return@onPreviewKeyEvent false
                            if (e.action == android.view.KeyEvent.ACTION_DOWN && e.repeatCount == 0) subtitles = !subtitles
                            true
                        }, state = scroll, verticalArrangement = Arrangement.spacedBy(7.dp),
                        contentPadding = PaddingValues(6.dp)) {
                        itemsIndexed(labels) { i, label ->
                            val active = selection == i
                            Surface(onClick = {
                                onUserActivity()
                                if (subtitles) onSelectSubtitle(label)
                                else {
                                    val track = tracks[i]
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon().clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                        .setOverrideForType(TrackSelectionOverride(track.group, track.trackIndex))
                                        .setPreferredAudioLanguages(track.language, getIso2LanguageCode(track.language),
                                            getIso3LanguageCode(track.language)).build()
                                }
                                onClose()
                            }, modifier = if (i == first) Modifier.focusRequester(requester) else Modifier,
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                colors = ClickableSurfaceDefaults.colors(containerColor = Color.White.copy(.07f),
                                    contentColor = Color.White, focusedContainerColor = Color.White,
                                    focusedContentColor = Night)) {
                                Row(Modifier.fillMaxWidth().height(41.dp).padding(horizontal = 15.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(label, Modifier.weight(1f), fontSize = 15.sp, maxLines = 1)
                                    if (active) Icon(Icons.Default.Check, "Selected", Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
                if (subtitles && labels.size > 1) {
                    Label(String.format(java.util.Locale.US, "Subtitle timing  %+.2f s", subtitleOffsetMs / 1000.0), 13, color = Mist)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("−0.25 s" to subtitleOffsetMs - 250, "Reset" to 0, "+0.25 s" to subtitleOffsetMs + 250)
                            .forEach { (label, value) ->
                                Surface(onClick = { onUserActivity(); onSetSubtitleOffset(value) },
                                    colors = ClickableSurfaceDefaults.colors(containerColor = Frost, contentColor = Color.White,
                                        focusedContainerColor = Color.White, focusedContentColor = Night)) {
                                    Text(label, Modifier.padding(14.dp, 8.dp), fontSize = 13.sp)
                                }
                            }
                    }
                }
                Surface(onClick = onClose, colors = ClickableSurfaceDefaults.colors(containerColor = Frost,
                    contentColor = Color.White, focusedContainerColor = Color.White, focusedContentColor = Night)) {
                    Text("Done", Modifier.padding(18.dp, 8.dp), fontSize = 14.sp)
                }
            }
        }
    }
}
