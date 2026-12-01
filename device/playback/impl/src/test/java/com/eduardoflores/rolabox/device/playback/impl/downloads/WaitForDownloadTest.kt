package com.eduardoflores.rolabox.device.playback.impl.downloads

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.PlaceholderDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.test.utils.FakeClock
import androidx.media3.test.utils.robolectric.ShadowMediaCodecConfig
import androidx.test.core.app.ApplicationProvider
import com.eduardoflores.rolabox.common.userdata.testing.FakeUserDataRepository
import com.eduardoflores.rolabox.device.library.testing.audio.FixtureContent
import com.eduardoflores.rolabox.device.library.testing.audio.Mp3Stream
import com.eduardoflores.rolabox.device.library.testing.audio.Mp3Tags
import com.eduardoflores.rolabox.device.playback.api.ItemDownload
import com.eduardoflores.rolabox.device.playback.api.PlaybackItemId
import com.eduardoflores.rolabox.device.playback.impl.buildPlayer
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The player waiting for the download of the episode it plays rather than fetching the same bytes (ADR-046), on the
 * networks that matter: slow, stalled, cut off, and a seek ahead of the download. A real [ExoPlayer] or the player's
 * own data source, a real download, and [FakeEpisodeServer] on the loopback, a minute of audio in several pieces.
 */
@RunWith(RobolectricTestRunner::class)
@OptIn(UnstableApi::class)
class WaitForDownloadTest {
    @get:Rule
    val codecs: ShadowMediaCodecConfig = ShadowMediaCodecConfig.withAllDefaultSupportedCodecs()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val bytes = FixtureContent.Mp3(Mp3Tags.None, Mp3Stream(durationMs = LENGTH_MS)).bytes()
    private val server = FakeEpisodeServer(bytes)
    private val scope = CoroutineScope(SupervisorJob() + Main.dispatcher)
    private var latest: Map<PlaybackItemId, ItemDownload> = emptyMap()
    private lateinit var cache: EpisodeCache
    private lateinit var downloads: MediaDownloads
    private lateinit var player: ExoPlayer

    @Before
    fun setUp() {
        TestNetwork.wifi(context)
        cache = EpisodeCache(
            File(folder.root, "episodes"),
            { StandaloneDatabaseProvider(context) },
            DefaultHttpDataSource.Factory(),
        )
        val network = EpisodeNetworkPolicy(ConnectivityPhoneNetwork(context, scope), FakeUserDataRepository(), scope)
        downloads = MediaDownloads(context, cache, scope, Main.dispatcher, Main.io, network) { it.resumeDownloads() }
        scope.launch { downloads.observe().collect { latest = it } }
        player = buildPlayer(context, cache.playerDataSource(context)) {
            setClock(FakeClock(true))
            setStuckBufferingDetectionTimeoutMs(Int.MAX_VALUE)
            setStuckPlayingDetectionTimeoutMs(Int.MAX_VALUE)
            setStuckPlayingNotEndingTimeoutMs(Int.MAX_VALUE)
            setStuckSuppressedDetectionTimeoutMs(Int.MAX_VALUE)
        }
        assertTrue("The fixture spans several pieces", bytes.size > PIECES * PIECE_BYTES)
    }

    @After
    fun tearDown() {
        player.release()
        server.close()
        scope.cancel()
        cache.release()
    }

    @Test
    fun onASlowNetwork_anEpisodePlayedAsItDownloads_isFetchedOnce() {
        server.bytesPerSecond = SLOW_BYTES_PER_SECOND

        Main.run { downloads.download(EPISODE, server.url, bytes.size.toLong()) }
        play()

        Main.until("the episode ends") { player.playbackState == Player.STATE_ENDED }
        assertEquals("Only the download asked: ${server.ranges}", 1, server.ranges.size)
        assertEquals(bytes.size.toLong(), server.served.get())
    }

    @Test
    fun aDownloadThatStallsBriefly_asInATunnel_isWaitedFor_andNothingIsFetchedTwice() {
        server.stallAfter = bytes.size * TWO_FIFTHS / 5
        Main.run { downloads.download(EPISODE, server.url, bytes.size.toLong()) }
        play()
        Main.until("the download stalls") { server.served.get() >= bytes.size * TWO_FIFTHS / 5 }

        // Shorter than the time a download is waited for, and than Media3's HTTP waits for a byte.
        val stalledUntil = System.currentTimeMillis() + BRIEF_STALL_MS
        Main.until("the stall is over") { System.currentTimeMillis() >= stalledUntil }
        server.release()

        Main.until("the episode ends") { player.playbackState == Player.STATE_ENDED }
        assertEquals("Only the download asked: ${server.ranges}", 1, server.ranges.size)
        assertEquals(bytes.size.toLong(), server.served.get())
    }

    @Test
    fun aSeekFarAheadOfASlowDownload_isFetchedAtOnce() {
        server.bytesPerSecond = CRAWL_BYTES_PER_SECOND
        Main.run { downloads.download(EPISODE, server.url, bytes.size.toLong()) }
        Main.until("the download fetches") { server.served.get() > 0 }
        val ahead = bytes.size - TAIL_BYTES
        server.bytesPerSecond = null
        val source = playerSource()

        source.open(DataSpec.Builder().setUri(server.url).setKey(KEY).setPosition(ahead.toLong()).build())
        val read = source.readToEnd()

        assertTrue("Ranges: ${server.ranges}", server.ranges.any { it?.startsWith("bytes=$ahead-") == true })
        assertTrue(read.contentEquals(bytes.copyOfRange(ahead, bytes.size)))
        source.close()
    }

