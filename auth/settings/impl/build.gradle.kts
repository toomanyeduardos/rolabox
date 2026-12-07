plugins {
    id("rolabox.android.screens")
}

android {
    namespace = "com.eduardoflores.rolabox.auth.settings.impl"
}

dependencies {
    // The one place where auth depends on the device.
    implementation(project(":device:settings:api"))
    implementation(project(":auth:data:api"))
    implementation(project(":auth:ui:api"))

    testImplementation(project(":auth:data:testing"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
