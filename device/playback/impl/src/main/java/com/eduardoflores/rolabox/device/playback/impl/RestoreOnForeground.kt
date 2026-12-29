package com.eduardoflores.rolabox.device.playback.impl

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.eduardoflores.rolabox.common.util.ApplicationScope
import com.eduardoflores.rolabox.common.util.ProcessStartTask
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Loads what was stored each time the app comes to the front, and stores where it is each time it goes to the
 * background. Never at the start of the process alone: a process the system starts in the background, for a
 * bind of the session, a job or a media button, leaves the player empty, so no media notification shows with the app
 * never opened. A play with nothing loaded gets the stored point through the session's resumption.
 *
 * While the app is in front, playback also follows what is listened to on the user's other phones, once what was
 * stored here is loaded, so that comes first.
 */
internal class RestoreOnForeground(
    private val playback: MediaPlayback,
    private val scope: CoroutineScope,
    private val lifecycle: () -> Lifecycle,
) : ProcessStartTask {
    @Inject
    constructor(playback: MediaPlayback, @ApplicationScope scope: CoroutineScope) :
        this(playback, scope, { ProcessLifecycleOwner.get().lifecycle })

    override fun onProcessStart() {
        // The process lifecycle must be observed from the main thread, which a task runs on.
        lifecycle().addObserver(
            object : DefaultLifecycleObserver {
                private var following: Job? = null

                override fun onStart(owner: LifecycleOwner) {
                    val restoring = scope.launch { playback.restore() }
                    following = scope.launch {
                        restoring.join()
                        playback.followOtherPhones()
                    }
                }

                override fun onStop(owner: LifecycleOwner) {
                    following?.cancel()
                    scope.launch { playback.storeNow() }
                }
            },
        )
    }
}
