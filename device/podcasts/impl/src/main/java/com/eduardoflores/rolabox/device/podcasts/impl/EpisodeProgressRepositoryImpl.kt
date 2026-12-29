package com.eduardoflores.rolabox.device.podcasts.impl

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.left
import arrow.core.right
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeProgressRepository
import com.eduardoflores.rolabox.device.podcasts.api.PodcastError
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeProgressLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeRecord
import com.eduardoflores.rolabox.device.podcasts.local.api.PodcastsLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.local.api.ProgressRecord
import java.time.Clock
import javax.inject.Inject
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow

/** Positions, and the rule of played, which is the podcasts part's alone. */
internal class EpisodeProgressRepositoryImpl @Inject constructor(
    private val episodes: PodcastsLocalDataSource,
    private val progress: EpisodeProgressLocalDataSource,
    private val clock: Clock,
    private val settling: ProgressSettled,
) : EpisodeProgressRepository {
    override suspend fun getPosition(episodeId: EpisodeId): Either<PodcastError, Duration> =
        episode(episodeId).map { it.position }

    override suspend fun setPosition(
        episodeId: EpisodeId,
        position: Duration,
        length: Duration?,
        settled: Boolean,
    ): Either<PodcastError, Unit> = episode(episodeId).flatMap { episode ->
        val stored = position.coerceAtLeast(Duration.ZERO)
        val playerLength = length ?: episode.progress?.playerLength
        // Played stays played: a position back at the start doesn't clear it.
        val played = episode.progress?.isPlayed == true || reachesPlayed(stored, playerLength ?: episode.feedLength)
        store(episode, ProgressRecord(stored, played, playerLength, clock.instant()), settled)
    }

    override suspend fun setEnded(episodeId: EpisodeId, length: Duration?): Either<PodcastError, Unit> =
        episode(episodeId).flatMap { episode ->
            val playerLength = length ?: episode.progress?.playerLength
            val end = playerLength ?: episode.feedLength ?: episode.position
            store(episode, ProgressRecord(end, isPlayed = true, playerLength, clock.instant()), settled = true)
        }

    override fun observePositionElsewhere(episodeId: EpisodeId): Flow<Either<PodcastError, Duration?>> =
        progress.observePositionElsewhere(episodeId)

    override fun observeLastListenedElsewhere(): Flow<Either<PodcastError, EpisodeId?>> =
        progress.observeLastListenedElsewhere()

    // What is stored already isn't stored again: its time would be later than that of a newer position another phone
    // stored, though nothing was listened to here.
    private suspend fun store(
        episode: EpisodeRecord,
        record: ProgressRecord,
        settled: Boolean,
    ): Either<PodcastError, Unit> {
        val changed = episode.progress?.copy(lastPlayedAt = record.lastPlayedAt) != record
        val stored = if (changed) progress.setProgress(episode.id, record) else Unit.right()
        return stored.onRight { settling.onStored(changed, settled) }
    }

    private suspend fun episode(episodeId: EpisodeId): Either<PodcastError, EpisodeRecord> =
        episodes.getEpisode(episodeId).flatMap { it?.right() ?: PodcastError.EpisodeNotFound(episodeId).left() }
}
