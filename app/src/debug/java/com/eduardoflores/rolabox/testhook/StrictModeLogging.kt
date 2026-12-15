package com.eduardoflores.rolabox.testhook

import android.os.StrictMode
import com.eduardoflores.rolabox.common.util.ProcessStartTask
import javax.inject.Inject

/**
 * Logs what StrictMode finds in debug builds, under its own `StrictMode` tag: disk or network work on the main thread,
 * and leaked resources. It only logs, so a violation in a library doesn't stop a test or a developer.
 */
internal class StrictModeLogging @Inject constructor() : ProcessStartTask {
    override fun onProcessStart() {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectAll().penaltyLog().build())
    }
}
