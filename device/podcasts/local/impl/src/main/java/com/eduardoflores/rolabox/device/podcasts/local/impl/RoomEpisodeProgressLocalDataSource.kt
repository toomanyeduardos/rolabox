package com.eduardoflores.rolabox.device.podcasts.local.impl

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.left
import arrow.core.right
import com.eduardoflores.rolabox.common.sync.api.LastWriteWins
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.util.Dispatcher
import com.eduardoflores.rolabox.common.util.NonFatalReport
import com.eduardoflores.rolabox.common.util.RolaboxDispatchers.IO
import com.eduardoflores.rolabox.common.util.catchNamed
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.PodcastError
import com.eduardoflores.rolabox.device.podcasts.api.SyncedEpisodeProgress
import com.eduardoflores.rolabox.device.podcasts.api.resolveProgress
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeProgressLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.local.api.ProgressRecord
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** The progress table in Room, and how far it was synced. */
internal class RoomEpisodeProgressLocalDataSource @Inject constructor(
    private val dao: ProgressDao,
    private val syncDao: ProgressSyncDao,
    @param:Dispatcher(IO) private val ioDispatcher: CoroutineDispatcher,
    private val report: NonFatalReport,
    private val lastWriteWins: LastWriteWins,
) : EpisodeProgressLocalDataSource {
    override suspend fun setProgress(episodeId: EpisodeId, progress: ProgressRecord): Either<PodcastError, Unit> =
        catchNamed(::toError) { dao.replace(episodeId.value) { key, stored -> progress.replacing(stored, key) } }
            .flatMap { found -> if (found) Unit.right() else PodcastError.EpisodeNotFound(episodeId).left() }

    // The table changes every few seconds while an episode plays, and the answer rarely does.
    override fun observeLastListenedElsewhere(): Flow<Either<PodcastError, EpisodeId?>> =
        dao.observeLastListenedElsewhere()
            .distinctUntilChanged()
            .map { it?.let(::EpisodeId) }
            .flowOn(ioDispatcher)
            .catchNamed(::toError)

    override fun observePositionElsewhere(episodeId: EpisodeId): Flow<Either<PodcastError, Duration?>> =
        dao.observePositionElsewhere(episodeId.value)
            .distinctUntilChanged()
            .map { it?.milliseconds }
            .flowOn(ioDispatcher)
            .catchNamed(::toError)

    override suspend fun startProgressSync(userId: String): Either<PodcastError, SyncTimestamp?> =
        catchNamed(::toError) { syncDao.startSync(userId)?.let(::SyncTimestamp) }

    override suspend fun setProgressReadUpTo(readUpTo: SyncTimestamp): Either<PodcastError, Unit> =
        catchNamed(::toError) { syncDao.setReadUpTo(readUpTo.epochMillis) }

    override suspend fun getPendingProgress(): Either<PodcastError, SyncedEpisodeProgress> =
        catchNamed(::toError) { syncDao.getPending().toSyncedProgress() }

    // Resolved inside the transaction, against what is stored at that moment.
    override suspend fun applySyncedProgress(remote: SyncedEpisodeProgress): Either<PodcastError, Unit> =
        catchNamed(::toError) {
            val keys = remote.keys.map { ProgressKeyRow(it.directoryId.value, it.itemKey) }
            syncDao.applySynced(keys) { key, stored ->
                val held = remote.getValue(EpisodeKey(DirectoryId(key.directoryId), key.itemKey))
                checkNotNull(lastWriteWins.resolveProgress(stored?.toSynced(), held)).toEntity(key, stored, held)
            }
        }

    private fun toError(error: Throwable): PodcastError? = toPodcastError(error, report)
}
