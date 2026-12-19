package com.jeffrwatts.astroplanner.skyimage.data

import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import kotlin.math.roundToLong

/**
 * A survey image of the sky: square, [sizeDegrees] across, north up and east left, centred on
 * [center] (J2000) in the gnomonic (TAN) projection, so offsets on the tangent plane map
 * linearly to pixels. [url] is fetched by the image loader, which also caches it.
 */
data class SkyImage(
    val url: String,
    val center: EquatorialPosition,
    val sizeDegrees: Double,
    val pixels: Int,
)

/** Where sky images come from. One image per object; the device zooms, pans and rotates it. */
interface SkyImageSource {
    fun imageAround(center: EquatorialPosition): SkyImage
}

/** Sent with every image request so the service can see who is asking and how to reach us. */
const val SKY_IMAGE_USER_AGENT = "AstroPlanner (+https://github.com/jeffrwatts/AstroPlanner)"

internal const val SKYVIEW_URL = "https://skyview.gsfc.nasa.gov/current/cgi/runquery.pl"

/**
 * NASA SkyView's Digitized Sky Survey cut-outs: 5° (the largest SkyView serves well) at 3000
 * pixels, about 6″ per pixel. Compared on M51, that keeps a C8-sized 1° view about as sharp as a
 * 2° request, so one image serves every setup. JPEG is a quarter of the PNG's size with no
 * visible difference. Positions are rounded to 0.0001° so the same object always gives the same
 * URL, and so the same cache entry.
 */
internal class SkyViewImageSource(
    private val sizeDegrees: Double = 5.0,
    private val pixels: Int = 3000,
) : SkyImageSource {
    override fun imageAround(center: EquatorialPosition): SkyImage {
        val ra = rounded(center.rightAscensionHours * 15.0)
        val dec = rounded(center.declinationDegrees)
        val url = "$SKYVIEW_URL?Survey=DSS&Position=$ra,$dec&coordinates=J2000&Projection=Tan" +
            "&Size=$sizeDegrees&Pixels=$pixels&Scaling=Log&Return=JPEG"
        return SkyImage(url, center, sizeDegrees, pixels)
    }

    private fun rounded(value: Double): String = ((value * 10_000).roundToLong() / 10_000.0).toString()
}
