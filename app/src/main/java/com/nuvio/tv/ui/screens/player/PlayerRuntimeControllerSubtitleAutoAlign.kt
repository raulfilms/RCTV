package com.nuvio.tv.ui.screens.player

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import com.nuvio.tv.R
import com.nuvio.tv.core.subsync.CueSpan
import com.nuvio.tv.core.subsync.SpeechActivityAnalyzer
import com.nuvio.tv.core.subsync.SpeechWindow
import com.nuvio.tv.core.subsync.SubtitleAligner
import com.nuvio.tv.core.subsync.SubtitleAlignment
import com.nuvio.tv.core.subsync.SubtitleOffsetMap
import com.nuvio.tv.domain.model.Subtitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToLong

/*
 * RCTV: every subtitle that doesn't come inside the file (OpenSubtitles, AIOStreams, Torrentio, any
 * addon) is synced to the movie's own audio, on its own, as the movie plays, and kept in sync to the
 * end (the way a streaming service's subtitles are made for its own video):
 *
 * 1. Within seconds, when the stream is a file the app can read: a few stretches across the movie
 *    are heard (decoded in the background) and the shift (and, for a subtitle made for another frame
 *    rate, the stretch) where the subtitle's lines fall on the speech is set. RCTV (owner, faster):
 *    three stretches first, and the sound the player plays races them: whichever settles it first.
 * 2. As the movie plays, from the sound the player decodes ([LiveSpeechTap]; any source: HLS, this
 *    device's torrent server, a file): every half minute the last two minutes heard are checked.
 *    Where the lines no longer fall on the speech (a subtitle of another cut: a scene more or less,
 *    a longer logo), the subtitle moves from there on. When the stream couldn't be read, the first
 *    match comes from that sound too, after two or three minutes.
 * 3. When the sound goes out undecoded (passthrough to a receiver) or mpv plays: a minute read from
 *    the stream, just ahead, every few minutes, does the same.
 *
 * The first time a language is chosen on a stream, every file of that language the subtitle sources
 * offer is compared with the same speech, and the one that fits the movie best is put on. RCTV
 * (owner): when the one on doesn't sync (made for another version of the movie), the others are
 * tried again with what was heard, and the one that syncs is put on; OK held on CC compares them all
 * again.
 *
 * Only applied when the match is clear (a subtitle of another movie is left as it is), and the sync
 * stops at once when the delay is set by hand. Subtitles inside the file are made for it: left alone.
 */

private const val TAG = "SubtitleAutoSync"
/**
 * Stretches of the movie heard first (where in it, 0..1), and more when those don't settle it.
 * RCTV (owner, faster sync): three first (it was five: most of the wait was reading them), the
 * other six only when those three don't settle it (nine at most, as before).
 */
private val FIRST_WINDOWS = listOf(0.15, 0.45, 0.75)
private val MORE_WINDOWS = listOf(0.08, 0.30, 0.60, 0.88, 0.22, 0.52)
private const val WINDOW_MS = 36_000L
/** Shorter than this (a trailer, a clip): left alone. */
private const val MIN_DURATION_MS = 5L * 60 * 1000
/** RCTV: a delay change is the next video opening (not the person's) when the video changes within this. */
private const val NEXT_VIDEO_SETTLE_MS = 3_000L
private const val DURATION_WAIT_MS = 90_000L
/** The movie's start isn't slowed down by this: it begins a moment after the picture shows. */
private const val START_AFTER_FIRST_FRAME_MS = 3_000L
private const val NOTICE_MS = 4_000L

/** Following the subtitle along the movie: how often the loop runs, and looks at the speech heard. */
private const val FOLLOW_TICK_MS = 1_000L
private const val LOOK_EVERY_MS = 30_000L
/** ...the last this much of the movie that played, when at least [MIN_RECENT_HEARD_MS] of it was heard. */
private const val RECENT_MS = 120_000L
private const val MIN_RECENT_HEARD_MS = 60_000L
/** A second look this much later (half of it new) must agree before the subtitle moves. */
private const val CONFIRM_AFTER_MS = 60_000L
/** A shift this far from the one in use moves the subtitle (closer: it is in place); looks agree within [AGREE_MS]. */
private const val MOVE_MS = 200L
private const val AGREE_MS = 150L
/** Looks with no clear match in a row before the search widens (a long scene of another cut). */
private const val MISSES_BEFORE_WIDE = 3
private const val WIDE_RANGE_MS = 180_000L
/**
 * No match yet (the stream can't be read here): tried from the sound played once this much is heard,
 * every so often, up to... RCTV: from 1 minute, every 20 s (it was 2.5 minutes, every minute): on the
 * Mi Box the stream is never read (Android 9), so this is the only first match there, and the lines
 * were out of step for minutes. A match still needs the aligner's full confidence.
 */
