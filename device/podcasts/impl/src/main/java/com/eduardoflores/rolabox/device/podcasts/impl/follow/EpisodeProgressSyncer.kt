package com.eduardoflores.rolabox.device.podcasts.impl.follow

import arrow.core.Either
import arrow.core.raise.either
import com.eduardoflores.rolabox.common.sync.api.LastWriteWins
import com.eduardoflores.rolabox.common.sync.api.RemoteError
import com.eduardoflores.rolabox.common.sync.api.SyncError
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.sync.api.Syncer
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.PodcastError
import com.eduardoflores.rolabox.device.podcasts.api.SyncedEpisodeProgress
import com.eduardoflores.rolabox.device.podcasts.api.SyncedProgress
import com.eduardoflores.rolabox.device.podcasts.api.resolveProgress
import com.eduardoflores.rolabox.device.podcasts.impl.ProgressSettled
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeProgressLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.network.api.EpisodeProgressNetworkDataSource
import javax.inject.Inject
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.Flow

/**
 * Syncs where the user is in each episode, and which are played, episode by episode and field by field, with
 * last-write-wins. It is the only class that uses both the local and the network side of the progress. Unlike the
 * follows, there can be hundreds, so a sync reads only what changed in the cloud since the last one, and writes only
 * what changed here. Sync never deletes any: only deleting the account does, all of it.
 */
internal class EpisodeProgressSyncer @Inject constructor(
    private val local: EpisodeProgressLocalDataSource,
    private val network: EpisodeProgressNetworkDataSource,
    private val lastWriteWins: LastWriteWins,
    private val settling: ProgressSettled,
) : Syncer {
    override fun observeLocalChanges(): Flow<Unit> = settling.settled

    override suspend fun sync(userId: String): Either<SyncError, Unit> = either {
        val readUpTo = local.startProgressSync(userId).mapLeft(PodcastError::toSyncError).bind()
        val changes = network.changesSince(userId, readUpTo?.minusOverlap()).mapLeft(SyncError::Remote).bind()
        local.applySyncedProgress(changes.progress).mapLeft(PodcastError::toSyncError).bind()
        changes.readUpTo?.let { local.setProgressReadUpTo(it).mapLeft(PodcastError::toSyncError).bind() }

        val pending = local.getPendingProgress().mapLeft(PodcastError::toSyncError).bind()
            .filter { (key, progress) -> isAccepted(key, progress) }
        if (pending.isNotEmpty()) {
            val merged = network.merge(userId, pending.keys) { remote -> pending.mergedWith(remote) }
                .mapLeft(SyncError::Remote)
                .bind()
            // Applying resolves each again, so what was listened to while this sync ran is kept, and still waits.
            local.applySyncedProgress(merged).mapLeft(PodcastError::toSyncError).bind()
        }
    }

    override suspend fun deleteRemote(userId: String): Either<RemoteError, Unit> = network.delete(userId)

    private fun SyncedEpisodeProgress.mergedWith(remote: SyncedEpisodeProgress): SyncedEpisodeProgress =
        mapValues { (key, progress) ->
            checkNotNull(lastWriteWins.resolveProgress(progress, remote[key])) { "$key is on this side" }
        }

    // Writes reach the server in another order than their times, by a little, so the last ones are read again.
    private fun SyncTimestamp.minusOverlap() = SyncTimestamp(epochMillis - OVERLAP.inWholeMilliseconds)

    // What the security rules refuse would fail the whole write, and every other episode in it, each time.
    private fun isAccepted(key: EpisodeKey, progress: SyncedProgress) =
        key.itemKey.length in 1..MAX_ITEM_KEY && progress.position.value <= MAX_POSITION

    private companion object {
        val OVERLAP = 10.minutes
        const val MAX_ITEM_KEY = 2048
        val MAX_POSITION = 30.days
    }
}
