package com.eduardoflores.rolabox.device.playback.impl.downloads

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSink
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.TimeSource

/**
 * Where each episode's download is, by its cache key, as the download's HTTP reads it: the bytes it fetched, written
 * to the cache or not yet. The player asks it whether to wait for the download rather than fetch the bytes itself
 * (ADR-046, rule 2). [DownloadProgress.Recording] wraps the download's HTTP to keep it, and
 * [DownloadProgress.Writing] what writes its bytes to the cache, since the last piece is in the cache only once that
 * is closed, after the HTTP. The download is expected from when it is added, since the player opens its first request
 * before the download does.
 *
 * Any thread: the download's threads write it, and the player's loading thread reads it.
 */
// A monotonic clock of the JVM's own, not SystemClock, which Robolectric moves with the player's fake clock.
internal class DownloadProgress(private val now: () -> Long = monotonicMs(), private val stallMs: Long = STALL_MS) {
    private class Run(val start: Long, val startedAt: Long, val connected: Boolean) {
        @Volatile
        var position: Long = start

        @Volatile
        var movedAt: Long = startedAt

        /** Whether its bytes are being written to the cache, so it ends when they all are, not when its HTTP does. */
        @Volatile
        var writing: Boolean = false
    }

    private val runs = ConcurrentHashMap<String, Run>()

    /**
     * A download of [key] was just added or resumed, and will fetch from [from]. A connection under way is kept: it
     * knows better.
     */
    fun expect(key: String, from: Long) {
        val at = now()
        runs.compute(key) { _, run -> run?.takeIf { it.connected } ?: Run(from, at, connected = false) }
    }

    /**
     * Whether the download will soon have [position] of [key] in the cache, so the player waits for it: it is under
     * way and fetched a byte, or opened, within [stallMs] ([STALL_MS] but in tests), [position] isn't behind where it
     * started, and at the rate it goes it gets there within [REACH_MS]. A download that is stalled, gone or far
     * behind isn't waited for.
     */
    fun willReach(key: String, position: Long): Boolean {
        val run = runs[key] ?: return false
        val at = now()
        val ahead = position - run.position
        val fetched = run.position - run.start
        val elapsed = at - run.startedAt
        return when {
            at - run.movedAt > stallMs || position < run.start -> false
            ahead <= 0 -> true
            fetched <= 0 || elapsed <= 0 -> false
            else -> ahead * elapsed / fetched <= REACH_MS
        }
    }

    private fun opened(key: String, position: Long) {
        runs[key] = Run(position, now(), connected = true)
    }

    private fun read(key: String, count: Int) {
        runs[key]?.let {
            it.position += count
            it.movedAt = now()
        }
    }

    private fun writing(key: String) {
        runs[key]?.writing = true
    }

    /** The HTTP is closed. While what it fetched is still being written to the cache, [written] ends it instead. */
    private fun closed(key: String) {
        runs.computeIfPresent(key) { _, run -> run.takeIf { it.writing } }
    }

    private fun written(key: String) {
        runs.remove(key)
    }

    /** The download's HTTP, which tells [DownloadProgress] where each download is. */
    @OptIn(UnstableApi::class)
    class Recording(private val progress: DownloadProgress, private val upstream: DataSource) : DataSource {
        private var key: String? = null

        override fun addTransferListener(transferListener: TransferListener) =
            upstream.addTransferListener(transferListener)

        override fun open(dataSpec: DataSpec): Long {
            key = dataSpec.key?.also { progress.opened(it, dataSpec.position) }
            return upstream.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            upstream.read(buffer, offset, length).also { count -> if (count > 0) key?.let { progress.read(it, count) } }

        override fun getUri(): Uri? = upstream.uri

        override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

        override fun close() {
            key?.let(progress::closed)
            key = null
            upstream.close()
        }

        class Factory(private val progress: DownloadProgress, private val upstream: DataSource.Factory) :
            DataSource.Factory {
            override fun createDataSource(): DataSource = Recording(progress, upstream.createDataSource())
        }
    }

    /**
     * What writes the download's bytes to the cache, which tells [DownloadProgress] when they are all in it. Media3
     * closes it after the HTTP, and only then is the last piece in the cache. It is never opened when the HTTP fails
     * to open, so then [Recording] alone ends the download.
     */
    @OptIn(UnstableApi::class)
    class Writing(private val progress: DownloadProgress, private val sink: DataSink) : DataSink {
        private var key: String? = null

        override fun open(dataSpec: DataSpec) {
            key = dataSpec.key?.also(progress::writing)
            sink.open(dataSpec)
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) = sink.write(buffer, offset, length)

        override fun close() {
            try {
                sink.close()
            } finally {
                key?.let(progress::written)
                key = null
            }
        }

        class Factory(private val progress: DownloadProgress, private val sink: DataSink.Factory) : DataSink.Factory {
            override fun createDataSink(): DataSink = Writing(progress, sink.createDataSink())
        }
    }

    companion object {
        /**
         * How long a download may fetch nothing and still be waited for: Media3's own HTTP gives up on a read after as
         * long (`DefaultHttpDataSource.DEFAULT_READ_TIMEOUT_MILLIS`).
         */
        const val STALL_MS = 8_000L

        /** How far ahead of the download, in its time at its rate, the player waits for it rather than fetching. */
        const val REACH_MS = 5_000L
    }
}

/** Milliseconds since it was made, on a clock that only goes forward. */
private fun monotonicMs(): () -> Long {
    val origin = TimeSource.Monotonic.markNow()
    return { origin.elapsedNow().inWholeMilliseconds }
}
