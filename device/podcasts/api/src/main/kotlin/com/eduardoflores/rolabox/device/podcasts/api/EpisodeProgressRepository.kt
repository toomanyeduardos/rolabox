package com.eduardoflores.rolabox.device.podcasts.api

import arrow.core.Either
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow

/**
 * Where each episode is, kept by the podcasts part and written by playback. It decides played: an
 * episode is played once its position reaches 90% of its length, or it ends, and stays played. It syncs, so a position
 * can change without playback here.
 */
interface EpisodeProgressRepository {
    /** The position the episode resumes from: zero when it was never started. */
    suspend fun getPosition(episodeId: EpisodeId): Either<PodcastError, Duration>

    /**
     * Stores the [position], with the [length] the player knows, which replaces the feed's. With no length known,
     * neither the player's nor the feed's, a position never makes the episode played: only its end does. A position
     * that isn't [settled], such as each one stored while the episode plays, doesn't ask for a sync.
     */
    suspend fun setPosition(
        episodeId: EpisodeId,
        position: Duration,
        length: Duration?,
        settled: Boolean = true,
    ): Either<PodcastError, Unit>

    /** The episode played to its end: it is played, and its position is the end. */
    suspend fun setEnded(episodeId: EpisodeId, length: Duration?): Either<PodcastError, Unit>

    /**
     * The episode's position when another phone stored it, and it isn't played. `null` when this phone did, so what
     * playback stores never comes back to it. A `Left` ends the flow.
     */
    fun observePositionElsewhere(episodeId: EpisodeId): Flow<Either<PodcastError, Duration?>>

    /**
     * The episode the user listened to last, on any phone, when it was another one, the library has it, and it isn't
     * played. `null` otherwise. A `Left` ends the flow.
     */
    fun observeLastListenedElsewhere(): Flow<Either<PodcastError, EpisodeId?>>
}
