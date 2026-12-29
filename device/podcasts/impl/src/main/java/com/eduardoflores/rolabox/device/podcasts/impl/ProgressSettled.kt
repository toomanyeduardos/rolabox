package com.eduardoflores.rolabox.device.podcasts.impl

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Tells sync when progress stored here is worth uploading. A position is stored every few seconds while an episode
 * plays, and uploading each would write to the cloud all the time, so only a settled one is told: a pause, a stop, an
 * end, or another episode. A sync that runs for something else uploads what is stored by then all the same.
 */
@Singleton
internal class ProgressSettled @Inject constructor() {
    private val signal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var untold = false

    val settled: Flow<Unit> = signal

    /** Progress was stored, or was already what is stored when it isn't [changed]. */
    @Synchronized
    fun onStored(changed: Boolean, settled: Boolean) {
        untold = untold || changed
        if (settled && untold) {
            untold = false
            signal.tryEmit(Unit)
        }
    }
}
