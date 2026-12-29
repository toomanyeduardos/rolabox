package com.eduardoflores.rolabox.device.podcasts.impl.follow

import arrow.core.left
import arrow.core.right
import com.eduardoflores.rolabox.common.storage.api.StorageError
import com.eduardoflores.rolabox.common.sync.api.RemoteError
import com.eduardoflores.rolabox.common.sync.api.SyncError
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.sync.api.SyncedValue
import com.eduardoflores.rolabox.common.sync.testing.FakeLastWriteWins
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryEpisode
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryId
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryShow
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.SyncedEpisodeProgress
import com.eduardoflores.rolabox.device.podcasts.api.SyncedProgress
import com.eduardoflores.rolabox.device.podcasts.impl.EpisodeProgressRepositoryImpl
import com.eduardoflores.rolabox.device.podcasts.impl.FakeEpisodeDownloads
import com.eduardoflores.rolabox.device.podcasts.impl.PodcastsRepositoryImpl
import com.eduardoflores.rolabox.device.podcasts.impl.ProgressSettled
import com.eduardoflores.rolabox.device.podcasts.testing.FakeEpisodeProgressNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.testing.FakePodcastsLocalDataSource
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Two phones of one user, each with its own database and clock, and the cloud between them. */
@OptIn(ExperimentalCoroutinesApi::class)
class EpisodeProgressSyncerTest {
    private val network = FakeEpisodeProgressNetworkDataSource()

