plugins {
    id("rolabox.jvm.library")
}

dependencies {
    // Flow and Either appear in the public signatures.
    api(libs.kotlinx.coroutines.core)
    api(libs.arrow.core)
    // Consumers declare the module of StorageError themselves.
    implementation(project(":common:storage:api"))
}
