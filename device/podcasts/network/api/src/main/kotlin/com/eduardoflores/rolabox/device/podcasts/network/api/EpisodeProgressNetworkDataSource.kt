package com.eduardoflores.rolabox.device.podcasts.network.api

import arrow.core.Either
import com.eduardoflores.rolabox.common.sync.api.RemoteError
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.SyncedEpisodeProgress

/**
 * What changed in the cloud: the [progress], and [readUpTo], the server's time of the latest change among them, `null`
 * when nothing did.
 */
data class ProgressChanges(val progress: SyncedEpisodeProgress, val readUpTo: SyncTimestamp?)

/**
 * The progress of the user's episodes in the cloud, one document per episode. A user has hundreds of them, so a sync
 * never reads them all again: it reads what changed, and writes what this phone changed. Only the `Syncer` of the
 * progress calls it, so sync, and deleting an account, stay the only paths to Firebase, and no-account mode makes no
 * request.
 */
interface EpisodeProgressNetworkDataSource {
    /**
     * The progress of the user [userId] written after [since], by the server's clock, or all of it when it is `null`.
     * It is read from the server, never from the cache.
     */
    suspend fun changesSince(userId: String, since: SyncTimestamp?): Either<RemoteError, ProgressChanges>

    /**
     * Reads the remote progress of each of [keys], and writes back what [merge] returns that differs from it, in
     * transactions of some of them at a time: a write from another phone between the read and the write makes one start
     * over. Returns the merged progress. [merge] may run more than once.
     */
    suspend fun merge(
        userId: String,
        keys: Set<EpisodeKey>,
        merge: (remote: SyncedEpisodeProgress) -> SyncedEpisodeProgress,
    ): Either<RemoteError, SyncedEpisodeProgress>

    /**
     * Deletes all the progress of the user [userId], because their account is being deleted. Sync never deletes any.
     * It is listed from the server, never from the cache, and each write waits for the server: offline, or when the
     * server doesn't answer in time, it fails with [RemoteError.Unavailable] rather than leaving the delete queued as
     * done. Deleting progress that isn't there succeeds.
     */
    suspend fun delete(userId: String): Either<RemoteError, Unit>
}
