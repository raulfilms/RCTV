package com.nuvio.tv.core.bugreport

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RCTV (owner): the bug report system. A button anywhere calls [open]; the list of problems shows
 * (the app hosts it over any screen, the player included); the person picks one and [send] does
 * the rest: the app gathers everything itself ([BugReportCollector]), keeps it on the TV
 * ([BugReportStore]) and hands it to each service connected ([BugReportSink]: Sentry, and Firebase
 * when the build is connected to it). What couldn't go yet goes later ([retryPending]: at the app's start,
 * and with every new report).
 */
@Singleton
class BugReports @Inject constructor(
    @ApplicationContext private val context: Context,
    private val collector: BugReportCollector,
    private val store: BugReportStore,
    sentry: SentryBugReportSink,
    firebase: FirebaseBugReportSink,
    /** Starts with the reports (it follows the favorites and the history from then on). */
    @Suppress("unused") private val libraryProbe: BugReportLibraryProbe
) {
    /** Where reports go: Sentry, and Firebase when this build is connected to it. */
    private val sinks: List<BugReportSink> = listOfNotNull(sentry, firebase.takeIf { it.isConnected })

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sending = Mutex()

    init {
        current = this
    }

    private val _open = MutableStateFlow(false)
    /** The list of problems is on screen. */
    val isOpen: StateFlow<Boolean> = _open.asStateFlow()

    /** Shows the list of problems (from the bug button, wherever it is). */
    fun open() {
        BugReportLog.event("report", "bug report list opened")
        _open.value = true
    }

    fun close() {
        _open.value = false
    }

    /** How a report went: [sent] when a service took it now, else kept on the TV to send later. */
    data class Result(val reportId: String, val sent: Boolean)

    /**
     * The person picked [category]: the report is gathered, kept and sent on the app's own time,
     * so closing the list (or the screen) never stops it; the list waits for its [Result].
     */
    fun submit(category: BugReportCategory): Deferred<Result> = scope.async { send(category) }

    /**
     * RCTV (owner, 23 Dec 2026: Young Sheldon's subtitles out of step, "esto no puede fallar"): a
     * report the app sends by itself when it sees a problem the person may never report ([reason]: what
     * it saw). The same report as the person's, marked automatic; [AUTO_PER_DAY] a day on a TV at most.
     * False when today's are used up.
     */
    fun submitAutomatic(category: BugReportCategory, reason: String): Boolean {
        if (!takeAutomaticToday()) return false
        scope.launch { runCatching { send(category, reason.take(300)) } }
        return true
    }

    private fun takeAutomaticToday(): Boolean = synchronized(this) {
        val prefs = context.getSharedPreferences(AUTO_PREFS, Context.MODE_PRIVATE)
        val today = (System.currentTimeMillis() / DAY_MS).toInt()
        val count = if (prefs.getInt(AUTO_DAY, -1) == today) prefs.getInt(AUTO_COUNT, 0) else 0
        if (count >= AUTO_PER_DAY) return false
        prefs.edit().putInt(AUTO_DAY, today).putInt(AUTO_COUNT, count + 1).apply()
        true
    }

    private suspend fun send(category: BugReportCategory, automaticReason: String? = null): Result {
        val reportId = store.newReportId()
        BugReportLog.event("report", "bug report $reportId: ${category.key}" + (automaticReason?.let { " (sent by itself: $it)" } ?: ""))
        val report = try {
            collector.collect(category, reportId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Whatever failed to read, the report still goes with what it is.
            JSONObject()
                .put("schema", 1)
                .put("report_id", reportId)
                .put("created_at_ms", System.currentTimeMillis())
                .put("category", JSONObject().put("key", category.key).put("label", category.label))
                .put("collect_error", e.javaClass.simpleName)
        }
        if (automaticReason != null) report.put("automatic", JSONObject().put("reason", automaticReason))
        withContext(Dispatchers.IO) { store.save(report) }
        val sent = withTimeoutOrNull(SEND_WAIT_MS) { sending.withLock { deliver(report) } } ?: false
        // The others waiting go along.
        scope.launch { retryPending() }
        return Result(reportId, sent)
    }

    /** Sends what's waiting on the TV to every service ready that hasn't taken it yet. */
    suspend fun retryPending() {
        sending.withLock {
            withContext(Dispatchers.IO) { store.pending() }.forEach { report -> deliver(report) }
        }
    }

    /** At the app's start: what's waiting goes a moment later (never in the way of the opening). */
    fun retryPendingSoon() {
        scope.launch {
            delay(START_DELAY_MS)
            runCatching { retryPending() }
        }
    }

    /** True when at least one service took it (now or before). */
    private suspend fun deliver(report: JSONObject): Boolean {
        val reportId = report.optString("report_id").ifBlank { return false }
        val names = sinks.map { it.name }
        val already = store.deliveredTo(report)
        var anyTook = already.isNotEmpty()
        for (sink in sinks) {
            if (sink.name in already || !sink.isReady()) continue
            val took = try {
                sink.send(report)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (took) {
                anyTook = true
                withContext(Dispatchers.IO) { store.markDelivered(reportId, sink.name, names) }
            }
        }
        return anyTook
    }

    companion object {
        /** The reports' system, once the app has made it (for the reports the app sends by itself). */
        @Volatile
        var current: BugReports? = null
            private set

        /** The person waits at most this long on "Sending…" (it goes on behind). */
        private const val SEND_WAIT_MS = 15_000L
        private const val START_DELAY_MS = 60_000L
        private const val AUTO_PER_DAY = 5
        private const val AUTO_PREFS = "rctv_auto_reports"
        private const val AUTO_DAY = "day"
        private const val AUTO_COUNT = "count"
        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
