package com.example.data

import android.graphics.Bitmap

/** Reject empty decoder output and black storyboard padding, but keep dark scenes. */
internal fun Bitmap.hasScenePixels(x: Int = 0, y: Int = 0, w: Int = width, h: Int = height): Boolean {
    for (row in 0 until 6) for (column in 0 until 10) {
        val color = getPixel(x + (2 * column + 1) * w / 20, y + (2 * row + 1) * h / 12)
        if (color ushr 24 > 0 && color and 0x00f8f8f8 != 0) return true
    }
    return false
}
