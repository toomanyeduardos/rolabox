package com.eduardoflores.rolabox.device.podcasts.local.impl

import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.sync.api.SyncedValue
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.SyncedEpisodeProgress
import com.eduardoflores.rolabox.device.podcasts.api.SyncedProgress
import com.eduardoflores.rolabox.device.podcasts.local.api.ProgressRecord
import kotlin.time.Duration.Companion.milliseconds

// The progress of the episodes as stored, and as sync speaks it.

/**
 * The progress set on this phone in place of [stored]. Played stays, with when it was. The time is always after the
 * stored one: one from a phone whose clock is ahead would otherwise win over what the user just did here.
 */
internal fun ProgressRecord.replacing(stored: ProgressEntity?, key: ProgressKeyRow): ProgressEntity {
    val now = lastPlayedAt.toEpochMilli()
    val at = if (stored == null) now else maxOf(now, stored.lastPlayedAt + 1)
    return ProgressEntity(
        directoryId = key.directoryId,
        itemKey = key.itemKey,
        positionMillis = position.inWholeMilliseconds,
        playedAt = stored?.playedAt ?: at.takeIf { isPlayed },
        playerLengthMillis = playerLength?.inWholeMilliseconds,
        lastPlayedAt = at,
        pendingUpload = true,
        fromSync = false,
    )
}

/**
 * The resolved progress as a sync stores it in place of [stored]. It waits to be uploaded when it isn't [remote], what
 * the cloud holds.
 */
internal fun SyncedProgress.toEntity(
    key: ProgressKeyRow,
    stored: ProgressEntity?,
    remote: SyncedProgress,
): ProgressEntity {
    val keepsPosition = stored != null && stored.toSynced().position == position
    return ProgressEntity(
        directoryId = key.directoryId,
        itemKey = key.itemKey,
        positionMillis = position.value.inWholeMilliseconds,
        playedAt = playedAt?.epochMillis,
        playerLengthMillis = stored?.playerLengthMillis,
        lastPlayedAt = position.updatedAt.epochMillis,
        pendingUpload = this != remote,
        fromSync = if (keepsPosition) stored.fromSync else true,
    )
}

internal fun ProgressEntity.toSynced(): SyncedProgress = SyncedProgress(
    position = SyncedValue(positionMillis.milliseconds, SyncTimestamp(lastPlayedAt)),
    playedAt = playedAt?.let(::SyncTimestamp),
)

internal fun List<ProgressEntity>.toSyncedProgress(): SyncedEpisodeProgress =
    associate { EpisodeKey(DirectoryId(it.directoryId), it.itemKey) to it.toSynced() }
