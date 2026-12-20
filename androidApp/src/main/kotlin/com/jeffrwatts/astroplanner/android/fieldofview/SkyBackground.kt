package com.jeffrwatts.astroplanner.android.fieldofview

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.jeffrwatts.astroplanner.astro.ImageStretch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Measures the grey level of the sky in a field image, for the contrast slider ([ImageStretch]). */
internal object SkyBackground {

    private const val TAG = "SkyBackground"
    private const val SAMPLE_SIDE = 256

    /**
     * Measures the image at [url] from a separate small request. The display image is a hardware
     * bitmap, which can't be read or drawn onto a software canvas, so this asks for a software
     * copy at [SAMPLE_SIDE] pixels; it comes from Coil's disk cache, not the network. Returns
     * null (and logs) if the image can't be measured, which leaves the slider without effect.
     */
    suspend fun measure(context: Context, url: String): Double? = try {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(SAMPLE_SIDE)
            .allowHardware(false)
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        if (result is SuccessResult) {
            withContext(Dispatchers.Default) { level(result.image.toBitmap()) }
        } else {
            Log.w(TAG, "Background measurement request failed for $url")
            null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Background measurement failed for $url", e)
        null
    }

    /** The sky's grey level (0–255) in [bitmap], which must be readable (not a hardware bitmap). */
    fun level(bitmap: Bitmap): Double? {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val histogram = IntArray(256)
        for (p in pixels) histogram[(((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)) / 3]++
        return ImageStretch.backgroundLevel(histogram)
    }
}
