package com.eduardoflores.rolabox.device.playback.impl

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.test.utils.FakeClock
import androidx.media3.test.utils.robolectric.ShadowMediaCodecConfig
import androidx.media3.test.utils.robolectric.TestPlayerRunHelper
import androidx.test.core.app.ApplicationProvider
import arrow.core.right
import com.eduardoflores.rolabox.common.testing.FakeNonFatalReport
import com.eduardoflores.rolabox.common.userdata.api.Shuffle
import com.eduardoflores.rolabox.common.userdata.testing.FakeUserDataRepository
import com.eduardoflores.rolabox.device.library.api.Album
import com.eduardoflores.rolabox.device.library.api.AlbumId
import com.eduardoflores.rolabox.device.library.api.Artist
import com.eduardoflores.rolabox.device.library.api.ArtistId
import com.eduardoflores.rolabox.device.library.api.ArtworkRef
import com.eduardoflores.rolabox.device.library.api.Song
import com.eduardoflores.rolabox.device.library.api.SongId
import com.eduardoflores.rolabox.device.library.testing.FakeArtworkRepository
import com.eduardoflores.rolabox.device.library.testing.FakeLibraryRepository
import com.eduardoflores.rolabox.device.library.testing.audio.FixtureContent
import com.eduardoflores.rolabox.device.library.testing.audio.Mp3Stream
import com.eduardoflores.rolabox.device.library.testing.audio.Mp3Tags
import com.eduardoflores.rolabox.device.playback.api.PlaybackItemId
import com.eduardoflores.rolabox.device.playback.api.PlaybackSource
import com.eduardoflores.rolabox.device.playback.local.api.PlayOrder
import com.eduardoflores.rolabox.device.playback.local.api.ResumePoint
import com.eduardoflores.rolabox.device.playback.local.api.ShuffledBy
import com.eduardoflores.rolabox.device.playback.testing.FakePlaybackLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.testing.FakeEpisodeProgressRepository
import com.eduardoflores.rolabox.device.podcasts.testing.FakePodcastArtworkRepository
import com.eduardoflores.rolabox.device.podcasts.testing.FakePodcastsRepository
import java.io.File
import kotlin.coroutines.ContinuationInterceptor
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What is stored as the real player plays, and what a new process makes of it. */
@RunWith(RobolectricTestRunner::class)
@OptIn(UnstableApi::class)
class ResumeWhereYouLeftOffTest {
    @get:Rule
    val codecs: ShadowMediaCodecConfig = ShadowMediaCodecConfig.withAllDefaultSupportedCodecs()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val artist = Artist(ArtistId(1), "Artist")
    private val album = Album(AlbumId(1), artist.id, "Album", 2000, ArtworkRef(SongId(1)))
    private val source = PlaybackSource.ByAlbum(album.id)
    private val library = FakeLibraryRepository()
    private val local = FakePlaybackLocalDataSource()
    private val userData = FakeUserDataRepository()
    private val scope = TestScope()
    private lateinit var player: ExoPlayer

    /** How many times the player was asked for, each of which would start a service that had stopped. */
    private var connections = 0
    private lateinit var playback: MediaPlayback

    @Before
    fun setUp() {
        library.artists = listOf(artist)
        library.albums = listOf(album)
        library.songs = (1..5).map(::song)
        player = buildPlayer(context) { setClock(FakeClock(true)) }
        val dispatcher = scope.coroutineContext[ContinuationInterceptor] as CoroutineDispatcher
        val connection = object : PlayerConnection {
            override val dispatcher = dispatcher

            override suspend fun player() = player.right().also { connections++ }
        }
        playback =
            MediaPlayback(
                library,
                connection,
                PhoneVolume(context),
                local,
                scope.backgroundScope,
                scope.testScheduler.timeSource,
                FakeArtworkRepository(),
                userData,
                PlayOrders(Random(0)),
                FakeNonFatalReport(),
                Podcasts(FakePodcastsRepository(), FakeEpisodeProgressRepository(), FakePodcastArtworkRepository()),
                FakeEpisodeDownloader(),
            )
    }

    @After
    fun tearDown() {
        player.release()
    }

    @Test
    fun nothingStored_loadsNothing() = scope.runTest {
        playback.restore()
        runCurrent()

        assertNull(playback.currentItem.first())
        assertEquals(0, player.mediaItemCount)
    }

