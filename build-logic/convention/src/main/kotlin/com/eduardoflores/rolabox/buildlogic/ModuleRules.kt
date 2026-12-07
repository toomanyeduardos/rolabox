package com.eduardoflores.rolabox.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.artifacts.ProjectDependency

private const val APP_PATH = ":app"

// The product areas, and what they share (ADR-001).
private const val AUTH_PREFIX = ":auth:"
private const val DEVICE_PREFIX = ":device:"
private const val COMMON_PREFIX = ":common:"

// The modules that aren't split, because they have nothing to hide behind an interface.
private const val UTIL_PATH = ":common:util"
private const val DESIGNSYSTEM_PATH = ":common:designsystem"
private const val DEVICE_HOST_PATH = ":device:host"

// The one place where auth depends on the device: the account section of the settings list.
private const val AUTH_SETTINGS_PATH = ":auth:settings:impl"
private const val DEVICE_SETTINGS_API_PATH = ":device:settings:api"

// A part is split into :api, :impl and :testing, at any depth.
private const val API_SUFFIX = ":api"
private const val IMPL_SUFFIX = ":impl"
private const val TESTING_SUFFIX = ":testing"

// The playback screens never see the playback engine's side of the area (ADR-005 rule 15).
private const val PLAYBACK_UI_PREFIX = ":device:playback:ui:"
private const val PLAYBACK_IMPL_PATH = ":device:playback:impl"
private const val PLAYBACK_TESTING_PATH = ":device:playback:testing"

// A data part's local and network sides are sub-parts, seen only from inside the part (ADR-001 rule 51).
private val SUB_PART_API = Regex("^(.+):(local|network):api$")
private const val NETWORK_IMPL_SUFFIX = ":network:impl"

// Sync is a mechanism that names no data: the part that owns the data syncs it (ADR-001 rule 54).
private const val SYNC_PREFIX = ":common:sync:"
private const val USERDATA_PREFIX = ":common:userdata:"

// Firestore is a dependency of :network:impl modules and :common:firestore only (ADR-001 rule 53), and only
// :network:impl modules depend on :common:firestore (ADR-001 rule 72).
private const val FIREBASE_GROUP = "com.google.firebase"
private const val FIRESTORE_NAME_PREFIX = "firebase-firestore"
private const val FIRESTORE_PATH = ":common:firestore"

// Crashlytics is a dependency of :common:crashreporting:impl only (ADR-002 rule 30).
private const val CRASHLYTICS_NAME_PREFIX = "firebase-crashlytics"
private const val CRASHREPORTING_IMPL_PATH = ":common:crashreporting:impl"

// App Check is a dependency of :common:appcheck:impl only, and its debug provider only of debug builds (ADR-003 rule 45).
private const val APPCHECK_NAME_PREFIX = "firebase-appcheck"
private const val APPCHECK_DEBUG_NAME = "firebase-appcheck-debug"
private const val APPCHECK_IMPL_PATH = ":common:appcheck:impl"
private const val DEBUG_CONFIGURATION_PREFIX = "debug"

// Media3 is a dependency of the playback engine's module only (ADR-006 rule 9).
private const val MEDIA3_GROUP = "androidx.media3"

// Room and SQLite are dependencies of :local:impl modules only (ADR-006 rule 15).
private val DATABASE_GROUPS = setOf("androidx.room", "androidx.sqlite")

// Artwork is loaded by the library itself, with no image library (ADR-006 rule 27): Coil, Glide, Picasso and Fresco.
private val IMAGE_LIBRARY_GROUPS =
    setOf("io.coil-kt", "io.coil-kt.coil3", "com.github.bumptech.glide", "com.squareup.picasso", "com.facebook.fresco")
private const val LOCAL_IMPL_SUFFIX = ":local:impl"

// HTTP and JSON are dependencies of :network:impl modules only (ADR-006 rule 36).
private const val OKHTTP_GROUP = "com.squareup.okhttp3"
private const val KOTLINX_GROUP = "org.jetbrains.kotlinx"
private const val SERIALIZATION_JSON_PREFIX = "kotlinx-serialization-json"

