package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import com.example.data.hasScenePixels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8

/** A null sheet is still loading. A completed sheet can have an unavailable image or tile. */
internal class SpriteSheet(private val bitmap: Bitmap?) {
    fun tile(cue: ThumbnailCue): Bitmap? {
        val image = bitmap?.takeUnless { it.isRecycled } ?: return null
        val crop = spritePreviewCrop(cue, image.width, image.height, 200f, 112f) ?: return null
        if (!image.hasScenePixels(crop.x, crop.y, crop.width, crop.height)) return null
        // Only upload the small tile to the TV GPU. A full storyboard can exceed its texture limit.
        return Bitmap.createBitmap(image, crop.x, crop.y, crop.width, crop.height)
    }
}

@Composable
internal fun rememberSpriteSheet(url: String, headers: Map<String, String>): SpriteSheet? {
    val context = LocalContext.current
    return key(url, headers) {
        val sheet by produceState<SpriteSheet?>(null) {
            value = withContext(Dispatchers.IO) {
                try {
                    val cacheKey = (url + "\n" + headers.toSortedMap().entries.joinToString("\n"))
                        .encodeUtf8().sha256().hex()
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .memoryCacheKey(cacheKey)
                        .diskCacheKey(cacheKey)
                        .size(Size.ORIGINAL)
                        .apply { headers.forEach { (name, value) -> addHeader(name, value) } }
                        .allowHardware(false)
                        .build()
                    val result = Coil.imageLoader(context).execute(request) as? SuccessResult
                    SpriteSheet((result?.drawable as? BitmapDrawable)?.bitmap)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    SpriteSheet(null)
                }
            }
        }
        sheet
    }
}

@Composable
fun SpriteThumbnail(cue: ThumbnailCue?, modifier: Modifier = Modifier, headers: Map<String, String> = emptyMap()) {
    if (cue == null) return
    val sheet = rememberSpriteSheet(cue.imageUrl, headers)
    val tile = remember(sheet, cue) { sheet?.tile(cue) }
    if (tile != null) SpriteThumbnail(tile, modifier)
}

@Composable
internal fun SpriteThumbnail(tile: Bitmap, modifier: Modifier) {
    val image = remember(tile) { tile.asImageBitmap() }
    Canvas(modifier) {
        drawImage(image, srcOffset = IntOffset.Zero, srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
    }
}
