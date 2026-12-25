package com.eduardoflores.rolabox.device.podcasts.impl

import arrow.core.left
import com.eduardoflores.rolabox.common.storage.api.StorageError
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.sync.api.SyncedValue
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryEpisode
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryId
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryShow
import com.eduardoflores.rolabox.device.podcasts.api.DownloadState
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeOrder
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeOrderChoice
import com.eduardoflores.rolabox.device.podcasts.api.Owner
import com.eduardoflores.rolabox.device.podcasts.api.OwnerId
import com.eduardoflores.rolabox.device.podcasts.api.PodcastError
import com.eduardoflores.rolabox.device.podcasts.api.ShowFeed
import com.eduardoflores.rolabox.device.podcasts.api.ShowId
import com.eduardoflores.rolabox.device.podcasts.api.ShowKind
import com.eduardoflores.rolabox.device.podcasts.impl.follow.FakeFollowCheckScheduler
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeWrite
import com.eduardoflores.rolabox.device.podcasts.local.api.FeedWrite
import com.eduardoflores.rolabox.device.podcasts.local.api.ShowWrite
import com.eduardoflores.rolabox.device.podcasts.testing.FakePodcastsLocalDataSource
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PodcastsRepositoryImplTest {
    private val local = FakePodcastsLocalDataSource()
    private val downloads = FakeEpisodeDownloads()
    private val clock = Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC)
    private val followCheck = FakeFollowCheckScheduler()
    private val repository = PodcastsRepositoryImpl(local, downloads, clock, followCheck)

    private val daily = DirectoryShow(DirectoryId.itunes(1), "The Daily", "NY Times", "https://example.com/feed")

    private fun episode(guid: String?, url: String = "https://example.com/$guid.mp3", day: Long = 1) =
        DirectoryEpisode(guid, "Episode $guid", Instant.ofEpochSecond(day * DAY), 30.minutes, null, url)

    private suspend fun add(episode: DirectoryEpisode, show: DirectoryShow = daily): EpisodeId =
        repository.addEpisode(show, episode).getOrNull()!!

    private suspend fun showOf(episodeId: EpisodeId): ShowId = repository.getEpisode(episodeId).getOrNull()!!.showId

    // The user's choice of episode order: the feed's order clears it, any other is stored, each with when it was made.
    @Test
    fun anOrderOtherThanTheFeeds_isStored_andTheFeedsClearsIt() = runTest {
        val showId = showOf(repository.addEpisode(daily, episode("g1"), ShowKind.Serial).getOrNull()!!)

        repository.setEpisodeOrder(showId, EpisodeOrder.Newest)

        assertEquals(
            mapOf(daily.directoryId to SyncedValue(EpisodeOrderChoice.Newest, SyncTimestamp(NOW))),
            local.episodeOrders,
        )
        assertEquals(EpisodeOrder.Newest, repository.observeShow(showId).first().getOrNull()?.episodeOrder)

        repository.setEpisodeOrder(showId, EpisodeOrder.Oldest)

        assertEquals(EpisodeOrderChoice.Feed, local.episodeOrders[daily.directoryId]?.value)
        assertEquals(EpisodeOrder.Oldest, repository.observeShow(showId).first().getOrNull()?.episodeOrder)
    }

    @Test
    fun anOrderOfAShowThatIsntThere_isShowNotFound() = runTest {
        assertEquals(
            PodcastError.ShowNotFound(ShowId(9)).left(),
            repository.setEpisodeOrder(ShowId(9), EpisodeOrder.Oldest),
        )
    }

    @Test
    fun followingFromSearch_keepsTheFeedsKind() = runTest {
        val showId = repository.follow(
            ShowFeed(daily, "NY Times", listOf(episode("g1")), ShowKind.Serial),
        ).getOrNull()!!

        assertEquals(EpisodeOrder.Oldest, repository.observeShow(showId).first().getOrNull()?.episodeOrder)
    }

    @Test
    fun addingTheSameEpisodeTwice_givesTheSameEpisode() = runTest {
        val first = add(episode("g1"))
        val second = add(episode("g1"))

        assertEquals(first, second)
        repository.setFollowed(showOf(first), followed = true)
        assertEquals(listOf(first), repository.observeEpisodesByShow(showOf(first)).first().getOrNull()?.map { it.id })
    }

    @Test
    fun anEpisodeFromAFeed_keepsItsAudiosSize() = runTest {
        val id = add(episode("g1").copy(audioSizeBytes = 35_000_000, audioType = "audio/mpeg"))

        assertEquals(35_000_000L, repository.getEpisode(id).getOrNull()!!.audioSizeBytes)
    }

    @Test
    fun anEpisodeWithNoGuid_isIdentifiedByItsAudio() = runTest {
        val first = add(episode(guid = null, url = "https://example.com/a.mp3"))
        val again = add(episode(guid = " ", url = "https://example.com/a.mp3"))
        val other = add(episode(guid = null, url = "https://example.com/b.mp3"))

        assertEquals(first, again)
        assertTrue(other != first)
    }

    @Test
    fun aShowsOwner_isItsCreator_groupedIgnoringCaseAndWhitespace() = runTest {
        add(episode("g1"))
        add(episode("g2"), DirectoryShow(DirectoryId.itunes(2), "Hard Fork", "  ny   TIMES ", "https://e.com/2"))
        add(episode("g3"), DirectoryShow(DirectoryId.itunes(3), "Unsigned", "   ", "https://e.com/3"))

        val owners = repository.observeOwners().first().getOrNull()!!

        assertEquals(setOf(OwnerId("ny times"), OwnerId("")), owners.map(Owner::id).toSet())
        assertEquals(null, owners.single { it.id == OwnerId("") }.name)
        val nyTimes = repository.observeShowsByOwner(OwnerId("ny times")).first().getOrNull()!!
        assertEquals(setOf("The Daily", "Hard Fork"), nyTimes.map { it.title }.toSet())
        assertEquals("ny TIMES", nyTimes.single { it.title == "Hard Fork" }.ownerName)
    }

    @Test
    fun aShowAddedByPlaying_isFollowOff_andListsOnlyWhatHasADownload() = runTest {
        val notDownloaded = add(episode("g1", day = 3))
        val downloading = add(episode("g2", day = 2))
        val downloaded = add(episode("g3", day = 1))
        val showId = showOf(notDownloaded)

        assertEquals(false, repository.observeShow(showId).first().getOrNull()?.isFollowed)
        // Until podcasts/07, nothing is downloaded, so a show with Follow Off lists nothing.
        assertEquals(emptyList<Any>(), repository.observeEpisodesByShow(showId).first().getOrNull())

        downloads.states.value = mapOf(
            downloading to DownloadState.Downloading(0.38f),
            downloaded to DownloadState.Downloaded,
        )
        val listed = repository.observeEpisodesByShow(showId).first().getOrNull()!!

        assertEquals(listOf(downloading, downloaded), listed.map { it.id })
        assertEquals(listOf(DownloadState.Downloading(0.38f), DownloadState.Downloaded), listed.map { it.download })
    }

    @Test
    fun followOn_listsEveryEpisode_newestFirst_andOffAgain_keepsTheirRows() = runTest {
        val older = add(episode("g1", day = 1))
        val newer = add(episode("g2", day = 2))
        val showId = showOf(older)

        assertEquals(Unit, repository.setFollowed(showId, followed = true).getOrNull())
        assertEquals(true, repository.observeShow(showId).first().getOrNull()?.isFollowed)
        assertEquals(
            listOf(newer, older),
            repository.observeEpisodesByShow(showId).first().getOrNull()?.map { it.id },
        )
        assertEquals(true to Instant.ofEpochMilli(NOW), local.follows[DirectoryId.itunes(1)])

        repository.setFollowed(showId, followed = false)
        assertEquals(emptyList<Any>(), repository.observeEpisodesByShow(showId).first().getOrNull())
        assertEquals(false to Instant.ofEpochMilli(NOW), local.follows[DirectoryId.itunes(1)])
        repository.setFollowed(showId, followed = true)
        assertEquals(2, repository.observeEpisodesByShow(showId).first().getOrNull()?.size)
    }

    // Bug 202: an unfollowed show stayed in the lists.
    @Test
    fun anUnfollowedShow_leavesTheLists_andComesBackWhenFollowedAgain() = runTest {
        val showId = showOf(add(episode("g1")))
        add(episode("g2"), DirectoryShow(DirectoryId.itunes(2), "Radiolab", "WNYC", "https://e.com/2"))
        repository.setFollowed(showId, followed = true)
        assertEquals(setOf("NY Times", "WNYC"), ownerNames())

        repository.setFollowed(showId, followed = false)

        assertEquals(setOf("WNYC"), ownerNames())
        assertEquals(PodcastError.OwnerNotFound(nyTimes).left(), repository.observeShowsByOwner(nyTimes).first())

        repository.setFollowed(showId, followed = true)

        assertEquals(setOf("NY Times", "WNYC"), ownerNames())
        assertEquals(listOf(showId), listedShows())
    }

    @Test
    fun anUnfollowedShow_leavesItsOwnersOtherShowsListed() = runTest {
        val dailyId = showOf(add(episode("g1")))
        val hardFork = DirectoryShow(DirectoryId.itunes(2), "Hard Fork", "NY Times", "https://e.com/2")
        val hardForkId = showOf(add(episode("g2"), hardFork))
        repository.setFollowed(dailyId, followed = true)

        repository.setFollowed(dailyId, followed = false)

        assertEquals(listOf(hardForkId), listedShows())
        assertEquals(setOf("NY Times"), ownerNames())
    }

    @Test
    fun unfollowing_removesTheShowsDownloads_andNoOthers_soItLeavesTheLists() = runTest {
        val done = add(episode("g1"))
        val running = add(episode("g2"))
        val other = add(episode("g3"), DirectoryShow(DirectoryId.itunes(2), "Radiolab", "WNYC", "https://e.com/2"))
        val showId = showOf(done)
        repository.setFollowed(showId, followed = true)
        downloads.states.value = mapOf(
            done to DownloadState.Downloaded,
            running to DownloadState.Downloading(0.2f),
            other to DownloadState.Downloaded,
        )

        assertEquals(Unit, repository.setFollowed(showId, followed = false).getOrNull())

        assertEquals(mapOf(other to DownloadState.Downloaded), downloads.states.value)
        assertEquals(setOf("WNYC"), ownerNames())
    }

    @Test
    fun anUnfollowThatFails_keepsTheDownloads() = runTest {
        val id = add(episode("g1"))
        val showId = showOf(id)
        repository.setFollowed(showId, followed = true)
        downloads.states.value = mapOf(id to DownloadState.Downloaded)
        local.readError = StorageError.Unavailable

        assertTrue(repository.setFollowed(showId, followed = false).isLeft())

        assertEquals(mapOf(id to DownloadState.Downloaded), downloads.states.value)
    }

    @Test
    fun anUnfollowedShow_playedAgainFromSearch_isListed_whileItHasADownload() = runTest {
        val id = add(episode("g1"))
        val showId = showOf(id)
        repository.setFollowed(showId, followed = true)
        repository.setFollowed(showId, followed = false)

        listOf(DownloadState.Downloading(0.2f), DownloadState.Downloaded).forEach { state ->
            downloads.states.value = mapOf(id to state)
            assertEquals(setOf("NY Times"), ownerNames())
            assertEquals(listOf(showId), listedShows())
        }
    }

    // An owner's screen under the show's one is still observed when Follow is turned Off and On again.
    @Test
    fun anOwnersOnlyShow_unfollowedAndFollowedAgain_isListedToWhoeverWasObserving() = runTest {
        val showId = showOf(add(episode("g1")))
        repository.setFollowed(showId, followed = true)
        val seen = mutableListOf<List<ShowId>?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.observeShowsByOwner(nyTimes).collect { shows -> seen += shows.getOrNull()?.map { it.id } }
        }

        repository.setFollowed(showId, followed = false)
        assertEquals(null, seen.last())
        repository.setFollowed(showId, followed = true)
        assertEquals(listOf(showId), seen.last())
    }

    private val nyTimes = OwnerId("ny times")

    private suspend fun ownerNames() = repository.observeOwners().first().getOrNull()!!.map { it.name }.toSet()

    private suspend fun listedShows() = repository.observeShowsByOwner(nyTimes).first().getOrNull()?.map { it.id }

    @Test
    fun anEpisode_readsAsNotDownloaded_untilPlaybackSaysOtherwise() = runTest {
        val id = add(episode("g1"))

        assertEquals(DownloadState.NotDownloaded, repository.getEpisode(id).getOrNull()?.download)
        downloads.states.value = mapOf(id to DownloadState.Downloaded)
        assertEquals(DownloadState.Downloaded, repository.observeEpisode(id).first().getOrNull()?.download)
    }

    @Test
    fun whatIsntThere_isNotFound_andEndsTheFlow() = runTest {
        val owner = OwnerId("nobody")
        val show = ShowId(9)
        val episode = EpisodeId(9)

        assertEquals(listOf(PodcastError.OwnerNotFound(owner).left()), repository.observeShowsByOwner(owner).toList())
        assertEquals(listOf(PodcastError.ShowNotFound(show).left()), repository.observeShow(show).toList())
        assertEquals(listOf(PodcastError.ShowNotFound(show).left()), repository.observeEpisodesByShow(show).toList())
        assertEquals(listOf(PodcastError.EpisodeNotFound(episode).left()), repository.observeEpisode(episode).toList())
        assertEquals(PodcastError.EpisodeNotFound(episode).left(), repository.getEpisode(episode))
        assertEquals(PodcastError.ShowNotFound(show).left(), repository.setFollowed(show, followed = true))
    }

    @Test
    fun followingFromSearch_addsTheShowWithTheFeedsOwner_everyEpisode_andFollowOn() = runTest {
        val feed = ShowFeed(daily, "The New York Times", listOf(episode("g2", day = 2), episode("g1")))

        val showId = repository.follow(feed).getOrNull()!!

        val show = repository.observeShow(showId).first().getOrNull()!!
        assertEquals(true, show.isFollowed)
        assertEquals("The New York Times", show.ownerName)
        assertEquals(
            listOf("Episode g2", "Episode g1"),
            repository.observeEpisodesByShow(showId).first().getOrNull()?.map { it.title },
        )
    }

    @Test
    fun aShowAndAnEpisodeFromSearch_areFoundInTheLibrary_onlyOnceAdded() = runTest {
        assertEquals(null, repository.findShow(daily).getOrNull())
        assertEquals(null, repository.findEpisode(daily, episode("g1")).getOrNull())

        val id = add(episode("g1"))

        assertEquals(showOf(id), repository.findShow(daily).getOrNull()?.id)
        assertEquals(id, repository.findEpisode(daily, episode("g1")).getOrNull())
        assertEquals(null, repository.findEpisode(daily, episode("g2")).getOrNull())
    }

    @Test
    fun aFeedInTheLibrary_hasTheLibrarysEpisodes_inTheFeedsOrder_whateverItsFollowSays() = runTest {
        val feed = ShowFeed(daily, "NY Times", listOf(episode("g3", day = 3), episode("g2", day = 2), episode("g1")))
        assertEquals(null, repository.observeInLibrary(feed).first().getOrNull())

        val played = add(episode("g2", day = 2))
        downloads.states.value = mapOf(played to DownloadState.Downloading(0.5f))

        val inLibrary = repository.observeInLibrary(feed).first().getOrNull()!!
        assertEquals(false, inLibrary.show.isFollowed)
        assertEquals(listOf(null, played, null), inLibrary.episodes.map { it?.id })
        assertEquals(DownloadState.Downloading(0.5f), inLibrary.episodes[1]?.download)
    }

    @Test
    fun aStorageError_isPassedOn() = runTest {
        local.readError = StorageError.Unavailable

        assertEquals(PodcastError.Storage(StorageError.Unavailable).left(), repository.addEpisode(daily, episode("g1")))
        assertEquals(
            PodcastError.Storage(StorageError.Unavailable).left(),
            repository.observeOwners().first(),
        )
    }

    @Test
    fun turningFollowOn_readsTheShowsFeed_andOffDoesnt() = runTest {
        val showId = showOf(add(episode("g1")))

        repository.setFollowed(showId, followed = true)
        repository.setFollowed(showId, followed = false)

        assertEquals(listOf<DirectoryId?>(DirectoryId.itunes(1)), followCheck.requested)
    }

    @Test
    fun anEpisodeThatLeftTheFeed_isListedOnlyWithADownload_andAgainOnceItComesBack() = runTest {
        val left = add(episode("g1", day = 1))
        val leftDownloaded = add(episode("g2", day = 2))
        val stays = add(episode("g3", day = 3))
        val showId = showOf(left)
        repository.setFollowed(showId, followed = true)
        downloads.states.value = mapOf(leftDownloaded to DownloadState.Downloaded)

        local.applyFeed(feedOf("g3"), Instant.ofEpochMilli(NOW))
        val whileLeft = repository.observeEpisodesByShow(showId).first().getOrNull()?.map { it.id }
        local.applyFeed(feedOf("g1", "g3"), Instant.ofEpochMilli(NOW))
        val back = repository.observeEpisodesByShow(showId).first().getOrNull()?.map { it.id }

        assertEquals(listOf(stays, leftDownloaded), whileLeft)
        assertEquals(listOf(stays, leftDownloaded, left), back)
    }

    @Test
    fun anEpisodeThatLeftTheFeed_withFollowOff_isListedWithItsDownload() = runTest {
        val left = add(episode("g1", day = 1))
        val showId = showOf(left)
        repository.setFollowed(showId, followed = true)
        local.applyFeed(feedOf("g2"), Instant.ofEpochMilli(NOW))
        repository.setFollowed(showId, followed = false)
        downloads.states.value = mapOf(left to DownloadState.Downloading(0.5f))

        assertEquals(listOf(left), repository.observeEpisodesByShow(showId).first().getOrNull()?.map { it.id })
    }

    /** The Daily's feed, with the episodes of [guids], as the follow check applies it. */
    private fun feedOf(vararg guids: String) = FeedWrite(
        show = ShowWrite(
            directoryId = daily.directoryId,
            feedUrl = daily.feedUrl,
            title = daily.title,
            ownerName = daily.creator,
            ownerKey = OwnerId("ny times"),
            titleSortKey = "daily",
            ownerSortKey = "ny times",
        ),
        imageUrl = null,
        etag = null,
        lastModified = null,
        episodes = guids.map { guid ->
            val day = guid.removePrefix("g").toLong()
            EpisodeWrite(
                guid,
                guid,
                "Episode $guid",
                Instant.ofEpochSecond(day * DAY),
                30.minutes,
                null,
                "https://example.com/$guid.mp3",
            )
        },
    )

    private companion object {
        const val NOW = 5_000L
        const val DAY = 86_400L
    }
}