    @Test
    fun whatWasStored_isLoadedPausedAtItsPosition_withTheWholeList() = scope.runTest {
        local.point = point(song = 3, index = 2, position = 4.seconds)
        val starts = playback.startCount.first()

        playback.restore()
        runCurrent()

        assertEquals(songId(3), playback.currentItem.first()?.id)
        assertEquals((1..5).map(::songId), playback.queue.first().map { it.id })
        assertEquals(2, playback.queueIndex.first())
        assertEquals(4.seconds, playback.position.first())
        assertFalse(playback.isPlaying.first())
        assertFalse(player.playWhenReady)
        assertEquals(starts, playback.startCount.first())
    }

    @Test
    fun aProcessStartedInTheBackground_loadsNothing_soNoNotificationShows() = scope.runTest {
        local.point = point(song = 3, index = 2, position = 4.seconds)
        val app = LifecycleRegistry.createUnsafe(TestLifecycleOwner)

        RestoreOnForeground(playback, scope.backgroundScope) { app }.onProcessStart()
        app.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        runCurrent()

        assertNull(playback.currentItem.first())
        assertEquals(0, player.mediaItemCount)
    }

    @Test
    fun theAppComingToTheFront_loadsWhatWasStored() = scope.runTest {
        local.point = point(song = 3, index = 2, position = 4.seconds)
        val app = LifecycleRegistry.createUnsafe(TestLifecycleOwner)
        RestoreOnForeground(playback, scope.backgroundScope) { app }.onProcessStart()

        app.handleLifecycleEvent(Lifecycle.Event.ON_START)
        runCurrent()

        assertEquals(songId(3), playback.currentItem.first()?.id)
        assertFalse(player.playWhenReady)
    }

    @Test
    fun aStoredSongThatIsGone_loadsTheNextOneFromTheStart() = scope.runTest {
        library.songs = library.songs.filterNot { it.id == SongId(3) }
        local.point = point(song = 3, index = 2, position = 4.seconds)

        playback.restore()
        runCurrent()

        assertEquals(songId(4), playback.currentItem.first()?.id)
        assertEquals(Duration.ZERO, playback.position.first())
    }

    @Test
    fun aStoredLastSongThatIsGone_loadsNothing_andForgetsIt() = scope.runTest {
        library.songs = library.songs.filterNot { it.id == SongId(5) }
        local.point = point(song = 5, index = 4, position = 4.seconds)

        playback.restore()
        runCurrent()

        assertNull(playback.currentItem.first())
        assertNull(local.point)
    }

    @Test
    fun aStoredListThatIsGone_loadsNothing_andForgetsIt() = scope.runTest {
        library.albums = emptyList()
        library.songs = emptyList()
        local.point = point(song = 1, index = 0, position = 4.seconds)

        playback.restore()
        runCurrent()

        assertNull(playback.currentItem.first())
        assertNull(local.point)
    }

    @Test
    fun whatTheUserPlayed_isNotReplacedByWhatWasStored() = scope.runTest {
        playback.play(source, songId(1))
        runCurrent()
        local.point = point(song = 3, index = 2, position = 4.seconds)

        playback.restore()
        runCurrent()

        assertEquals(songId(1), playback.currentItem.first()?.id)
        assertTrue(playback.isPlaying.first())
    }

    @Test
    fun playingStoresTheListAndItem_andPauseStoresThePosition() = scope.runTest {
        playback.play(source, songId(2))
        runCurrent()
        assertEquals(source, local.point?.source)
        assertEquals(songId(2), local.point?.item)
        assertEquals(1, local.point?.index)

        playTo(2.seconds, index = 1)
        playback.pause()
        runCurrent()

        assertTrue(local.point!!.position >= StoredAtLeast)
    }

    @Test
    fun whilePlaying_itStoresEverySoOften() = scope.runTest {
        playback.play(source, songId(1))
        runCurrent()
        assertTrue(local.point!!.position < StoredAtLeast)
        playTo(2.seconds, index = 0)
        // Reaching the position pauses the player.
        playback.resume()

        advanceTimeBy(StoreEvery + 1.milliseconds)
        runCurrent()

        assertTrue(local.point!!.position >= StoredAtLeast)
    }

    @Test
    fun theServiceStoppingWhileItPlays_storesWhereItIs_andNothingIsLoaded() = scope.runTest {
        playback.play(source, songId(2))
        playTo(2.seconds, index = 1)
        // Reaching the position pauses the player.
        playback.resume()
        runCurrent()
        // Whatever was stored on the way there, so only stopping can store it again.
        local.point = null

        playback.onServiceStopping(player)
        runCurrent()

        assertEquals(songId(2), local.point?.item)
        assertTrue(local.point!!.position >= StoredAtLeast)
        assertNull(playback.currentItem.first())
        assertFalse(playback.isPlaying.first())
    }

