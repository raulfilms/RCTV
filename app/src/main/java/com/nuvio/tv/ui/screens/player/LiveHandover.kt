package com.nuvio.tv.ui.screens.player

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * RCTV (owner: "Cambio sin pausa"): a live channel that stops getting video while the picture still
 * has some saved doesn't wait for it to stop. A fresh connection to the channel opens behind it and
 * fills in memory ([LivePrefetch]); when the saved video runs out, the player starts again on what
 * that connection brought: a small jump ahead, no stop and no loading screen. The stalled
 * connection is closed before the fresh one opens: never two at once (the owner's rule).
 *
 * Only for a channel's own stream (not HLS), only with the switch on ([LiveSeamlessSwitch]): with
 * it off nothing here is used and the channels play as before. Never the address in the logs: it
 * carries the IPTV login.
 */
@UnstableApi
internal object LiveHandover {
    private const val TAG = "LiveHandover"
    private val generations = AtomicInteger(0)

    // All of these under `this`.
    private var currentGeneration = -1
    private var currentUrl: String? = null
    private var currentClose: (() -> Unit)? = null
    private var blockedGeneration = -1
    private var prefetch: LivePrefetch? = null
    private var handedTo: String? = null

    /** The watchdog's notes on this channel (they outlive a player that's rebuilt). */
    val watch = LiveHandoverWatch()

    /** A channel's stream was built for [url] with the switch on: its number. */
    fun newSource(url: String): Int = synchronized(this) {
        val generation = generations.incrementAndGet()
        currentGeneration = generation
        currentUrl = url
        currentClose = null
        generation
    }

    /** [generation]'s connection opened (or took the fresh one): [close] closes it. */
    fun opened(generation: Int, close: () -> Unit) = synchronized(this) {
        if (generation == currentGeneration) currentClose = close
    }

    /** A stalled connection closed on purpose: it doesn't open again (the fresh one takes over). */
    fun isBlocked(generation: Int): Boolean = synchronized(this) { generation == blockedGeneration }

    /** The stream playing [url] was built by the switch (it can be handed over). */
    fun isBuiltFor(url: String): Boolean = synchronized(this) { currentGeneration > 0 && currentUrl == url }

    fun prefetchNow(): LivePrefetch? = synchronized(this) { prefetch }

    /**
     * Starts the fresh connection; [closeFirst]: the stalled one is closed before (one connection
     * on the account).
     */
    fun start(fresh: LivePrefetch, closeFirst: Boolean) {
        val earlier: LivePrefetch?
        val close: (() -> Unit)?
        synchronized(this) {
            earlier = prefetch
            prefetch = fresh
            handedTo = null
            close = if (closeFirst) {
                blockedGeneration = currentGeneration
                currentClose
            } else {
                null
            }
        }
        earlier?.cancel()
        close?.let { runCatching { it() } }
        fresh.start()
    }

    /** The next stream built for [url] takes what the fresh connection brought. */
    fun handTo(url: String) = synchronized(this) {
        if (prefetch?.url == url) handedTo = url
    }

    /** Handed over and not taken yet (the new player didn't start through the switch). */
    fun handedButNotTaken(): Boolean = synchronized(this) { handedTo != null }

    /** The stream [generation] for [url] opening at [position]: the fresh connection, once. */
    fun adopt(generation: Int, url: String, position: Long): LivePrefetch? = synchronized(this) {
        val fresh = prefetch ?: return null
        if (handedTo != url || fresh.url != url || position != 0L) return null
        prefetch = null
        handedTo = null
        blockedGeneration = -1
        if (generation == currentGeneration) currentClose = fresh::cancel
        fresh
    }

    /** Gives the handover up: the fresh connection closes and the stalled one may open again. */
    fun abandon() {
        val fresh: LivePrefetch?
        synchronized(this) {
            fresh = prefetch
            prefetch = null
            handedTo = null
            blockedGeneration = -1
        }
        fresh?.cancel()
    }

    /** The channel player closed or another channel was picked: nothing kept. */
    fun reset() {
        abandon()
        synchronized(this) {
            currentGeneration = -1
            currentUrl = null
            currentClose = null
        }
        watch.reset(null)
    }

    internal fun log(message: String) {
        Log.i(TAG, message)
    }
}

/** RCTV: what the watchdog keeps of a channel's handovers (how its video normally arrives, the one on now). */
internal class LiveHandoverWatch {
    /** The channel these notes are about. */
    var channelKey: String? = null
    var lastMarkerMs = -1L
    var lastGrowthAtMs = 0L
    /** The usual waits between new video (an HLS-like server sends it every few seconds). */
    val normalGapsMs = ArrayDeque<Long>()
    var startedAtMs = 0L
    var target: String? = null
    var targetHeaders: Map<String, String>? = null
    var reason = ""
    var aheadAtStartMs = 0L
    var markerAtStartMs = 0L
    var closedFirst = false
    var toOtherVersion = false
    /** When the player moved to the fresh connection, until its first picture. */
    var swappedAtMs = 0L
    /** What the last handover was like, for its note once the picture is back. */
    var lastDetails: Map<String, String> = emptyMap()
    /** When this channel's recent handovers started (several soon: the channel's other version). */
    val recentStartsMs = ArrayDeque<Long>()

    fun reset(key: String?) {
        channelKey = key
        lastMarkerMs = -1L
        lastGrowthAtMs = 0L
        normalGapsMs.clear()
        clearHandover()
        swappedAtMs = 0L
        lastDetails = emptyMap()
        recentStartsMs.clear()
    }

    /** A new player for the channel: its video is counted from its own start. */
    fun playerRebuilt() {
        lastMarkerMs = -1L
        lastGrowthAtMs = 0L
    }

    fun clearHandover() {
        startedAtMs = 0L
        target = null
        targetHeaders = null
        reason = ""
        aheadAtStartMs = 0L
        markerAtStartMs = 0L
        closedFirst = false
        toOtherVersion = false
    }

    /** The handover on now, for its note (never an address). */
    @UnstableApi
    fun details(aheadNowMs: Long, fresh: LivePrefetch): Map<String, String> = mapOf(
        "reason" to reason,
        "saved_at_start_ms" to aheadAtStartMs.toString(),
        "saved_left_ms" to aheadNowMs.toString(),
        "fresh_kb" to (fresh.pipe.buffered / 1024).toString(),
        "fresh_first_byte_ms" to (if (fresh.firstByteAtMs > 0L) fresh.firstByteAtMs - fresh.startedAtMs else -1L).toString(),
        "closed_first" to closedFirst.toString(),
        "other_version" to toOtherVersion.toString(),
        "usual_pause_ms" to (normalGapsMs.maxOrNull() ?: 0L).toString()
    )

    /** Video arrived again: the wait since the last time is a usual one (while playing well). */
    fun noteGrowth(markerMs: Long, nowMs: Long, countGap: Boolean) {
        if (countGap && lastMarkerMs >= 0 && lastGrowthAtMs > 0L) {
            normalGapsMs.addLast(nowMs - lastGrowthAtMs)
            while (normalGapsMs.size > MAX_GAPS) normalGapsMs.removeFirst()
        }
        lastMarkerMs = markerMs
        lastGrowthAtMs = nowMs
    }

    /** How long without new video means it's stalling: 3 s, or more for a server that sends it in pieces. */
    fun stallThresholdMs(): Long {
        val usual = normalGapsMs.maxOrNull() ?: 0L
        return (usual * 3 / 2 + 1_000L).coerceIn(MIN_STALL_MS, MAX_STALL_MS)
    }

    companion object {
        private const val MAX_GAPS = 40
        const val MIN_STALL_MS = 3_000L
        const val MAX_STALL_MS = 9_000L
    }
}

/**
 * RCTV: the fresh connection, read on its own thread into memory ([LivePipe]) until the player takes
 * it ([LiveHandoverDataSource]); then it keeps feeding the player through the same pipe.
 */
@UnstableApi
internal class LivePrefetch(
    val url: String,
    private val upstreamFactory: DataSource.Factory,
    /** Closes the connection whatever it's doing (its own OkHttp dispatcher's calls). */
    private val cancelCalls: () -> Unit,
    capBytes: Long
) {
    val pipe = LivePipe(capBytes)
    @Volatile var startedAtMs = 0L
        private set
    @Volatile var firstByteAtMs = 0L
        private set
    @Volatile var bytes = 0L
        private set
    @Volatile var failed = false
        private set
    @Volatile private var cancelled = false
    private var thread: Thread? = null

    /** Enough has come for the player to start on it. */
    val ready: Boolean get() = !failed && bytes >= READY_BYTES

    /** Memory for it is nearly full: the player should take it now. */
    val nearlyFull: Boolean get() = pipe.buffered >= pipe.capBytes * 9 / 10

    fun start() {
        if (thread != null) return
        startedAtMs = SystemClock.elapsedRealtime()
        thread = Thread({ run() }, "rctv-live-handover").apply {
            isDaemon = true
            start()
        }
    }

    private fun run() {
        val source = upstreamFactory.createDataSource()
        try {
            source.open(DataSpec(Uri.parse(url)))
            val chunk = ByteArray(CHUNK_BYTES)
            while (!cancelled) {
                val read = source.read(chunk, 0, chunk.size)
                if (read == C.RESULT_END_OF_INPUT) break
                if (read <= 0) continue
                if (firstByteAtMs == 0L) firstByteAtMs = SystemClock.elapsedRealtime()
                if (!pipe.write(chunk, 0, read)) break
                bytes += read
            }
            pipe.finish(null)
        } catch (error: IOException) {
            if (!cancelled) {
                failed = true
                LiveHandover.log("fresh connection failed: ${error.javaClass.simpleName}")
            }
            pipe.finish(error)
        } catch (error: RuntimeException) {
            failed = true
            pipe.finish(IOException(error.javaClass.simpleName))
        } finally {
            runCatching { source.close() }
        }
    }

    /** Closes the fresh connection and lets go of what it brought. */
    fun cancel() {
        cancelled = true
        pipe.close()
        runCatching { cancelCalls() }
    }

    companion object {
        private const val CHUNK_BYTES = 64 * 1024
        /** About a second of a channel's video. */
        const val READY_BYTES = 256L * 1024
    }
}

/**
 * RCTV: bytes from the fresh connection's thread to the player's, in memory up to [capBytes] (the
 * writer waits when it's full). Ends when the writer finishes (its error, if any, is the reader's).
 */
internal class LivePipe(val capBytes: Long) {
    private val lock = Object()
    private val chunks = ArrayDeque<ByteArray>()
    private var headOffset = 0
    private var size = 0L
    private var finished = false
    private var error: IOException? = null
    private var closed = false

    val buffered: Long get() = synchronized(lock) { size }

    /** False when the pipe was closed (nobody will read it). */
    fun write(source: ByteArray, offset: Int, length: Int): Boolean {
        if (length <= 0) return true
        synchronized(lock) {
            while (!closed && size + length > capBytes && size > 0) {
                lock.wait(WAIT_MS)
            }
            if (closed) return false
            chunks.addLast(source.copyOfRange(offset, offset + length))
            size += length
            lock.notifyAll()
            return true
        }
    }

    fun finish(failure: IOException?) {
        synchronized(lock) {
            finished = true
            error = failure
            lock.notifyAll()
        }
    }

    /** Waits for bytes; [C.RESULT_END_OF_INPUT] at the end, the writer's error if it failed. */
    fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        synchronized(lock) {
            while (size == 0L && !finished && !closed) {
                lock.wait(WAIT_MS)
            }
            if (closed) throw InterruptedIOException("closed")
            if (size == 0L) {
                error?.let { throw it }
                return C.RESULT_END_OF_INPUT
            }
            var copied = 0
            while (copied < length && chunks.isNotEmpty()) {
                val head = chunks.first()
                val take = minOf(length - copied, head.size - headOffset)
                System.arraycopy(head, headOffset, target, offset + copied, take)
                copied += take
                headOffset += take
                if (headOffset == head.size) {
                    chunks.removeFirst()
                    headOffset = 0
                }
            }
            size -= copied
            lock.notifyAll()
            return copied
        }
    }

    fun close() {
        synchronized(lock) {
            closed = true
            chunks.clear()
            size = 0L
            lock.notifyAll()
        }
    }

    private companion object {
        const val WAIT_MS = 250L
    }
}

