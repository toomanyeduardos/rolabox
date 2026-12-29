package com.eduardoflores.rolabox.device.podcasts.local.impl

import arrow.core.right
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.sync.api.SyncedValue
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.OwnerId
import com.eduardoflores.rolabox.device.podcasts.api.SyncedProgress
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeProgressLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeWrite
import com.eduardoflores.rolabox.device.podcasts.local.api.PodcastsLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.local.api.ProgressRecord
import com.eduardoflores.rolabox.device.podcasts.local.api.ShowWrite
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * What the episodes' progress promises, here and when it syncs, run against the Room database
 * ([RoomEpisodeProgressLocalContractTest]) and against the fake ([FakeEpisodeProgressLocalContractTest]), as
 * [PodcastsLocalContract] is.
 */
abstract class EpisodeProgressLocalContract {
    protected abstract val local: PodcastsLocalDataSource
    protected abstract val progress: EpisodeProgressLocalDataSource

    private suspend fun add(id: Long, key: String): EpisodeId {
        val show = ShowWrite(
            directoryId = DirectoryId.itunes(id),
            feedUrl = "https://example.com/$id/feed",
            title = "Show $id",
            ownerName = "NY Times",
            ownerKey = OwnerId("ny times"),
            titleSortKey = "show $id",
            ownerSortKey = "ny times",
        )
        val episode = EpisodeWrite(
            itemKey = key,
            guid = key,
            title = key,
            publishedAt = null,
            length = 30.minutes,
            description = null,
            audioUrl = "https://example.com/$key.mp3",
        )
        return local.addEpisode(show, episode, Instant.ofEpochMilli(1_000)).getOrNull()!!
    }

    private val dailyKey = EpisodeKey(DirectoryId.itunes(1), "g1")

    private fun at(position: Duration, updatedAt: Long, playedAt: Long? = null) =
        SyncedProgress(SyncedValue(position, SyncTimestamp(updatedAt)), playedAt?.let(::SyncTimestamp))

    private suspend fun addDailyEpisode() = add(1, "g1")

    private suspend fun listen(id: EpisodeId, position: Duration, at: Long, played: Boolean = false) =
        progress.setProgress(id, ProgressRecord(position, played, null, Instant.ofEpochMilli(at)))

    private suspend fun lastListenedElsewhere() = progress.observeLastListenedElsewhere().first().getOrNull()

    private suspend fun pending() = progress.getPendingProgress().getOrNull()

    @Test
    fun progressSetHere_waitsToBeUploaded_untilTheCloudHoldsIt() = runTest {
        listen(addDailyEpisode(), 12.minutes, at = 10)
        assertEquals(mapOf(dailyKey to at(12.minutes, 10)), pending())

        progress.applySyncedProgress(mapOf(dailyKey to at(12.minutes, 10)))

        assertEquals(emptyMap<Any, Any>(), pending())
    }

    // The position moved on while the upload ran, so what was uploaded isn't what is stored.
    @Test
    fun progressSetWhileAnUploadRan_isKept_andStillWaits() = runTest {
        val id = addDailyEpisode()
        listen(id, 13.minutes, at = 20)

        progress.applySyncedProgress(mapOf(dailyKey to at(12.minutes, 10)))

        assertEquals(13.minutes, local.getEpisode(id).getOrNull()?.progress?.position)
        assertEquals(mapOf(dailyKey to at(13.minutes, 20)), pending())
    }

    @Test
    fun progressOfAnEpisodeNotInTheLibrary_isKept_andReadOnceItJoins() = runTest {
        progress.applySyncedProgress(mapOf(dailyKey to at(12.minutes, 10)))
        assertNull(lastListenedElsewhere())

        val id = addDailyEpisode()

        assertEquals(12.minutes, local.getEpisode(id).getOrNull()?.progress?.position)
        assertEquals(id, lastListenedElsewhere())
        assertEquals(12.minutes.right(), progress.observePositionElsewhere(id).first())
        assertEquals(emptyMap<Any, Any>(), pending())
    }

    // Each field on its own: the newer position of one phone doesn't undo that the other played it.
    @Test
    fun playedOnEitherPhone_isPlayed_withTheNewerPosition() = runTest {
        val id = addDailyEpisode()
        listen(id, 29.minutes, at = 10, played = true)

        progress.applySyncedProgress(mapOf(dailyKey to at(3.minutes, 20)))

        val stored = local.getEpisode(id).getOrNull()?.progress
        assertEquals(3.minutes to true, stored?.position to stored?.isPlayed)
        assertEquals(mapOf(dailyKey to at(3.minutes, 20, playedAt = 10)), pending())
    }

    @Test
    fun anEpisodePlayed_staysPlayed_whenSetAgain() = runTest {
        val id = addDailyEpisode()
        listen(id, 29.minutes, at = 10, played = true)

        listen(id, 1.minutes, at = 20)

        assertEquals(mapOf(dailyKey to at(1.minutes, 20, playedAt = 10)), pending())
    }

    // The other phone's clock is ahead: what is done here afterwards is still the later change.
    @Test
    fun progressSetHere_isAlwaysLaterThanTheOneItReplaces() = runTest {
        val id = addDailyEpisode()
        progress.applySyncedProgress(mapOf(dailyKey to at(12.minutes, 5_000)))

        listen(id, 14.minutes, at = 1_000)

        assertEquals(mapOf(dailyKey to at(14.minutes, 5_001)), pending())
    }

    @Test
    fun theLastListened_isElsewheres_onlyWhenItIsTheMostRecent_andNotPlayed() = runTest {
        val id = addDailyEpisode()
        val other = add(2, "g2")
        val otherKey = EpisodeKey(DirectoryId.itunes(2), "g2")
        assertNull(lastListenedElsewhere())

        progress.applySyncedProgress(mapOf(dailyKey to at(12.minutes, 10)))
        assertEquals(id, lastListenedElsewhere())

        // Another one listened to here since is this phone's, so there is none.
        listen(other, 1.minutes, at = 20)
        assertNull(lastListenedElsewhere())

        progress.applySyncedProgress(mapOf(otherKey to at(5.minutes, 30)))
        assertEquals(other, lastListenedElsewhere())

        progress.applySyncedProgress(mapOf(otherKey to at(30.minutes, 40, playedAt = 40)))
        assertNull(lastListenedElsewhere())
    }

    // Reading back what this phone uploaded doesn't make it another phone's.
    @Test
    fun progressUploadedFromHere_isNotElsewheres() = runTest {
        listen(addDailyEpisode(), 12.minutes, at = 10)

        progress.applySyncedProgress(mapOf(dailyKey to at(12.minutes, 10)))

        assertNull(lastListenedElsewhere())
        assertEquals(null.right(), progress.observePositionElsewhere(EpisodeId(1)).first())
    }

    @Test
    fun howFarTheProgressWasRead_isTheLastUsers_andAnotherUploadsEverythingAgain() = runTest {
        listen(addDailyEpisode(), 12.minutes, at = 10)
        assertEquals(null.right(), progress.startProgressSync("alice"))
        progress.applySyncedProgress(mapOf(dailyKey to at(12.minutes, 10)))
        progress.setProgressReadUpTo(SyncTimestamp(500))

        assertEquals(SyncTimestamp(500).right(), progress.startProgressSync("alice"))
        assertEquals(emptyMap<Any, Any>(), pending())

        assertEquals(null.right(), progress.startProgressSync("bob"))
        assertEquals(setOf(dailyKey), pending()?.keys)
    }
}
