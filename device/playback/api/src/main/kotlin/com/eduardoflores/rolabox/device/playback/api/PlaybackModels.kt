package com.eduardoflores.rolabox.device.playback.api

import com.eduardoflores.rolabox.device.library.api.AlbumId
import com.eduardoflores.rolabox.device.library.api.ArtistId
import com.eduardoflores.rolabox.device.library.api.ArtworkRef
import com.eduardoflores.rolabox.device.library.api.GenreId
import com.eduardoflores.rolabox.device.library.api.SongId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import kotlin.time.Duration

/** Which item of which kind: one case per kind of item the queue can hold. */
sealed interface PlaybackItemId {
    data class Song(val id: SongId) : PlaybackItemId

    /** An episode of a podcast, which keeps its own position. */
    data class Episode(val id: EpisodeId) : PlaybackItemId
}

/**
 * An item in the queue, with what Now Playing shows: the names of its artist and album, not their ids. Where
 * its audio is doesn't belong here, since the screens see it. What the library doesn't know is
 * `null`, and the screens have the words for it. [artwork] is where its cover is, not the image,
 * and `null` for a kind of item that can't have one. An episode's [artist] is its show and its [album] its
 * owner, and its [artwork] is `null`: its artwork is the podcasts'. [duration] is the library's, or the
 * podcasts', until the player knows the length of its audio, and the player's from then on.
 */
data class PlaybackItem(
    val id: PlaybackItemId,
    val title: String?,
    val artist: String?,
    val album: String?,
    val duration: Duration,
    val artwork: ArtworkRef?,
)

/** The items that couldn't be played in a run of skips, [count] of them: the [last] one, and why it failed. */
data class SkippedItems(val last: PlaybackItem, val error: PlaybackError.Unplayable, val count: Int)

/**
 * What happens at the ends of the queue. [Off] ends it after its last item. [One] starts the item that ends
 * again, and ⏮ and ⏭ move as with [Off]. [All] starts the first item after the last, and ⏮ and ⏭ wrap.
 */
enum class RepeatMode { Off, One, All }

/** Which way [PlaybackController.startSeeking] moves the position. */
enum class SeekDirection { Backward, Forward }

/**
 * The list an item was selected from. Playing an item queues the whole list, in the order it is shown, except for an
 * [Episode], which is queued alone.
 */
sealed interface PlaybackSource {
    /** Every song of the library. */
    data object AllSongs : PlaybackSource

    data class ByArtist(val artistId: ArtistId) : PlaybackSource

    data class ByAlbum(val albumId: AlbumId) : PlaybackSource

    /** An artist's songs in a genre, from "All Songs" under the genre. */
    data class ByGenreAndArtist(val genreId: GenreId, val artistId: ArtistId) : PlaybackSource

    /** An album's songs in a genre, from the album under the genre. */
    data class ByGenreAndAlbum(val genreId: GenreId, val albumId: AlbumId) : PlaybackSource

    /** One episode, queued alone: nothing plays after it. */
    data class Episode(val id: EpisodeId) : PlaybackSource
}
