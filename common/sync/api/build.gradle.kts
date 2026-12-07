plugins {
    id("rolabox.jvm.library")
}

dependencies {
    // Flow and Either appear in the public signatures. Consumers declare the module of StorageError
    // themselves.
    api(libs.kotlinx.coroutines.core)
    api(libs.arrow.core)
    implementation(project(":common:storage:api"))
}
