package com.eduardoflores.rolabox.device.podcasts.api

import com.eduardoflores.rolabox.common.sync.api.LastWriteWins
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.sync.api.SyncedValue
import kotlin.time.Duration

/**
 * What names an episode across phones, which the database's [EpisodeId] doesn't: its show's [directoryId], and
 * [itemKey], its GUID, or its enclosure URL when it has none.
 */
data class EpisodeKey(val directoryId: DirectoryId, val itemKey: String)

/**
 * Where the user is in an episode, as sync keeps it: the [position] and when it was stored, and when the episode was
 * played, or `null` while it isn't. The two are fields of their own, so an older position never takes played with it.
 */
data class SyncedProgress(val position: SyncedValue<Duration>, val playedAt: SyncTimestamp?)

/**
 * The progress of episodes, by what names each across phones. Only the podcasts' sync reads and writes it: the local
 * and the network side both speak it.
 */
typealias SyncedEpisodeProgress = Map<EpisodeKey, SyncedProgress>

/**
 * The progress two phones agree on, each field resolved on its own. An episode that isn't played has no value for it,
 * which never wins, so one played on either phone is played on both.
 */
fun LastWriteWins.resolveProgress(local: SyncedProgress?, remote: SyncedProgress?): SyncedProgress? {
    val position = resolve(local?.position, remote?.position) ?: return null
    val played = resolve(local?.playedField, remote?.playedField)
    return SyncedProgress(position, played?.updatedAt)
}

private val SyncedProgress.playedField: SyncedValue<Boolean>? get() = playedAt?.let { SyncedValue(true, it) }
