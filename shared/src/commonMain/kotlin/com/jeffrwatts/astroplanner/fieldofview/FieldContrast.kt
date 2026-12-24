package com.jeffrwatts.astroplanner.fieldofview

import com.jeffrwatts.astroplanner.astro.ImageStretch

/**
 * The contrast slider's colour mapping for a field image ([ImageStretch]), for a screen that
 * draws the image itself. Android uses `ImageStretch` directly; this gives iOS the same rule.
 */
object FieldContrast {
    /** The sky's grey level (0–255) from a 256-bin histogram of the image's mean grey; null if empty. */
    fun backgroundLevel(histogram: List<Int>): Double? = ImageStretch.backgroundLevel(histogram.toIntArray())

    /**
     * `out = in × gain + offset` per colour channel, on a 0–1 scale, for [contrast] (0–1) and the
     * measured [background]. The same gain and offset on every channel keeps a colour image's hues.
     */
    fun mapping(background: Double?, contrast: Double): ContrastMapping {
        val stretch = ImageStretch.stretch(background, contrast)
        return ContrastMapping(gain = stretch.gain, offset = -stretch.blackPoint * stretch.gain / 255.0)
    }
}

/** A linear mapping applied to each colour channel, on a 0–1 scale. */
data class ContrastMapping(val gain: Double, val offset: Double)
