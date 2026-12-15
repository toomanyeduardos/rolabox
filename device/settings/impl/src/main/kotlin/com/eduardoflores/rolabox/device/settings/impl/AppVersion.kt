package com.eduardoflores.rolabox.device.settings.impl

import android.content.Context
import android.content.pm.ApplicationInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The installed app's version, as About shows it. An interface so the ViewModel's tests don't need Android. */
internal fun interface AppVersion {
    fun name(): String
}

/**
 * Reads the version name the app was built with. `:app` sets it, and Settings can't see `:app`. The debug build,
 * which installs beside the Play build, is the debuggable one.
 */
internal class PackageAppVersion @Inject constructor(@param:ApplicationContext private val context: Context) :
    AppVersion {
    override fun name(): String = shownVersion(
        versionName = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty(),
        isDebugBuild = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
    )
}

/**
 * The version as About shows it: [versionName], marked `-debug` on the debug build so it can't be mistaken for the
 * Play build. Only the shown text has the mark; the version name itself is the same in every build.
 */
internal fun shownVersion(versionName: String, isDebugBuild: Boolean): String =
    if (isDebugBuild) "$versionName$DEBUG_MARK" else versionName

private const val DEBUG_MARK = "-debug"
