package com.eduardoflores.rolabox.buildlogic

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A violating and a passing dependency for each rule that `ModuleRules.kt` checks. */
class ModuleRulesTest {
    @Test
    fun `rule 1 - common depends only on common`() {
        assertViolates("rule 1", ":common:sync:impl", ":auth:data:api")
        assertViolates("rule 1", ":common:designsystem", ":device:host")
        assertAllowed(":common:sync:impl", ":common:storage:api")
        assertAllowed(":common:userdata:api", ":common:storage:api")
    }

    @Test
    fun `rule 2 - the device never depends on auth`() {
        assertViolates("rule 2", ":device:ui:impl", ":auth:ui:api")
        assertViolates("rule 2", ":device:settings:api", ":auth:data:api")
        assertViolates("rule 2", ":device:ui:impl", ":auth:data:testing", TEST)
        assertAllowed(":device:ui:impl", ":device:settings:api")
    }

    @Test
    fun `rule 3 - auth depends on the device only from the account section`() {
        assertViolates("rule 3", ":auth:ui:impl", ":device:settings:api")
        assertViolates("rule 3", ":auth:settings:impl", ":device:ui:api")
        assertViolates("rule 3", ":auth:settings:impl", ":device:host")
        assertAllowed(":auth:settings:impl", ":device:settings:api")
    }

    @Test
    fun `rule 4 - only app depends on an impl, at any depth`() {
        assertViolates("rule 4", ":auth:ui:impl", ":auth:data:impl")
        assertViolates("rule 4", ":device:ui:impl", ":device:settings:impl")
        assertViolates("rule 4", ":auth:data:testing", ":auth:data:impl")
        assertViolates("rule 4", ":auth:ui:impl", ":common:storage:impl", TEST)
        assertAllowed(":app", ":auth:data:impl")
        assertAllowed(":app", ":device:settings:impl")
    }

    @Test
    fun `rule 5 - an impl depends on apis, util and the design system`() {
        assertViolates("rule 5", ":auth:data:impl", ":some:module")
        assertAllowed(":auth:ui:impl", ":auth:data:api")
        assertAllowed(":auth:ui:impl", ":common:util")
        assertAllowed(":auth:ui:impl", ":common:designsystem")
        assertAllowed(":device:ui:impl", ":device:host")
        assertAllowed(":auth:ui:impl", ":auth:data:testing", TEST)
    }

    @Test
    fun `rule 6 - an api depends on apis and util`() {
        assertViolates("rule 6", ":auth:ui:api", ":common:designsystem")
        assertViolates("rule 6", ":auth:data:api", ":auth:data:testing", TEST)
        assertAllowed(":auth:data:api", ":common:storage:api")
        assertAllowed(":auth:data:api", ":common:util")
    }

    @Test
    fun `rule 7 - testing modules only from test configurations`() {
        assertViolates("rule 7", ":app", ":common:testing")
        assertViolates("rule 7", ":auth:ui:impl", ":auth:data:testing", "debugImplementation")
        assertAllowed(":app", ":common:testing", "androidTestImplementation")
        assertAllowed(":auth:ui:impl", ":auth:data:testing", "testDebugImplementation")
    }

    @Test
    fun `rule 8 - the host depends on the design system and util, and only device impls depend on it`() {
        assertViolates("rule 8", ":device:host", ":device:settings:api")
        assertViolates("rule 8", ":app", ":device:host")
        assertViolates("rule 8", ":device:ui:api", ":device:host")
        assertAllowed(":device:host", ":common:designsystem")
        assertAllowed(":device:host", ":common:util")
        assertAllowed(":device:ui:impl", ":device:host")
    }

    @Test
    fun `ADR-005 rule 15 - the playback screens do not see the playback impl or testing`() {
        assertViolatesAdr018Rule15(":device:playback:ui:impl", ":device:playback:impl")
        assertViolatesAdr018Rule15(":device:playback:ui:api", ":device:playback:impl", TEST)
        assertViolatesAdr018Rule15(":device:playback:ui:impl", ":device:playback:testing")
        assertAllowed(":device:playback:ui:impl", ":device:playback:api")
        assertAllowed(":device:playback:ui:impl", ":device:playback:testing", TEST)
        assertAllowed(":device:playback:impl", ":device:playback:api")
        assertAllowed(":app", ":device:playback:impl")
    }

