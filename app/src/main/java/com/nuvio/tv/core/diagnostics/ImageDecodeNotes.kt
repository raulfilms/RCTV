package com.nuvio.tv.core.diagnostics

import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryLevel
import java.net.URI
import java.util.Locale

/**
 * RCTV (owner: the app closed by itself on the Mi Box, Sentry RCTV-TV-2: a crash inside Android's
 * own picture decoder, SkCodec::getPixels, with no word of which picture): each picture is noted as
 * it starts decoding, so a crash in the decoder says which one: where it's from, its kind and the
 * size asked, and the decoder. Never its address (only a few known sites by name, and the app's own
 * logo files by name).
 */
object ImageDecodeNotes {

    /**
     * The pictures decoding right now, for [IN_FLIGHT_KEY]: by their request's identity (the request
     * itself isn't held), never more than a few (a decode that failed never says it ended).
     */
    private val inFlight = java.util.concurrent.ConcurrentHashMap<Int, String>()

    /** [key] (the image request) starts decoding [data]. */
    fun decoding(key: Any, data: Any?, decoderName: String, width: Int?, height: Int?) {
        if (!Sentry.isEnabled()) return
        runCatching {
            val note = describe(data) + " at " + side(width) + "x" + side(height) + " (" + decoderName + ")"
            val breadcrumb = Breadcrumb().apply {
                category = "image.decode"
                type = "info"
                level = SentryLevel.INFO
                message = note
            }
            Sentry.addBreadcrumb(breadcrumb)
            if (inFlight.size >= MAX_TRACKED) inFlight.clear()
            inFlight[System.identityHashCode(key)] = note
            publishInFlight()
        }
    }

    /** [key]'s decoding ended (well or not). */
    fun decoded(key: Any) {
        if (inFlight.remove(System.identityHashCode(key)) == null || !Sentry.isEnabled()) return
        runCatching { publishInFlight() }
    }

    /**
     * RCTV: a crash in the decoder comes with the pictures decoding at that moment (the notes before
     * it may have scrolled away behind the app's calls).
     */
    private fun publishInFlight() {
        val now = inFlight.values.take(MAX_IN_FLIGHT)
        Sentry.setExtra(IN_FLIGHT_KEY, if (now.isEmpty()) "none" else now.joinToString(" | "))
    }

    private const val IN_FLIGHT_KEY = "images_decoding"
    private const val MAX_IN_FLIGHT = 6
    private const val MAX_TRACKED = 24

    private fun side(px: Int?): String = px?.takeIf { it > 0 }?.toString() ?: "any"

    /** "TMDB jpg", "logo server", "app logo the-cw.webp", "other site png": never an address. */
    internal fun describe(data: Any?): String = when (data) {
        null -> "nothing"
        is Int -> "app picture"
        is String -> describeAddress(data)
        else -> {
            val text = data.toString()
            if (text.contains("://")) describeAddress(text) else data.javaClass.simpleName
        }
    }

    private fun describeAddress(address: String): String {
        val uri = runCatching { URI(address) }.getOrNull() ?: return "unreadable address"
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val path = uri.rawPath.orEmpty()
        val fileName = path.substringAfterLast('/')
        val kind = fileName.substringAfterLast('.', missingDelimiterValue = "")
            .lowercase(Locale.ROOT).takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
        return when (scheme) {
            "file" -> if (path.contains("/channel-logos/")) "app logo $fileName" else "file ${kind ?: ""}".trim()
            "android.resource", "content" -> "app picture"
            "data" -> "inline picture"
            "http", "https" -> {
                val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
                val site = KNOWN_SITES.entries.firstOrNull { (suffix, _) -> host == suffix || host.endsWith(".$suffix") }?.value
                when {
                    site == null -> "other site ${kind ?: ""}".trim()
                    site == "logo server" || site == "ESPN resizer" -> site
                    else -> "$site ${kind ?: ""}".trim()
                }
            }
            else -> "other"
        }
    }

    private val KNOWN_SITES = linkedMapOf(
        "image.tmdb.org" to "TMDB",
        "rctv-imagenes.raulfilmspr.workers.dev" to "logo server",
        "a.espncdn.com" to "ESPN",
        "ytimg.com" to "YouTube",
        "img.youtube.com" to "YouTube",
        "metahub.space" to "MetaHub",
        "fanart.tv" to "fanart"
    )
}
