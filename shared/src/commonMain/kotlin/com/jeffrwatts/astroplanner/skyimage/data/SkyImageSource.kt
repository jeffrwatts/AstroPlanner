package com.jeffrwatts.astroplanner.skyimage.data

import com.jeffrwatts.astroplanner.image.data.photosByObjectId
import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject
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

/**
 * Where sky images come from: [fieldDegrees] across ([NARROW_FIELD_DEGREES] or [WIDE_FIELD_DEGREES]).
 * One image per object and field size; the device zooms, pans and rotates it.
 */
interface SkyImageSource {
    fun imageAround(center: EquatorialPosition, fieldDegrees: Int = NARROW_FIELD_DEGREES): SkyImage
}

/** The sharper field size, about 6″ per pixel: for long focal lengths such as a C8's 1° frame. */
const val NARROW_FIELD_DEGREES = 5

/** The wider field size, about 12″ per pixel: for short focal lengths such as a RedCat's 4.5° frame. */
const val WIDE_FIELD_DEGREES = 10

/**
 * The field size for a frame [widthDegrees] × [heightDegrees]: the narrow one if the frame turns
 * freely in it with room to move it, its diagonal no more than 70 % of the field (a C8's 1.0°),
 * else the wide one (a RedCat 61's 5.4°, a Seestar's 4.6°). With no frame, the narrow one.
 */
fun fieldDegreesFor(widthDegrees: Double?, heightDegrees: Double?): Int {
    if (widthDegrees == null || heightDegrees == null) return NARROW_FIELD_DEGREES
    val diagonal = kotlin.math.hypot(widthDegrees, heightDegrees)
    return if (diagonal <= NARROW_FIELD_DEGREES * 0.7) NARROW_FIELD_DEGREES else WIDE_FIELD_DEGREES
}

/** Sent with every image request so the service can see who is asking and how to reach us. */
const val SKY_IMAGE_USER_AGENT = "AstroPlanner (+https://github.com/jeffrwatts/AstroPlanner)"

internal const val SKYVIEW_URL = "https://skyview.gsfc.nasa.gov/current/cgi/runquery.pl"

/**
 * NASA SkyView's Digitized Sky Survey cut-outs at 3000 pixels, the fallback for positions the
 * bucket has no image for yet. Compared on M51, 5° keeps a C8-sized 1° view about as sharp as a
 * 2° request; 10° renders more slowly. JPEG is a quarter of the PNG's size with no
 * visible difference. Positions are rounded to 0.0001° so the same object always gives the same
 * URL, and so the same cache entry.
 */
internal class SkyViewImageSource(
    private val pixels: Int = 3000,
) : SkyImageSource {
    override fun imageAround(center: EquatorialPosition, fieldDegrees: Int): SkyImage {
        val ra = rounded(center.rightAscensionHours * 15.0)
        val dec = rounded(center.declinationDegrees)
        val sizeDegrees = fieldDegrees.toDouble()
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
 * colour, 5° or 10° at 3000 pixels, made once per position, so they load in about a second instead of being
 * rendered on request. A position without an image yet answers 404, and the loader falls back to
 * [fallback]'s image of the same field (greyscale DSS from SkyView).
 */
internal class CdnSkyImageSource(
    private val baseUrl: String = SKY_IMAGE_BASE_URL,
    private val fallback: SkyImageSource = SkyViewImageSource(),
) : SkyImageSource {
    override fun imageAround(center: EquatorialPosition, fieldDegrees: Int): SkyImage = SkyImage(
        url = "$baseUrl/${skyImagePath(center, fieldDegrees)}",
        center = center,
        sizeDegrees = fieldDegrees.toDouble(),
        pixels = 3000,
        fallbackUrl = fallback.imageAround(center, fieldDegrees).url,
    )
}

/**
 * The image's path, written exactly as the backend writes it (`specs/sky-images.md`, whose test
 * vectors CdnSkyImageSourceTest repeats): `dss2color/5deg/<ra>_<dec>.jpg` or `…/10deg/…`, right ascension in degrees in
 * [0, 360), each with four decimals rounded half away from zero.
 */
internal fun skyImagePath(center: EquatorialPosition, fieldDegrees: Int = NARROW_FIELD_DEGREES): String =
    "$SKY_IMAGE_SURVEY/${fieldDegrees}deg/${positionPart(center)}.jpg"

/** The survey folder the app reads: DSS2 colour. */
internal const val SKY_IMAGE_SURVEY = "dss2color"

/** The two framed pictures the backend makes per catalog object (`specs/sky-images.md`). */
enum class FramedPicture(internal val folder: String) {
    /** 16:9, up to 1200 × 675 pixels, for the details screen. */
    HERO("hero"),

    /** Square, up to 400 pixels, for the list. */
    THUMB("thumb"),
}

/**
 * A framed picture's path, written exactly as the backend writes it: `dss2color/hero/24arcmin/202.4696_47.1952.jpg`,
 * the survey, the kind, the catalog's `frameArcmin`, then the position as in [skyImagePath].
 */
internal fun framedPicturePath(center: EquatorialPosition, frameArcmin: Int, picture: FramedPicture): String =
    "$SKY_IMAGE_SURVEY/${picture.folder}/${frameArcmin}arcmin/${positionPart(center)}.jpg"

/**
 * The URL of an object's survey picture, framed to its size, or null for an object without a
 * frame (saved lookups, or a catalog cached before frames were published). An object the backend
 * has not made one for yet answers 404, and the image loader shows its drawn picture instead.
 */
fun framedPictureUrl(center: EquatorialPosition, frameArcmin: Int?, picture: FramedPicture, baseUrl: String = SKY_IMAGE_BASE_URL): String? =
    frameArcmin?.takeIf { it > 0 }?.let { "$baseUrl/${framedPicturePath(center, it, picture)}" }

/** `<ra>_<dec>`: right ascension in degrees in [0, 360) and declination, four decimals, rounded half away from zero. */
private fun positionPart(center: EquatorialPosition): String {
    val raDegrees = center.rightAscensionHours * 15.0
    // Wrapped only when outside the range, so an in-range value is rounded exactly as given.
    val wrapped = if (raDegrees >= 0.0 && raDegrees < 360.0) raDegrees else ((raDegrees % 360.0) + 360.0) % 360.0
    val ra = formatDecimal(wrapped, 4).let { if (it == "360.0000") "0.0000" else it }
    return "${ra}_${formatDecimal(center.declinationDegrees, 4)}"
}

/**
 * Object id → list thumbnail: the owner's photo where [photos] has one (matched by designation, see
 * [photosByObjectId]), otherwise the object's survey
 * thumbnail where the catalog gives it a frame. Ids in [photos] that are not deep-sky objects (the
 * Moon, the planets) keep their photo.
 */
fun thumbnailsWithSurveyPictures(objects: List<DeepSkyObject>, photos: Map<String, String>): Map<String, String> {
    val byObject = photosByObjectId(objects, photos)
    return objects.mapNotNull { o ->
        // Star fields are nearly black at thumbnail size: photometry targets show their drawn picture.
        if (o.id in byObject || o.type.isPhotometry) return@mapNotNull null
        framedPictureUrl(EquatorialPosition(o.rightAscensionHours, o.declinationDegrees), o.frameArcmin, FramedPicture.THUMB)?.let { o.id to it }
    }.toMap() + byObject
}
