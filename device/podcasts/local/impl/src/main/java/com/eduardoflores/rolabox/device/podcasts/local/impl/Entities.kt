package com.eduardoflores.rolabox.device.podcasts.local.impl

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// Every table is the user's data: a change to any of them has a migration tested against the
// exported schema. Times are milliseconds since the epoch.

/**
 * A show of the library. [directoryId] is its identity across phones, and [ownerKey] the grouping key of
 * [ownerName], empty for a show with no owner. [titleSortKey] and [ownerSortKey] are what the lists sort by, ignoring
 * case and accents, as the part's `:impl` gives them. The feed's [etag], [lastModified] and [feedReadAt] are written
 * by the follow check (podcasts/09), and [imageUrl] by the feed. [kind] is the feed's `itunes:type`, the name of a
 * `ShowKind`, or `null` when it says none.
 */
@Entity(tableName = "shows", indices = [Index(value = ["directoryId"], unique = true), Index("ownerKey")])
internal data class ShowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val directoryId: String,
    val feedUrl: String,
    val title: String,
    val titleSortKey: String,
    val ownerName: String?,
    val ownerKey: String,
    val ownerSortKey: String?,
    val imageUrl: String? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val feedReadAt: Long? = null,
    val joinedAt: Long,
    val kind: String? = null,
)

/**
 * An episode, as its feed says. [itemKey] identifies it within its show: its GUID, or its enclosure URL when it has
 * none. [lengthMillis] is the feed's length. [listedAt] is when it was first stored, and [leftFeedAt] when a check last
 * found the feed without it, `null` while it is in it.
 */
@Entity(
    tableName = "episodes",
    foreignKeys = [ForeignKey(entity = ShowEntity::class, parentColumns = ["id"], childColumns = ["showId"])],
    indices = [Index(value = ["showId", "itemKey"], unique = true)],
)
internal data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val showId: Long,
    val itemKey: String,
    val guid: String?,
    val title: String?,
    val publishedAt: Long?,
    val lengthMillis: Long?,
    val description: String?,
    val audioUrl: String,
    val audioSize: Long?,
    val audioType: String?,
    val imageUrl: String? = null,
    val listedAt: Long,
    val leftFeedAt: Long? = null,
)

/**
 * Where an episode is, by its show's directory id and its item key, apart from the episodes: reading a feed again never
 * touches it, and it can arrive by sync before its show. [lastPlayedAt] is when the position was stored, and [playedAt]
 * when the episode was played, `null` while it isn't. [playerLengthMillis] is the length the player knew, which
 * replaces the feed's, and isn't synced. [pendingUpload] is whether the cloud may not have this yet, and [fromSync]
 * whether the position came from another phone.
 */
@Entity(tableName = "progress", primaryKeys = ["directoryId", "itemKey"])
internal data class ProgressEntity(
    val directoryId: String,
    val itemKey: String,
    val positionMillis: Long,
    val playedAt: Long?,
    val playerLengthMillis: Long?,
    val lastPlayedAt: Long,
    val pendingUpload: Boolean,
    val fromSync: Boolean,
)

/**
 * How far the progress of the last user to sync was read, by the server's clock. There is one row, or none before the
 * first sync.
 */
@Entity(tableName = "progressSync")
internal data class ProgressSyncEntity(@PrimaryKey val id: Int = ONLY_ROW, val userId: String, val readUpTo: Long?) {
    companion object {
        const val ONLY_ROW = 0
    }
}

/**
 * The Follow switch of a show, by its directory id, apart from the shows: a follow can arrive by sync before its show,
 * and an unfollow is kept as the record that wins over an older follow.
 */
@Entity(tableName = "follows")
internal data class FollowEntity(
    @PrimaryKey val directoryId: String,
    val feedUrl: String,
    val followed: Boolean,
    val updatedAt: Long,
)

/**
 * The user's choice of a show's episode order, by its directory id, apart from the shows and the follows: a choice can
 * arrive by sync before its show, and is synced apart from the follow. [value] is the name of an
 * `EpisodeOrderChoice`, `Feed` for a choice cleared, kept as the record that wins over an older one.
 */
@Entity(tableName = "episodeOrders")
internal data class EpisodeOrderEntity(@PrimaryKey val directoryId: String, val value: String, val updatedAt: Long)
