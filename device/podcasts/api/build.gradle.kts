plugins {
    id("rolabox.jvm.library")
}

dependencies {
    // Flow and Either appear in the public signatures.
    api(libs.kotlinx.coroutines.core)
    api(libs.arrow.core)
    // Consumers declare the module of StorageError themselves.
    implementation(project(":common:storage:api"))
    // SyncedValue, which the follows sync as. Consumers declare it themselves.
    implementation(project(":common:sync:api"))
    // ArtworkImage, the pixels an artwork crosses an :api as.
    implementation(project(":device:library:api"))
}
