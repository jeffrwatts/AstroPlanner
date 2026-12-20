package com.jeffrwatts.astroplanner.astro

/** A linear levels adjustment: `out = (in - blackPoint) * gain`, on a 0–255 scale. */
data class Stretch(val blackPoint: Double, val gain: Double) {
    /** The output level (clamped to 0–255) for an input [level]. */
    fun apply(level: Double): Double = ((level - blackPoint) * gain).coerceIn(0.0, 255.0)
}

/**
 * Contrast stretch for survey images whose sky background sits at a different grey level in each
 * field (SkyView's log scaling depends on the image's own range of values).
 */
object ImageStretch {
    /**
     * The grey the background ends at under full contrast, on 0–255. It is what the original
     * fixed black point of 135 gave M51's background of 148, so every field now looks like M51.
     */
    const val TARGET_BACKGROUND = 27.5

    /**
     * The sky background level: the most common grey in a 256-bin [histogram], since most pixels
     * of a survey field are sky. The histogram is smoothed over ±2 bins so noise doesn't pick a
     * spurious spike. Null when the histogram is empty.
     */
    fun backgroundLevel(histogram: IntArray): Double? {
        require(histogram.size == LEVELS) { "histogram needs $LEVELS bins" }
        var best = -1
        var bestWeight = 0L
        for (i in 0 until LEVELS) {
            var weight = 0L
            for (j in maxOf(0, i - 2)..minOf(LEVELS - 1, i + 2)) weight += histogram[j]
            if (weight > bestWeight) {
                bestWeight = weight
                best = i
            }
        }
        return if (best < 0) null else best.toDouble()
    }

    /**
     * The stretch for [contrast] (0–1) given the measured [background]: black point at
     * `contrast ×` the value that sends the background to [TARGET_BACKGROUND], gain putting white
     * back at 255. Contrast 0 (or no measurement) is the identity.
     */
    fun stretch(background: Double?, contrast: Double): Stretch {
        if (background == null || contrast <= 0.0) return Stretch(0.0, 1.0)
        val full = (255.0 * (background - TARGET_BACKGROUND) / (255.0 - TARGET_BACKGROUND)).coerceAtLeast(0.0)
        val black = contrast.coerceAtMost(1.0) * full
        return Stretch(black, 255.0 / (255.0 - black))
    }

    private const val LEVELS = 256
}