    @Test
    fun `rule 13 - app's code uses only the auth and device entry apis and common`() {
        assertViolates("rule 13", ":app", ":device:playback:api")
        assertViolates("rule 13", ":app", ":device:settings:api")
        assertAllowed(":app", ":auth:data:api")
        assertAllowed(":app", ":auth:ui:api")
        assertAllowed(":app", ":device:ui:api")
        assertAllowed(":app", ":common:designsystem")
        assertAllowed(":app", ":device:playback:impl")
        assertAllowed(":app", ":device:settings:api", ANDROID_TEST)
        assertAllowed(":app", ":device:library:api", ANDROID_TEST)
    }

    @Test
    fun `ADR-001 rule 51 - a sub-part's api is seen only from inside its part`() {
        assertViolatesRule("ADR-001 rule 51", ":device:settings:impl", ":common:userdata:local:api")
        assertViolatesRule("ADR-001 rule 51", ":auth:data:impl", ":common:userdata:network:api")
        assertViolatesRule("ADR-001 rule 51", ":common:userdata:network:impl", ":common:userdata:local:api")
        assertViolatesRule("ADR-001 rule 51", ":common:userdata:api", ":common:userdata:local:api")
        assertViolatesRule("ADR-001 rule 51", ":app", ":common:userdata:network:api", ANDROID_TEST)
        assertAllowed(":common:userdata:impl", ":common:userdata:local:api")
        assertAllowed(":common:userdata:impl", ":common:userdata:network:api")
        assertAllowed(":common:userdata:testing", ":common:userdata:local:api")
        assertAllowed(":common:userdata:local:impl", ":common:userdata:local:api")
        assertAllowed(":common:userdata:network:impl", ":common:userdata:network:api")
        assertAllowed(":device:library:impl", ":device:library:local:api")
        assertAllowed(":app", ":common:userdata:local:impl")
    }

    @Test
    fun `ADR-002 rule 30 - Crashlytics only in the crash reporting impl`() {
        assertTrue(crashlyticsViolation(":app")!!.contains("ADR-002 rule 30"))
        assertTrue(crashlyticsViolation(":common:util")!!.contains("ADR-002 rule 30"))
        assertTrue(crashlyticsViolation(":device:playback:impl")!!.contains("ADR-002 rule 30"))
        assertNull(crashlyticsViolation(":common:crashreporting:impl"))
    }

    @Test
    fun `ADR-003 rule 45 - App Check only in the App Check impl`() {
        assertTrue(appCheckViolation(":app", "firebase-appcheck")!!.contains("ADR-003 rule 45"))
        assertTrue(appCheckViolation(":auth:data:impl", "firebase-appcheck-playintegrity")!!.contains("ADR-003 rule 45"))
        assertTrue(appCheckViolation(":common:firestore", "firebase-appcheck-debug", "debugImplementation")!!.contains("ADR-003 rule 45"))
        assertNull(appCheckViolation(":common:appcheck:impl", "firebase-appcheck"))
        assertNull(appCheckViolation(":common:appcheck:impl", "firebase-appcheck-playintegrity", "releaseImplementation"))
    }

    @Test
    fun `ADR-003 rule 45 - the App Check debug provider only in debug builds`() {
        assertTrue(appCheckViolation(":common:appcheck:impl", "firebase-appcheck-debug")!!.contains("ADR-003 rule 45"))
        assertTrue(
            appCheckViolation(":common:appcheck:impl", "firebase-appcheck-debug", "releaseImplementation")!!
                .contains("ADR-003 rule 45"),
        )
        assertNull(appCheckViolation(":common:appcheck:impl", "firebase-appcheck-debug", "debugImplementation"))
    }

    @Test
    fun `ADR-001 rule 53 - Firestore only in a network impl and the shared Firestore module`() {
        assertTrue(firestoreViolation(":common:sync:impl")!!.contains("ADR-001 rule 53"))
        assertTrue(firestoreViolation(":common:userdata:impl")!!.contains("ADR-001 rule 53"))
        assertTrue(firestoreViolation(":app")!!.contains("ADR-001 rule 53"))
        assertNull(firestoreViolation(":common:userdata:network:impl"))
        assertNull(firestoreViolation(":device:podcasts:network:impl"))
        assertNull(firestoreViolation(":common:firestore"))
        assertNull(externalDependencyViolation(":auth:data:impl", "com.google.firebase", "firebase-auth", false))
        assertNull(externalDependencyViolation(":common:sync:impl", "com.google.firebase", "firebase-bom", false))
    }