/**
 * RCTV: a channel's stream with the switch on: it opens [upstream] as always, unless the handover
 * gave it the fresh connection (then it plays what that brought, and its bytes count in the stats);
 * a stalled connection closed on purpose doesn't open again.
 */
@UnstableApi
internal class LiveHandoverDataSource(
    private val generation: Int,
    private val url: String,
    private val upstream: DataSource,
    /** Closes this stream's connection from another thread (its own OkHttp dispatcher's calls). */
    private val cancelCalls: () -> Unit
) : DataSource {
    private val listeners = mutableListOf<TransferListener>()
    private var adopted: LivePrefetch? = null
    private var adoptedSpec: DataSpec? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val fresh = LiveHandover.adopt(generation, url, dataSpec.position)
        if (fresh != null) {
            adopted = fresh
            adoptedSpec = dataSpec
            listeners.forEach { it.onTransferInitializing(this, dataSpec, true) }
            listeners.forEach { it.onTransferStart(this, dataSpec, true) }
            LiveHandover.log("player took the fresh connection (${fresh.pipe.buffered / 1024} KB ready)")
            return C.LENGTH_UNSET.toLong()
        }
        if (LiveHandover.isBlocked(generation)) throw IOException("closed for the handover")
        // Closed from the watchdog by cancelling its call (the socket closes, the read here fails
        // cleanly), never by closing this source from another thread.
        LiveHandover.opened(generation, cancelCalls)
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val fresh = adopted
        if (fresh != null) {
            val read = fresh.pipe.read(buffer, offset, length)
            if (read > 0) {
                val spec = adoptedSpec
                if (spec != null) listeners.forEach { it.onBytesTransferred(this, spec, true, read) }
            }
            return read
        }
        return upstream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = if (adopted != null) Uri.parse(url) else upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        if (adopted != null) emptyMap() else upstream.responseHeaders

    override fun close() {
        val fresh = adopted
        if (fresh != null) {
            adopted = null
            val spec = adoptedSpec
            adoptedSpec = null
            fresh.cancel()
            if (spec != null) listeners.forEach { it.onTransferEnd(this, spec, true) }
            return
        }
        // Also after an open that failed (the media3 rule); harmless when it never opened.
        upstream.close()
    }

    class Factory(
        private val generation: Int,
        private val url: String,
        private val upstreamFactory: DataSource.Factory,
        private val cancelCalls: () -> Unit
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            LiveHandoverDataSource(generation, url, upstreamFactory.createDataSource(), cancelCalls)
    }
}
