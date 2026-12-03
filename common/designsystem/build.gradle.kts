plugins {
    id("rolabox.android.library")
    id("rolabox.android.compose")
    id("rolabox.android.paparazzi")
}

android {
    namespace = "com.eduardoflores.rolabox.common.designsystem"

    // The screenshot test harness other modules' tests use (ADR-016).
    testFixtures {
        enable = true
    }
}

dependencies {
    api(libs.androidx.compose.material3)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    testFixturesApi(libs.paparazzi)
    testFixturesApi(libs.junit)
    testFixturesImplementation(libs.composable.preview.scanner)
    testFixturesImplementation(platform(libs.androidx.compose.bom))
    testFixturesImplementation(libs.androidx.compose.ui)
    // WindowInsetsCompat, for the store run's system bar insets on API 29 (ADR-049).
    testFixturesImplementation(libs.androidx.core.ktx)
}
