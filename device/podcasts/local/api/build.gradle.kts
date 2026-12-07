plugins {
    id("rolabox.jvm.library")
}

dependencies {
    // Flow and Either appear in the public signatures. Consumers declare the module of the podcasts' models
    // themselves.
    api(libs.kotlinx.coroutines.core)
    api(libs.arrow.core)
    implementation(project(":device:podcasts:api"))
    // SyncedValue, which the follows are read and applied as.
    implementation(project(":common:sync:api"))
    // ArtworkImage, the pixels an artwork is.
    implementation(project(":device:library:api"))
}
