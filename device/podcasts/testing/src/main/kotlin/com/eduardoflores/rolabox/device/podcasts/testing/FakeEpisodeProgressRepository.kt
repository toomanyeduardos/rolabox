package com.eduardoflores.rolabox.device.podcasts.testing

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeProgressRepository
import com.eduardoflores.rolabox.device.podcasts.api.PodcastError
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Positions that tests set in [positions] and read back. It keeps what playback stores, and doesn't decide played:
 * [ended] records the episodes that played to their end. [error] makes every call return it.
 */
@Singleton
class FakeEpisodeProgressRepository @Inject constructor() : EpisodeProgressRepository {
    val positions = mutableMapOf<EpisodeId, Duration>()

    /** What [observePositionElsewhere] gives, by episode. Storing a position here takes the episode out of it. */
    val positionsElsewhere = MutableStateFlow<Map<EpisodeId, Duration>>(emptyMap())

    /** What [observeLastListenedElsewhere] gives. */
    val lastListenedElsewhere = MutableStateFlow<EpisodeId?>(null)

    /** Whether each position was stored as settled, in order. */
    val settled = mutableListOf<Boolean>()

    /** The last length each episode's position was stored with. */
    val lengths = mutableMapOf<EpisodeId, Duration?>()

    val ended = mutableSetOf<EpisodeId>()

    var error: PodcastError? = null

    override suspend fun getPosition(episodeId: EpisodeId): Either<PodcastError, Duration> =
        error?.left() ?: (positions[episodeId] ?: Duration.ZERO).right()

    override suspend fun setPosition(
        episodeId: EpisodeId,
        position: Duration,
        length: Duration?,
        settled: Boolean,
    ): Either<PodcastError, Unit> = error?.left() ?: run {
        positions[episodeId] = position
        positionsElsewhere.update { it - episodeId }
        lengths[episodeId] = length
        this.settled += settled
        Unit.right()
    }

    override suspend fun setEnded(episodeId: EpisodeId, length: Duration?): Either<PodcastError, Unit> =
        error?.left() ?: run {
            ended += episodeId
            length?.let { positions[episodeId] = it }
            lengths[episodeId] = length
            Unit.right()
        }

    override fun observePositionElsewhere(episodeId: EpisodeId): Flow<Either<PodcastError, Duration?>> =
        positionsElsewhere.map { error?.left() ?: it[episodeId].right() }.distinctUntilChanged()

    override fun observeLastListenedElsewhere(): Flow<Either<PodcastError, EpisodeId?>> =
        lastListenedElsewhere.map { error?.left() ?: it.right() }
}