    @Test
    fun `ADR-001 rule 72 - only a network impl depends on the shared Firestore module`() {
        assertViolatesRule("ADR-001 rule 72", ":common:userdata:impl", ":common:firestore")
        assertViolatesRule("ADR-001 rule 72", ":device:podcasts:local:impl", ":common:firestore")
        assertViolatesRule("ADR-001 rule 72", ":common:sync:impl", ":common:firestore")
        assertViolatesRule("ADR-001 rule 72", ":app", ":common:firestore")
        assertViolatesRule("ADR-001 rule 72", ":device:podcasts:api", ":common:firestore")
        assertAllowed(":common:userdata:network:impl", ":common:firestore")
        assertAllowed(":device:podcasts:network:impl", ":common:firestore")
    }

    @Test
    fun `ADR-006 rule 9 - Media3 only in the playback impl`() {
        assertTrue(media3Violation(":app")!!.contains("ADR-006 rule 9"))
        assertTrue(media3Violation(":device:playback:api")!!.contains("ADR-006 rule 9"))
        assertTrue(media3Violation(":device:playback:ui:impl")!!.contains("ADR-006 rule 9"))
        assertTrue(media3Violation(":device:playback:testing")!!.contains("ADR-006 rule 9"))
        assertNull(media3Violation(":device:playback:impl"))
        assertNull(externalDependencyViolation(":device:playback:impl", "androidx.media3", "media3-test-utils", false))
    }

    @Test
    fun `ADR-006 rule 15 - Room and SQLite only in a local impl`() {
        assertTrue(databaseViolation(":device:library:impl", "androidx.room", "room-runtime")!!.contains("ADR-006 rule 15"))
        assertTrue(databaseViolation(":device:library:local:api", "androidx.room", "room-common")!!.contains("ADR-006 rule 15"))
        assertTrue(databaseViolation(":device:library:testing", "androidx.room", "room-testing")!!.contains("ADR-006 rule 15"))
        assertTrue(databaseViolation(":common:storage:impl", "androidx.sqlite", "sqlite-bundled")!!.contains("ADR-006 rule 15"))
        assertTrue(databaseViolation(":app", "androidx.room", "room-runtime")!!.contains("ADR-006 rule 15"))
        assertNull(databaseViolation(":device:library:local:impl", "androidx.room", "room-runtime"))
        assertNull(databaseViolation(":device:library:local:impl", "androidx.room", "room-compiler"))
        assertNull(databaseViolation(":device:library:local:impl", "androidx.sqlite", "sqlite-bundled"))
        assertNull(databaseViolation(":device:playback:local:impl", "androidx.room", "room-runtime"))
    }

    @Test
    fun `ADR-006 rule 27 - no image-loading library anywhere`() {
        listOf(
            ":device:playback:ui:impl" to "io.coil-kt.coil3",
            ":common:designsystem" to "io.coil-kt",
            ":device:library:local:impl" to "com.github.bumptech.glide",
            ":app" to "com.squareup.picasso",
            ":device:music:ui:impl" to "com.facebook.fresco",
        ).forEach { (module, group) ->
            assertTrue(externalDependencyViolation(module, group, "any", true)!!.contains("ADR-006 rule 27"))
        }
        assertNull(externalDependencyViolation(":device:playback:impl", "androidx.media3", "media3-datasource", true))
    }

