package com.example.ui.screens.player

import com.example.ui.screens.ThumbnailCue

/** VTT intervals are half open: the next frame owns its exact start time. */
internal fun seekPreviewIndex(cues: List<ThumbnailCue>, timeMs: Long): Int {
    if (cues.isEmpty()) return -1
    var low = 0
    var high = cues.lastIndex
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (cues[mid].startMs <= timeMs) low = mid + 1 else high = mid - 1
    }
    return high.coerceIn(0, cues.lastIndex)
}

// Anchor is the integer part of the animated position, independent of the target.
internal fun sceneWindow(anchor: Int, count: Int): IntRange =
    maxOf(0, anchor - 4)..minOf(count - 1, anchor + 5)
