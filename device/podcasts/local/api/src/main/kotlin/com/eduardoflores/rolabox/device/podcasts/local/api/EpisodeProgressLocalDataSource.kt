package com.eduardoflores.rolabox.device.podcasts.local.api

import arrow.core.Either
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.api.PodcastError
import com.eduardoflores.rolabox.device.podcasts.api.SyncedEpisodeProgress
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow

/**
 * The progress of each episode, in a table apart from the episodes', so reading a feed again never touches it, and
 * kept by what names the episode across phones, so it can arrive by sync before its show does. It is read with its
 * episode, in [EpisodeRecord.progress].
 */
interface EpisodeProgressLocalDataSource {
    /**
     * Replaces the episode's progress, which is then waiting to be uploaded. An episode that was played stays played,
     * and its `lastPlayedAt` is always after the one it replaces, even one from a phone whose clock is ahead. Returns
     * [PodcastError.EpisodeNotFound] when there is no such episode.
     */
    suspend fun setProgress(episodeId: EpisodeId, progress: ProgressRecord): Either<PodcastError, Unit>

    /**
     * The episode whose progress is the most recent, when the library has it, it is started and not played, and that
     * progress came from another phone. `null` otherwise: an older one is never given in its place.
     */
    fun observeLastListenedElsewhere(): Flow<Either<PodcastError, EpisodeId?>>

    /** The episode's position when it came from another phone and the episode isn't played, `null` otherwise. */
    fun observePositionElsewhere(episodeId: EpisodeId): Flow<Either<PodcastError, Duration?>>

    /**
     * Starts a sync for the user [userId], and returns the server's time up to which their progress was read, `null`
     * when it never was. For another user than the last one, every progress is waiting to be uploaded again.
     */
    suspend fun startProgressSync(userId: String): Either<PodcastError, SyncTimestamp?>

    /** Stores that the progress of the user of the last [startProgressSync] was read up to [readUpTo]. */
    suspend fun setProgressReadUpTo(readUpTo: SyncTimestamp): Either<PodcastError, Unit>

    /** The progress waiting to be uploaded. */
    suspend fun getPendingProgress(): Either<PodcastError, SyncedEpisodeProgress>

    /**
     * Applies [remote], what the cloud holds, in one transaction, resolving each field with last-write-wins against
     * what is stored at that moment. A progress that then is what the cloud holds is no longer waiting to be
     * uploaded, and one that isn't, such as one stored while the sync ran, is. One of an episode the library hasn't is
     * kept, for when its show joins.
     */
    suspend fun applySyncedProgress(remote: SyncedEpisodeProgress): Either<PodcastError, Unit>
}