    @Test
    fun afterTheServiceStopped_nothingStartsItAgain_untilTheAppIsOpened() = scope.runTest {
        playback.play(source, songId(2))
        playTo(2.seconds, index = 1)
        playback.resume()
        // A read of the position is due at the moment the service stops.
        advanceTimeBy(Tick)
        playback.onServiceStopping(player)
        player.clearMediaItems()
        val before = connections

        // The process says the app went to the background a little after it was closed.
        playback.storeNow()
        advanceTimeBy(StoreEvery * 2)
        runCurrent()
        assertEquals(before, connections)

        playback.restore()
        runCurrent()
        assertEquals(songId(2), playback.currentItem.first()?.id)
        assertFalse(playback.isPlaying.first())
        assertTrue(player.currentPosition.milliseconds >= StoredAtLeast)
    }

    @Test
    fun whenNothingIsLeftLoaded_nothingStaysStored() = scope.runTest {
        playback.play(source, songId(5))
        runCurrent()
        assertNotNull(local.point)

        library.songs = library.songs.filterNot { it.id == SongId(5) }
        runCurrent()

        assertNull(local.point)
    }

    @Test
    fun aResumption_givesWhatWasStored() = scope.runTest {
        local.point = point(song = 3, index = 2, position = 4.seconds)

        val resumed = playback.resumption()
        runCurrent()

        val items = resumed.get()
        assertEquals(5, items.mediaItems.size)
        assertEquals(2, items.startIndex)
        assertEquals(4_000, items.startPositionMs)
        assertNotNull(items.mediaItems[2].localConfiguration)
    }

    @Test
    fun aResumptionWithNothingStored_fails() = scope.runTest {
        val resumed = playback.resumption()
        runCurrent()

        assertTrue(resumed.isDone)
        assertTrue(runCatching { resumed.get() }.exceptionOrNull()?.cause is UnsupportedOperationException)
    }

    // ADR-006, rule 41: a shuffled queue's order and what shuffled it are stored, and the point's index is into it.
    @Test
    fun aShuffledPlay_storesItsOrder_andThePointsIndexIsIntoIt() = scope.runTest {
        userData.setShuffle(Shuffle.SONGS)

        playback.play(source, songId(3))
        runCurrent()

        val queue = playback.queue.first().map { it.id }
        assertEquals(PlayOrder(queue, ShuffledBy.Songs), local.order)
        assertEquals(0, local.point?.index)
    }

    @Test
    fun aPlayInTheListsOrder_storesNoOrder() = scope.runTest {
        local.order = PlayOrder(listOf(songId(1)), ShuffledBy.Songs)

        playback.play(source, songId(3))
        runCurrent()

        assertNull(local.order)
    }

    // the order is written when it changes, and not every few seconds as the point is.
    @Test
    fun theOrder_isNotWrittenWhileItPlays() = scope.runTest {
        userData.setShuffle(Shuffle.SONGS)
        playback.play(source, songId(1))
        runCurrent()
        val writes = local.orderWrites

        advanceTimeBy(StoreEvery * 3)
        runCurrent()

        assertEquals(writes, local.orderWrites)
    }

    @Test
    fun aChangeOfShuffle_writesTheNewOrder() = scope.runTest {
        playback.play(source, songId(2))
        runCurrent()

        userData.setShuffle(Shuffle.SONGS)
        runCurrent()

        assertEquals(songId(2), local.order?.items?.first())
        assertEquals(ShuffledBy.Songs, local.order?.shuffledBy)
    }

    @Test
    fun aStoredShuffledQueue_comesBackInItsOrder_atTheStoredSong() = scope.runTest {
        userData.setShuffle(Shuffle.SONGS)
        local.point = point(song = 3, index = 1, position = 4.seconds)
        local.order = PlayOrder(listOf(2, 3, 1, 5, 4).map(::songId), ShuffledBy.Songs)

        playback.restore()
        runCurrent()

        assertEquals(listOf(2, 3, 1, 5, 4).map(::songId), playback.queue.first().map { it.id })
        assertEquals(1, playback.queueIndex.first())
        assertEquals(songId(3), playback.currentItem.first()?.id)
        assertEquals(4.seconds, playback.position.first())
        assertTrue(playback.isShuffled.first())
    }