private const val FIRST_MATCH_HEARD_MS = 45_000L
private const val FIRST_MATCH_EVERY_MS = 15_000L
private const val FIRST_MATCH_GIVE_UP_HEARD_MS = 15L * 60 * 1000
/** Decoded sound waited for this long before the stream is read instead (passthrough). */
private const val NO_PCM_WAIT_MS = 45_000L
/** Without decoded sound: a stretch this long, this far ahead, read from the stream this often. */
private const val AHEAD_MS = 60_000L
private const val AHEAD_LEAD_MS = 15_000L
private const val AHEAD_EVERY_MS = 6L * 60 * 1000

/** Files of the chosen language compared at most (each a small download), each given this long. */
private const val MAX_SIBLINGS = 20
private const val SIBLING_TIMEOUT_MS = 15_000L
/**
 * RCTV (owner, faster sync): downloaded this many at a time (it was one by one). RCTV (owner, 24 Dec
 * 2026: OpenSubtitles refused 10 of Young Sheldon's asked 6 at a time, "too many requests", and
 * those were never compared): 2 at a time.
 */
private const val SIBLINGS_AT_ONCE = 2
/** RCTV (owner, 24 Dec 2026): the ones that couldn't be had are asked once more after this pause. */
private const val SIBLINGS_RETRY_PAUSE_MS = 3_000L
/** Another file is put on when it stands out this much more clearly than the one chosen. */
private const val SWITCH_MARGIN = 1.0

/**
 * RCTV: per stream, the subtitle languages whose files were compared with the movie's speech, and
 * the file the sync picked (with its match, so it's on in place at once).
 */
internal class SubtitleChoiceState {
    private var streamUrl: String? = null
    private val compared = HashSet<String>()
    private var picked: Pair<Subtitle, SubtitleAlignment>? = null

    private fun on(url: String) {
        if (url == streamUrl) return
        streamUrl = url
        compared.clear()
        picked = null
    }

    @Synchronized
    fun wasCompared(url: String, language: String): Boolean {
        on(url)
        return language in compared
    }

    @Synchronized
    fun markCompared(url: String, language: String) {
        on(url)
        compared += language
    }

    /** RCTV: compared again (OK held on CC). */
    @Synchronized
    fun forget(url: String, language: String) {
        on(url)
        compared -= language
    }

    @Synchronized
    fun pick(url: String, subtitle: Subtitle, alignment: SubtitleAlignment) {
        on(url)
        picked = subtitle to alignment
    }

    /** The match for [subtitle] when the sync itself just put it on (once). */
    @Synchronized
    fun takePicked(url: String, subtitle: Subtitle): SubtitleAlignment? {
        on(url)
        val choice = picked?.takeIf { it.first == subtitle } ?: return null
        picked = null
        return choice.second
    }
}

/** One subtitle being synced on one stream. */
private class SubtitleSync(
    val subtitle: Subtitle,
    val streamUrl: String,
    val headers: Map<String, String>,
    val cues: List<CueSpan>
) {
    var scale = 1.0
    /** The shift along the movie; empty until the first match. */
    val offsets = SubtitleOffsetMap()
    /** The delay the sync set last (another one: set by hand, and the sync stops). */
    var appliedDelayMs = 0
    /** The other files of its language, as downloaded (null: couldn't be). */
    val siblingCues = HashMap<String, List<CueSpan>?>()
}

/**
 * RCTV (owner, 23 Dec 2026: Young Sheldon's subtitles out of step, "esto no puede fallar"): the
 * subtitle couldn't be synced (or the person had to fix it by hand): the same report as "Subtitles not
 * working", sent by the app itself with what the sync did (its log). Once per video; a few a day at most
 * ([com.nuvio.tv.core.bugreport.BugReports.submitAutomatic]). Never an address: only what happened.
 */
private object SubtitleSyncReports {
    private const val KEPT = 50
    private val reported = LinkedHashSet<Int>()

    /** True the first time for this video. */
    @Synchronized
    fun first(streamUrl: String): Boolean {
        if (!reported.add(streamUrl.hashCode())) return false
        while (reported.size > KEPT) reported.remove(reported.first())
        return true
    }
}

private fun PlayerRuntimeController.reportSubtitleSync(kind: String, detail: String) {
    val url = currentStreamUrl
    if (url.isBlank() || !SubtitleSyncReports.first(url)) return
    val subtitle = _uiState.value.selectedAddonSubtitle
    val reason = "$kind: $detail" + (subtitle?.let { " · ${it.reportName()}" } ?: "")
    val sent = com.nuvio.tv.core.bugreport.BugReports.current
        ?.submitAutomatic(com.nuvio.tv.core.bugreport.BugReportCategory.SUBTITLES, reason) == true
    noteSubtitleStep("sync: " + if (sent) "reported by itself ($kind)" else "not reported ($kind): today's reports are used")
}

