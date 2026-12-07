plugins {
    id("rolabox.jvm.library")
}

dependencies {
    // Either appears in the public signatures. Consumers declare the modules of RemoteError and
    // SyncedPreferences themselves.
    api(libs.arrow.core)
    implementation(project(":common:sync:api"))
    implementation(project(":common:userdata:api"))
}
