package com.eduardoflores.rolabox.device.playback.impl

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.eduardoflores.rolabox.common.designsystem.R
import com.eduardoflores.rolabox.device.library.api.ArtworkRepository
import com.eduardoflores.rolabox.device.playback.impl.downloads.EpisodeCache
import com.eduardoflores.rolabox.device.playback.impl.downloads.EpisodeNetworkPolicy
import com.eduardoflores.rolabox.device.playback.impl.downloads.episodeCacheKey
import com.eduardoflores.rolabox.device.podcasts.api.PodcastArtworkRepository
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import java.util.Optional
import javax.inject.Inject
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel

/**
 * Owns the player and its session: nothing else holds the [ExoPlayer]. The device reaches it through
 * a `MediaController`, as the system's controls and the media buttons do, so every way in plays the same
 * player. Media3 makes it a foreground service while the player plays and for ten minutes after it pauses, and
 * the media notification shows only then. It plays on in the background, and stops when the app is closed from the
 * recents. It stores where it is when it stops, and what a media button resumes after the app was closed or killed is
 * what was stored.
 */
@AndroidEntryPoint
internal class PlaybackService : MediaSessionService() {
    // Absent in tests that replace PlaybackModule, whose session only plays what it is given.
    @Inject
    lateinit var resumption: Optional<SessionResumption>

    // Absent in this module's instrumented tests, whose graph has no library: the session then loads what Media3 does.
    @Inject
    lateinit var artwork: Optional<ArtworkRepository>

    // Absent there too: an episode then has no artwork in the notification.
    @Inject
    lateinit var episodeArtwork: Optional<PodcastArtworkRepository>

    // The cache the episodes download into, which the player reads them through.
    @Inject
    lateinit var episodes: EpisodeCache

    // Whether an episode's bytes may come over the network now, which the player's stream follows.
    @Inject
    lateinit var network: EpisodeNetworkPolicy

    private var session: MediaSession? = null

    // Where the artwork loads, for as long as the service lives.
    private val scope = MainScope()

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ds_ic_notification)
            },
        )
        val player = buildPlayer(this, episodes.playerDataSource(this) { network.state.value.needsWifi })
        // The play order that Rolabox's controller sends, which only the ExoPlayer can take.
        player.addListener(PlayOrderKeeper(player))
        // ⏮ and ⏭ of every controller skip by seconds while an episode is loaded.
        session = MediaSession.Builder(this, EpisodeSkips(player))
            .setCallback(SessionCallback(resumption.orElse(null), packageName))
            .apply { artwork.ifPresent { setBitmapLoader(artworkLoader(it)) } }
            .apply { theApp()?.let(::setSessionActivity) }
            .build()
    }

    /** The artwork of the notification and the lock screen, as Now Playing shows it. */
    @OptIn(UnstableApi::class)
    private fun artworkLoader(artwork: ArtworkRepository) = ArtworkBitmapLoader(
        artwork = artwork,
        fallback = DataSourceBitmapLoader(this),
        scope = scope,
        episodeArtwork = episodeArtwork.orElse(null),
    )

    /** What the notification opens: the app's launcher activity, which only `:app` knows. */
    private fun theApp(): PendingIntent? = packageManager.getLaunchIntentForPackage(packageName)?.let {
        PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    // The notification shows only while the service is in the foreground, so the system takes it away with the process.
    // Media3 would also show it for a queue that was loaded and never played, and once the service has left the
    // foreground some time after a pause. The service isn't started then, so the system doesn't tell it that the app
    // was closed: it kills the process, and the notification would stay on screen with nothing behind it.
    //
    // With nothing loaded, or the session gone, Media3 removes it itself, and drops one still waiting for its artwork.
    //
    // Void is the type of the method it overrides.
    @Suppress("ForbiddenVoid")
    @OptIn(UnstableApi::class)
    override fun onUpdateNotificationAsync(
        session: MediaSession,
        startInForegroundRequired: Boolean,
    ): ListenableFuture<Void?> {
        val isLoaded = isSessionAdded(session) && session.player.mediaItemCount > 0
        if (startInForegroundRequired || !isLoaded) {
            return super.onUpdateNotificationAsync(session, startInForegroundRequired)
        }
        removeNotification()
        return Futures.immediateFuture(null)
    }

    @OptIn(UnstableApi::class)
    private fun removeNotification() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java)
            .cancel(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID)
    }

    // Closing the app stops playback, whether it plays or is paused. Media3 would let it play on.
    //
    // The service stops and its notification goes with it. Media3 only stops it, and when it wasn't in the foreground
    // the system kills the process right after, before onDestroy, so what Media3 posts while it stops stays on screen.
    // So the session is removed first, which keeps Media3 from posting, and the notification is cancelled.
    @OptIn(UnstableApi::class)
    override fun onTaskRemoved(rootIntent: Intent?) {
        session?.let { current ->
            removeSession(current)
            removeNotification()
        }
        super.onTaskRemoved(rootIntent)
        // The process outlives this when it was playing, or an episode is downloading, and the app may be opened again.
        // A session the service no longer has would play with no foreground and no notification, so it goes: its
        // controller disconnects, and connects to a new service.
        release()
    }

    override fun onDestroy() {
        release()
        scope.cancel()
        super.onDestroy()
    }

    private fun release() {
        session?.run {
            resumption.ifPresent { it.onServiceStopping(player) }
            player.release()
            release()
        }
        session = null
    }
}