/** The speech heard in the last streams (another subtitle for one of them lines up at once). */
private object HeardSpeech {
    private const val KEPT = 3
    private val streams = LinkedHashMap<String, List<SpeechWindow>>()

    @Synchronized
    fun get(url: String): List<SpeechWindow>? = streams[url]

    @Synchronized
    fun put(url: String, speech: List<SpeechWindow>) {
        streams.remove(url)
        streams[url] = speech
        while (streams.size > KEPT) streams.remove(streams.keys.first())
    }
}

/** Watches the subtitle chosen: each external one is synced to the audio as soon as it's on. */
internal fun PlayerRuntimeController.startSubtitleAutoAlignWatch() {
    scope.launch {
        // RCTV (owner, 24 Dec 2026): the subtitle on before, and the video it was on.
        var before: Subtitle? = null
        var beforeOwner: String? = null
        _uiState.map { it.selectedAddonSubtitle }.distinctUntilChanged().collect { subtitle ->
            subtitleAutoAlignJob?.cancel()
            setSubtitleTimeScale(1.0)
            val owner = subtitleDelayOwnerNow()
            // Another subtitle on the same video: the app's delay for the one before goes.
            if (before != null && beforeOwner == owner) clearAppSubtitleDelay(owner)
            before = subtitle
            beforeOwner = owner
            if (subtitle == null) return@collect
            subtitleAutoAlignJob = scope.launch {
                try {
                    autoAlignSubtitle(subtitle)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Couldn't sync the subtitle: ${e.message}")
                    noteSubtitleStep("sync: couldn't (${e.reportReason()})")
                    reportSubtitleSync("error", e.javaClass.simpleName)
                }
            }
        }
    }
}

/**
 * RCTV (owner): OK held on CC: the subtitle on screen is synced again now, as turning it off and on
 * did (its shift found again from the movie's sound). A subtitle inside the file is made for it: it's
 * put on again as it is.
 */