    @Test
    fun aDownloadCutOffBySixtyPercent_playsTheSixtyPercent_andThenWaitsForTheNetwork() {
        val cut = bytes.size * SIXTY_PERCENT / 100
        server.stallAfter = cut
        Main.run { downloads.download(EPISODE, server.url, bytes.size.toLong()) }
        Main.until("sixty percent is fetched") { server.served.get() >= cut }
        // A dead zone: the connection goes, and every request after it fails.
        server.offline = true
        server.dropConnections()
        Main.until("what came is in the cache") { cache.cachedBytes() == cut.toLong() }
        val source = playerSource()

        source.open(DataSpec.Builder().setUri(server.url).setKey(KEY).build())
        val read = ByteArray(bytes.size)
        var at = 0
        val failed = runCatching {
            while (true) {
                val count = source.read(read, at, read.size - at)
                if (count == C.RESULT_END_OF_INPUT) break
                at += count
            }
        }.exceptionOrNull()

        assertEquals(cut, at)
        assertTrue(read.copyOf(at).contentEquals(bytes.copyOf(at)))
        assertTrue("Failed with $failed", failed is IOException)
        source.close()
    }

    @Test
    fun anEpisodeInManyPieces_isRemovedWhole_byItsCacheKey() {
        Main.run { downloads.download(EPISODE, server.url, bytes.size.toLong()) }
        Main.until("the download is done") { latest[ITEM] == ItemDownload.Done }
        assertTrue(cache.cache.getCachedSpans(KEY).size > PIECES)

        Main.run { downloads.manager.removeDownload(KEY) }

        Main.until("no piece is left") { pieces().isEmpty() && cache.cache.getCachedSpans(KEY).isEmpty() }
    }

    @Test
    fun everyPiece_theLastToo_isWaitedForUntilItIsInTheCache() {
        val waitedFor = mutableListOf<Boolean>()
        // Told as each piece is committed, which for the last one is after the download's HTTP is closed.
        cache.cache.addListener(
            KEY,
            object : Cache.Listener {
                override fun onSpanAdded(cache: Cache, span: CacheSpan) {
                    waitedFor += this@WaitForDownloadTest.cache.progress.willReach(KEY, span.position)
                }

                override fun onSpanRemoved(cache: Cache, span: CacheSpan) = Unit

                override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) = Unit
            },
        )

        downloadWhole()

        assertTrue("Pieces: $waitedFor", waitedFor.size > PIECES)
        assertTrue("Waited for: $waitedFor", waitedFor.all { it })
        assertFalse("The download is over", cache.progress.willReach(KEY, bytes.size - 1L))
    }

    @Test
    fun aDownloadThatEndsRightAfterThePlayerLooksAtTheCache_isReadFromTheCache() {
        var ended = false
        val endsAfterTheLook = object : Cache by cache.cache {
            override fun getCachedLength(key: String, position: Long, length: Long): Long {
                val found = cache.cache.getCachedLength(key, position, length)
                if (!ended) {
                    ended = true
                    downloadWhole()
                }
                return found
            }
        }
        // Its network fails when it is opened.
        val source = WaitForDownloadDataSource(endsAfterTheLook, cache.progress, PlaceholderDataSource.INSTANCE)

        source.open(DataSpec.Builder().setUri(server.url).setKey(KEY).build())

        assertTrue(source.readToEnd().contentEquals(bytes))
        assertEquals("Only the download asked: ${server.ranges}", 1, server.ranges.size)
        source.close()
    }

    /** Downloads the episode on this thread, through what the downloads write the cache through. */
    private fun downloadWhole() {
        val download = cache.downloadDataSource().createDataSource()
        download.open(
            DataSpec.Builder()
                .setUri(server.url)
                .setKey(KEY)
                .setFlags(DataSpec.FLAG_ALLOW_CACHE_FRAGMENTATION)
                .build(),
        )
        download.readToEnd()
        download.close()
    }

    private fun play() {
        player.setMediaItem(MediaItem.Builder().setUri(server.url).setCustomCacheKey(KEY).build())
        player.prepare()
        player.play()
    }

    private fun playerSource(): DataSource = cache.playerDataSource(context).createDataSource()

    private fun DataSource.readToEnd(): ByteArray {
        // One byte more than the episode, since a read of no bytes never finds the end.
        val read = ByteArray(bytes.size + 1)
        var at = 0
        while (true) {
            val count = read(read, at, read.size - at)
            if (count == C.RESULT_END_OF_INPUT) return read.copyOf(at)
            at += count
        }
    }

    private fun EpisodeCache.cachedBytes(): Long = cache.getCachedBytes(KEY, 0, bytes.size.toLong())

    private fun pieces(): List<File> = folder.root.walk().filter { it.name.endsWith(".exo") }.toList()

    private companion object {
        val EPISODE = EpisodeId(4)
        val ITEM = PlaybackItemId.Episode(EPISODE)
        val KEY = episodeCacheKey(EPISODE)

        // About 1 MB at the fixture's 128 kbps: four pieces.
        const val LENGTH_MS = 64_000
        const val PIECES = 3

        // The whole episode in about 4 s, slower than the player reads.
        const val SLOW_BYTES_PER_SECOND = 256 * 1024

        // Far too slow to wait for: the tail of the episode would take minutes.
        const val CRAWL_BYTES_PER_SECOND = 4 * 1024
        const val TAIL_BYTES = 50_000

        const val SIXTY_PERCENT = 60
        const val TWO_FIFTHS = 2
        const val BRIEF_STALL_MS = 3_000L
    }
}
