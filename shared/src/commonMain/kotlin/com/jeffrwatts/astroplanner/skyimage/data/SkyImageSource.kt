package com.jeffrwatts.astroplanner.skyimage.data

import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.core.format.formatDecimal
import kotlin.math.roundToLong

/**
 * A survey image of the sky: square, [sizeDegrees] across, north up and east left, centred on
 * [center] (J2000) in the gnomonic (TAN) projection, so offsets on the tangent plane map
 * linearly to pixels. [url] is fetched by the image loader, which also caches it; if that fails,
 * the loader tries [fallbackUrl], the same field from another service.
 */
data class SkyImage(
    val url: String,
    val center: EquatorialPosition,
    val sizeDegrees: Double,
    val pixels: Int,
    val fallbackUrl: String? = null,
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

/** AstroPlanner's own sky images: a public Cloud Storage bucket filled by the backend's image job. */
internal const val SKY_IMAGE_BASE_URL = "https://storage.googleapis.com/astroplanner-sky-images"

/**
 * Precomputed images served as static files (AstroPlannerBackend `specs/sky-images.md`): DSS2
 * colour, 5° at 3000 pixels, made once per position, so they load in about a second instead of being
 * rendered on request. A position without an image yet answers 404, and the loader falls back to
 * [fallback]'s image of the same field (greyscale DSS from SkyView).
 */
internal class CdnSkyImageSource(
    private val baseUrl: String = SKY_IMAGE_BASE_URL,
    private val fallback: SkyImageSource = SkyViewImageSource(),
) : SkyImageSource {
    override fun imageAround(center: EquatorialPosition): SkyImage = SkyImage(
        url = "$baseUrl/${skyImagePath(center)}",
        center = center,
        sizeDegrees = 5.0,
        pixels = 3000,
        fallbackUrl = fallback.imageAround(center).url,
    )
}

/**
 * The image's path, written exactly as the backend writes it (`specs/sky-images.md`, whose test
 * vectors CdnSkyImageSourceTest repeats): `dss2color/5deg/<ra>_<dec>.jpg`, right ascension in degrees in
 * [0, 360), each with four decimals rounded half away from zero.
 */
internal fun skyImagePath(center: EquatorialPosition): String {
    val raDegrees = center.rightAscensionHours * 15.0
    // Wrapped only when outside the range, so an in-range value is rounded exactly as given.
    val wrapped = if (raDegrees >= 0.0 && raDegrees < 360.0) raDegrees else ((raDegrees % 360.0) + 360.0) % 360.0
    val ra = formatDecimal(wrapped, 4).let { if (it == "360.0000") "0.0000" else it }
    return "dss2color/5deg/${ra}_${formatDecimal(center.declinationDegrees, 4)}.jpg"
}
