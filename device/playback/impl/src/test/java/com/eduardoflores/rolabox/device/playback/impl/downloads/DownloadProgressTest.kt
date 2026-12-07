package com.eduardoflores.rolabox.device.playback.impl.downloads

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.PlaceholderDataSource
import androidx.media3.test.utils.FakeDataSource
import com.eduardoflores.rolabox.device.playback.impl.downloads.DownloadProgress.Companion.REACH_MS
import com.eduardoflores.rolabox.device.playback.impl.downloads.DownloadProgress.Companion.STALL_MS
import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When the player waits for an episode's download, and when it fetches the bytes itself (ADR-006, rule 45). */
@RunWith(RobolectricTestRunner::class)
@OptIn(UnstableApi::class)
class DownloadProgressTest {
    private var now = 0L
    private val progress = DownloadProgress(now = { now })

    @Test
    fun withNoDownload_nothingIsWaitedFor() {
        assertFalse(progress.willReach(KEY, 0))
    }

    @Test
    fun aDownloadJustAdded_isWaitedForAtWhereItStarts_untilItStalls() {
        progress.expect(KEY, from = 1_000)

        assertTrue(progress.willReach(KEY, 1_000))
        assertFalse("Behind where it starts", progress.willReach(KEY, 999))
        assertFalse("Ahead, with no rate yet", progress.willReach(KEY, 2_000))
        now += STALL_MS + 1
        assertFalse(progress.willReach(KEY, 1_000))
    }

    @Test
    fun aDownloadUnderWay_isWaitedForWhereItWillBeWithinItsReach() {
        val download = recording(BYTES)
        download.open(DataSpec.Builder().setUri("http://e/x.mp3").setKey(KEY).build())
        now += 1_000
        download.read(ByteArray(BYTES), 0, BYTES)

        // A 1000 bytes a second, so within the reach is 1000 × REACH_MS / 1000 bytes ahead.
        assertTrue("Fetched, not yet written", progress.willReach(KEY, BYTES.toLong() - 1))
        assertTrue(progress.willReach(KEY, BYTES + REACH_MS))
        assertFalse(progress.willReach(KEY, BYTES + REACH_MS + 1))
        download.close()
        assertFalse("Gone", progress.willReach(KEY, 0))
    }

    @Test
    fun aConnectionUnderWay_isKept_whenTheDownloadIsAddedAgain() {
        val download = recording(BYTES)
        download.open(DataSpec.Builder().setUri("http://e/x.mp3").setKey(KEY).build())
        now += 1_000
        download.read(ByteArray(BYTES), 0, BYTES)

        progress.expect(KEY, from = 0)

        assertTrue(progress.willReach(KEY, BYTES + REACH_MS))
        download.close()
    }

    @Test
    fun aDownloadWhoseConnectionFails_isGone_thoughNothingWasWritten() {
        val download = DownloadProgress.Recording(progress, PlaceholderDataSource.INSTANCE)

        assertThrows(IOException::class.java) {
            download.open(DataSpec.Builder().setUri("http://e/x.mp3").setKey(KEY).build())
        }
        download.close()

        assertFalse(progress.willReach(KEY, 0))
    }

    private fun recording(size: Int) = DownloadProgress.Recording(
        progress,
        FakeDataSource().apply { dataSet.newDefaultData().appendReadData(size) },
    )

    private companion object {
        const val KEY = "episode-1"
        const val BYTES = 1_000
    }
}
