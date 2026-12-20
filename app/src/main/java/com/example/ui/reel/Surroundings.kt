package com.example.ui.reel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import com.example.model.Movie
import kotlin.random.Random

/** Original scenery is drawn in the margins, leaving the artwork and playback surface untouched. */
@Composable
internal fun Surroundings(movie: Movie, accent: Color) {
    val sky = when {
        movie.id == "66732" || movie.genreIds.any { it == 27 || it == 14 || it == 10765 } -> "forest"
        movie.id == "157336" || 12 in movie.genreIds -> "orbit"
        else -> "city"
    }
    Canvas(Modifier.fillMaxSize()) {
        val unit = size.width / 960
        val random = Random(movie.id.hashCode())
        val dark = lerp(accent, Color.Black, .83f)
        val top = if (accent.luminance() > .33f) accent else lerp(accent, Night, .38f)
        drawRect(Brush.verticalGradient(0f to top, .42f to accent, .82f to dark, 1f to Night))
        repeat(82) {
            drawCircle(Color.White.copy(random.nextFloat() * .75f), unit * (random.nextFloat() + .25f),
                Offset(random.nextFloat() * size.width, random.nextFloat() * size.height * .64f))
        }
        val sun = Offset(46 * unit, 147 * unit)
        drawCircle(Brush.radialGradient(listOf(Cream, Color.Transparent), sun, 108 * unit), 108 * unit, sun)
        drawCircle(if (sky == "orbit") dark else Cream.copy(.81f), 40 * unit, sun)
        for (side in 0..1) {
            repeat(3) { depth ->
                val color = lerp(accent, dark, .35f + .28f * depth)
                repeat(18) { j ->
                    val x = (side * 850 + j * 7) * unit
                    val h = (114 + random.nextInt(100) - depth * 39) * unit
                    val y = 356 * unit - h
                    when (sky) {
                        "city" -> {
                            drawRect(color, Offset(x, y), Size(12 * unit, h))
                            drawLine(color, Offset(x + 4 * unit, y), Offset(x + 4 * unit, y - 16 * unit), unit)
                            repeat((h / (8 * unit)).toInt()) { k ->
                                drawRect(accent.copy(.48f), Offset(x + 2 * unit, y + (4 + k * 8) * unit), Size(3 * unit, unit))
                            }
                        }
                        "forest" -> {
                            val path = Path().apply {
                                moveTo(x, y)
                                lineTo(x + 18 * unit, 356 * unit)
                                lineTo(x - 18 * unit, 356 * unit)
                                close()
                            }
                            drawPath(path, color)
                        }
                        else -> drawCircle(color, unit, Offset(x, y))
                    }
                }
            }
        }
        drawRect(Brush.verticalGradient(.45f to Color.Transparent, .66f to Night.copy(.90f), 1f to Night))
    }
}
