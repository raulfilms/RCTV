package com.nuvio.tv.core.smartscraper

import com.nuvio.tv.domain.model.Stream

/**
 * RCTV (owner, Dec 17 2026: "ese nuevo de Multi Bridge que sea solo español y LATAM como los otros de
 * latino", and its links can play on their own): the Multi Bridge addon (links from Spanish web
 * pages, no debrid) is read as one of the Spanish servers, like Addon LATAM ([LatamAdapter]), and
 * only its Latin American Spanish links are kept: never Castellano (Spain) or VOSE (original audio
 * with subtitles). A link that doesn't say Latino isn't kept either.
 */
object MultiBridge {

    /** Its manifest's id. */
    const val ADDON_ID = "org.multibridge.stremio.cf"

    /** The addon, by its manifest id or its name in the app ("Multi Bridge"). */
    fun isIt(addonId: String?, addonName: String?): Boolean =
        addonId?.trim().equals(ADDON_ID, ignoreCase = true) || isName(addonName)

    /** Its name in the app: "Multi Bridge", "MultiBridge", "Multi-Bridge". */
    fun isName(addonName: String?): Boolean = addonName != null && NAME.containsMatchIn(addonName)

    /** The link says its audio is Latin American Spanish ("Latino", "LAT", "LATAM", the Mexican flag). */
    fun isLatino(stream: Stream): Boolean {
        val text = listOfNotNull(stream.name, stream.title, stream.description, stream.behaviorHints?.filename)
            .joinToString(" ")
        return LATINO.containsMatchIn(text)
    }

    /** [streams] of Multi Bridge with only its Latino links; any other addon's, as they are. */
    fun latinoOnly(addonId: String?, addonName: String?, streams: List<Stream>): List<Stream> =
        if (isIt(addonId, addonName)) streams.filter(::isLatino) else streams

    private val NAME = Regex("(?<![a-z])multi[ ._-]?bridge", RegexOption.IGNORE_CASE)

    private val LATINO = Regex(
        "(?<![a-z])(latino|latinoamerica\\w*|lat|latam|es[-_ ]?419)(?![a-z])|\uD83C\uDDF2\uD83C\uDDFD",
        RegexOption.IGNORE_CASE
    )
}