    @Test
    fun `ADR-006 rule 36 - OkHttp and kotlinx-serialization-json only in a network impl`() {
        listOf(
            Triple(":device:library:impl", "com.squareup.okhttp3", "okhttp"),
            Triple(":device:library:network:api", "com.squareup.okhttp3", "okhttp"),
            Triple(":device:library:local:impl", "org.jetbrains.kotlinx", "kotlinx-serialization-json"),
            Triple(":app", "org.jetbrains.kotlinx", "kotlinx-serialization-json-okio"),
        ).forEach { (module, group, name) ->
            assertTrue(externalDependencyViolation(module, group, name, false)!!.contains("ADR-006 rule 36"))
        }
        assertNull(externalDependencyViolation(":device:library:network:impl", "com.squareup.okhttp3", "okhttp", false))
        assertNull(
            externalDependencyViolation(
                ":device:library:network:impl",
                "org.jetbrains.kotlinx",
                "kotlinx-serialization-json",
                false,
            ),
        )
        // The core of kotlinx.serialization isn't JSON, and navigation keys use it everywhere.
        assertNull(externalDependencyViolation(":device:ui:api", "org.jetbrains.kotlinx", "kotlinx-serialization-core", false))
    }

    @Test
    fun `ADR-001 rule 54 - sync depends on no userdata module`() {
        assertViolatesRule("ADR-001 rule 54", ":common:sync:impl", ":common:userdata:api")
        assertViolatesRule("ADR-001 rule 54", ":common:sync:api", ":common:userdata:api")
        assertViolatesRule("ADR-001 rule 54", ":common:sync:impl", ":common:userdata:network:api")
        assertViolatesRule("ADR-001 rule 54", ":common:sync:impl", ":common:userdata:testing", TEST)
        assertAllowed(":common:userdata:impl", ":common:sync:api")
        assertAllowed(":common:sync:impl", ":common:storage:api")
    }

    @Test
    fun `a module may use its own test fixtures`() {
        assertAllowed(":common:designsystem", ":common:designsystem", TEST)
    }

    @Test
    fun `ADR-001 rule 38 - an api has no Hilt`() {
        assertTrue(externalDependencyViolation(":auth:data:api", "com.google.dagger", "hilt-android", false)!!.contains("ADR-001 rule 38"))
        assertNull(externalDependencyViolation(":auth:data:impl", "com.google.dagger", "hilt-android", false))
        assertNull(externalDependencyViolation(":auth:data:api", "javax.inject", "javax.inject", false))
    }

    @Test
    fun `ADR-004 rule 10 - Paparazzi only with its plugin`() {
        assertTrue(externalDependencyViolation(":auth:ui:impl", "app.cash.paparazzi", "paparazzi", false)!!.contains("ADR-004 rule 10"))
        assertNull(externalDependencyViolation(":auth:ui:impl", "app.cash.paparazzi", "paparazzi", true))
    }

    private fun assertViolates(rule: String, module: String, dependency: String, configuration: String = MAIN) {
        val violation = projectDependencyViolation(module, dependency, configuration)
        assertTrue("$module -> $dependency should violate $rule, but was: $violation", violation?.contains("ADR-001 $rule:") == true)
    }

    private fun assertViolatesAdr018Rule15(module: String, dependency: String, configuration: String = MAIN) =
        assertViolatesRule("ADR-005 rule 15", module, dependency, configuration)

    private fun assertViolatesRule(rule: String, module: String, dependency: String, configuration: String = MAIN) {
        val violation = projectDependencyViolation(module, dependency, configuration)
        assertTrue("$module -> $dependency should violate $rule, but was: $violation", violation?.contains("$rule:") == true)
    }

    private fun firestoreViolation(module: String) =
        externalDependencyViolation(module, "com.google.firebase", "firebase-firestore", false)

    private fun crashlyticsViolation(module: String) =
        externalDependencyViolation(module, "com.google.firebase", "firebase-crashlytics", false)

    private fun appCheckViolation(module: String, name: String, configuration: String = "implementation") =
        externalDependencyViolation(module, "com.google.firebase", name, false, configuration)

    private fun media3Violation(module: String) =
        externalDependencyViolation(module, "androidx.media3", "media3-exoplayer", false)

    private fun databaseViolation(module: String, group: String, name: String) =
        externalDependencyViolation(module, group, name, false)

    private fun assertAllowed(module: String, dependency: String, configuration: String = MAIN) {
        assertNull("$module -> $dependency", projectDependencyViolation(module, dependency, configuration))
    }

    private companion object {
        const val MAIN = "implementation"
        const val TEST = "testImplementation"
        const val ANDROID_TEST = "androidTestImplementation"
    }
}
