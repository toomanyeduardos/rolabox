package com.eduardoflores.rolabox.device.podcasts.testing

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.left
import arrow.core.right
import com.eduardoflores.rolabox.common.storage.api.StorageError
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.sync.api.SyncedValue
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeOrder
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeOrderChoice
import com.eduardoflores.rolabox.device.podcasts.api.Follow
import com.eduardoflores.rolabox.device.podcasts.api.Owner
import com.eduardoflores.rolabox.device.podcasts.api.OwnerId
import com.eduardoflores.rolabox.device.podcasts.api.PodcastError
import com.eduardoflores.rolabox.device.podcasts.api.Show
import com.eduardoflores.rolabox.device.podcasts.api.ShowId
import com.eduardoflores.rolabox.device.podcasts.api.SyncedEpisodeOrders
import com.eduardoflores.rolabox.device.podcasts.api.SyncedEpisodeProgress
import com.eduardoflores.rolabox.device.podcasts.api.SyncedFollows
import com.eduardoflores.rolabox.device.podcasts.api.SyncedProgress
import com.eduardoflores.rolabox.device.podcasts.api.episodeOrder
import com.eduardoflores.rolabox.device.podcasts.api.order
import com.eduardoflores.rolabox.device.podcasts.local.api.ArtworkSource
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeProgressLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeRecord
import com.eduardoflores.rolabox.device.podcasts.local.api.EpisodeWrite
import com.eduardoflores.rolabox.device.podcasts.local.api.FeedWrite
import com.eduardoflores.rolabox.device.podcasts.local.api.FollowedFeed
import com.eduardoflores.rolabox.device.podcasts.local.api.PodcastsLocalDataSource
import com.eduardoflores.rolabox.device.podcasts.local.api.ProgressRecord
import com.eduardoflores.rolabox.device.podcasts.local.api.ShowWrite
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update

/**
 * The podcasts' database in memory, for the tests of the part's `:impl`. It keeps what the Room database keeps, with
 * the progress apart from the episodes, and the follows and the choices of episode order apart from the shows, gives
 * the ids in the order things are added, and lists them in the database's orders. The contract test in
 * `:device:podcasts:local:impl` runs the same checks against this fake and the Room database. [readError] makes every
 * call fail with `Left(Storage(error))`.
 */
