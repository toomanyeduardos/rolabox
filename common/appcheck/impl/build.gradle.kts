plugins {
    id("rolabox.android.library")
}

android {
    namespace = "com.eduardoflores.rolabox.common.appcheck.impl"
}

dependencies {
    // The only module that depends on App Check (ADR-048 rule 2). The debug provider never reaches a release build.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.appcheck)
    releaseImplementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
}
