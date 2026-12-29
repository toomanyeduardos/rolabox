package com.eduardoflores.rolabox.device.podcasts.testing

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.eduardoflores.rolabox.common.sync.api.RemoteError
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.SyncedEpisodeProgress
import com.eduardoflores.rolabox.device.podcasts.network.api.EpisodeProgressNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.api.ProgressChanges
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The progress of the episodes in the cloud, in memory: [remote] is what Firestore holds. Each write is stamped with
 * [serverTime], as the server does, and recorded in [written]. [error] makes every read and merge fail, and
 * [mergeError] only the merges.
 */
@Singleton
class FakeEpisodeProgressNetworkDataSource @Inject constructor() : EpisodeProgressNetworkDataSource {
    var remote: SyncedEpisodeProgress = emptyMap()
        private set
    private var syncedAt: Map<EpisodeKey, SyncTimestamp> = emptyMap()

    var serverTime = SyncTimestamp(0)
    var error: RemoteError? = null
    var mergeError: RemoteError? = null
    val written = mutableListOf<EpisodeKey>()

    /** What each read asked for, in order. */
    val readSince = mutableListOf<SyncTimestamp?>()

    /** Runs before a merge reads, as if something else happened while the sync ran. */
    var beforeMerge: suspend () -> Unit = {}

    /** Stores [progress] at [serverTime], as another phone would. */
    fun store(progress: SyncedEpisodeProgress) {
        remote = remote + progress
        syncedAt = syncedAt + progress.mapValues { serverTime }
    }

    override suspend fun changesSince(userId: String, since: SyncTimestamp?): Either<RemoteError, ProgressChanges> {
        error?.let { return it.left() }
        readSince += since
        val changed = syncedAt.filterValues { since == null || it > since }
        return ProgressChanges(remote.filterKeys { it in changed }, changed.values.maxOrNull()).right()
    }

    override suspend fun merge(
        userId: String,
        keys: Set<EpisodeKey>,
        merge: (remote: SyncedEpisodeProgress) -> SyncedEpisodeProgress,
    ): Either<RemoteError, SyncedEpisodeProgress> {
        (error ?: mergeError)?.let { return it.left() }
        beforeMerge()
        val merged = merge(remote.filterKeys { it in keys })
        val changed = merged.filter { (key, progress) -> remote[key] != progress }
        written += changed.keys
        store(changed)
        return merged.right()
    }

    /** When set, [delete] fails with this error and deletes nothing. */
    var deleteError: RemoteError? = null

    /** The users whose progress [delete] deleted, in order. */
    val deletedFor = mutableListOf<String>()

    override suspend fun delete(userId: String): Either<RemoteError, Unit> {
        deleteError?.let { return it.left() }
        deletedFor += userId
        remote = emptyMap()
        syncedAt = emptyMap()
        return Unit.right()
    }
}