internal fun PlayerRuntimeController.resyncSubtitlesNow() {
    val state = _uiState.value
    val subtitle = state.selectedAddonSubtitle
    if (subtitle == null) {
        state.subtitleTracks.firstOrNull { it.isSelected }?.let { track ->
            onEvent(PlayerEvent.OnSelectSubtitleTrack(track.index))
        }
        return
    }
    Log.i(TAG, "Subtitle sync asked again by hand")
    // RCTV (owner, 23 Dec): the person saw it out of step: what the sync did goes to the owner by itself.
    reportSubtitleSync("resync_by_hand", "OK held on CC")
    // Every file of its language compared again with the movie: the one that syncs goes on.
    subtitleChoice.forget(currentStreamUrl, PlayerSubtitleUtils.normalizeLanguageCode(subtitle.lang))
    subtitleAutoAlignJob?.cancel()
    setSubtitleTimeScale(1.0)
    subtitleAutoAlignJob = scope.launch {
        try {
            autoAlignSubtitle(subtitle, now = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't sync the subtitle: ${e.message}")
            noteSubtitleStep("sync: couldn't (${e.reportReason()})")
            reportSubtitleSync("error", e.javaClass.simpleName)
        }
    }
}

private suspend fun PlayerRuntimeController.autoAlignSubtitle(subtitle: Subtitle, now: Boolean = false) {
    val streamUrl = currentStreamUrl
    val headers = currentHeaders
    val durationMs = awaitPlaying() ?: return
    if (durationMs < MIN_DURATION_MS || _playbackTimeline.value.isLive) return
    if (!now) delay(START_AFTER_FIRST_FRAME_MS)
    if (!stillOn(subtitle, streamUrl)) return
    val startedAt = SystemClock.elapsedRealtime()

    val cues = subtitleCueSpans(subtitle)
    if (cues == null || cues.size < 20) {
        Log.i(TAG, "Too few lines to sync")
        reportSubtitleSync("too_few_lines", if (cues == null) "the subtitle couldn't be read" else "${cues.size} lines")
        // RCTV (owner, Sentry 30 Dec 2026: NCIS on the Shield and Lab Rats on the Mi Box got an
        // AIOStreams file with 1 line, so no subtitles): a file with almost nothing in it isn't a
        // subtitle for this episode: the next one of its language goes on (only one the app put on;
        // one chosen by hand stays).
        onAddonSubtitleNotShown(subtitle, if (cues == null) "couldn't be read" else "only ${cues.size} lines")
        return
    }
    val sync = SubtitleSync(subtitle, streamUrl, headers, cues)
    sync.appliedDelayMs = _uiState.value.subtitleDelayMs
    // The sound ExoPlayer decodes is heard from now on (mpv plays its own). RCTV (owner, 24 Dec
    // 2026): on the same video, with what was heard already (another subtitle, OK held on CC).
    val tapSession = if (isUsingMpvEngine()) null else liveSpeechTap.start(streamUrl)
    try {
        // Put on by the sync itself (the best file of its language): its match is known.
        subtitleChoice.takePicked(streamUrl, subtitle)?.let { picked ->
            if (applyMatch(sync, picked)) {
                Log.i(TAG, "Subtitle picked and synced: ${sync.appliedDelayMs} ms, x${picked.scale}")
                noteSubtitleStep("sync: set ${sync.appliedDelayMs} ms")
                showSyncedNotice(sync)
                followAlong(sync, tapSession)
            }
            return
        }
        showPlayerNotice(context.getString(R.string.subtitle_auto_sync_working), NOTICE_MS)
        if (SpeechActivityAnalyzer.canAnalyze(streamUrl)) {
            val (found, speech) = firstMatch(sync, durationMs, tapSession)
            if (found != null) {
                if (!applyMatch(sync, found)) return
                Log.i(
                    TAG,
                    "Subtitle synced: ${sync.appliedDelayMs} ms, x${found.scale}, confidence " +
                        "${"%.1f".format(found.confidence)}, in ${SystemClock.elapsedRealtime() - startedAt} ms"
                )
                noteSubtitleStep("sync: set ${sync.appliedDelayMs} ms")
                showSyncedNotice(sync)
            }
            if (handChanged(sync)) return
            if (speech != null && switchToBestOfLanguage(sync, speech, found)) return
        }
        followAlong(sync, tapSession)
    } finally {
        tapSession?.let { liveSpeechTap.stop(it) }
    }
}

/**
 * RCTV (owner, faster sync): the first match from whichever comes first: the stretches read from the
 * file, or the sound the player has played (once enough of it is heard). With the speech it came
 * from (to compare the other files of the language with), or the file's when nothing matched.
 */
private suspend fun PlayerRuntimeController.firstMatch(
    sync: SubtitleSync,
    durationMs: Long,
    tapSession: Int?
): Pair<SubtitleAlignment?, List<SpeechWindow>?> {
    // Beside this wait, not inside it: once the sound played settles it, a read still going on
    // (a slow server) is stopped and not waited for.
    val fromFile = scope.async { alignAcrossMovie(sync, durationMs) }
    try {
        var lastTry = 0L
        while (true) {
            // The file's answer, when it's in (waited a second at a time).
            val done = withTimeoutOrNull(FOLLOW_TICK_MS) { FileAnswer(fromFile.await()) }
            if (done != null) return done.found to HeardSpeech.get(sync.streamUrl)
            if (!stillOn(sync.subtitle, sync.streamUrl) || handChanged(sync)) return null to null
            if (tapSession == null || !liveSpeechTap.hearsPcm) continue
            val now = SystemClock.elapsedRealtime()
            if (now - lastTry < FIRST_MATCH_EVERY_MS || liveSpeechTap.heardMs() < FIRST_MATCH_HEARD_MS) continue
            lastTry = now
            val speech = withContext(Dispatchers.Default) { liveSpeechTap.speech() } ?: continue
            val found = align(sync.cues, speech) ?: continue
            // The sound played settled it first: the file isn't read any further.
            Log.i(TAG, "First match from the sound played (before the file's)")
            return found to speech
        }
    } finally {
        if (!fromFile.isCompleted) fromFile.cancel()
    }
}

/** What the file read gave (null: no clear match), told apart from "not in yet". */
private class FileAnswer(val found: SubtitleAlignment?)

/** A few stretches across the movie, read from the stream (more when those don't settle it). */
private suspend fun PlayerRuntimeController.alignAcrossMovie(sync: SubtitleSync, durationMs: Long): SubtitleAlignment? {
    val url = sync.streamUrl
    var speech = HeardSpeech.get(url) ?: hear(url, sync.headers, windowsOf(durationMs, FIRST_WINDOWS))
        ?.also { HeardSpeech.put(url, it) }
        ?: return null
    var alignment = align(sync.cues, speech)
    if (alignment == null && speech.size <= FIRST_WINDOWS.size && stillOn(sync.subtitle, url)) {
        // Not settled yet: a few more stretches of the movie.
        hear(url, sync.headers, windowsOf(durationMs, MORE_WINDOWS))?.let { more ->
            speech = (speech + more).sortedBy { it.startMs }
            HeardSpeech.put(url, speech)
            alignment = align(sync.cues, speech)
        }
    }
    if (alignment == null) Log.i(TAG, "No clear match across the movie yet")
    return alignment
}

/**
 * Follows the subtitle along the movie (see the top of this file): the shift for each part of it,
 * and the first match when the stream couldn't give it. Until the subtitle or the stream changes,
 * or the delay is set by hand.
 */
private suspend fun PlayerRuntimeController.followAlong(sync: SubtitleSync, tapSession: Int?) {
    val canRead = SpeechActivityAnalyzer.canAnalyze(sync.streamUrl)
    val startedAt = SystemClock.elapsedRealtime()
    var lastLook = startedAt
    var lastLookPosition = Long.MIN_VALUE
    var lastAhead = startedAt
    var lastFirstTry = 0L
    var pendingOffset: Long? = null
    var pendingAt = 0L
    var misses = 0
    while (stillOn(sync.subtitle, sync.streamUrl)) {
        delay(FOLLOW_TICK_MS)
        if (handChanged(sync)) {
            // RCTV (Sentry 30 Dec 2026, NCIS on the Shield: every "set to 0 ms by hand" came as the next
            // episode opened): the next video sets its own delay as it opens, a moment before it
            // plays: that isn't the person's, nothing to report.
            delay(NEXT_VIDEO_SETTLE_MS)
            if (!stillOn(sync.subtitle, sync.streamUrl)) return
            Log.i(TAG, "Subtitle delay set by hand: the sync leaves it")
            reportSubtitleSync(
                "delay_by_hand",
                "set to ${_uiState.value.subtitleDelayMs} ms (the sync had ${sync.appliedDelayMs} ms" +
                    (if (sync.offsets.isEmpty) ", no match yet)" else ")")
            )
            return
        }
        val position = currentPlaybackPositionMs() ?: continue
        // Each part of the movie with its own shift: the one for where it plays now.
        sync.offsets.offsetAt(position)?.let { wanted ->
            if (delayFor(wanted) != sync.appliedDelayMs) setSyncDelay(sync, wanted)
        }
        val now = SystemClock.elapsedRealtime()
        val hearsPlayer = tapSession != null && liveSpeechTap.hearsPcm
        if (!hearsPlayer && tapSession != null && now - startedAt < NO_PCM_WAIT_MS) continue

        if (sync.offsets.isEmpty) {
            // No match yet: only the sound played can still give it.
            if (!hearsPlayer) {
                // RCTV (owner): this file doesn't fit this version of the movie: another one of its
                // language that does goes on.
                val heardBefore = HeardSpeech.get(sync.streamUrl)
                if (heardBefore != null && switchToBestOfLanguage(sync, heardBefore, null, force = true)) return
                Log.i(TAG, "No clear match for the subtitle (another cut or another movie?): left as it is")
                noteSubtitleStep("sync: no clear match, left as it is")
                reportSubtitleSync(
                    "no_match",
                    "the player's sound wasn't heard (" + (if (tapSession == null) "mpv" else "passthrough or no sound") +
                        "), the file " + (if (heardBefore != null) "read" else "not read")
                )
                return
            }
            if (now - lastFirstTry < FIRST_MATCH_EVERY_MS) continue
            val heard = liveSpeechTap.heardMs()
            if (heard < FIRST_MATCH_HEARD_MS) continue
            lastFirstTry = now
            val speech = withContext(Dispatchers.Default) { liveSpeechTap.speech() } ?: continue
            val found = align(sync.cues, speech)
            if (found != null) {
                if (!applyMatch(sync, found)) return
                Log.i(TAG, "Subtitle synced from the sound played: ${sync.appliedDelayMs} ms, x${found.scale}")
                noteSubtitleStep("sync: set ${sync.appliedDelayMs} ms (from the sound played)")
                showSyncedNotice(sync)
            }
            if (switchToBestOfLanguage(sync, speech, found)) return
            if (found == null && heard >= FIRST_MATCH_GIVE_UP_HEARD_MS) {
                // RCTV (owner): one more try among the others, with all that was heard.
                if (switchToBestOfLanguage(sync, speech, null, force = true)) return
                Log.i(TAG, "No clear match for the subtitle (another cut or another movie?): left as it is")
                noteSubtitleStep("sync: no clear match, left as it is")
                reportSubtitleSync("no_match", "${heard / 60_000} min of the player's sound heard, no file fits")
                return
            }
            continue
        }

        // Matched: now and then, whether the lines still fall on the speech here.
        val lookFrom: Long
        val speech: List<SpeechWindow>
        when {
            hearsPlayer -> {
                if (now - lastLook < LOOK_EVERY_MS || abs(position - lastLookPosition) < LOOK_EVERY_MS / 2) continue
                lastLook = now
                lastLookPosition = position
                lookFrom = (position - RECENT_MS).coerceAtLeast(0L)
                if (liveSpeechTap.heardMs(lookFrom, position) < MIN_RECENT_HEARD_MS) continue
                speech = withContext(Dispatchers.Default) { liveSpeechTap.speech(lookFrom, position) } ?: continue
            }
            canRead -> {
                if (now - lastAhead < AHEAD_EVERY_MS) continue
                lastAhead = now
                lookFrom = position + AHEAD_LEAD_MS
                speech = hear(sync.streamUrl, sync.headers, listOf(lookFrom..(lookFrom + AHEAD_MS))) ?: continue
            }
            // Nothing to hear along the movie: the first match holds.
            else -> return
        }
        if (!stillOn(sync.subtitle, sync.streamUrl)) return
        val current = sync.offsets.offsetAt(position) ?: continue
        // A stretch read now and then decides alone, so it must stand out more; so must a wide search.
        val wide = hearsPlayer && misses >= MISSES_BEFORE_WIDE
        val near = withContext(Dispatchers.Default) {
            SubtitleAligner.alignNear(
                sync.cues,
                speech,
                sync.scale,
                aroundMs = current,
                rangeMs = if (wide) WIDE_RANGE_MS else SubtitleAligner.NEAR_RANGE_MS,
                strict = !hearsPlayer || wide
            )
        }
        if (near == null) {
            misses++
            continue
        }
        misses = 0
        if (abs(near.offsetMs - current) < MOVE_MS) {
            pendingOffset = null
            continue
        }
        val agreed = pendingOffset?.let { abs(it - near.offsetMs) <= AGREE_MS && now - pendingAt >= CONFIRM_AFTER_MS } == true
        if (hearsPlayer && !agreed) {
            if (pendingOffset == null || abs(pendingOffset - near.offsetMs) > AGREE_MS) {
                pendingOffset = near.offsetMs
                pendingAt = now
            }
            continue
        }
        pendingOffset = null
        // From the middle of what was heard on: where the other cut's scene starts is in there.
        val at = if (hearsPlayer) lookFrom + (position - lookFrom) / 2 else lookFrom
        sync.offsets.put(at, near.offsetMs)
        Log.i(TAG, "Subtitle followed: ${near.offsetMs} ms from ${at / 1000} s of the movie (was $current ms)")
        if (position >= at) setSyncDelay(sync, near.offsetMs)
    }
}

/**
 * The first time this language is chosen on this stream: every other file of it the subtitle sources
 * offer is compared with the same [speech]; when one fits the movie clearly better than the one on
 * ([current]: its match, null when none), that one is put on (true; its own sync then starts in
 * place). Tried again later while nothing fits yet.
 */
private suspend fun PlayerRuntimeController.switchToBestOfLanguage(
    sync: SubtitleSync,
    speech: List<SpeechWindow>,
    current: SubtitleAlignment?,
    /** RCTV: compared even when it already was (the one on doesn't sync). */
    force: Boolean = false
): Boolean {
    val language = PlayerSubtitleUtils.normalizeLanguageCode(sync.subtitle.lang)
    if (language.isBlank() || (!force && subtitleChoice.wasCompared(sync.streamUrl, language))) return false
    val others = _uiState.value.addonSubtitles
        .filter { it.url != sync.subtitle.url && PlayerSubtitleUtils.normalizeLanguageCode(it.lang) == language }
        // RCTV (owner): never one of this stream's that couldn't be shown.
        .filterNot { failedSubtitleStream == sync.streamUrl && addonSubtitleKey(it) in failedSubtitleKeys }
        .distinctBy { it.url }
        .take(MAX_SIBLINGS)
    var best: Subtitle? = null
    var bestFound: SubtitleAlignment? = null
    // RCTV (owner, faster sync): the files not downloaded yet, several at a time. RCTV (owner, 24 Dec
    // 2026): the ones that couldn't be had (refused: too many asked) once more, after a pause.
    val toGet = others.filterNot { sync.siblingCues.containsKey(it.url) }
    for (round in 0..1) {
        val pending = if (round == 0) toGet else toGet.filter { sync.siblingCues[it.url] == null }
        if (pending.isEmpty()) break
        if (round == 1) {
            Log.i(TAG, "${pending.size} subtitle files couldn't be had: asked once more")
            delay(SIBLINGS_RETRY_PAUSE_MS)
        }
        for (batch in pending.chunked(SIBLINGS_AT_ONCE)) {
            if (!stillOn(sync.subtitle, sync.streamUrl) || handChanged(sync)) return false
            val got = kotlinx.coroutines.coroutineScope {
                batch.map { other ->
                    async { other.url to withTimeoutOrNull(SIBLING_TIMEOUT_MS) { subtitleCueSpans(other) } }
                }.map { it.await() }
            }
            got.forEach { (url, cues) -> sync.siblingCues[url] = cues }
        }
    }
    for (other in others) {
        if (!stillOn(sync.subtitle, sync.streamUrl) || handChanged(sync)) return false
        val cues = sync.siblingCues[other.url]
        if (cues == null || cues.size < 20) continue
        val found = align(cues, speech) ?: continue
        if (bestFound == null || found.confidence > bestFound.confidence) {
            best = other
            bestFound = found
        }
    }
    // Nothing fits yet (too little heard): compared again with more.
    if (current == null && bestFound == null) return false
    subtitleChoice.markCompared(sync.streamUrl, language)
    if (best == null || bestFound == null) return false
    if (current != null && bestFound.confidence < current.confidence + SWITCH_MARGIN) return false
    if (!stillOn(sync.subtitle, sync.streamUrl) || handChanged(sync)) return false
    Log.i(
        TAG,
        "Another $language subtitle fits this movie better (confidence " +
            "${current?.let { "%.1f".format(it.confidence) } ?: "none"} -> ${"%.1f".format(bestFound.confidence)}): put on"
    )
    subtitleChoice.pick(sync.streamUrl, best, bestFound)
    noteSubtitleStep("sync: another ${best.lang} file fits this video better")
    noteSubtitleGoingOn(best, byApp = true)
    selectAddonSubtitle(best)
    return true
}

/** [found] as the subtitle's timing for the whole movie; false when this subtitle path can't take it. */
private fun PlayerRuntimeController.applyMatch(sync: SubtitleSync, found: SubtitleAlignment): Boolean {
    if (!stillOn(sync.subtitle, sync.streamUrl) || handChanged(sync)) return false
    if (found.scale != 1.0 && !canStretchSubtitles() && !moveSubtitleToSidecar(sync.subtitle)) {
        Log.i(TAG, "The subtitle is for another frame rate (x${found.scale}): this subtitle path can't stretch it")
        reportSubtitleSync("frame_rate", "x${found.scale}, this subtitle can't be stretched")
        return false
    }
    setSubtitleTimeScale(found.scale)
    sync.scale = found.scale
    sync.offsets.reset(found.offsetMs)
    setSyncDelay(sync, found.offsetMs)
    // RCTV (owner, Skip Intro): where someone talks in this file, so a skip never jumps over it.
    syncedSubtitleLines = SyncedSubtitleLines(sync.streamUrl, sync.subtitle, sync.cues, sync.scale)
    return true
}

/**
 * RCTV (owner, Skip Intro): an external subtitle synced to a stream's audio: its spoken lines (as
 * its file times them) and stretch; with the subtitle delay on, where they are in the episode.
 */
internal class SyncedSubtitleLines(
    val streamUrl: String,
    val subtitle: Subtitle,
    val cues: List<CueSpan>,
    val scale: Double
)

private fun PlayerRuntimeController.showSyncedNotice(sync: SubtitleSync) {
    showPlayerNotice(
        if (abs(sync.appliedDelayMs) < 100 && sync.scale == 1.0) {
            context.getString(R.string.subtitle_auto_sync_already)
        } else {
            context.getString(R.string.subtitle_auto_sync_done, formatAutoSyncDelay(sync.appliedDelayMs))
        },
        NOTICE_MS
    )
}

/** A shift as the delay control's value (10 ms steps, within its range). */
private fun delayFor(offsetMs: Long): Int =
    ((offsetMs / 10.0).roundToLong() * 10).toInt().coerceIn(SUBTITLE_DELAY_MIN_MS, SUBTITLE_DELAY_MAX_MS)

private fun PlayerRuntimeController.setSyncDelay(sync: SubtitleSync, offsetMs: Long) {
    val delayMs = delayFor(offsetMs)
    sync.appliedDelayMs = delayMs
    if (_uiState.value.subtitleDelayMs != delayMs) applyAutoAlignedDelay(delayMs)
}

/** The delay isn't the one the sync set: someone set it by hand. */
private fun PlayerRuntimeController.handChanged(sync: SubtitleSync): Boolean =
    _uiState.value.subtitleDelayMs != sync.appliedDelayMs

private fun PlayerRuntimeController.stillOn(subtitle: Subtitle, streamUrl: String): Boolean =
    _uiState.value.selectedAddonSubtitle == subtitle && currentStreamUrl == streamUrl

/** The movie's length, once it plays (null: it didn't start in time). */
private suspend fun PlayerRuntimeController.awaitPlaying(): Long? {
    val deadline = SystemClock.elapsedRealtime() + DURATION_WAIT_MS
    while (SystemClock.elapsedRealtime() < deadline) {
        val duration = maxOf(lastKnownDuration, _playbackTimeline.value.duration)
        if (duration > 0 && hasRenderedFirstFrame) return duration
        delay(500)
    }
    return null
}

private fun windowsOf(durationMs: Long, fractions: List<Double>): List<LongRange> =
    fractions.map { fraction ->
        val start = (durationMs * fraction).toLong()
        start..(start + WINDOW_MS)
    }.filter { it.last < durationMs }

/** The speech in [windows] of the stream (decoded in the background); null when its audio can't be read. */
/** The file's sound in [windows]; null when it can't be read here (see SpeechReadGuard). */
private suspend fun PlayerRuntimeController.hear(url: String, headers: Map<String, String>, windows: List<LongRange>): List<SpeechWindow>? =
    // RCTV: on Android 9 and older (the Mi Box), in a process of its own: a crash there never closes the app.
    if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.P) {
        com.nuvio.tv.core.subsync.SpeechAnalysisClient.analyze(
            context, url, headers, windows, timeoutMs = 30_000L + windows.size * 20_000L
        )
    } else withContext(Dispatchers.IO) {
        com.nuvio.tv.core.subsync.SpeechReadGuard.reading(context) {
            SpeechActivityAnalyzer.analyze(url, headers, windows) { !isActive }
        }
    }