// What :app's own code uses from the product areas (ADR-001 rule 13). It also uses :common, and lists every :impl.
private val APP_ALLOWED_API_PATHS = setOf(":auth:data:api", ":auth:ui:api", ":device:ui:api")

private val IMPL_ALLOWED_PATHS = setOf(UTIL_PATH, DESIGNSYSTEM_PATH)
private val DEVICE_HOST_ALLOWED_PATHS = setOf(UTIL_PATH, DESIGNSYSTEM_PATH)

private val ANDROID_PLUGINS = listOf("com.android.application", "com.android.library")
private const val DAGGER_GROUP = "com.google.dagger"
private const val PAPARAZZI_GROUP = "app.cash.paparazzi"
private const val PAPARAZZI_PLUGIN = "app.cash.paparazzi"

/** Checks the `[enforced]` dependency rules of ADR-001, ADR-002, ADR-004 and ADR-006 while the build is configured. */
internal fun Project.enforceModuleRules() {
    val modulePath = path

    if (modulePath.isApi()) {
        ANDROID_PLUGINS.forEach { pluginId ->
            pluginManager.withPlugin(pluginId) {
                throw GradleException(
                    "Module rule violated: $modulePath applies $pluginId. " +
                        "ADR-001 rule 6: an :api is a JVM module with no Android dependencies.",
                )
            }
        }
    }

    configurations.configureEach {
        val configurationName = name
        dependencies.withType(ProjectDependency::class.java).configureEach {
            val violation = projectDependencyViolation(modulePath, path, configurationName)
            if (violation != null) {
                throw GradleException(
                    "Module rule violated: $modulePath -> $path ($configurationName). $violation.",
                )
            }
        }
    }

    enforceExternalDependencyRules()
}

// Catalog dependencies are added lazily, and resolution doesn't pass them through configureEach,
// so they're checked once the build file has been evaluated.
private fun Project.enforceExternalDependencyRules() = afterEvaluate {
    configurations.forEach { configuration ->
        configuration.dependencies.withType(ExternalModuleDependency::class.java).forEach { dependency ->
            val violation = externalDependencyViolation(
                path,
                dependency.group,
                dependency.name,
                pluginManager.hasPlugin(PAPARAZZI_PLUGIN),
                configuration.name,
            )
            if (violation != null) {
                throw GradleException(
                    "Module rule violated: $path -> ${dependency.group}:${dependency.name} (${configuration.name}). " +
                        "$violation.",
                )
            }
        }
    }
}

internal fun externalDependencyViolation(
    modulePath: String,
    group: String?,
    name: String,
    appliesPaparazzi: Boolean,
    configurationName: String = "implementation",
): String? =
    when {
        modulePath.isApi() && group == DAGGER_GROUP ->
            "ADR-001 rule 38: :api modules use only javax.inject and contain no Hilt modules"

        group == FIREBASE_GROUP && name.startsWith(FIRESTORE_NAME_PREFIX) &&
            !modulePath.endsWith(NETWORK_IMPL_SUFFIX) && modulePath != FIRESTORE_PATH ->
            "ADR-001 rule 53: Firestore is a dependency of :network:impl modules and $FIRESTORE_PATH only. Map " +
                "the data in the part's :network:impl, and reach it through its :network:api"

        group == FIREBASE_GROUP && name.startsWith(CRASHLYTICS_NAME_PREFIX) && modulePath != CRASHREPORTING_IMPL_PATH ->
            "ADR-002 rule 30: Crashlytics is a dependency of $CRASHREPORTING_IMPL_PATH only. Report a non-fatal " +
                "error through NonFatalReport in :common:util"

        group == FIREBASE_GROUP && name.startsWith(APPCHECK_NAME_PREFIX) && modulePath != APPCHECK_IMPL_PATH ->
            "ADR-003 rule 45: App Check is a dependency of $APPCHECK_IMPL_PATH only. It installs the provider " +
                "for the whole app, and Firestore and Auth find it through Firebase's components"

        group == FIREBASE_GROUP && name == APPCHECK_DEBUG_NAME &&
            !configurationName.startsWith(DEBUG_CONFIGURATION_PREFIX) ->
            "ADR-003 rule 45: the App Check debug provider is only a debug dependency (debugImplementation), so it " +
                "is never in a release build"

        group == MEDIA3_GROUP && modulePath != PLAYBACK_IMPL_PATH ->
            "ADR-006 rule 9: Media3 is a dependency of $PLAYBACK_IMPL_PATH only. Reach playback through " +
                "PlaybackController and PlaybackState in :device:playback:api"

        group in DATABASE_GROUPS && !modulePath.endsWith(LOCAL_IMPL_SUFFIX) ->
            "ADR-006 rule 15: Room and SQLite are dependencies of :local:impl modules only. Keep the part's " +
                "database in its :local:impl, and reach it through its :local:api"

        (group == OKHTTP_GROUP || group == KOTLINX_GROUP && name.startsWith(SERIALIZATION_JSON_PREFIX)) &&
            !modulePath.endsWith(NETWORK_IMPL_SUFFIX) ->
            "ADR-006 rule 36: OkHttp and kotlinx-serialization-json are dependencies of :network:impl modules " +
                "only. Make the request in the part's :network:impl, and reach it through its :network:api"

        group in IMAGE_LIBRARY_GROUPS ->
            "ADR-006 rule 27: no image-loading library is a dependency. Load artwork through ArtworkRepository " +
                "in :device:library:api"

        group == PAPARAZZI_GROUP && !appliesPaparazzi ->
            "ADR-004 rule 10: Paparazzi comes only from the rolabox.android.paparazzi plugin, which the module doesn't apply"

        else -> null
    }

