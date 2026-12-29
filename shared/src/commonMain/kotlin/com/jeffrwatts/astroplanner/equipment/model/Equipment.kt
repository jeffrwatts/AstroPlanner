package com.jeffrwatts.astroplanner.equipment.model

import com.jeffrwatts.astroplanner.astro.FieldOfView
import com.jeffrwatts.astroplanner.astro.FieldOfViewMath
import com.jeffrwatts.astroplanner.astro.Optics

/**
 * A telescope and camera used together, which sets the field of view. [reducerFactor] is 1 for
 * none, below 1 for a focal reducer (0.63×), above 1 for a Barlow (2×). [camera] names a built-in
 * sensor for all-in-one telescopes such as the Seestar.
 */
data class EquipmentSetup(
    val id: String,
    val name: String,
    val telescope: String,
    val focalLengthMillimeters: Double,
    val reducerFactor: Double,
    val camera: String,
    val pixelSizeMicrometers: Double,
    val widthPixels: Int,
    val heightPixels: Int,
) {
    val optics: Optics
        get() = Optics(focalLengthMillimeters, pixelSizeMicrometers, widthPixels, heightPixels, reducerFactor)

    val fieldOfView: FieldOfView
        get() = FieldOfViewMath.fieldOfView(optics)
}

/** A setup to save: checked here so invalid input never reaches the database. */
data class NewEquipmentSetup(
    val name: String,
    val telescope: String,
    val focalLengthMillimeters: Double,
    val reducerFactor: Double,
    val camera: String,
    val pixelSizeMicrometers: Double,
    val widthPixels: Int,
    val heightPixels: Int,
) {
    init {
        require(name.isNotBlank()) { "Setup name is blank" }
        require(focalLengthMillimeters > 0) { "Focal length must be positive: $focalLengthMillimeters" }
        require(reducerFactor > 0) { "Reducer factor must be positive: $reducerFactor" }
        require(pixelSizeMicrometers > 0) { "Pixel size must be positive: $pixelSizeMicrometers" }
        require(widthPixels > 0 && heightPixels > 0) { "Resolution must be positive: $widthPixels × $heightPixels" }
    }
}