@Suppress("TooManyFunctions") // One for each function of the two sources it fakes.
@Singleton
class FakePodcastsLocalDataSource @Inject constructor() :
    PodcastsLocalDataSource,
    EpisodeProgressLocalDataSource {
    private val state = MutableStateFlow(Stored())
    private val readErrorState = MutableStateFlow<StorageError?>(null)

    var readError: StorageError?
        get() = readErrorState.value
        set(value) {
            readErrorState.value = value
        }

    /** The follows as stored, by directory id, with when each was last set. */
    val follows: Map<DirectoryId, Pair<Boolean, Instant>>
        get() = state.value.follows

    /** The feed URL each follow keeps for sync, by directory id. */
    val followFeedUrls: Map<DirectoryId, String>
        get() = state.value.followFeedUrls

    /** The feed URL each show in the library is read from, by directory id. */
    val showFeedUrls: Map<DirectoryId, String>
        get() = state.value.shows.associate { it.write.directoryId to it.write.feedUrl }

    /** Stores a follow of a show that may not be in the library, as sync would. */
    fun storeFollow(directoryId: DirectoryId, feedUrl: String, followed: Boolean, updatedAt: Instant) {
        state.update {
            it.copy(
                follows = it.follows + (directoryId to (followed to updatedAt)),
                followFeedUrls = it.followFeedUrls + (directoryId to feedUrl),
            )
        }
    }

    // Each owner's name is the spelling most of its shows have. Owners and shows are sorted by the sort keys they were
    // written with, the owner with none last.
    override fun observeOwners(hidden: Set<ShowId>): Flow<Either<PodcastError, List<Owner>>> = read { stored ->
        stored.shows.groupBy { it.write.ownerKey }
            .filterValues { shows -> shows.any { it.id !in hidden } }
            .map { (key, shows) ->
                Owner(key, mostCommonSpelling(shows.map { it.write.ownerName })) to
                    shows.mapNotNull { it.write.ownerSortKey }.minOrNull()
            }
            .sortedWith(
                compareBy<Pair<Owner, String?>> { it.second == null }
                    .thenBy { it.second }
                    .thenBy { it.first.id.value },
            )
            .map { it.first }
    }

    override fun observeUnfollowedShows(): Flow<Either<PodcastError, Map<ShowId, Set<EpisodeId>>>> = read { stored ->
        stored.shows.filter { stored.follows[it.write.directoryId]?.first == false }.associate { show ->
            show.id to stored.episodes.filter { it.showId == show.id }.map { it.id }.toSet()
        }
    }

    override fun observeShowsByOwner(ownerId: OwnerId): Flow<Either<PodcastError, List<Show>>> = read { stored ->
        stored.shows.filter { it.write.ownerKey == ownerId }
            .sortedWith(compareBy<StoredShow> { it.write.titleSortKey }.thenBy { it.id.value })
            .map { stored.showOf(it) }
    }

    override fun observeShow(showId: ShowId): Flow<Either<PodcastError, Show?>> =
        read { stored -> stored.shows.firstOrNull { it.id == showId }?.let(stored::showOf) }

    override suspend fun getShow(showId: ShowId): Either<PodcastError, Show?> =
        now { stored -> stored.shows.firstOrNull { it.id == showId }?.let(stored::showOf) }

    override fun observeShowByDirectoryId(directoryId: DirectoryId): Flow<Either<PodcastError, Show?>> =
        read { stored -> stored.shows.firstOrNull { it.write.directoryId == directoryId }?.let(stored::showOf) }

    override suspend fun getEpisodeId(directoryId: DirectoryId, itemKey: String): Either<PodcastError, EpisodeId?> =
        now { stored ->
            val show = stored.shows.firstOrNull { it.write.directoryId == directoryId }
            stored.episodes.firstOrNull { it.showId == show?.id && it.write.itemKey == itemKey }?.id
        }

    override fun observeEpisodesByShow(showId: ShowId): Flow<Either<PodcastError, List<EpisodeRecord>>> =
        read { stored ->
            // Newest first, those with no date last, and the last added first among the same date. Oldest first is
            // its reverse for the dated ones, and the undated ones stay last, as newest first lists them.
            val newestFirst = stored.episodes.filter { it.showId == showId }
                .sortedWith(
                    compareBy<StoredEpisode> { it.write.publishedAt == null }
                        .thenByDescending { it.write.publishedAt }
                        .thenByDescending { it.id.value },
                )
            val show = stored.shows.firstOrNull { it.id == showId }?.let(stored::showOf)
            val listed = if (show?.episodeOrder == EpisodeOrder.Oldest) {
                val (dated, undated) = newestFirst.partition { it.write.publishedAt != null }
                dated.reversed() + undated
            } else {
                newestFirst
            }
            listed.map(stored::recordOf)
        }

    override fun observeEpisode(episodeId: EpisodeId): Flow<Either<PodcastError, EpisodeRecord?>> =
        read { stored -> stored.episodes.firstOrNull { it.id == episodeId }?.let(stored::recordOf) }

    override suspend fun getEpisode(episodeId: EpisodeId): Either<PodcastError, EpisodeRecord?> =
        now { stored -> stored.episodes.firstOrNull { it.id == episodeId }?.let(stored::recordOf) }

    override suspend fun setFollow(showId: ShowId, followed: Boolean, updatedAt: Instant): Either<PodcastError, Unit> =
        now { stored -> stored.shows.firstOrNull { it.id == showId } }.flatMap { show ->
            if (show == null) return@flatMap PodcastError.ShowNotFound(showId).left()
            storeFollow(show.write.directoryId, show.write.feedUrl, followed, updatedAt)
            Unit.right()
        }

    override suspend fun setEpisodeOrder(
        showId: ShowId,
        choice: EpisodeOrderChoice,
        updatedAt: Instant,
    ): Either<PodcastError, Unit> = now { stored -> stored.shows.firstOrNull { it.id == showId } }.flatMap { show ->
        if (show == null) return@flatMap PodcastError.ShowNotFound(showId).left()
        storeEpisodeOrder(show.write.directoryId, choice, updatedAt)
        Unit.right()
    }

    /** Stores a choice of a show's order that may not be in the library, as sync would. */
    fun storeEpisodeOrder(directoryId: DirectoryId, choice: EpisodeOrderChoice, updatedAt: Instant) {
        state.update {
            it.copy(orders = it.orders + (directoryId to SyncedValue(choice, SyncTimestamp(updatedAt.toEpochMilli()))))
        }
    }

    /** The choices of episode order as stored, by directory id, with when each was made. */
    val episodeOrders: SyncedEpisodeOrders
        get() = state.value.orders

    override suspend fun addEpisode(
        show: ShowWrite,
        episode: EpisodeWrite,
        addedAt: Instant,
    ): Either<PodcastError, EpisodeId> {
        readError?.let { return PodcastError.Storage(it).left() }
        var added = EpisodeId(0)
        state.update { stored ->
            val existingShow = stored.shows.firstOrNull { it.write.directoryId == show.directoryId }
            val storedShow = existingShow ?: StoredShow(ShowId(stored.shows.size + 1L), show)
            val shows = if (existingShow == null) stored.shows + storedShow else stored.shows
            val existingEpisode = stored.episodes.firstOrNull {
                it.showId == storedShow.id && it.write.itemKey == episode.itemKey
            }
            val storedEpisode = existingEpisode ?: StoredEpisode(
                EpisodeId(stored.episodes.size + 1L),
                storedShow.id,
                episode,
            )
            added = storedEpisode.id
            stored.copy(
                shows = shows,
                episodes = if (existingEpisode == null) stored.episodes + storedEpisode else stored.episodes,
            )
        }
        return added.right()
    }

    override suspend fun follow(
        show: ShowWrite,
        episodes: List<EpisodeWrite>,
        followedAt: Instant,
    ): Either<PodcastError, ShowId> {
        readError?.let { return PodcastError.Storage(it).left() }
        var followed = ShowId(0)
        state.update { stored ->
            val existingShow = stored.shows.firstOrNull { it.write.directoryId == show.directoryId }
            // The feed was just read whole, so a show already there takes its kind.
            val storedShow = existingShow?.let { it.copy(write = it.write.copy(kind = show.kind)) }
                ?: StoredShow(ShowId(stored.shows.size + 1L), show)
            followed = storedShow.id
            var all = stored.episodes
            episodes.forEach { episode ->
                if (all.none { it.showId == storedShow.id && it.write.itemKey == episode.itemKey }) {
                    all = all + StoredEpisode(EpisodeId(all.size + 1L), storedShow.id, episode)
                }
            }
            stored.copy(
                shows = if (existingShow == null) {
                    stored.shows + storedShow
                } else {
                    stored.shows.map { if (it.id == storedShow.id) storedShow else it }
                },
                episodes = all,
                follows = stored.follows + (show.directoryId to (true to followedAt)),
                followFeedUrls = stored.followFeedUrls + (show.directoryId to show.feedUrl),
            )
        }
        return followed.right()
    }

    // As in the database: played stays, and the time is always after the one replaced.
    override suspend fun setProgress(episodeId: EpisodeId, progress: ProgressRecord): Either<PodcastError, Unit> =
        now { stored -> stored.keyOf(episodeId) }.flatMap { key ->
            if (key == null) return@flatMap PodcastError.EpisodeNotFound(episodeId).left()
            state.update {
                val was = it.progress[key]
                val now = progress.lastPlayedAt.toEpochMilli()
                val at = SyncTimestamp(if (was == null) now else maxOf(now, was.position.updatedAt.epochMillis + 1))
                val replaced = StoredProgress(
                    position = SyncedValue(progress.position, at),
                    playedAt = was?.playedAt ?: at.takeIf { progress.isPlayed },
                    playerLength = progress.playerLength,
                    pendingUpload = true,
                    fromSync = false,
                )
                it.copy(progress = it.progress + (key to replaced))
            }
            Unit.right()
        }

    override fun observeLastListenedElsewhere(): Flow<Either<PodcastError, EpisodeId?>> = read { stored ->
        stored.progress.entries.maxByOrNull { it.value.position.updatedAt }
            ?.takeIf { (_, last) -> last.fromSync && last.playedAt == null && last.position.value.isPositive() }
            ?.let { (key, _) -> stored.episodes.firstOrNull { stored.keyOf(it.id) == key }?.id }
    }.distinctUntilChanged()

    override fun observePositionElsewhere(episodeId: EpisodeId): Flow<Either<PodcastError, Duration?>> =
        read { stored ->
            stored.progress[stored.keyOf(episodeId)]?.takeIf { it.fromSync && it.playedAt == null }?.position?.value
        }.distinctUntilChanged()

    override suspend fun startProgressSync(userId: String): Either<PodcastError, SyncTimestamp?> {
        readError?.let { return PodcastError.Storage(it).left() }
        state.update { stored ->
            if (stored.progressUser == userId) return@update stored
            stored.copy(
                progress = stored.progress.mapValues { it.value.copy(pendingUpload = true) },
                progressUser = userId,
                progressReadUpTo = null,
            )
        }
        return state.value.progressReadUpTo.right()
    }

    override suspend fun setProgressReadUpTo(readUpTo: SyncTimestamp): Either<PodcastError, Unit> {
        readError?.let { return PodcastError.Storage(it).left() }
        state.update { it.copy(progressReadUpTo = readUpTo) }
        return Unit.right()
    }

    override suspend fun getPendingProgress(): Either<PodcastError, SyncedEpisodeProgress> = now { stored ->
        stored.progress.filterValues { it.pendingUpload }.mapValues { it.value.synced }
    }

    // Resolved field by field as LastWriteWins does, the later change winning and the remote one on a tie, against
    // what is stored when it is applied.
    override suspend fun applySyncedProgress(remote: SyncedEpisodeProgress): Either<PodcastError, Unit> {
        readError?.let { return PodcastError.Storage(it).left() }
        state.update { stored ->
            stored.copy(
                progress = stored.progress + remote.mapValues { (key, held) ->
                    val was = stored.progress[key]
                    val position =
                        was?.position?.takeIf { it.updatedAt > held.position.updatedAt } ?: held.position
                    val playedAt = listOfNotNull(was?.playedAt, held.playedAt).maxOrNull()
                    StoredProgress(
                        position = position,
                        playedAt = playedAt,
                        playerLength = was?.playerLength,
                        pendingUpload = SyncedProgress(position, playedAt) != held,
                        fromSync = if (was != null && was.position == position) was.fromSync else true,
                    )
                },
            )
        }
        return Unit.right()
    }

    /** The progress of every episode as sync speaks it, uploaded or not. */
    val syncedProgress: SyncedEpisodeProgress
        get() = state.value.progress.mapValues { it.value.synced }

    private fun <T> read(answer: (Stored) -> T): Flow<Either<PodcastError, T>> =
        combine(state, readErrorState) { stored, error ->
            error?.let { PodcastError.Storage(it).left() } ?: answer(stored).right()
        }

    private fun <T> now(answer: (Stored) -> T): Either<PodcastError, T> =
        readError?.let { PodcastError.Storage(it).left() } ?: answer(state.value).right()

    override suspend fun getArtworkSource(episodeId: EpisodeId): Either<PodcastError, ArtworkSource?> {
        readError?.let { return PodcastError.Storage(it).left() }
        val stored = state.value
        val episode = stored.episodes.firstOrNull { it.id == episodeId }
        val show = stored.shows.firstOrNull { it.id == episode?.showId }
        val source = if (episode != null && show != null) {
            ArtworkSource(
                episodeId = episode.id,
                showId = show.id,
                itemKey = episode.write.itemKey,
                feedUrl = show.write.feedUrl,
                episodeImageUrl = episode.imageUrl,
                showImageUrl = show.imageUrl,
            )
        } else {
            null
        }
        return source.right()
    }

    override suspend fun setImageUrls(
        showId: ShowId,
        showImageUrl: String?,
        episodeImageUrls: Map<String, String>,
    ): Either<PodcastError, Unit> {
        readError?.let { return PodcastError.Storage(it).left() }
        state.update { stored ->
            stored.copy(
                shows = stored.shows.map { if (it.id == showId) it.copy(imageUrl = showImageUrl) else it },
                episodes = stored.episodes.map { episode ->
                    val url = episodeImageUrls[episode.write.itemKey]
                    if (episode.showId == showId && url != null) episode.copy(imageUrl = url) else episode
                },
            )
        }
        return Unit.right()
    }

    override suspend fun getFollowedFeeds(): Either<PodcastError, List<FollowedFeed>> = now { stored ->
        stored.follows.filterValues { it.first }.keys.sortedBy { it.value }.map { directoryId ->
            val show = stored.shows.firstOrNull { it.write.directoryId == directoryId }
            FollowedFeed(
                directoryId = directoryId,
                feedUrl = show?.write?.feedUrl ?: stored.followFeedUrls.getValue(directoryId),
                show = show?.let(stored::showOf),
                etag = show?.etag,
                lastModified = show?.lastModified,
            )
        }
    }

    override suspend fun applyFeed(feed: FeedWrite, readAt: Instant): Either<PodcastError, ShowId?> {
        readError?.let { return PodcastError.Storage(it).left() }
        val directoryId = feed.show.directoryId
        var applied: ShowId? = null
        state.update { stored ->
            if (stored.follows[directoryId]?.first != true) return@update stored
            val existing = stored.shows.firstOrNull { it.write.directoryId == directoryId }
            val show = StoredShow(
                id = existing?.id ?: ShowId(stored.shows.size + 1L),
                write = feed.show,
                imageUrl = feed.imageUrl ?: existing?.imageUrl,
                etag = feed.etag,
                lastModified = feed.lastModified,
            )
            applied = show.id
            val inFeed = feed.episodes.distinctBy { it.itemKey }.associateBy { it.itemKey }
            var episodes = stored.episodes.map { episode ->
                if (episode.showId == show.id) episode.readFrom(inFeed[episode.write.itemKey], readAt) else episode
            }
            inFeed.values.forEach { read ->
                if (episodes.none { it.showId == show.id && it.write.itemKey == read.itemKey }) {
                    episodes = episodes + StoredEpisode(EpisodeId(episodes.size + 1L), show.id, read, read.imageUrl)
                }
            }
            stored.copy(
                shows = if (existing ==
                    null
                ) {
                    stored.shows + show
                } else {
                    stored.shows.map { if (it.id == show.id) show else it }
                },
                episodes = episodes,
                followFeedUrls = stored.followFeedUrls + (directoryId to feed.show.feedUrl),
            )
        }
        return applied.right()
    }

    override suspend fun applyFeedNotModified(
        directoryId: DirectoryId,
        feedUrl: String,
        readAt: Instant,
    ): Either<PodcastError, Unit> {
        readError?.let { return PodcastError.Storage(it).left() }
        state.update { stored ->
            val show = stored.shows.firstOrNull { it.write.directoryId == directoryId }
            if (stored.follows[directoryId]?.first != true || show == null) return@update stored
            stored.copy(
                shows = stored.shows.map { if (it == show) it.copy(write = it.write.copy(feedUrl = feedUrl)) else it },
                followFeedUrls = stored.followFeedUrls + (directoryId to feedUrl),
            )
        }
        return Unit.right()
    }

    override fun observeSyncedFollows(): Flow<Either<PodcastError, SyncedFollows>> =
        read { stored -> stored.syncedFollows() }.distinctUntilChanged()

    override suspend fun getSyncedFollows(): Either<PodcastError, SyncedFollows> = now { it.syncedFollows() }

    // Resolved as LastWriteWins does, the later change winning and the merged one on a tie, against what is stored
    // when it is applied. A show in the library keeps its own feed URL, as in the database.
    override suspend fun applySyncedFollows(follows: SyncedFollows): Either<PodcastError, Set<DirectoryId>> {
        readError?.let { return PodcastError.Storage(it).left() }
        val turnedOn = mutableSetOf<DirectoryId>()
        state.update { stored ->
            turnedOn.clear()
            var applied = stored.follows
            var feedUrls = stored.followFeedUrls
            follows.forEach { (directoryId, merged) ->
                val was = stored.follows[directoryId]
                val keepStored = was != null && was.second.toEpochMilli() > merged.updatedAt.epochMillis
                if (keepStored) return@forEach
                val showFeedUrl = stored.shows.firstOrNull { it.write.directoryId == directoryId }?.write?.feedUrl
                applied =
                    applied +
                    (directoryId to (merged.value.followed to Instant.ofEpochMilli(merged.updatedAt.epochMillis)))
                feedUrls = feedUrls + (directoryId to (showFeedUrl ?: merged.value.feedUrl))
                if (merged.value.followed && was?.first != true) turnedOn += directoryId
            }
            stored.copy(follows = applied, followFeedUrls = feedUrls)
        }
        return turnedOn.toSet().right()
    }

    override fun observeSyncedEpisodeOrders(): Flow<Either<PodcastError, SyncedEpisodeOrders>> =
        read { stored -> stored.orders }.distinctUntilChanged()

    override suspend fun getSyncedEpisodeOrders(): Either<PodcastError, SyncedEpisodeOrders> = now { it.orders }

    // Resolved as LastWriteWins does, the later change winning and the merged one on a tie, against what is stored
    // when it is applied.
    override suspend fun applySyncedEpisodeOrders(orders: SyncedEpisodeOrders): Either<PodcastError, Unit> {
        readError?.let { return PodcastError.Storage(it).left() }
        state.update { stored ->
            stored.copy(
                orders = stored.orders + orders.filter { (directoryId, merged) ->
                    val was = stored.orders[directoryId]
                    was == null || was.updatedAt <= merged.updatedAt
                },
            )
        }
        return Unit.right()
    }

    /** The episode as a feed read at [readAt] leaves it: updated from [read], or marked as left when it is `null`. */
    private fun StoredEpisode.readFrom(read: EpisodeWrite?, readAt: Instant): StoredEpisode = when {
        read != null -> copy(write = read, imageUrl = read.imageUrl ?: imageUrl, leftFeedAt = null)
        leftFeedAt == null -> copy(leftFeedAt = readAt)
        else -> this
    }

    /** Sets the image URLs the feed would have named, as [setImageUrls] stores them. */
    fun setImages(episodeId: EpisodeId, episodeImageUrl: String?, showImageUrl: String?) {
        state.update { stored ->
            val showId = stored.episodes.first { it.id == episodeId }.showId
            stored.copy(
                shows = stored.shows.map { if (it.id == showId) it.copy(imageUrl = showImageUrl) else it },
                episodes = stored.episodes.map { if (it.id == episodeId) it.copy(imageUrl = episodeImageUrl) else it },
            )
        }
    }

    private data class StoredShow(
        val id: ShowId,
        val write: ShowWrite,
        val imageUrl: String? = null,
        val etag: String? = null,
        val lastModified: String? = null,
    )

    private data class StoredEpisode(
        val id: EpisodeId,
        val showId: ShowId,
        val write: EpisodeWrite,
        val imageUrl: String? = null,
        val leftFeedAt: Instant? = null,
    )

    private data class StoredProgress(
        val position: SyncedValue<Duration>,
        val playedAt: SyncTimestamp?,
        val playerLength: Duration?,
        val pendingUpload: Boolean,
        val fromSync: Boolean,
    ) {
        val synced get() = SyncedProgress(position, playedAt)

        val record
            get() = ProgressRecord(
                position = position.value,
                isPlayed = playedAt != null,
                playerLength = playerLength,
                lastPlayedAt = Instant.ofEpochMilli(position.updatedAt.epochMillis),
            )
    }

    private data class Stored(
        val shows: List<StoredShow> = emptyList(),
        val episodes: List<StoredEpisode> = emptyList(),
        val progress: Map<EpisodeKey, StoredProgress> = emptyMap(),
        val progressUser: String? = null,
        val progressReadUpTo: SyncTimestamp? = null,
        val follows: Map<DirectoryId, Pair<Boolean, Instant>> = emptyMap(),
        val followFeedUrls: Map<DirectoryId, String> = emptyMap(),
        val orders: SyncedEpisodeOrders = emptyMap(),
    ) {
        fun keyOf(episodeId: EpisodeId): EpisodeKey? = episodes.firstOrNull { it.id == episodeId }?.let { episode ->
            shows.firstOrNull {
                it.id == episode.showId
            }?.let { EpisodeKey(it.write.directoryId, episode.write.itemKey) }
        }

        fun syncedFollows(): SyncedFollows = follows.mapValues { (directoryId, follow) ->
            SyncedValue(
                Follow(feedUrl = followFeedUrls.getValue(directoryId), followed = follow.first),
                SyncTimestamp(follow.second.toEpochMilli()),
            )
        }

        fun showOf(show: StoredShow): Show {
            val feedOrder = show.write.kind.episodeOrder
            return Show(
                id = show.id,
                directoryId = show.write.directoryId,
                title = show.write.title,
                ownerId = show.write.ownerKey,
                ownerName = show.write.ownerName,
                isFollowed = follows[show.write.directoryId]?.first == true,
                episodeOrder = orders[show.write.directoryId]?.value?.order ?: feedOrder,
                feedEpisodeOrder = feedOrder,
            )
        }

        fun recordOf(episode: StoredEpisode) = EpisodeRecord(
            id = episode.id,
            showId = episode.showId,
            itemKey = episode.write.itemKey,
            title = episode.write.title,
            publishedAt = episode.write.publishedAt,
            feedLength = episode.write.length,
            description = episode.write.description,
            audioUrl = episode.write.audioUrl,
            audioSizeBytes = episode.write.audioSizeBytes,
            progress = progress[keyOf(episode.id)]?.record,
            leftFeedAt = episode.leftFeedAt,
        )
    }
}

/** The spelling most have, and the first A to Z among those tied, as the database picks it. */
private fun mostCommonSpelling(names: List<String?>): String? = names.groupingBy { it }.eachCount()
    .entries
    .sortedWith(compareByDescending<Map.Entry<String?, Int>> { it.value }.thenBy(nullsFirst()) { it.key })
    .first()
    .key
