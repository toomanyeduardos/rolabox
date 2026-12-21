import java.util.Properties

plugins {
    id("rolabox.android.library")
}

// The QA account's fixed App Check debug secret, from the git-ignored local.properties (README, "App Check").
// Debug builds put it in the debug provider's store, so a cleared app keeps a secret that's registered in the
// Firebase console. Without the key, as in CI, the provider makes up its own secret, as before.
val appCheckDebugSecret: String =
    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText
        .map { text ->
            val properties = Properties().apply { load(text.reader()) }
            properties.getProperty("rolabox.qa.appCheckDebugSecret").orEmpty()
        }
        .getOrElse("")
        .trim()
require(appCheckDebugSecret.isEmpty() || appCheckDebugSecret.matches(Regex("[0-9a-fA-F-]{36}"))) {
    "rolabox.qa.appCheckDebugSecret in local.properties must be a UUID, as App Check's debug tokens are."
}

android {
    namespace = "com.eduardoflores.rolabox.common.appcheck.impl"
    buildFeatures.buildConfig = true
    buildTypes.getByName("debug") {
        buildConfigField("String", "APP_CHECK_DEBUG_SECRET", "\"$appCheckDebugSecret\"")
    }
}

dependencies {
    // The only module that depends on App Check. The debug provider never reaches a release build.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.appcheck)
    releaseImplementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
}
