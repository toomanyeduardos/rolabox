package com.eduardoflores.rolabox.device.playback.impl.downloads

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.PlaceholderDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import java.io.InterruptedIOException
import kotlin.math.min

/**
 * What the player's [CacheDataSource] reads what isn't in the cache from (ADR-046). While the episode's download will
 * soon have the bytes ([DownloadProgress.willReach]), it waits for them and reads them from the cache, so no byte is
 * fetched twice. When the download is stalled, gone or far behind, as after a seek ahead of it, it fetches from
 * [network], without writing: only the download writes.
 *
 * It reads on as one stream, from the cache and the network in turn, and ends only where the episode does, since the
 * [CacheDataSource] takes an end as the end of the file. That one switches to the cache itself once it holds the
 * bytes it reads next.
 */
@OptIn(UnstableApi::class)
internal class WaitForDownloadDataSource(
    private val cache: Cache,
    private val progress: DownloadProgress,
    private val network: DataSource,
    private val pollMs: Long = POLL_MS,
) : DataSource {
    // Reads only what is cached, since each read is bounded to it, so its upstream is never opened.
    private val cached: DataSource = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(PlaceholderDataSource.FACTORY)
        .setCacheWriteDataSinkFactory(null)
        .createDataSource()

    private var spec: DataSpec? = null
    private var position = 0L
    private var remaining = C.LENGTH_UNSET.toLong()
    private var current: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) = network.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        position = dataSpec.position
        remaining = dataSpec.length
        val opened = openNext()
        return when {
            current === network || dataSpec.length != C.LENGTH_UNSET.toLong() -> opened ?: dataSpec.length
            else -> contentLength().let { if (it == C.LENGTH_UNSET.toLong()) it else it - position }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        var count: Int? = null
        while (count == null) count = if (remaining == 0L) C.RESULT_END_OF_INPUT else readOnce(buffer, offset, length)
        return count
    }

    /** One read at [position], or `null` when the cached bytes ended there and the next source is due. */
    private fun readOnce(buffer: ByteArray, offset: Int, length: Int): Int? {
        val source = current ?: openNext()?.let { current } ?: return C.RESULT_END_OF_INPUT
        val wanted = if (remaining == C.LENGTH_UNSET.toLong()) length else min(length.toLong(), remaining).toInt()
        val count = source.read(buffer, offset, wanted)
        return when {
            count != C.RESULT_END_OF_INPUT -> {
                position += count
                if (remaining != C.LENGTH_UNSET.toLong()) remaining -= count
                count
            }

            // The network's end is the episode's. The cache's is only where the cached bytes end.
            source === network -> C.RESULT_END_OF_INPUT

            else -> {
                closeCurrent()
                null
            }
        }
    }

    override fun getUri(): Uri? = if (current === network) network.uri else spec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        if (current === network) network.responseHeaders else emptyMap()

    override fun close() {
        spec = null
        closeCurrent()
    }

    /**
     * Opens what the bytes at [position] come from, waiting while the download is about to have them, and gives its
     * length: the cache's when they are cached, else the network's. `null` at the end of the episode.
     */
    private fun openNext(): Long? {
        val spec = checkNotNull(spec)
        val key = checkNotNull(spec.key) { "The player's cache always gives a key" }
        val total = contentLength()
        if (total != C.LENGTH_UNSET.toLong() && position >= total) return null
        while (cache.getCachedLength(key, position, remaining) <= 0 && progress.willReach(key, position)) pause()
        // Looked at again, since the download may have written the bytes, and ended, after the last look.
        val cachedLength = cache.getCachedLength(key, position, remaining)
        val source = if (cachedLength > 0) cached else network
        current = source
        val length = if (source === cached) cachedLength else remaining
        return source.open(spec.buildUpon().setPosition(position).setLength(length).build())
    }

    private fun contentLength(): Long =
        ContentMetadata.getContentLength(cache.getContentMetadata(checkNotNull(checkNotNull(spec).key)))

    // The player cancels a load by interrupting its thread.
    private fun pause() {
        try {
            Thread.sleep(pollMs)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException()
        }
    }

    private fun closeCurrent() {
        val source = current ?: return
        current = null
        source.close()
    }

    class Factory(
        private val cache: Cache,
        private val progress: DownloadProgress,
        private val network: DataSource.Factory,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            WaitForDownloadDataSource(cache, progress, network.createDataSource())
    }

    private companion object {
        /** How often a wait looks at the cache again: a part of the download's piece comes in about as often. */
        const val POLL_MS = 20L
    }
}
