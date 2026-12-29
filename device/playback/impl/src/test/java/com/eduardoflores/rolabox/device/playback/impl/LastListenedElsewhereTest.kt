package com.eduardoflores.rolabox.device.playback.impl

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.test.utils.FakeClock
import androidx.media3.test.utils.robolectric.ShadowMediaCodecConfig
import androidx.media3.test.utils.robolectric.TestPlayerRunHelper
import androidx.test.core.app.ApplicationProvider
import arrow.core.right
import com.eduardoflores.rolabox.common.testing.FakeNonFatalReport
import com.eduardoflores.rolabox.common.userdata.testing.FakeUserDataRepository
import com.eduardoflores.rolabox.device.library.testing.FakeArtworkRepository
import com.eduardoflores.rolabox.device.library.testing.FakeLibraryRepository
import com.eduardoflores.rolabox.device.library.testing.audio.FixtureContent
import com.eduardoflores.rolabox.device.library.testing.audio.Mp3Stream
import com.eduardoflores.rolabox.device.library.testing.audio.Mp3Tags
import com.eduardoflores.rolabox.device.playback.api.PlaybackItemId
import com.eduardoflores.rolabox.device.playback.api.PlaybackSource
import com.eduardoflores.rolabox.device.playback.local.api.ResumePoint
import com.eduardoflores.rolabox.device.playback.testing.FakePlaybackLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.api.Episode
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.testing.FakeEpisodeProgressRepository
import com.eduardoflores.rolabox.device.podcasts.testing.FakePodcastArtworkRepository
import com.eduardoflores.rolabox.device.podcasts.testing.FakePodcastsRepository
import com.eduardoflores.rolabox.device.podcasts.testing.PodcastSamples
import java.io.File
import kotlin.coroutines.ContinuationInterceptor
import kotlin.math.abs
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * What was listened to on the user's other phones, as sync brings it, with the app in front. The player is a real
 * [ExoPlayer] with Media3's fake clock, playing an MP3 as an episode's audio, behind [MediaPlayback].
 */
@RunWith(RobolectricTestRunner::class)
@OptIn(UnstableApi::class, ExperimentalCoroutinesApi::class)
class LastListenedElsewhereTest {
    @get:Rule
    val codecs: ShadowMediaCodecConfig = ShadowMediaCodecConfig.withAllDefaultSupportedCodecs()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = TestScope()
    private val podcasts = FakePodcastsRepository()
    private val progress = FakeEpisodeProgressRepository()
    private val local = FakePlaybackLocalDataSource()
    private val userData = FakeUserDataRepository()
    private val downloader = FakeEpisodeDownloader()
    private lateinit var episode: Episode
    private lateinit var player: ExoPlayer
    private lateinit var playback: MediaPlayback
    private val app = LifecycleRegistry.createUnsafe(TestLifecycleOwner)

    @Before
    fun setUp() {
        val file = File(folder.root, "episode.mp3")
        file.writeBytes(FixtureContent.Mp3(Mp3Tags.None, Mp3Stream(durationMs = LENGTH_MS)).bytes())
        episode =
            PodcastSamples.unplayed.copy(audioUrl = Uri.fromFile(file).toString(), length = LENGTH_MS.milliseconds)
        podcasts.owners = PodcastSamples.owners
        podcasts.shows = PodcastSamples.shows
        podcasts.episodes = listOf(episode, episode.copy(id = OTHER))
        player = buildPlayer(context) {
            setClock(FakeClock(true))
            setStuckBufferingDetectionTimeoutMs(Int.MAX_VALUE)
            setStuckPlayingDetectionTimeoutMs(Int.MAX_VALUE)
            setStuckPlayingNotEndingTimeoutMs(Int.MAX_VALUE)
            setStuckSuppressedDetectionTimeoutMs(Int.MAX_VALUE)
        }
        val dispatcher = scope.coroutineContext[ContinuationInterceptor] as CoroutineDispatcher
        val connection = object : PlayerConnection {
            override val dispatcher = dispatcher

            override suspend fun player() = player.right()
        }
        playback = MediaPlayback(
            FakeLibraryRepository(),
            connection,
            PhoneVolume(context),
            local,
            scope.backgroundScope,
            scope.testScheduler.timeSource,
            FakeArtworkRepository(),
            userData,
            PlayOrders(Random(0)),
            FakeNonFatalReport(),
            Podcasts(podcasts, progress, FakePodcastArtworkRepository()),
            downloader,
        )
        RestoreOnForeground(playback, scope.backgroundScope) { app }.onProcessStart()
    }

    @After
    fun tearDown() {
        player.release()
    }

    @Test
    fun withNothingLoaded_theEpisodeIsLoadedPaused_whereTheOtherPhoneLeftIt() = scope.runTest {
        listenedElsewhere(25.seconds)

        open()

        assertEquals(item, playback.currentItem.first()?.id)
        assertFalse(player.playWhenReady)
        assertNear(25.seconds, player.currentPosition.milliseconds)
        assertEquals(item, local.point?.item)
    }

