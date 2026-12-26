package com.jeffrwatts.astroplanner.fieldofview

import com.jeffrwatts.astroplanner.astro.EquatorialPosition
import com.jeffrwatts.astroplanner.astro.FieldOfViewMath
import com.jeffrwatts.astroplanner.astro.SkyOffset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * How a sky image sits under the camera frame. The frame is fixed at the centre of the view,
 * upright like the camera's sensor; the image moves, turns and zooms under it.
 *
 * - [frameOffset]: where the frame's centre is on the image, from the image centre (tangent plane).
 * - [rotationDegrees]: the image's clockwise turn on screen.
 * - [viewWidthDegrees]: how much sky the view's width shows (the zoom).
 * - Flips mirror the image, as a star diagonal or a camera's readout direction can.
 *
 * Screen coordinates are pixels with x to the right and y down. Unflipped and unturned, the
 * image has north up and east left, as seen on the sky.
 */
data class Framing(
    val imageSizeDegrees: Double,
    val viewWidthDegrees: Double,
    val frameOffset: SkyOffset = SkyOffset(0.0, 0.0),
    val rotationDegrees: Double = 0.0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
) {
    fun pixelsPerDegree(viewWidthPixels: Float): Double = viewWidthPixels / viewWidthDegrees

    /**
     * The image dragged by ([dx], [dy]) screen pixels: the frame then sits over a different part
     * of it. The frame's centre stays on the image.
     */
    fun panBy(dx: Float, dy: Float, viewWidthPixels: Float): Framing {
        val scale = pixelsPerDegree(viewWidthPixels)
        val (x, y) = unflip(rotate(dx / scale, dy / scale, -rotationDegrees))
        val half = imageSizeDegrees / 2
        return copy(
            frameOffset = SkyOffset(
                eastDegrees = (frameOffset.eastDegrees + x).coerceIn(-half, half),
                northDegrees = (frameOffset.northDegrees + y).coerceIn(-half, half),
            ),
        )
    }

    /** [factor] above 1 magnifies. Between [MIN_VIEW_DEGREES] and the whole image across. */
    fun zoomBy(factor: Float): Framing =
        copy(viewWidthDegrees = (viewWidthDegrees / factor).coerceIn(MIN_VIEW_DEGREES, imageSizeDegrees))

    fun rotateBy(degrees: Float): Framing = copy(rotationDegrees = (rotationDegrees + degrees).mod(360.0))

    /**
     * The camera's position angle: the direction of the frame's top edge on the sky, from north
     * through east, 0–360°. This is the angle to set in capture software.
     */
    val cameraAngleDegrees: Double
        get() {
            val base = rotationDegrees + if (flipVertical) 180.0 else 0.0
            val mirrored = flipHorizontal != flipVertical
            return (if (mirrored) -base else base).mod(360.0)
        }

    /** Unit vector pointing north on screen, for the N/E marker. */
    val northOnScreen: Pair<Double, Double> get() = rotate(flip(0.0, -1.0), rotationDegrees)

    /** Unit vector pointing east on screen. */
    val eastOnScreen: Pair<Double, Double> get() = rotate(flip(-1.0, 0.0), rotationDegrees)

    /** Where the image's centre is on screen, relative to the view's centre, in pixels. */
    fun imageCenterOnScreen(viewWidthPixels: Float): Pair<Double, Double> {
        val scale = pixelsPerDegree(viewWidthPixels)
        val (x, y) = rotate(flip(frameOffset.eastDegrees, frameOffset.northDegrees), rotationDegrees)
        return x * scale to y * scale
    }

    /**
     * Where the sky at [offset] from the image centre is on screen, relative to the view's
     * centre, in pixels: for markers drawn over the image, upright whatever its turn.
     */
    fun screenPositionOf(offset: SkyOffset, viewWidthPixels: Float): Pair<Double, Double> {
        val scale = pixelsPerDegree(viewWidthPixels)
        val (x, y) = rotate(flip(frameOffset.eastDegrees - offset.eastDegrees, frameOffset.northDegrees - offset.northDegrees), rotationDegrees)
        return x * scale to y * scale
    }

    /**
     * This framing pointed, turned and flipped as [other] is: the same sky under the frame, on an
     * image of either size, since both are centred on the object.
     */
    fun keepingPointingOf(other: Framing): Framing {
        val half = imageSizeDegrees / 2
        return copy(
            frameOffset = SkyOffset(other.frameOffset.eastDegrees.coerceIn(-half, half), other.frameOffset.northDegrees.coerceIn(-half, half)),
            rotationDegrees = other.rotationDegrees,
            flipHorizontal = other.flipHorizontal,
            flipVertical = other.flipVertical,
        )
    }

    /** The sky position under the frame's centre. */
    fun frameCenter(imageCenter: EquatorialPosition): EquatorialPosition = FieldOfViewMath.positionAt(frameOffset, imageCenter)

    private fun flip(x: Double, y: Double) = (if (flipHorizontal) -x else x) to (if (flipVertical) -y else y)

    private fun unflip(v: Pair<Double, Double>) = flip(v.first, v.second)

    companion object {
        /** Closer than this, the 5° survey image's pixels start to show. */
        const val MIN_VIEW_DEGREES = 0.3

        /** A view a little wider than the frame, so its edges and some surroundings show. */
        fun fitting(frameWidthDegrees: Double, imageSizeDegrees: Double): Framing =
            Framing(imageSizeDegrees, viewWidthDegrees = (frameWidthDegrees * 1.4).coerceIn(MIN_VIEW_DEGREES, imageSizeDegrees))
    }
}

/** Turns ([x], [y]) clockwise on screen (y down) by [degrees]. */
private fun rotate(x: Double, y: Double, degrees: Double): Pair<Double, Double> {
    val a = degrees * PI / 180.0
    return (x * cos(a) - y * sin(a)) to (x * sin(a) + y * cos(a))
}

private fun rotate(v: Pair<Double, Double>, degrees: Double): Pair<Double, Double> = rotate(v.first, v.second, degrees)
