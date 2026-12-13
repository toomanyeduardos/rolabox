package com.eduardoflores.rolabox.device.playback.impl

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.test.utils.robolectric.RobolectricUtil
import androidx.media3.test.utils.robolectric.ShadowMediaCodecConfig
import androidx.test.core.app.ApplicationProvider
import com.eduardoflores.rolabox.common.userdata.api.UserDataRepository
import com.eduardoflores.rolabox.common.userdata.testing.FakeUserDataRepository
import com.eduardoflores.rolabox.device.library.testing.audio.FixtureContent
import com.eduardoflores.rolabox.device.library.testing.audio.Mp3Stream
import com.eduardoflores.rolabox.device.library.testing.audio.Mp3Tags
import com.eduardoflores.rolabox.device.playback.impl.di.PlaybackModule
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import java.io.File
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

/**
 * When the media notification shows. It must never be there while the service is out of the foreground: the system then
 * closes the app without telling the service, and what is on screen stays.
 *
 * The service is the real one, made anew for each test. On a device it outlives a test, and with it the time Media3
 * keeps it in the foreground after a pause.
 */
@HiltAndroidTest
@UninstallModules(PlaybackModule::class)
@Config(application = HiltTestApplication::class)
@RunWith(RobolectricTestRunner::class)
@OptIn(UnstableApi::class)
class MediaNotificationTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @get:Rule
    val codecs: ShadowMediaCodecConfig = ShadowMediaCodecConfig.withAllDefaultSupportedCodecs()

    @get:Rule
    val folder = TemporaryFolder()

    // The service reads Use Mobile Data for its player's stream.
    @BindValue
    val userData: UserDataRepository = FakeUserDataRepository()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private lateinit var service: ServiceController<PlaybackService>
    private lateinit var player: Player

    @Before
    fun setUp() {
        val file = File(folder.root, "song.mp3")
        file.writeBytes(FixtureContent.Mp3(Mp3Tags.None, Mp3Stream(durationMs = 20_000)).bytes())
        service = Robolectric.buildService(PlaybackService::class.java).create()
        val controller =
            MediaSession.ControllerInfo.createTestOnlyControllerInfo(
                app.packageName,
                0,
                0,
                0,
                0,
                true,
                Bundle.EMPTY,
                true,
            )
        val session = checkNotNull(service.get().onGetSession(controller))
        service.get().addSession(session)
        player = session.player
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        player.prepare()
        RobolectricUtil.runMainLooperUntil { player.playbackState == Player.STATE_READY }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        service.destroy()
    }

    @Test
    fun loadedAndNotPlayed_showsNone_andPlayingShowsIt() {
        assertNull(notification())

        play()

        assertNotNull(notification())
    }

    @Test
    fun paused_itStaysForTenMinutes_andThenGoes() {
        play()
        player.pause()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(notification())

        shadowOf(Looper.getMainLooper()).idleFor(
            Duration.ofMillis(MediaSessionService.DEFAULT_FOREGROUND_SERVICE_TIMEOUT_MS + 1),
        )

        assertNull(notification())
    }

    private fun play() {
        player.play()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun notification(): Notification? =
        app.getSystemService(NotificationManager::class.java).activeNotifications
            .firstOrNull { it.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) }
            ?.notification
}
