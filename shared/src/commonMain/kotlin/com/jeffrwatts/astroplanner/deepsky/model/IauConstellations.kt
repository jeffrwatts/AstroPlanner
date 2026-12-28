package com.jeffrwatts.astroplanner.deepsky.model

/** The official IAU three-letter abbreviation for each constellation name. */
internal object IauConstellations {

    /**
     * The abbreviation for [name], or null for a name not in the table. Feeds spell names their own
     * way (astropy writes `Boötes`), so letters with diacritics are compared without them.
     */
    fun abbreviation(name: String): String? = abbreviations[name] ?: abbreviations[withoutDiacritics(name)]

    private fun withoutDiacritics(name: String): String = name.map { DIACRITICS[it] ?: it }.joinToString("")

    private val DIACRITICS = mapOf('ö' to 'o', 'ä' to 'a', 'ü' to 'u', 'é' to 'e', 'è' to 'e', 'ë' to 'e', 'ï' to 'i')

    /** The IAU name for an abbreviation ("Cam" → "Camelopardalis"); "Ser" gives "Serpens". */
    fun name(abbreviation: String): String = names.getValue(abbreviation)

    private val abbreviations = mapOf(
        "Andromeda" to "And", "Antlia" to "Ant", "Apus" to "Aps", "Aquarius" to "Aqr",
        "Aquila" to "Aql", "Ara" to "Ara", "Aries" to "Ari", "Auriga" to "Aur",
        "Bootes" to "Boo", "Caelum" to "Cae", "Camelopardalis" to "Cam", "Cancer" to "Cnc",
        "Canes Venatici" to "CVn", "Canis Major" to "CMa", "Canis Minor" to "CMi",
        "Capricornus" to "Cap", "Carina" to "Car", "Cassiopeia" to "Cas", "Centaurus" to "Cen",
        "Cepheus" to "Cep", "Cetus" to "Cet", "Chamaeleon" to "Cha", "Circinus" to "Cir",
        "Columba" to "Col", "Coma Berenices" to "Com", "Corona Australis" to "CrA",
        "Corona Borealis" to "CrB", "Corvus" to "Crv", "Crater" to "Crt", "Crux" to "Cru",
        "Cygnus" to "Cyg", "Delphinus" to "Del", "Dorado" to "Dor", "Draco" to "Dra",
        "Equuleus" to "Equ", "Eridanus" to "Eri", "Fornax" to "For", "Gemini" to "Gem",
        "Grus" to "Gru", "Hercules" to "Her", "Horologium" to "Hor", "Hydra" to "Hya",
        "Hydrus" to "Hyi", "Indus" to "Ind", "Lacerta" to "Lac", "Leo" to "Leo",
        "Leo Minor" to "LMi", "Lepus" to "Lep", "Libra" to "Lib", "Lupus" to "Lup",
        "Lynx" to "Lyn", "Lyra" to "Lyr", "Mensa" to "Men", "Microscopium" to "Mic",
        "Monoceros" to "Mon", "Musca" to "Mus", "Norma" to "Nor", "Octans" to "Oct",
        "Ophiuchus" to "Oph", "Orion" to "Ori", "Pavo" to "Pav", "Pegasus" to "Peg",
        "Perseus" to "Per", "Phoenix" to "Phe", "Pictor" to "Pic", "Pisces" to "Psc",
        "Piscis Austrinus" to "PsA", "Puppis" to "Pup", "Pyxis" to "Pyx", "Reticulum" to "Ret",
        "Sagitta" to "Sge", "Sagittarius" to "Sgr", "Scorpius" to "Sco", "Sculptor" to "Scl",
        "Scutum" to "Sct", "Serpens" to "Ser", "Serpens Caput" to "Ser", "Serpens Cauda" to "Ser",
        "Sextans" to "Sex", "Taurus" to "Tau", "Telescopium" to "Tel", "Triangulum" to "Tri",
        "Triangulum Australe" to "TrA", "Tucana" to "Tuc", "Ursa Major" to "UMa",
        "Ursa Minor" to "UMi", "Vela" to "Vel", "Virgo" to "Vir", "Volans" to "Vol",
        "Vulpecula" to "Vul",
        // Older app versions saved looked-up objects with Astronomy Engine's spelling.
        "Camelopardis" to "Cam",
    )

    private val names: Map<String, String> by lazy {
        buildMap { abbreviations.forEach { (name, abbreviation) -> if (abbreviation !in this) put(abbreviation, name) } }
    }
}
