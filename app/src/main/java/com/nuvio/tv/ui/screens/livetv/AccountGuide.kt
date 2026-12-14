package com.nuvio.tv.ui.screens.livetv

import android.content.Context
import com.nuvio.tv.core.rctvcontrol.RctvAccessManager
import com.nuvio.tv.domain.model.EpgProgram
import com.nuvio.tv.domain.model.LiveTvChannel
import com.nuvio.tv.ui.util.XmltvParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File

/**
 * RCTV (owner: "Schedule Direct en mi cuenta master, mía nada más"): the TV guide his own Cloud DVR
 * server makes every day (the same programs Jellyfin records by, with each episode's season and
 * number, its name and the day it first aired). Each IPTV channel in his guide table (by its name in
 * the IPTV; West channels 3 hours later, made on the server) shows those programs; every other
 * channel keeps the provider's guide, as before.
 *
 * Only the Master account gets it: the website answers no other account, and this asks only on a
 * Master TV. A guide that can't be read now keeps the last one read (then the provider's): it never
 * leaves a channel without programs. Its address carries a short permission: never logged.
 */
internal class AccountGuide(
    private val appContext: Context,
    private val client: OkHttpClient,
    private val access: () -> RctvAccessManager
) {
    /** IPTV channel name ([LiveTvCuratedGuide.nameKey]) → its guide key ("acct:I12345", West "acct:I12345+3"). */
    @Volatile private var names: Map<String, String>? = null
    @Volatile private var programs: Map<String, List<EpgProgram>> = emptyMap()
    @Volatile private var readAtMs = 0L

    private val namesFile: File get() = File(appContext.filesDir, NAMES_FILE)

    /** The table's channel names (kept on the TV, so the Guide shows these programs at once next time). */
    fun names(): Map<String, String> {
        names?.let { return it }
        val read = runCatching {
            namesFile.takeIf { it.exists() }?.readLines()?.mapNotNull { line ->
                val tab = line.lastIndexOf('\t')
                if (tab <= 0) null else line.substring(0, tab) to line.substring(tab + 1)
            }?.toMap()
        }.getOrNull().orEmpty()
        names = read
        return read
    }

    /**
     * The guide's programs by key: read again when it's [FRESH_MS] old; the last one read when it
     * can't be now (up to [KEEP_MS]); nothing on any account but the Master.
     */
    suspend fun load(nowMs: Long = System.currentTimeMillis()): Map<String, List<EpgProgram>> {
        val manager = access()
        if (!manager.isEnabled) return emptyMap()
        val state = manager.state.value
        if (state.needsActivation) return kept(nowMs)
        val account = state.account ?: return kept(nowMs)
        if (!account.master) {
            forget()
            return emptyMap()
        }
        if (programs.isNotEmpty() && nowMs - readAtMs < FRESH_MS) return programs
        val (status, text) = manager.dvr(JSONObject().put("action", "guide").put("slot", 1)) ?: return kept(nowMs)
        if (status != 200 || text == null) return kept(nowMs)
        val answer = runCatching { JSONObject(text) }.getOrNull() ?: return kept(nowMs)
        val url = answer.optString("url", "").takeIf { it.startsWith("https://") && !answer.isNull("url") }
        if (url == null) {
            // The website has none for this account (not set up, or not the Master).
            forget()
            return emptyMap()
        }
        return try {
            val guide = withContext(Dispatchers.IO) {
                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val body = response.body ?: error("Empty response")
                    com.nuvio.tv.core.diagnostics.NativeMemoryGuard.during("guide-epg") {
                        XmltvParser.parseStream(
                            input = body.byteStream(),
                            fromMs = nowMs - WINDOW_PAST_MS,
                            toMs = nowMs + WINDOW_AHEAD_MS
                        )
                    }
                }
            }
            val readNames = guide.channels.associate { LiveTvCuratedGuide.nameKey(it.displayName) to it.id }
            val read = guide.programs.groupBy { it.channelId }.mapValues { (_, list) -> list.sortedBy { it.startMs } }
            if (readNames.isEmpty() || read.isEmpty()) return kept(nowMs)
            names = readNames
            runCatching { namesFile.writeText(readNames.entries.joinToString("\n") { "${it.key}\t${it.value}" }) }
            programs = read
            readAtMs = nowMs
            read
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            kept(nowMs)
        }
    }

    private fun kept(nowMs: Long): Map<String, List<EpgProgram>> =
        if (nowMs - readAtMs < KEEP_MS) programs else emptyMap()

    private fun forget() {
        if (names?.isEmpty() == true && programs.isEmpty()) return
        names = emptyMap()
        programs = emptyMap()
        readAtMs = 0L
        runCatching { namesFile.delete() }
    }

    companion object {
        private const val NAMES_FILE = "account_guide_names.tsv"
        private const val KEY_PREFIX = "acct:"
        /** Read again after this long (the server makes a new one once a day). */
        private const val FRESH_MS = 3L * 60 * 60 * 1000
        /** The last one read is used this long when a new one can't be read. */
        private const val KEEP_MS = 30L * 60 * 60 * 1000
        /** The same window as the provider's guide (2 hours ago to 36 hours ahead). */
        private const val WINDOW_PAST_MS = 2L * 60 * 60 * 1000
        private const val WINDOW_AHEAD_MS = 36L * 60 * 60 * 1000

        /** A guide key of this guide (kept from the last load when it can't be read now). */
        fun isOwnKey(key: String): Boolean = key.startsWith(KEY_PREFIX)

        /** The playlist's channels ([loaded], with the IPTV's names) in the table: channel id → guide key. */
        fun keysById(loaded: List<LiveTvChannel>, names: Map<String, String>): Map<String, String> {
            if (names.isEmpty()) return emptyMap()
            val out = HashMap<String, String>()
            for (channel in loaded) {
                names[LiveTvCuratedGuide.nameKey(channel.name)]?.let { out[channel.id] = it }
            }
            return out
        }

        /**
         * [channels] and [hidden] with this guide for the ones in the table that it has programs
         * for now ([epg]); a channel the table doesn't name by itself takes its versions' ([hidden]
         * with [LiveTvChannel.versionOf]: the normal feed's over a West one). The others as they are.
         */
        fun point(
            channels: List<LiveTvChannel>,
            hidden: List<LiveTvChannel>,
            keysById: Map<String, String>,
            epg: Map<String, List<EpgProgram>>,
            nowMs: Long = System.currentTimeMillis()
        ): Pair<List<LiveTvChannel>, List<LiveTvChannel>> {
            if (keysById.isEmpty() || epg.isEmpty()) return channels to hidden
            val byVersion = HashMap<String, String>()
            for (version in hidden) {
                val owner = version.versionOf ?: continue
                val key = keysById[version.id] ?: continue
                val current = byVersion[owner]
                if (current == null || ('+' in current && '+' !in key)) byVersion[owner] = key
            }
            fun pointed(channel: LiveTvChannel): LiveTvChannel {
                if (channel.versionOf != null) return channel
                val key = keysById[channel.id] ?: byVersion[channel.id] ?: return channel
                val list = epg[key] ?: return channel
                return if (list.any { it.startMs <= nowMs && it.endMs > nowMs }) channel.copy(epgChannelId = key) else channel
            }
            return channels.map(::pointed) to hidden.map(::pointed)
        }
    }
}