    @Test
    fun aStoredShuffleSongsQueue_comesBackShuffled_withShuffleOff() = scope.runTest {
        local.point = point(song = 3, index = 1, position = 4.seconds)
        local.order = PlayOrder(listOf(2, 3, 1, 5, 4).map(::songId), ShuffledBy.ShuffleSongs)

        playback.restore()
        runCurrent()

        assertEquals(listOf(2, 3, 1, 5, 4).map(::songId), playback.queue.first().map { it.id })
        assertTrue(playback.isShuffled.first())
    }

    // the settings are read as they are, so Shuffle Off brings the list's order back, at the stored song.
    @Test
    fun aStoredShuffledQueue_withShuffleOff_comesBackInTheListsOrder() = scope.runTest {
        local.point = point(song = 3, index = 1, position = 4.seconds)
        local.order = PlayOrder(listOf(2, 3, 1, 5, 4).map(::songId), ShuffledBy.Songs)

        playback.restore()
        runCurrent()

        assertEquals((1..5).map(::songId), playback.queue.first().map { it.id })
        assertEquals(2, playback.queueIndex.first())
        assertEquals(4.seconds, playback.position.first())
        assertFalse(playback.isShuffled.first())
    }

    @Test
    fun anOrderWithoutTheStoredSong_isDropped_andANewOrderStartsFromIt() = scope.runTest {
        userData.setShuffle(Shuffle.SONGS)
        local.point = point(song = 3, index = 1, position = 4.seconds)
        local.order = PlayOrder(listOf(2, 1).map(::songId), ShuffledBy.Songs)

        playback.restore()
        runCurrent()

        val queue = playback.queue.first().map { it.id }
        assertEquals(songId(3), queue.first())
        assertEquals((1..5).map(::songId).toSet(), queue.toSet())
        assertEquals(4.seconds, playback.position.first())
    }

    // a song that is gone leaves the stored order, and the song now at its place loads.
    @Test
    fun aStoredSongThatIsGone_leavesTheOrder_andTheOneAtItsPlaceLoads() = scope.runTest {
        userData.setShuffle(Shuffle.SONGS)
        local.point = point(song = 3, index = 1, position = 4.seconds)
        local.order = PlayOrder(listOf(2, 3, 1, 5, 4).map(::songId), ShuffledBy.Songs)
        library.songs = library.songs.filterNot { it.id == SongId(3) }

        playback.restore()
        runCurrent()

        assertEquals(listOf(2, 1, 5, 4).map(::songId), playback.queue.first().map { it.id })
        assertEquals(songId(1), playback.currentItem.first()?.id)
        assertEquals(Duration.ZERO, playback.position.first())
    }

    @Test
    fun aResumption_givesTheStoredOrderToThePlayer() = scope.runTest {
        userData.setShuffle(Shuffle.SONGS)
        local.point = point(song = 3, index = 1, position = 4.seconds)
        local.order = PlayOrder(listOf(2, 3, 1, 5, 4).map(::songId), ShuffledBy.Songs)

        val resumed = playback.resumption()
        runCurrent()
        val items = resumed.get()
        player.setMediaItems(items.mediaItems, items.startIndex, items.startPositionMs)
        runCurrent()

        // Song 3 is at index 2 of the list, and song 1, at index 0, follows it in the stored order.
        assertEquals(2, items.startIndex)
        assertTrue(player.shuffleModeEnabled)
        assertEquals(0, player.currentTimeline.getNextWindowIndex(2, player.repeatMode, true))
    }

    private fun playTo(position: Duration, index: Int) {
        TestPlayerRunHelper.playUntilPosition(player, index, position.inWholeMilliseconds)
    }

    private fun point(song: Int, index: Int, position: Duration) = ResumePoint(source, songId(song), index, position)

    private fun songId(number: Int) = PlaybackItemId.Song(SongId(number.toLong()))

    private fun song(number: Int): Song {
        val file = File(folder.root, "$number.mp3")
        file.writeBytes(FixtureContent.Mp3(Mp3Tags.None, Mp3Stream(durationMs = 10_000)).bytes())
        return Song(
            id = SongId(number.toLong()),
            albumId = album.id,
            artistId = artist.id,
            title = "Song $number",
            trackNumber = number,
            duration = 10.seconds,
            uri = Uri.fromFile(file).toString(),
        )
    }
}

/** The player stops a little around the position it is told to reach. */
private val StoredAtLeast = 1.5.seconds

/** What owns the test's process lifecycle, which only drives its events. */
private object TestLifecycleOwner : LifecycleOwner {
    override val lifecycle: Lifecycle get() = error("The registry is the lifecycle")
}
