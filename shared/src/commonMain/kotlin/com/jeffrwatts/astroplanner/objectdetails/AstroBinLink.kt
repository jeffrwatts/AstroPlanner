package com.jeffrwatts.astroplanner.objectdetails

import com.jeffrwatts.astroplanner.deepsky.model.DeepSkyObject

/**
 * Links to AstroBin's image search, so the user can see how others have photographed an object.
 * AstroBin's public API is closed to new keys, so this is a plain web link that opens in the
 * browser; nothing is fetched by the app.
 */
object AstroBinLink {

    /**
     * The words to search for. A catalog designation ("NGC 2237") matches more reliably than a
     * common name, so the best designation comes first, then the lookup source's name for a saved
     * object, then the display name (the Moon and planets). A Caldwell number is the last choice
     * and is spelled out: AstroBin reads "C 39" as the start of a comet's name ("C/2023 A3").
     */
    fun searchTerm(name: String, dso: DeepSkyObject?): String {
        val designations = dso?.designations.orEmpty()
        designations.firstOrNull { !CALDWELL.matches(it) }?.let { return it }
        dso?.designation?.let { return it }
        designations.firstOrNull()?.let { return CALDWELL.replace(it, "Caldwell $1") }
        return name
    }

    private val CALDWELL = Regex("""^C\s*(\d+)$""")

    /** AstroBin's free-text image search for [term]. */
    fun searchUrl(term: String): String = "https://www.astrobin.com/search/?q=${encode(term.trim())}&d=i&t=all"

    /** Form encoding: unreserved characters stay, spaces become `+`, the rest UTF-8 percent-escapes. */
    private fun encode(text: String): String = buildString {
        for (byte in text.encodeToByteArray()) {
            val c = (byte.toInt() and 0xFF).toChar()
            when {
                c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c in "-._~" -> append(c)
                c == ' ' -> append('+')
                else -> append('%').append(HEX[(byte.toInt() shr 4) and 0xF]).append(HEX[byte.toInt() and 0xF])
            }
        }
    }

    private const val HEX = "0123456789ABCDEF"
}