/**
 * The player of the service, with the threshold of ⏮, the skips of an episode
 * and the phone's media volume as the volume. It handles audio focus as music, and pauses when the
 * headphones go. It reads through [dataSource] when there is one: the
 * episodes' cache, and Media3's default for a song. [configure] is for the tests, which set Media3's fake
 * clock.
 */
// The threshold and the device volume are decisions of the playback ADR, and Media3 marks them unstable: an upgrade may
// change them.
@OptIn(UnstableApi::class)
internal fun buildPlayer(
    context: Context,
    dataSource: DataSource.Factory? = null,
    configure: ExoPlayer.Builder.() -> Unit = {},
): ExoPlayer = ExoPlayer.Builder(context)
    .apply { dataSource?.let { setMediaSourceFactory(DefaultMediaSourceFactory(it)) } }
    .setMaxSeekToPreviousPositionMs(RestartThreshold.inWholeMilliseconds)
    .setSeekBackIncrementMs(SkipBack.inWholeMilliseconds)
    .setSeekForwardIncrementMs(SkipForward.inWholeMilliseconds)
    .setDeviceVolumeControlEnabled(true)
    .setAudioAttributes(MusicAttributes, true)
    .setHandleAudioBecomingNoisy(true)
    .apply(configure)
    .build()

/** The connection hint that marks Rolabox's own controller, which [SessionConnection] sends. */
internal const val OWN_CONTROLLER = "com.eduardoflores.rolabox.OWN_CONTROLLER"

private val MusicAttributes = AudioAttributes.Builder()
    .setUsage(C.USAGE_MEDIA)
    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
    .build()

/**
 * A controller sends its items to the session without where their audio is, unless it's in the same process.
 * The URI goes along in the request metadata, as Media3 expects, and is put back here. A play with nothing loaded, from
 * a media button or the system's controls, gets what [resumption] restores.
 *
 * Shuffle and repeat are the device's settings, which change only in its Settings: only Rolabox's
 * own controller, from [packageName] and with [OWN_CONTROLLER] in its hints, may set them, and only it may set the
 * playlist's metadata, which carries the play order (setPlayOrder). Every other controller, the notification's and the
 * system's among them, is offered none of the three, so the system's controls show no button for them.
 */
internal class SessionCallback(private val resumption: SessionResumption?, private val packageName: String) :
    MediaSession.Callback {
    @OptIn(UnstableApi::class)
    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        val isOwn = controller.packageName == packageName && controller.connectionHints.getBoolean(OWN_CONTROLLER)
        val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
        if (!isOwn) {
            result.setAvailablePlayerCommands(
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                    .removeAll(
                        Player.COMMAND_SET_SHUFFLE_MODE,
                        Player.COMMAND_SET_REPEAT_MODE,
                        Player.COMMAND_SET_PLAYLIST_METADATA,
                    )
                    .build(),
            )
        }
        return result.build()
    }

    @OptIn(UnstableApi::class)
    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        isForPlayback: Boolean,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
        resumption?.resumption() ?: super.onPlaybackResumption(mediaSession, controller, isForPlayback)

    // The custom cache key is unstable in Media3, and what reads an episode from its download.
    @OptIn(UnstableApi::class)
    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>,
    ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(
        mediaItems.map { item ->
            val uri = item.requestMetadata.mediaUri
            if (item.localConfiguration == null && uri != null) {
                // An episode is read through the cache by its own key, which the media ID gives back.
                item.buildUpon().setUri(uri).setCustomCacheKey(episodeOfMediaId(item.mediaId)?.let(::episodeCacheKey))
                    .build()
            } else {
                item
            }
        },
    )
}
