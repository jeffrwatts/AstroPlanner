package com.jeffrwatts.astroplanner.equipment.model

/**
 * The equipment the setup picker offers (backend `specs/equipment-v1.md`): published numbers that
 * fill in the setup form, which the user can still edit.
 */
data class EquipmentCatalog(
    /** The release date, "2026-12-26"; a later one replaces an earlier one. */
    val released: String,
    val telescopes: List<CatalogTelescope>,
    val cameras: List<CatalogCamera>,
    val smartTelescopes: List<CatalogSmartTelescope>,
    val reducers: List<CatalogReducer> = emptyList(),
) {
    /**
     * The entries of [kind] matching [query], by brand then model; all of them for a blank query.
     * Telescopes include smart telescopes, whose pick also sets the camera. For reducers, [telescope]
     * (the form's telescope name) brings the parts made for it to the top, then the ones that fit
     * most telescopes, then the rest.
     */
    fun search(kind: EquipmentKind, query: String, telescope: String = ""): List<CatalogEntry> {
        val entries: List<CatalogEntry> = when (kind) {
            EquipmentKind.TELESCOPE -> allTelescopes
            EquipmentKind.CAMERA -> cameras
            EquipmentKind.REDUCER -> reducersFor(telescope)
        }
        val tokens = query.lowercase().split(' ', '-').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return entries
        return entries.filter { entry -> entry.searchText.let { text -> tokens.all { it in text } } }
    }

    private fun reducersFor(telescope: String): List<CatalogReducer> {
        val sorted = reducers.sortedWith(compareBy({ it.brand.lowercase() }, { it.model.lowercase() }))
        val name = telescope.trim()
        return sorted.sortedBy { part ->
            when {
                name.isNotEmpty() && part.fits.any { it.equals(name, ignoreCase = true) } -> 0
                part.fits.isEmpty() -> 1
                else -> 2
            }
        }
    }

    private val allTelescopes: List<CatalogEntry> by lazy {
        (telescopes + smartTelescopes).sortedWith(compareBy({ it.brand.lowercase() }, { it.model.lowercase() }))
    }

    companion object {
        val Empty = EquipmentCatalog("", emptyList(), emptyList(), emptyList())
    }
}

/** Which list the picker shows; telescopes include smart telescopes. */
enum class EquipmentKind { TELESCOPE, CAMERA, REDUCER }

/** One entry of the list; [name] is what the setup form shows ("Celestron C8"). */
sealed interface CatalogEntry {
    val id: String
    val brand: String
    val model: String
    val aliases: List<String>

    val name: String get() = "$brand $model"

    /**
     * Brand, model and aliases, lowercased, also without spaces and hyphens, so "asi 2600" and
     * "redcat61" both match.
     */
    val searchText: String
        get() = (listOf(brand, model) + aliases).joinToString(" ").lowercase()
            .let { "$it ${it.filterNot { c -> c == ' ' || c == '-' }}" }
}

data class CatalogTelescope(
    override val id: String,
    override val brand: String,
    override val model: String,
    override val aliases: List<String>,
    val focalLengthMillimeters: Double,
    val apertureMillimeters: Double?,
    /** "refractor", "sct", "newtonian"… (backend `specs/equipment-v1.md`). */
    val design: String,
) : CatalogEntry {
    /** The design as people say it, "Schmidt-Cassegrain"; a design the app doesn't know, as published. */
    val designName: String
        get() = DESIGN_NAMES[design] ?: design
}

private val DESIGN_NAMES = mapOf(
    "refractor" to "Refractor",
    "newtonian" to "Newtonian",
    "sct" to "Schmidt-Cassegrain",
    "rasa" to "RASA",
    "ritchey-chretien" to "Ritchey-Chrétien",
    "cassegrain" to "Cassegrain",
    "maksutov" to "Maksutov",
    "maksutov-newtonian" to "Maksutov-Newtonian",
    "hac" to "Honders astrograph",
    "astrograph" to "Astrograph",
)

data class CatalogCamera(
    override val id: String,
    override val brand: String,
    override val model: String,
    override val aliases: List<String>,
    val sensor: String,
    val isColor: Boolean,
    val pixelSizeMicrometers: Double,
    val widthPixels: Int,
    val heightPixels: Int,
) : CatalogEntry

/** Fixed optics and camera, so one pick fills in the whole setup. */
data class CatalogSmartTelescope(
    override val id: String,
    override val brand: String,
    override val model: String,
    override val aliases: List<String>,
    val focalLengthMillimeters: Double,
    val apertureMillimeters: Double?,
    val sensor: String,
    val pixelSizeMicrometers: Double,
    val widthPixels: Int,
    val heightPixels: Int,
) : CatalogEntry

/**
 * A focal reducer ([factor] below 1) or a Barlow or extender (above 1). [fits] names the telescopes
 * a dedicated reducer is made for ("Celestron C8"); empty for parts that fit most telescopes.
 */
data class CatalogReducer(
    override val id: String,
    override val brand: String,
    override val model: String,
    override val aliases: List<String>,
    val factor: Double,
    val fits: List<String> = emptyList(),
) : CatalogEntry {
    val isBarlow: Boolean get() = factor > 1.0
}
