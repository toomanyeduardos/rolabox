package com.eduardoflores.rolabox.device.playback.impl

import com.eduardoflores.rolabox.device.podcasts.api.EpisodeId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeProgressRepository
import kotlin.time.Duration
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * What was listened to on the user's other phones, as the podcasts sync it.
 *
 * [onLastListened] is given the episode listened to last, on any phone, and loads it, paused, only when nothing is
 * loaded: what is loaded always stays, and a queue that ends here leaves the player empty until the app comes to the
 * front again. [onMoved] is given where another phone left the episode [loaded], and moves it there only while it is
 * paused. Nothing that plays is ever touched.
 */
internal class OtherPhones(
    private val progress: EpisodeProgressRepository,
    private val loaded: Flow<EpisodeId?>,
    private val onLastListened: suspend (EpisodeId) -> Unit,
    private val onMoved: suspend (EpisodeId, Duration) -> Unit,
) {
    /** Follows them until it is cancelled. */
    suspend fun follow(): Unit = coroutineScope {
        launch {
            progress.observeLastListenedElsewhere().collect { last -> last.getOrNull()?.let { onLastListened(it) } }
        }
        loaded.distinctUntilChanged().collectLatest { episode ->
            if (episode != null) {
                progress.observePositionElsewhere(episode).collect { position ->
                    position.getOrNull()?.let { onMoved(episode, it) }
                }
            }
        }
    }
}

/**
 * The position of the episode loaded that the podcasts have, read from them or given to them last. While it rests where
 * it was read, nothing was listened to, so there is nothing to give them: it would be the latest, over where another
 * phone is by then.
 */
internal class PodcastsPosition {
    private var position: Duration? = null
    private var rests = false

    /** The episode was loaded at, or moved to, a [position] read from the podcasts. */
    fun readAt(position: Duration) {
        this.position = position
        rests = true
    }

    /** Something else is loaded. */
    fun forget() {
        position = null
        rests = false
    }

    fun isAt(here: Duration): Boolean = here == position

    /** Whether [here] is to be given to the podcasts, which have it from then on. */
    fun isNewAt(here: Duration): Boolean {
        if (rests && isAt(here)) return false
        position = here
        rests = false
        return true
    }
}