    // Sync takes a moment after the app comes to the front, and so does the feed of a show followed elsewhere.
    @Test
    fun theEpisode_isLoaded_whenItArrivesWithTheAppOpen() = scope.runTest {
        open()
        assertNull(playback.currentItem.first())

        listenedElsewhere(25.seconds)
        tick()

        assertEquals(item, playback.currentItem.first()?.id)
        assertFalse(player.playWhenReady)
    }

    @Test
    fun whatWasStoredHere_stays() = scope.runTest {
        local.point = ResumePoint(PlaybackSource.Episode(OTHER), PlaybackItemId.Episode(OTHER), 0, 5.seconds)
        listenedElsewhere(25.seconds)

        open()

        assertEquals(PlaybackItemId.Episode(OTHER), playback.currentItem.first()?.id)
    }

    @Test
    fun whatPlaysHere_stays_andPlaysOn() = scope.runTest {
        open()
        playback.play(PlaybackSource.Episode(OTHER), PlaybackItemId.Episode(OTHER))

        listenedElsewhere(25.seconds)
        tick()

        assertEquals(PlaybackItemId.Episode(OTHER), playback.currentItem.first()?.id)
        assertTrue(player.playWhenReady)
    }

    @Test
    fun withTheAppInTheBackground_nothingIsLoaded_untilItIsOpenedAgain() = scope.runTest {
        open()
        close()

        listenedElsewhere(25.seconds)
        tick()
        assertEquals(0, player.mediaItemCount)

        open()
        assertEquals(item, playback.currentItem.first()?.id)
    }

    @Test
    fun theSameEpisodePausedHere_goesOnToWhereTheOtherPhoneLeftIt() = scope.runTest {
        open()
        playback.play(source, item)
        TestPlayerRunHelper.playUntilPosition(player, 0, 3.seconds.inWholeMilliseconds)
        tick()
        playback.pause()
        tick()

        listenedElsewhere(25.seconds)
        tick()

        assertNear(25.seconds, player.currentPosition.milliseconds)
        assertNear(25.seconds, playback.position.first())
        assertFalse(player.playWhenReady)
    }

    @Test
    fun theSameEpisodePlayingHere_isNotMoved() = scope.runTest {
        open()
        playback.play(source, item)
        ready()

        listenedElsewhere(25.seconds)
        tick()

        assertTrue(player.currentPosition < 10.seconds.inWholeMilliseconds)
        assertTrue(player.playWhenReady)
    }

    // Storing where it was loaded would be the latest position, over where the other phone is by now.
    @Test
    fun openingAndClosingTheApp_storesNoPosition() = scope.runTest {
        listenedElsewhere(25.seconds)

        open()
        close()
        playback.onServiceStopping(player)
        tick()

        assertEquals(emptyList<Boolean>(), progress.settled)
    }

    @Test
    fun aRestoredEpisodeMovedHere_isStored() = scope.runTest {
        listenedElsewhere(25.seconds)
        open()

        playback.seekTo(10.seconds)
        close()

        assertNear(10.seconds, progress.positions.getValue(episode.id))
        assertEquals(true, progress.settled.last())
    }

    @Test
    fun positions_areSettled_onceItPauses_andNotWhileItPlays() = scope.runTest {
        playback.play(source, item)
        ready()
        tick()
        assertFalse(progress.settled.any { it })

        playback.pause()
        tick()

        assertEquals(true, progress.settled.last())
    }

    // Playing another one is where the first was left, however soon after the last time it was stored.
    @Test
    fun playingAnotherEpisode_storesWhereTheFirstWas_settled() = scope.runTest {
        playback.play(source, item)
        ready()
        player.seekTo(20.seconds.inWholeMilliseconds)

        playback.play(PlaybackSource.Episode(OTHER), PlaybackItemId.Episode(OTHER))
        tick()

        assertNear(20.seconds, progress.positions.getValue(episode.id))
        assertTrue(progress.settled.any { it })
    }

    private fun listenedElsewhere(position: Duration) {
        progress.positions[episode.id] = position
        progress.positionsElsewhere.value = mapOf(episode.id to position)
        progress.lastListenedElsewhere.value = episode.id
    }

    private fun TestScope.open() {
        app.handleLifecycleEvent(Lifecycle.Event.ON_START)
        tick()
    }

    private fun TestScope.close() {
        app.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        tick()
    }

    private object TestLifecycleOwner : LifecycleOwner {
        override val lifecycle: Lifecycle get() = error("Not used")
    }

    private val source get() = PlaybackSource.Episode(episode.id)

    private val item get() = PlaybackItemId.Episode(episode.id)

    private fun ready() {
        TestPlayerRunHelper.run(player).untilState(Player.STATE_READY)
    }

    private fun TestScope.tick() {
        shadowOf(Looper.getMainLooper()).idle()
        advanceTimeBy(Tick)
        runCurrent()
    }

    private fun assertNear(expected: Duration, actual: Duration) {
        assertTrue("Expected $expected, was $actual", abs((actual - expected).inWholeMilliseconds) <= NEAR_MS)
    }

    private companion object {
        const val LENGTH_MS = 45_000
        const val NEAR_MS = 150
        val OTHER = EpisodeId(998)
    }
}