private suspend fun align(cues: List<CueSpan>, speech: List<SpeechWindow>): SubtitleAlignment? =
    withContext(Dispatchers.Default) { SubtitleAligner.align(cues, speech) }

/** The subtitle's lines (their times as its file has them); null when it can't be downloaded. */
private suspend fun PlayerRuntimeController.subtitleCueSpans(subtitle: Subtitle): List<CueSpan>? {
    val body = try {
        downloadSubtitleBody(subtitle.url, subtitle.lang, subtitle.headers)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't download the subtitle: ${e.message}")
        return null
    }
    return withContext(Dispatchers.Default) { subtitleCueSpansOf(body, subtitle.url) }
}

/** Stretching a subtitle works on the app's own subtitle drawing and on mpv. */
private fun PlayerRuntimeController.canStretchSubtitles(): Boolean =
    isUsingMpvEngine() || isSidecarAddonSubtitleActive()

/**
 * The subtitle drawn by the app itself (which can stretch it) instead of by ExoPlayer, without
 * reloading the movie; false when the app can't draw this one (ASS kept on libass).
 */
private fun PlayerRuntimeController.moveSubtitleToSidecar(subtitle: Subtitle): Boolean {
    if (isUsingMpvEngine() || !canAttachAddonSubtitleViaSidecar(subtitle)) return false
    _exoPlayer?.let { player ->
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }
    pendingAddonSubtitleLanguage = null
    pendingAddonSubtitleTrackId = null
    return startSidecarAddonSubtitle(subtitle)
}

