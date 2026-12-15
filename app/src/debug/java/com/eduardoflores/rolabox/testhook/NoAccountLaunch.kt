package com.eduardoflores.rolabox.testhook

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.eduardoflores.rolabox.MainActivity
import com.eduardoflores.rolabox.common.userdata.api.UserDataRepository
import com.eduardoflores.rolabox.common.util.ProcessStartTask
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.runBlocking

/**
 * The boolean extra that launches the app past Sign in, without an account. A release is checked for the start of this
 * name (build-logic's ReleaseTestHooks.kt), so every test hook has a string that begins with it.
 */
internal const val NO_ACCOUNT_EXTRA = "rolabox_testhook_no_account"

/**
 * Lets a device test start on the main menu: a launch with [NO_ACCOUNT_EXTRA] makes the choice that "Use offline
 * without an account" makes, so nothing in the app knows it was launched by a test.
 *
 * The main thread waits for the choice to be stored, before the activity is created, because the activity is what reads
 * it to decide where to start.
 */
internal class NoAccountLaunch @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userDataRepository: UserDataRepository,
) : ProcessStartTask {
    override fun onProcessStart() {
        (context as Application).registerActivityLifecycleCallbacks(
            object : ActivityCallbacks {
                override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                    val asked = activity is MainActivity && activity.intent.getBooleanExtra(NO_ACCOUNT_EXTRA, false)
                    if (asked && savedInstanceState == null) chooseNoAccount()
                }
            },
        )
    }

    private fun chooseNoAccount() = runBlocking {
        userDataRepository.setOfflineModeChosen(true).onLeft { error ->
            Log.e(TAG, "The choice of no account wasn't stored, so Sign in shows: $error")
        }
    }

    private companion object {
        const val TAG = "RolaboxTestHook"
    }
}

/** [Application.ActivityLifecycleCallbacks] with nothing to implement but what is needed. */
private interface ActivityCallbacks : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