/**
 * ADR-003 rule 1: Rolabox is one app, so no module declares product flavors. Called from the
 * Android convention plugins once the module's `android {}` block is final.
 */
internal fun CommonExtension.enforceNoProductFlavors(modulePath: String) {
    if (flavorDimensions.isNotEmpty() || productFlavors.isNotEmpty()) {
        throw GradleException(
            "Module rule violated: $modulePath declares product flavors ${productFlavors.names}. " +
                "ADR-003 rule 1: there are no product flavors; offline is a choice the user makes in the app.",
        )
    }
}

/** ADR-001 rules 1 to 8 and 13, ADR-001 rules 51 and 54, ADR-001 rule 72, and ADR-005 rule 15, in the order a violation is most useful to read. Null when the dependency is allowed. */
@Suppress("CyclomaticComplexMethod") // One branch per rule, which is what makes it readable.
internal fun projectDependencyViolation(modulePath: String, dependencyPath: String, configurationName: String): String? {
    val subPartApiViolation = subPartApiViolation(modulePath, dependencyPath)
    return when {
        // A module's own test fixtures.
        dependencyPath == modulePath -> null

        // More specific than rules 4 and 7 below, so a playback screen gets the reason in its own terms.
        modulePath.startsWith(PLAYBACK_UI_PREFIX) &&
            (dependencyPath == PLAYBACK_IMPL_PATH ||
                dependencyPath == PLAYBACK_TESTING_PATH && !configurationName.isTestConfiguration()) ->
            "ADR-005 rule 15: the playback screens ($PLAYBACK_UI_PREFIX*) depend on the playback state only " +
                "through :device:playback:api, never on $PLAYBACK_IMPL_PATH, and on $PLAYBACK_TESTING_PATH " +
                "only from test configurations"

        // ADR-001 rule 1 allows it, since both are :common. Every other part is already kept from sync by that rule.
        modulePath.startsWith(SYNC_PREFIX) && dependencyPath.startsWith(USERDATA_PREFIX) ->
            "ADR-001 rule 54: no :common:sync module depends on a :common:userdata module. The part that owns " +
                "synced data implements the Syncer of :common:sync:api and adds it to the set"

        // More specific than ADR-001 rule 5, so a module that isn't a :network:impl gets the reason in these terms.
        dependencyPath == FIRESTORE_PATH && !modulePath.endsWith(NETWORK_IMPL_SUFFIX) ->
            "ADR-001 rule 72: only :network:impl modules depend on $FIRESTORE_PATH. Reach Firestore through the " +
                "part's :network:api"

        dependencyPath.isTesting() && !configurationName.isTestConfiguration() ->
            "ADR-001 rule 7: testing modules (:common:testing and every :testing) may only be used from test " +
                "configurations (testImplementation, androidTestImplementation)"

        modulePath.startsWith(COMMON_PREFIX) && !dependencyPath.startsWith(COMMON_PREFIX) ->
            "ADR-001 rule 1: :common:* modules may only depend on :common:* modules. Declare an interface in " +
                "the common module's :api, and let the product area implement it"

        modulePath.startsWith(DEVICE_PREFIX) && dependencyPath.startsWith(AUTH_PREFIX) ->
            "ADR-001 rule 2: no :device module may depend on an :auth module"

        modulePath.startsWith(AUTH_PREFIX) && dependencyPath.startsWith(DEVICE_PREFIX) &&
            !(modulePath == AUTH_SETTINGS_PATH && dependencyPath == DEVICE_SETTINGS_API_PATH) ->
            "ADR-001 rule 3: the only :auth module that may depend on a :device module is $AUTH_SETTINGS_PATH, " +
                "and only on $DEVICE_SETTINGS_API_PATH"

        modulePath != APP_PATH && dependencyPath.isImpl() ->
            "ADR-001 rule 4: only $APP_PATH may depend on :impl modules; depend on the part's :api instead"

        subPartApiViolation != null -> subPartApiViolation

        dependencyPath == DEVICE_HOST_PATH && !(modulePath.startsWith(DEVICE_PREFIX) && modulePath.isImpl()) ->
            "ADR-001 rule 8: only :device :impl modules may depend on $DEVICE_HOST_PATH"

        modulePath == DEVICE_HOST_PATH && !dependencyPath.isTesting() &&
            dependencyPath !in DEVICE_HOST_ALLOWED_PATHS ->
            "ADR-001 rule 8: $DEVICE_HOST_PATH may only depend on $DESIGNSYSTEM_PATH and $UTIL_PATH"

        modulePath == APP_PATH && !configurationName.isTestConfiguration() && !dependencyPath.isImpl() &&
            !dependencyPath.startsWith(COMMON_PREFIX) && dependencyPath !in APP_ALLOWED_API_PATHS ->
            "ADR-001 rule 13: $APP_PATH's code may only use ${APP_ALLOWED_API_PATHS.joinToString()} and :common " +
                "modules. Only its tests may name another part's :api, to assert how the part is assembled"

        modulePath.isApi() && !dependencyPath.isApi() && dependencyPath != UTIL_PATH ->
            "ADR-001 rule 6: :api modules may only depend on other :api modules and $UTIL_PATH"

        modulePath.isImpl() && !dependencyPath.isTesting() && !dependencyPath.isApi() &&
            dependencyPath !in IMPL_ALLOWED_PATHS &&
            !(modulePath.startsWith(DEVICE_PREFIX) && dependencyPath == DEVICE_HOST_PATH) &&
            !(modulePath.endsWith(NETWORK_IMPL_SUFFIX) && dependencyPath == FIRESTORE_PATH) ->
            "ADR-001 rule 5: :impl modules may only depend on :api modules, $UTIL_PATH and $DESIGNSYSTEM_PATH, " +
                "a :device :impl also on $DEVICE_HOST_PATH, and a :network:impl also on $FIRESTORE_PATH (ADR-001)"

        else -> null
    }
}

// A :local:api or :network:api is seen by its part's :impl and :testing, and by its own :impl.
private fun subPartApiViolation(modulePath: String, dependencyPath: String): String? {
    val (part, side) = SUB_PART_API.matchEntire(dependencyPath)?.destructured ?: return null
    val allowed = setOf("$part$IMPL_SUFFIX", "$part$TESTING_SUFFIX", "$part:$side$IMPL_SUFFIX")
    return if (modulePath in allowed) {
        null
    } else {
        "ADR-001 rule 51: $dependencyPath belongs to $part, and is seen only by ${allowed.joinToString()}. " +
            "Depend on $part$API_SUFFIX instead"
    }
}

private fun String.isApi() = endsWith(API_SUFFIX)

private fun String.isImpl() = endsWith(IMPL_SUFFIX)

// :common:testing and every part's :testing.
private fun String.isTesting() = endsWith(TESTING_SUFFIX)

// Covers testImplementation, androidTestImplementation and their per-variant forms (testDebugImplementation, …).
private fun String.isTestConfiguration() = startsWith("test") || startsWith("androidTest")
