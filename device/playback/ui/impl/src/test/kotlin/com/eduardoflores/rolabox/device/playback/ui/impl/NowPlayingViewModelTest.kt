package com.eduardoflores.rolabox.device.playback.ui.impl

import arrow.core.left
import arrow.core.right
import com.eduardoflores.rolabox.common.testing.MainDispatcherRule
import com.eduardoflores.rolabox.device.library.api.ArtworkRef
import com.eduardoflores.rolabox.device.library.api.LibraryError
import com.eduardoflores.rolabox.device.library.api.SongId
import com.eduardoflores.rolabox.device.library.testing.FakeArtworkRepository
import com.eduardoflores.rolabox.device.playback.api.ItemDownload
import com.eduardoflores.rolabox.device.playback.api.PlaybackError
import com.eduardoflores.rolabox.device.playback.api.PlaybackItem
import com.eduardoflores.rolabox.device.playback.api.PlaybackItemId
import com.eduardoflores.rolabox.device.playback.api.RepeatMode
import com.eduardoflores.rolabox.device.playback.api.SkippedItems
import com.eduardoflores.rolabox.device.playback.testing.FakePlayback
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.testing.FakePodcastArtworkRepository
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NowPlayingViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val playback = FakePlayback()
    private val artwork = FakeArtworkRepository()
    private val episodeArtwork = FakePodcastArtworkRepository()

    private fun TestScope.observedViewModel() =
        NowPlayingViewModelImpl(playback, playback, artwork, episodeArtwork).also { viewModel ->
            backgroundScope.launch(mainDispatcherRule.testDispatcher) { viewModel.uiState.collect() }
        }

    @Test
    fun beforeAnythingIsObserved_isLoading() {
        assertEquals(
            NowPlayingUiState.Loading,
            NowPlayingViewModelImpl(playback, playback, artwork, episodeArtwork).uiState.value,
        )
    }

    @Test
    fun nothingLoaded_isNothingLoaded() = runTest {
        assertEquals(NowPlayingUiState.NothingLoaded, observedViewModel().uiState.value)
    }

    @Test
    fun aSong_isItsNamesItsPlaceInTheQueueAndItsPosition() = runTest {
        val viewModel = observedViewModel()

        playback.load(Queue, index = 2)
        playback.positionAt(1.minutes + 12.seconds)

        assertEquals(
            NowPlayingUiState.Playing(
                title = "Glasshouse",
                artist = "Maren Holt",
                album = "Paper Satellites",
                number = 3,
                count = 3,
                position = 1.minutes + 12.seconds,
                duration = 3.minutes + 41.seconds,
                volume = 50,
            ),
            viewModel.uiState.value,
        )
    }

    @Test
    fun aLONG_TITLE_isKeptWhole() = runTest {
        val viewModel = observedViewModel()

        playback.load(listOf(song(1, LONG_TITLE)), index = 0)

        assertEquals(LONG_TITLE, (viewModel.uiState.value as NowPlayingUiState.Playing).title)
    }

    // Shuffle and repeat

    @Test
    fun aShuffledQueue_andItsRepeatMode_areShown() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)
        val playing = { viewModel.uiState.value as NowPlayingUiState.Playing }
        assertEquals(false, playing().shuffled)
        assertEquals(RepeatMode.Off, playing().repeat)

        playback.order(shuffled = true, repeat = RepeatMode.One)

        assertEquals(true, playing().shuffled)
        assertEquals(RepeatMode.One, playing().repeat)
    }

    // Artwork

    private val NowPlayingViewModel.artwork get() = (uiState.value as NowPlayingUiState.Playing).artwork

    @Test
    fun aSongWithArtwork_showsIt() = runTest {
        artwork.covers[ArtworkRef(SongId(3))] = Blue.right()
        val viewModel = observedViewModel()

        playback.load(Queue, index = 2)

        assertEquals(Blue, viewModel.artwork)
        assertEquals(listOf(ArtworkRef(SongId(3))), artwork.loads)
    }

    // Episodes

    @Test
    fun anEpisode_showsItsOwnArtwork_andNeitherItsPlaceNorTheQueueIcons() = runTest {
        val episode = EpisodeId(7)
        episodeArtwork.artwork = mapOf(episode to Blue)
        val viewModel = observedViewModel()

        playback.load(
            listOf(PlaybackItem(PlaybackItemId.Episode(episode), "Episode", "The Daily", "NY Times", 30.minutes, null)),
            index = 0,
        )

        val playing = viewModel.uiState.value as NowPlayingUiState.Playing
        assertEquals(Blue, playing.artwork)
        assertTrue(playing.isEpisode)
        assertEquals(listOf(episode), episodeArtwork.observed)
        assertTrue(artwork.loads.isEmpty())
    }

    @Test
    fun anEpisodesArtworkThatArrives_replacesThePlaceholder() = runTest {
        val episode = EpisodeId(7)
        val viewModel = observedViewModel()
        playback.load(
            listOf(PlaybackItem(PlaybackItemId.Episode(episode), "Episode", "The Daily", "NY Times", 30.minutes, null)),
            index = 0,
        )
        assertNull(viewModel.artwork)

        episodeArtwork.artwork = mapOf(episode to Blue)

        assertEquals(Blue, viewModel.artwork)
    }

    @Test
    fun anEpisodeDownloading_showsWhatIsDownloaded_andSaysSo() = runTest {
        val viewModel = observedViewModel()
        playback.load(listOf(AnEpisode), index = 0)

        playback.downloadAt(ItemDownload.Downloading(0.38f))

        assertEquals(0.38f, viewModel.playing().downloaded)
        assertEquals(EpisodeTag.Downloading(38), viewModel.playing().tag)

        playback.downloadAt(ItemDownload.Waiting(0.996f))
        assertEquals(EpisodeTag.Downloading(99), viewModel.playing().tag)

        playback.downloadAt(ItemDownload.Done)
        assertEquals(1f, viewModel.playing().downloaded)
        assertNull(viewModel.playing().tag)
    }

    @Test
    fun anEpisodeWaiting_saysWhatFor_overTheDownload() = runTest {
        val viewModel = observedViewModel()
        playback.load(listOf(AnEpisode), index = 0)
        playback.downloadAt(ItemDownload.Waiting(0.38f))

        playback.waitingFor(PlaybackError.MobileDataOff)
        assertEquals(EpisodeTag.WaitingForWifi, viewModel.playing().tag)

        playback.waitingFor(PlaybackError.NoConnection)
        assertEquals(EpisodeTag.WaitingForConnection, viewModel.playing().tag)
        assertEquals(0.38f, viewModel.playing().downloaded)
    }

    @Test
    fun aDownloadThatFails_isSaidForAMoment_andTheBarLosesItsDownload() = runTest {
        val viewModel = observedViewModel()
        playback.load(listOf(AnEpisode), index = 0)
        playback.downloadAt(ItemDownload.Downloading(0.5f))

        playback.downloadAt(ItemDownload.Failed)

        assertTrue(viewModel.playing().downloadFailed)
        assertNull(viewModel.playing().downloaded)
        assertNull(viewModel.playing().tag)

        advanceTimeBy(DownloadFailedNotice + 1.seconds)

        assertFalse(viewModel.playing().downloadFailed)
    }

    @Test
    fun aSong_isNoEpisode() = runTest {
        val viewModel = observedViewModel()

        playback.load(Queue, index = 0)

        assertFalse((viewModel.uiState.value as NowPlayingUiState.Playing).isEpisode)
    }

    @Test
    fun aSongWithoutArtwork_hasNone_forThePlaceholder() = runTest {
        val viewModel = observedViewModel()

        playback.load(Queue, index = 2)

        assertNull(viewModel.artwork)
    }

    @Test
    fun artworkThatCantBeRead_isNone() = runTest {
        artwork.covers[ArtworkRef(SongId(3))] = LibraryError.FileUnreadable("content://song/3").left()
        val viewModel = observedViewModel()

        playback.load(Queue, index = 2)

        assertNull(viewModel.artwork)
    }

    @Test
    fun whileTheArtworkLoads_thereIsNone() = runTest {
        artwork.covers[ArtworkRef(SongId(3))] = Blue.right()
        val hold = CompletableDeferred<Unit>()
        artwork.hold = hold
        val viewModel = observedViewModel()

        playback.load(Queue, index = 2)
        assertNull(viewModel.artwork)

        hold.complete(Unit)
        assertEquals(Blue, viewModel.artwork)
    }

    @Test
    fun aCoverThatArrives_whileTheSongPlays_replacesThePlaceholder() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 2)
        assertNull(viewModel.artwork)

        // Downloaded for its album.
        artwork.covers[ArtworkRef(SongId(3))] = Blue.right()

        assertEquals(Blue, viewModel.artwork)
        assertEquals(listOf(ArtworkRef(SongId(3))), artwork.loads)
    }

    @Test
    fun whenTheSongChanges_theOldArtworkGoes_beforeTheNewOneLoads() = runTest {
        artwork.covers[ArtworkRef(SongId(1))] = Blue.right()
        artwork.covers[ArtworkRef(SongId(2))] = Red.right()
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)
        val hold = CompletableDeferred<Unit>()
        artwork.hold = hold

        playback.load(Queue, index = 1)
        assertNull(viewModel.artwork)

        hold.complete(Unit)
        assertEquals(Red, viewModel.artwork)
    }

    @Test
    fun whenTheSongChanges_toOneWithout_theOldArtworkGoes() = runTest {
        artwork.covers[ArtworkRef(SongId(1))] = Blue.right()
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)

        playback.load(Queue, index = 1)

        assertNull(viewModel.artwork)
    }

    @Test
    fun whileTheSongPlays_itsArtworkIsLoadedOnce() = runTest {
        artwork.covers[ArtworkRef(SongId(1))] = Blue.right()
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)

        playback.positionAt(30.seconds)
        playback.positionAt(31.seconds)

        assertEquals(Blue, viewModel.artwork)
        assertEquals(listOf(ArtworkRef(SongId(1))), artwork.loads)
    }

    @Test
    fun whenTheSongChanges_theStateFollowsAtItsStart() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)
        playback.positionAt(30.seconds)

        playback.load(Queue, index = 1)

        val state = viewModel.uiState.value as NowPlayingUiState.Playing
        assertEquals("Coastline", state.title)
        assertEquals(2, state.number)
        assertEquals(0.seconds, state.position)
    }

    @Test
    fun thePosition_isKeptWithinTheSong() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)

        playback.positionAt(10.minutes)

        assertEquals(1f, (viewModel.uiState.value as NowPlayingUiState.Playing).progress)
        assertEquals(Queue[0].duration, (viewModel.uiState.value as NowPlayingUiState.Playing).position)
    }

    @Test
    fun whenTheQueueEnds_isNothingLoaded() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)

        playback.unload()

        assertEquals(NowPlayingUiState.NothingLoaded, viewModel.uiState.value)
    }

    @Test
    fun aSkip_isShownWithTheTitleTheOthersAndWhy_untilItsTimeIsOver() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 1)

        playback.skippedItems(SkippedItems(Queue[0], PlaybackError.Unplayable.Damaged, count = 3))

        assertEquals(
            SkippedSongs(Queue[0].title, others = 2, SkipReason.Damaged),
            (viewModel.uiState.value as NowPlayingUiState.Playing).skipped,
        )

        playback.skippedItems(null)

        assertEquals(null, (viewModel.uiState.value as NowPlayingUiState.Playing).skipped)
    }

    @Test
    fun eachKindOfError_hasItsReason() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 1)
        val reasons = mapOf(
            PlaybackError.Unplayable.Missing to SkipReason.Missing,
            PlaybackError.Unplayable.Damaged to SkipReason.Damaged,
            PlaybackError.Unplayable.Unsupported to SkipReason.Unsupported,
            PlaybackError.Unplayable.Protected to SkipReason.Protected,
            PlaybackError.Unplayable.Unreadable to SkipReason.Unreadable,
            PlaybackError.Unplayable.Refused to SkipReason.Refused,
            PlaybackError.Unplayable.EngineFailed to SkipReason.Unknown,
        )

        reasons.forEach { (error, reason) ->
            playback.skippedItems(SkippedItems(Queue[0], error, count = 1))

            assertEquals(reason, (viewModel.uiState.value as NowPlayingUiState.Playing).skipped?.reason)
        }
    }

    @Test
    fun whenNothingLeftCanBePlayed_saysSo() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)

        playback.queueStopped(SkippedItems(Queue[2], PlaybackError.Unplayable.Unsupported, count = 3))

        assertEquals(
            NowPlayingUiState.NothingLeftToPlay(SkippedSongs(Queue[2].title, others = 2, SkipReason.Unsupported)),
            viewModel.uiState.value,
        )
    }

    @Test
    fun theProgress_isThePositionOverTheDuration() {
        val playing = NowPlayingUiState.Playing("t", "a", "b", 1, 1, position = 1.minutes, duration = 4.minutes)

        assertEquals(0.25f, playing.progress)
    }

    @Test
    fun aSongWithoutLength_isAtTheStart() {
        val playing = NowPlayingUiState.Playing("t", "a", "b", 1, 1, position = 0.seconds, duration = 0.seconds)

        assertEquals(0f, playing.progress)
    }

    /** In scrub at 1:00 of an item of 30 minutes. */
    private fun TestScope.scrubbingViewModelOf(id: PlaybackItemId) = observedViewModel().also {
        playback.load(listOf(PlaybackItem(id, "Long", "Artist", "Album", 30.minutes, null)), index = 0)
        playback.positionAt(1.minutes)
        it.onCenter()
    }

    private fun TestScope.scrubbingViewModel(position: Duration = 1.minutes) = observedViewModel().also {
        playback.load(Queue, index = 2)
        playback.positionAt(position)
        it.onCenter()
    }

    private fun NowPlayingViewModel.playing() = uiState.value as NowPlayingUiState.Playing

    @Test
    fun center_entersScrub() = runTest {
        val viewModel = scrubbingViewModel()

        assertEquals(NowPlayingMode.Scrub, viewModel.playing().mode)
    }

    @Test
    fun center_withNothingLoaded_doesNothing() = runTest {
        val viewModel = observedViewModel()

        viewModel.onCenter()

        assertEquals(NowPlayingUiState.NothingLoaded, viewModel.uiState.value)
    }

    @Test
    fun inScrub_aTurnMovesTheMarkerOneStepPerWheelStep_andDoesNotSeek() = runTest {
        val viewModel = scrubbingViewModel()

        viewModel.onTurn(3)

        assertEquals(1.minutes + FineStep * 3, viewModel.playing().position)
        assertEquals(emptyList<Duration>(), playback.seekCalls)
        assertEquals(emptyList<Int>(), playback.volumeStepCalls)
        assertEquals(NowPlayingMode.Scrub, viewModel.playing().mode)
    }

    @Test
    fun inScrub_aTurnCounterClockwiseMovesTheMarkerBackward() = runTest {
        val viewModel = scrubbingViewModel()

        viewModel.onTurn(-2)

        assertEquals(1.minutes - FineStep * 2, viewModel.playing().position)
    }

    @Test
    fun inScrub_turnsAddUp() = runTest {
        val viewModel = scrubbingViewModel()

        viewModel.onTurn(3)
        viewModel.onTurn(-1)

        assertEquals(1.minutes + FineStep * 2, viewModel.playing().position)
    }

    @Test
    fun inScrub_ofAnEpisode_aSlowTurnIsFine_andAFastOneIsAShareOfIt() = runTest {
        val viewModel = scrubbingViewModelOf(PlaybackItemId.Episode(EpisodeId(3)))

        viewModel.onTurn(1)
        assertEquals(1.minutes + 2.seconds, viewModel.playing().position)
        viewModel.onTurn(6)

        // 6 of the 240 fast steps that cross 30 minutes.
        assertEquals(1.minutes + 2.seconds + 45.seconds, viewModel.playing().position)
        assertEquals(emptyList<Duration>(), playback.seekCalls)
    }

    @Test
    fun inScrub_aSongAsLongAsAnEpisode_movesAsTheEpisodeDoes() = runTest {
        val viewModel = scrubbingViewModelOf(PlaybackItemId.Song(SongId(3)))

        viewModel.onTurn(1)
        viewModel.onTurn(6)

        assertEquals(1.minutes + 47.seconds, viewModel.playing().position)
    }

    @Test
    fun inScrub_beforeATurn_theBarFollowsTheSong() = runTest {
        val viewModel = scrubbingViewModel()

        playback.positionAt(1.minutes + 10.seconds)

        assertEquals(1.minutes + 10.seconds, viewModel.playing().position)
    }

    @Test
    fun inScrub_afterATurn_theMarkerStaysWhileTheSongPlays() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(1)

        playback.positionAt(1.minutes + 30.seconds)

        assertEquals(1.minutes + FineStep, viewModel.playing().position)
    }

    @Test
    fun inScrub_theMarkerStopsAtTheStart() = runTest {
        val viewModel = scrubbingViewModel(position = 2.seconds)

        viewModel.onTurn(-10)

        assertEquals(Duration.ZERO, viewModel.playing().position)
    }

    @Test
    fun inScrub_theMarkerStopsAtTheEnd() = runTest {
        val viewModel = scrubbingViewModel(position = Queue[2].duration - 1.seconds)

        viewModel.onTurn(10)

        assertEquals(Queue[2].duration, viewModel.playing().position)
    }

    @Test
    fun centerAgain_seeksToTheMarkerAndLeavesScrub() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(4)

        viewModel.onCenter()

        assertEquals(listOf(1.minutes + FineStep * 4), playback.seekCalls)
        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
    }

    @Test
    fun centerAgain_isNotAcceptedASecondTimeByTheTimer() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(4)
        viewModel.onCenter()

        advanceTimeBy(ScrubIdle + 1.milliseconds)

        assertEquals(listOf(1.minutes + FineStep * 4), playback.seekCalls)
    }

    @Test
    fun centerAgain_withoutATurn_leavesScrubAndDoesNotSeek() = runTest {
        val viewModel = scrubbingViewModel()

        viewModel.onCenter()

        assertEquals(emptyList<Duration>(), playback.seekCalls)
        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
    }

    @Test
    fun scrub_isAcceptedAfterThreeSecondsWithoutATurn() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(1)

        advanceTimeBy(ScrubIdle - 1.milliseconds)
        assertEquals(NowPlayingMode.Scrub, viewModel.playing().mode)
        assertEquals(emptyList<Duration>(), playback.seekCalls)
        advanceTimeBy(2.milliseconds)

        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
        assertEquals(listOf(1.minutes + FineStep), playback.seekCalls)
    }

    @Test
    fun scrubWithoutATurn_endsAfterThreeSecondsFromCenter_andDoesNotSeek() = runTest {
        val viewModel = scrubbingViewModel()

        advanceTimeBy(ScrubIdle + 1.milliseconds)

        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
        assertEquals(emptyList<Duration>(), playback.seekCalls)
    }

    @Test
    fun aTurn_restartsTheScrubTimer() = runTest {
        val viewModel = scrubbingViewModel()
        advanceTimeBy(ScrubIdle - 1.seconds)

        viewModel.onTurn(1)
        advanceTimeBy(ScrubIdle - 1.seconds)

        assertEquals(NowPlayingMode.Scrub, viewModel.playing().mode)
        advanceTimeBy(2.seconds)
        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
    }

    @Test
    fun menu_leavesScrubWithoutSeeking_andTheBarShowsTheSongAgain() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(20)

        viewModel.onMenu()
        advanceTimeBy(ScrubIdle + 1.milliseconds)

        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
        assertEquals(1.minutes, viewModel.playing().position)
        assertEquals(emptyList<Duration>(), playback.seekCalls)
    }

    @Test
    fun menu_outsideScrub_doesNothing() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)
        viewModel.onTurn(1)

        viewModel.onMenu()

        assertEquals(NowPlayingMode.Volume, viewModel.playing().mode)
    }

    @Test
    fun theAppGoingToTheBackground_leavesScrubWithoutSeeking_andItsWaitNeverSeeks() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(20)

        viewModel.onBackground()
        advanceTimeBy(ScrubIdle + 1.milliseconds)

        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
        assertEquals(1.minutes, viewModel.playing().position)
        assertEquals(emptyList<Duration>(), playback.seekCalls)
    }

    @Test
    fun theAppGoingToTheBackground_outsideScrub_doesNothing() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)
        viewModel.onTurn(1)

        viewModel.onBackground()

        assertEquals(NowPlayingMode.Volume, viewModel.playing().mode)
    }

    @Test
    fun aNewScrub_startsFromTheSong_notFromTheLastMarker() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(20)
        viewModel.onMenu()

        viewModel.onCenter()
        viewModel.onTurn(1)

        assertEquals(1.minutes + FineStep, viewModel.playing().position)
    }

    @Test
    fun theSongChangesInScrub_scrubEnds_andTheMarkerIsNotSought() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(20)

        playback.load(Queue, index = 1)

        assertEquals(emptyList<Duration>(), playback.seekCalls)
        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
        assertEquals(Duration.ZERO, viewModel.playing().position)
    }

    @Test
    fun theSongChangesInScrub_theScrubTimerDoesNotSeekLater() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(20)
        playback.load(Queue, index = 1)

        advanceTimeBy(ScrubIdle + 1.seconds)

        assertEquals(emptyList<Duration>(), playback.seekCalls)
        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
    }

    @Test
    fun theSongStartsAgainInScrub_scrubEnds_andTheMarkerIsNotSought() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(20)

        playback.restarted()
        advanceTimeBy(ScrubIdle + 1.seconds)

        assertEquals(emptyList<Duration>(), playback.seekCalls)
        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
        assertEquals("Glasshouse", viewModel.playing().title)
        assertEquals(Duration.ZERO, viewModel.playing().position)
    }

    @Test
    fun aScrubAfterTheSongStartedAgain_isSoughtAsAnyOther() = runTest {
        val viewModel = scrubbingViewModel()
        playback.restarted()

        viewModel.onCenter()
        viewModel.onTurn(4)
        viewModel.onCenter()

        assertEquals(listOf(FineStep * 4), playback.seekCalls)
    }

    @Test
    fun aPlaybackButton_leavesScrubWithoutSeeking_alsoWhenNothingStarts() = runTest {
        val viewModel = scrubbingViewModel()
        viewModel.onTurn(20)

        viewModel.onPlaybackButton()
        advanceTimeBy(ScrubIdle + 1.milliseconds)

        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
        assertEquals(1.minutes, viewModel.playing().position)
        assertEquals(emptyList<Duration>(), playback.seekCalls)
    }

    @Test
    fun aPlaybackButton_outsideScrub_doesNothing() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)
        viewModel.onTurn(1)

        viewModel.onPlaybackButton()

        assertEquals(NowPlayingMode.Volume, viewModel.playing().mode)
    }

    @Test
    fun outsideScrub_aTurnChangesTheVolumeByItsStepsAndShowsIt() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)

        viewModel.onTurn(3)
        playback.volumeAt(62)

        assertEquals(listOf(3), playback.volumeStepCalls)
        assertEquals(emptyList<Duration>(), playback.seekCalls)
        assertEquals(NowPlayingMode.Volume, viewModel.playing().mode)
        assertEquals(62, viewModel.playing().volume)
    }

    @Test
    fun outsideScrub_eachTurnAsksForItsOwnSteps_downIncluded() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)

        viewModel.onTurn(2)
        viewModel.onTurn(-5)

        assertEquals(listOf(2, -5), playback.volumeStepCalls)
    }

    @Test
    fun withNothingLoaded_aTurnChangesNothing() = runTest {
        val viewModel = observedViewModel()

        viewModel.onTurn(1)

        assertEquals(emptyList<Int>(), playback.volumeStepCalls)
        assertEquals(NowPlayingUiState.NothingLoaded, viewModel.uiState.value)
    }

    @Test
    fun theVolume_returnsToTheTimeAfterTwoSeconds() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)
        viewModel.onTurn(1)

        advanceTimeBy(VolumeIdle - 1.milliseconds)
        assertEquals(NowPlayingMode.Volume, viewModel.playing().mode)
        advanceTimeBy(2.milliseconds)

        assertEquals(NowPlayingMode.Time, viewModel.playing().mode)
    }

    @Test
    fun aTurn_restartsTheVolumeTimer() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)
        viewModel.onTurn(1)
        advanceTimeBy(VolumeIdle - 1.seconds)

        viewModel.onTurn(1)
        advanceTimeBy(VolumeIdle - 1.seconds)

        assertEquals(NowPlayingMode.Volume, viewModel.playing().mode)
    }

    @Test
    fun centerWhileTheVolumeShows_entersScrubInTime() = runTest {
        val viewModel = observedViewModel()
        playback.load(Queue, index = 0)
        viewModel.onTurn(1)

        viewModel.onCenter()
        advanceTimeBy(VolumeIdle + 1.milliseconds)

        // The volume timer is gone: only scrub's own timer is left, so scrub is still on.
        assertEquals(NowPlayingMode.Scrub, viewModel.playing().mode)
    }

    @Test
    fun theVolumeBar_isTheLevelOverOneHundred() {
        val playing = NowPlayingUiState.Playing("t", "a", "b", 1, 1, 1.minutes, 4.minutes, volume = 62)

        assertEquals(0.62f, playing.volumeFraction)
    }

    private companion object {
        const val LONG_TITLE = "The Unreasonably Long Name of a Song That Will Never Fit on a Small Display"

        fun song(id: Long, title: String, duration: Duration = 3.minutes + 41.seconds) = PlaybackItem(
            PlaybackItemId.Song(SongId(id)),
            title,
            "Maren Holt",
            "Paper Satellites",
            duration,
            ArtworkRef(SongId(id)),
        )

        val Blue = FakeArtworkRepository.solid(0xFF0000FF.toInt())
        val Red = FakeArtworkRepository.solid(0xFFFF0000.toInt())

        val Queue = listOf(song(1, "Dial Tone"), song(2, "Coastline"), song(3, "Glasshouse"))
        val AnEpisode =
            PlaybackItem(PlaybackItemId.Episode(EpisodeId(3)), "Episode", "The Daily", "NY Times", 30.minutes, null)
    }
}
