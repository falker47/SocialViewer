package io.github.falker47.socialviewer.ui.player

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

internal const val THUMBNAIL_MAX_BYTES = 1_500_000

/** Largest power of two `s` with `sourceWidth / s >= targetWidth`; 1 when already small. */
internal fun thumbnailSampleSize(sourceWidth: Int, targetWidth: Int = 32): Int {
    var sample = 1
    while (sourceWidth / (sample * 2) >= targetWidth) sample *= 2
    return sample
}

/** Sample by the longer side, so a very tall or very wide image still decodes tiny. */
internal fun thumbnailDecodeSampleSize(width: Int, height: Int): Int = thumbnailSampleSize(max(width, height))

internal fun loadStageThumbnail(url: String, http: UrlConnectionHttpClient): ImageBitmap? =
    try {
        if (!url.startsWith("https://", ignoreCase = true)) {
            null
        } else {
            http.getBytes(url, THUMBNAIL_MAX_BYTES)?.let { bytes ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    null
                } else {
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = thumbnailDecodeSampleSize(bounds.outWidth, bounds.outHeight)
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
                }
            }
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        // The preview is optional: any failure falls back to the plain loader (spec 7.4).
        null
    }

@Composable
internal fun rememberStageThumbnail(url: String?): ImageBitmap? {
    val state: State<ImageBitmap?> = produceState<ImageBitmap?>(initialValue = null, url) {
        value = if (url == null) {
            null
        } else {
            withContext(Dispatchers.IO) { loadStageThumbnail(url, UrlConnectionHttpClient()) }
        }
    }
    return state.value
}