/** A subtitle's lines at [scale] times their file's times (1: as they are). */
internal fun PlayerRuntimeController.setSubtitleTimeScale(scale: Double) {
    if (subtitleTimeScale == scale) return
    subtitleTimeScale = scale
    if (isUsingMpvEngine()) mpvView?.setSubtitleSpeed(scale)
    if (isSidecarAddonSubtitleActive()) {
        lastSidecarCueSignature = null
        renderSidecarCuesAtCurrentPosition()
    }
}

/**
 * RCTV (owner, 24 Dec 2026: "el ajuste... vuelve a cero al cambiar de subtítulos; el que tú pongas a
 * mano se respeta"): the delay the app set for the subtitle that was on (the sync's, or one saved
 * before) doesn't go with another one; that one's own sync finds its own. One the person set in this
 * playback stays. Only on the video the delay belongs to ([owner]); another video starting gets its
 * own where it's prepared (preparePlaybackBeforeStart).
 */
private fun PlayerRuntimeController.clearAppSubtitleDelay(owner: String) {
    if (!subtitleDelayByApp || owner != subtitleDelayOwner) return
    subtitleDelayByApp = false
    if (_uiState.value.subtitleDelayMs == 0) return
    Log.i(TAG, "Another subtitle on: the delay the app set for the one before is taken off")
    noteSubtitleStep("sync: the shift for the subtitle before taken off")
    subtitleDelayUs.set(0L)
    if (isUsingMpvEngine()) mpvView?.setSubtitleDelayMs(0)
    _uiState.update { it.copy(subtitleDelayMs = 0) }
    refreshActiveSubtitleTrackAfterTimingChange()
    // Not this release's correction any more (only the delay: the subtitle choice is saved as it was).
    subtitleCorrectionKey()?.let { key -> scope.launch { trackPreferenceDataStore.saveSubtitleDelayMs(key, null) } }
}

/** The found delay, set like the delay control sets it (without showing the control). */
private fun PlayerRuntimeController.applyAutoAlignedDelay(delayMs: Int) {
    // RCTV (owner, 24 Dec 2026): the app's: it doesn't go with another subtitle.
    subtitleDelayByApp = true
    subtitleDelayUs.set(delayMs.toLong() * 1000L)
    if (isUsingMpvEngine()) mpvView?.setSubtitleDelayMs(delayMs)
    _uiState.update { it.copy(subtitleDelayMs = delayMs) }
    refreshActiveSubtitleTrackAfterTimingChange()
    persistTrackPreference()
}
