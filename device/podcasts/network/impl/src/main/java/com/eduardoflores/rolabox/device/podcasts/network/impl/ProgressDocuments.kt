package com.eduardoflores.rolabox.device.podcasts.network.impl

import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.sync.api.SyncedValue
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.SyncedProgress
import com.google.firebase.Timestamp
import java.security.MessageDigest
import java.util.Date
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

// The document of an episode's progress: `showKey` and `episodeKey`, which name the episode, and `position` and
// `played`, each `{ value, updatedAt }`. There is no `played` until the episode is played.

internal const val SYNCED_AT = "syncedAt"
private const val SHOW_KEY = "showKey"
private const val EPISODE_KEY = "episodeKey"
private const val POSITION = "position"
private const val PLAYED = "played"
private const val VALUE = "value"
private const val UPDATED_AT = "updatedAt"

/** The name of the episode's document. A GUID can be any text, a URL too, so it is hashed. */
internal fun progressKeyOf(key: EpisodeKey): String {
    val hash = MessageDigest.getInstance("SHA-256").digest(key.itemKey.toByteArray())
    return "${key.directoryId.value}_${hash.joinToString("") { it.toHexString() }}"
}

internal fun progressDocumentOf(key: EpisodeKey, progress: SyncedProgress): Map<String, Any> = buildMap {
    put(SHOW_KEY, key.directoryId.value)
    put(EPISODE_KEY, key.itemKey)
    put(POSITION, field(progress.position.value.inWholeMilliseconds, progress.position.updatedAt))
    progress.playedAt?.let { put(PLAYED, field(true, it)) }
}

private fun field(value: Any, updatedAt: SyncTimestamp): Map<String, Any> =
    mapOf(VALUE to value, UPDATED_AT to Timestamp(Date(updatedAt.epochMillis)))

/** The episode a document names and its progress, or `null` when there is none, or it can't be read as one. */
internal fun progressOf(document: Map<String, Any>?): Pair<EpisodeKey, SyncedProgress>? {
    val key = document?.let(::episodeKeyOf)
    val position = (document?.get(POSITION) as? Map<*, *>)?.let(::positionOf)
    if (key == null || position == null) return null
    val playedAt = (document[PLAYED] as? Map<*, *>)?.takeIf { it[VALUE] == true }?.updatedAt()
    return key to SyncedProgress(position, playedAt)
}

private fun episodeKeyOf(document: Map<String, Any>): EpisodeKey? {
    val showKey = document[SHOW_KEY] as? String
    val episodeKey = document[EPISODE_KEY] as? String
    return if (showKey == null || episodeKey == null) null else EpisodeKey(DirectoryId(showKey), episodeKey)
}

private fun positionOf(field: Map<*, *>): SyncedValue<Duration>? {
    val millis = field[VALUE] as? Long
    val updatedAt = field.updatedAt()
    return if (millis == null || updatedAt == null) null else SyncedValue(millis.milliseconds, updatedAt)
}

private fun Map<*, *>.updatedAt(): SyncTimestamp? =
    (this[UPDATED_AT] as? Timestamp)?.let { SyncTimestamp(it.toDate().time) }