    private inner class Phone {
        var now = 0L
        val local = FakePodcastsLocalDataSource()
        private val settling = ProgressSettled()
        private val clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId): Clock = this
            override fun instant(): Instant = Instant.ofEpochMilli(now)
        }
        private val podcasts =
            PodcastsRepositoryImpl(local, FakeEpisodeDownloads(), clock, FakeFollowCheckScheduler())
        val progress = EpisodeProgressRepositoryImpl(local, local, clock, settling)
        val syncer = EpisodeProgressSyncer(local, network, FakeLastWriteWins(), settling)

        suspend fun add(guid: String): EpisodeId = podcasts.addEpisode(
            DirectoryShow(DAILY, "The Daily", "NY Times", "https://example.com/feed"),
            DirectoryEpisode(guid, guid, null, 30.minutes, null, "https://example.com/$guid.mp3"),
        ).getOrNull()!!

        suspend fun listen(id: EpisodeId, position: Duration, at: Long, settled: Boolean = true) {
            now = at
            progress.setPosition(id, position, 30.minutes, settled)
        }

        suspend fun sync() {
            val synced = syncer.sync(USER)
            assertEquals(Unit.right(), synced)
        }
    }

    private val mine = Phone()
    private val other = Phone()

    private fun key(guid: String) = EpisodeKey(DAILY, guid)

    private fun at(position: Duration, updatedAt: Long, playedAt: Long? = null) =
        SyncedProgress(SyncedValue(position, SyncTimestamp(updatedAt)), playedAt?.let(::SyncTimestamp))

    @Test
    fun whatIsListenedToHere_isOnTheOtherPhone_andIsItsLastListened() = runTest {
        mine.listen(mine.add("a"), 12.minutes, at = 10)
        val there = other.add("a")

        mine.sync()
        other.sync()

        assertEquals(12.minutes.right(), other.progress.getPosition(there))
        assertEquals(there.right(), other.progress.observeLastListenedElsewhere().first())
        assertNull(mine.progress.observeLastListenedElsewhere().first().getOrNull())
    }

    @Test
    fun anEpisodePlayedHere_isPlayedOnTheOtherPhone_thoughItIsNotDownloadedOrInItsLibrary() = runTest {
        val id = mine.add("a")
        mine.now = 10
        mine.progress.setEnded(id, 30.minutes)

        mine.sync()
        other.sync()

        val there = other.add("a")
        assertEquals(true, other.local.getEpisode(there).getOrNull()?.progress?.isPlayed)
        assertNull(other.progress.observeLastListenedElsewhere().first().getOrNull())
    }

    @Test
    fun theNewerPosition_wins_whicheverPhoneSyncsFirst() = runTest {
        val here = mine.add("a")
        val there = other.add("a")
        mine.listen(here, 20.minutes, at = 10)
        other.listen(there, 5.minutes, at = 20)

        other.sync()
        mine.sync()
        other.sync()

        assertEquals(mapOf(key("a") to at(5.minutes, 20)), network.remote)
        assertEquals(5.minutes.right(), mine.progress.getPosition(here))
        assertEquals(5.minutes.right(), other.progress.getPosition(there))
    }

    // Played on one phone and listened to again on the other, both offline: neither loses what it did.
    @Test
    fun playedOnOnePhone_andAnotherPositionOnTheOther_areBothKept() = runTest {
        val here = mine.add("a")
        val there = other.add("a")
        mine.listen(here, 29.minutes, at = 10)
        other.listen(there, 5.minutes, at = 20)

        mine.sync()
        other.sync()
        mine.sync()

        val both = at(5.minutes, 20, playedAt = 10)
        assertEquals(mapOf(key("a") to both), network.remote)
        assertEquals(mapOf(key("a") to both), mine.local.syncedProgress)
        assertEquals(mapOf(key("a") to both), other.local.syncedProgress)
    }

    // What was listened to without an account was stored with its time, so the first sync merges it like any change.
    @Test
    fun theFirstSync_uploadsWhatWasListenedToBefore() = runTest {
        mine.listen(mine.add("a"), 12.minutes, at = 10)
        mine.listen(mine.add("b"), 29.minutes, at = 20)

        mine.sync()

        assertEquals(setOf(key("a"), key("b")), network.remote.keys)
    }

    @Test
    fun aLaterSync_readsOnlyWhatChanged_andWritesOnlyWhatChangedHere() = runTest {
        val id = mine.add("a")
        mine.listen(id, 12.minutes, at = 10)
        mine.listen(mine.add("b"), 12.minutes, at = 20)
        network.serverTime = SyncTimestamp(1.minutes.inWholeMilliseconds * 60)
        mine.sync()
        mine.sync()
        network.written.clear()
        network.readSince.clear()

        mine.listen(id, 13.minutes, at = 30)
        mine.sync()

        assertEquals(listOf(key("a")), network.written)
        // Ten minutes before the latest change read, so a write that arrived late isn't missed.
        assertEquals(listOf<SyncTimestamp?>(SyncTimestamp(50.minutes.inWholeMilliseconds)), network.readSince)
    }

    @Test
    fun nothingNew_writesNothing() = runTest {
        mine.listen(mine.add("a"), 12.minutes, at = 10)
        mine.sync()
        network.written.clear()

        mine.sync()

        assertEquals(emptyList<EpisodeKey>(), network.written)
    }

    @Test
    fun whatIsListenedToWhileASyncRuns_isKept_andUploadedByTheNext() = runTest {
        val id = mine.add("a")
        mine.listen(id, 12.minutes, at = 10)
        network.beforeMerge = { mine.listen(id, 13.minutes, at = 20) }

        mine.sync()
        assertEquals(13.minutes.right(), mine.progress.getPosition(id))
        network.beforeMerge = {}
        mine.sync()

        assertEquals(mapOf(key("a") to at(13.minutes, 20)), network.remote)
    }

    @Test
    fun anUploadThatFailed_isTriedAgain() = runTest {
        mine.listen(mine.add("a"), 12.minutes, at = 10)
        network.mergeError = RemoteError.Unavailable
        assertEquals(SyncError.Remote(RemoteError.Unavailable).left(), mine.syncer.sync(USER))

        network.mergeError = null
        mine.sync()

        assertEquals(setOf(key("a")), network.remote.keys)
    }

    @Test
    fun anotherAccount_getsEverythingOfThisPhone() = runTest {
        mine.listen(mine.add("a"), 12.minutes, at = 10)
        mine.sync()
        network.delete(USER)

        assertEquals(Unit.right(), mine.syncer.sync("bob"))

        assertEquals(setOf(key("a")), network.remote.keys)
    }

    // The rules refuse it, and would refuse the others with it.
    @Test
    fun anEpisodeWhoseKeyIsTooLong_isNotUploaded_andTheOthersAre() = runTest {
        mine.listen(mine.add("x".repeat(2049)), 12.minutes, at = 10)
        mine.listen(mine.add("a"), 12.minutes, at = 20)

        mine.sync()

        assertEquals(setOf(key("a")), network.remote.keys)
    }

    @Test
    fun aRemoteFailure_andALocalOne_areTheirErrors() = runTest {
        network.error = RemoteError.Rejected
        assertEquals(SyncError.Remote(RemoteError.Rejected).left(), mine.syncer.sync(USER))

        mine.local.readError = StorageError.Corrupted
        assertEquals(SyncError.Local(StorageError.Corrupted).left(), mine.syncer.sync(USER))
    }

    @Test
    fun onlyAPauseOrAnEnd_isALocalChange_notEachPositionWhilePlaying() = runTest {
        val id = mine.add("a")
        val changes = mutableListOf<Unit>()
        val watching =
            launch(UnconfinedTestDispatcher(testScheduler)) { mine.syncer.observeLocalChanges().toList(changes) }

        mine.listen(id, 1.minutes, at = 10, settled = false)
        mine.listen(id, 2.minutes, at = 20, settled = false)
        assertEquals(0, changes.size)

        // Paused right where the last one was stored: that one wasn't told yet.
        mine.listen(id, 2.minutes, at = 30)
        assertEquals(1, changes.size)

        // Going to the background while paused stores the same place again, which is no change.
        mine.listen(id, 2.minutes, at = 40)
        assertEquals(1, changes.size)

        mine.progress.setEnded(id, 30.minutes)
        assertEquals(2, changes.size)
        watching.cancel()
    }

    @Test
    fun deleteRemote_deletesTheUsersProgress_andSyncNeverDoes() = runTest {
        network.store(mapOf(key("a") to at(1.minutes, 10)))
        mine.sync()
        assertEquals(emptyList<String>(), network.deletedFor)

        assertEquals(Unit.right(), mine.syncer.deleteRemote(USER))
        assertEquals(listOf(USER), network.deletedFor)
        assertEquals(emptyMap<EpisodeKey, SyncedProgress>(), network.remote as SyncedEpisodeProgress)

        network.deleteError = RemoteError.Unavailable
        assertEquals(RemoteError.Unavailable.left(), mine.syncer.deleteRemote(USER))
    }

    private companion object {
        const val USER = "alice"
        val DAILY = DirectoryId.itunes(1)
    }
}
