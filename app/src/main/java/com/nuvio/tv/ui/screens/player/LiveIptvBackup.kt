package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.remote.xtream.XtreamClient
import com.nuvio.tv.domain.model.LiveTvConnection
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale

/**
 * RCTV (owner, 29 Dec 2026): the Backup IPTV. The Main is the account's IPTV, as always; the Backup
 * (another provider: one server for every account, each profile its own user, set on the website)
 * is used only when a channel fails on the Main: the Main is closed and the same channel opens on
 * the Backup (never two connections). While this TV plays the Backup, its website session is the
 * Backup's ([session]): the guard keeps it, so the profile's "TVs at once" holds.
 */
object LiveIptvBackup {
    /** The Backup this TV plays now: whose profile ([slot]), what, its website session. */
    data class Session(val slot: Int, val title: String, val sessionId: String?, val ownerId: Int)

    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()

    fun start(session: Session) {
        _session.value = session
    }

    /** Back on the Main (another channel, or the player closed): only the player that started it. */
    fun leave(ownerId: Int) {
        _session.update { if (it?.ownerId == ownerId) null else it }
    }
}

/**
 * RCTV (the Backup IPTV): the same channel on another provider, found by its name. Two providers
 * write the same channel differently ("USA: FOX NEWS FHD", "US| Fox News HD", "FOX NEWS [US]"):
 * a channel's key leaves out the country tag, the quality and other version words, as the Guide's
 * versions do. Only the same key is the same channel: a channel the Backup doesn't have isn't
 * guessed (the usual "this channel isn't working" shows).
 */
object LiveBackupMatch {
    private val countryTag = Regex("^\\s*(usa|us|u\\.s\\.a?\\.?|united states|pri|pr|puerto rico)\\s*[:|\\-–—»•▎/]+\\s*")
    private val sevenTag = Regex("^\\s*(en\\s+)?24/7\\s*[·:|\\-]?\\s*")
    private val bracketTag = Regex(
        "[\\[(]\\s*(usa|us|pr|hd|fhd|uhd|4k|sd|hevc|h265|h264|backup|bk|east|west|1080p?|720p?|2160p?|raw|vip|multi)\\s*[\\])]"
    )
    private val versionWords = setOf(
        "hd", "fhd", "uhd", "4k", "sd", "hevc", "h265", "h264", "1080p", "1080", "720p", "720", "2160p", "raw",
        "60fps", "50fps", "fps", "backup", "bk", "east", "west", "channel", "feed", "vip", "multi"
    )
    private val separators = Regex("[^\\p{L}\\p{N}]+")
    private val usGroup = Regex("(^|[^\\p{L}])(us|usa|united states)([^\\p{L}]|$)")

    /** What makes two channels the same one ("" when nothing is left of the name). */
    fun key(name: String): String {
        var text = Normalizer.normalize(name, Normalizer.Form.NFKC).lowercase(Locale.ROOT).replace("ⓧ", " ")
        text = bracketTag.replace(text, " ")
        var before: String
        do {
            before = text
            text = countryTag.replaceFirst(text, "")
            text = sevenTag.replaceFirst(text, "")
        } while (text != before)
        val words = text.split(separators).filter { it.isNotEmpty() }.toMutableList()
        while (words.size > 1 && words.last() in versionWords) words.removeAt(words.lastIndex)
        return words.joinToString(" ")
    }

    /** The picture its name says (2160, 1080, 720, 480), null when it says none. */
    fun heightOf(name: String): Int? {
        val words = Normalizer.normalize(name, Normalizer.Form.NFKC).lowercase(Locale.ROOT).split(separators).toSet()
        return when {
            words.any { it in setOf("4k", "uhd", "2160p", "2160") } -> 2160
            words.any { it in setOf("fhd", "1080p", "1080") } -> 1080
            words.any { it in setOf("hd", "720p", "720") } -> 720
            "sd" in words -> 480
            else -> null
        }
    }

    /**
     * Which of the Backup's versions of a channel to open (higher first): the US one, then the best
     * picture (Full HD, then 4K, HD, unsaid; SD last: the owner never wants the quality to drop).
     */
    fun rank(name: String, group: String?): Int {
        val lower = Normalizer.normalize(name, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val us = countryTag.find(lower)?.groupValues?.get(1)?.let { it.startsWith("u") } == true ||
            (group != null && usGroup.containsMatchIn(group.lowercase(Locale.ROOT)))
        val picture = when (heightOf(name)) {
            1080 -> 40
            2160 -> 30
            720 -> 20
            null -> 10
            else -> 0
        }
        return (if (us) 100 else 0) + picture
    }
}

/**
 * RCTV (the Backup IPTV): the Backup's channels the Guide has, read once (its whole list goes by as
 * it downloads; only the Guide's channels are kept, a few numbers) and kept a while, so the next
 * channel that fails on the Main opens on the Backup at once.
 */
object LiveBackupIndex {
    private class Found(val id: String, val rank: Int)
    private class Built(val login: Int, val atMs: Long, val asked: Set<String>, val best: Map<String, Found>, val extension: String)

    private const val MAX_AGE_MS = 3 * 60 * 60 * 1000L
    private val mutex = Mutex()
    @Volatile private var built: Built? = null

    /**
     * The Backup's address for the channel named any of [names] (its name and its versions' on the
     * Main), or null when the Backup doesn't have it. [guideNames]: every Guide channel's name.
     * Throws when the Backup can't be read. The address carries the login: never logged.
     */
    suspend fun urlFor(
        client: XtreamClient,
        connection: LiveTvConnection.Xtream,
        names: Collection<String>,
        guideNames: () -> Collection<String>
    ): String? = mutex.withLock {
        val wanted = names.map(LiveBackupMatch::key).filter { it.isNotEmpty() }.toSet()
        if (wanted.isEmpty()) return@withLock null
        val login = "${connection.serverUrl.trim()}|${connection.username.trim()}".hashCode()
        val now = android.os.SystemClock.elapsedRealtime()
        val index = built?.takeIf { it.login == login && now - it.atMs < MAX_AGE_MS && it.asked.containsAll(wanted) }
            ?: withContext(Dispatchers.IO) {
                val asked = HashSet<String>(wanted)
                guideNames().forEach { name -> LiveBackupMatch.key(name).takeIf { it.isNotEmpty() }?.let(asked::add) }
                val best = HashMap<String, Found>()
                val extension = client.scanLiveStreams(connection) { id, name, group ->
                    val key = LiveBackupMatch.key(name)
                    if (key in asked) {
                        val rank = LiveBackupMatch.rank(name, group)
                        val current = best[key]
                        if (current == null || rank > current.rank) best[key] = Found(id, rank)
                    }
                }
                Built(login, now, asked, best, extension).also { built = it }
            }
        val found = wanted.mapNotNull { index.best[it] }.maxByOrNull { it.rank } ?: return@withLock null
        client.liveStreamUrl(connection, found.id, index.extension)
    }

    /** Read again next time (the Backup's channel didn't play: its list may have changed). */
    fun forget() {
        built = null
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LiveBackupEntryPoint {
    fun xtreamClient(): XtreamClient
    fun managedServices(): com.nuvio.tv.core.rctvcontrol.RctvManagedServices
    fun profileManager(): com.nuvio.tv.core.profile.ProfileManager
    fun rctvAccess(): com.nuvio.tv.core.rctvcontrol.RctvAccessManager
    fun guideLoader(): com.nuvio.tv.ui.screens.livetv.LiveTvGuideLoader
}
