import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.eduardoflores.rolabox.buildlogic.DEFAULT_ANDROID_UNIT_TEST_TASK
import com.eduardoflores.rolabox.buildlogic.ProjectConfig
import com.eduardoflores.rolabox.buildlogic.alignCoroutines
import com.eduardoflores.rolabox.buildlogic.applyStaticAnalysis
import com.eduardoflores.rolabox.buildlogic.configureAppVersion
import com.eduardoflores.rolabox.buildlogic.configureReleaseOptimization
import com.eduardoflores.rolabox.buildlogic.configureReleaseSigning
import com.eduardoflores.rolabox.buildlogic.enforceReleaseOptimization
import com.eduardoflores.rolabox.buildlogic.enforceModuleRules
import com.eduardoflores.rolabox.buildlogic.enforceNoProductFlavors
import com.eduardoflores.rolabox.buildlogic.registerDesignSystemResourceCheck
import com.eduardoflores.rolabox.buildlogic.registerReleaseAudioCheck
import com.eduardoflores.rolabox.buildlogic.registerReleaseTestHookCheck
import com.eduardoflores.rolabox.buildlogic.registerScreenshotPluginCheck
import com.eduardoflores.rolabox.buildlogic.registerUnitTestTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class RolaboxAndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.application")
            enforceModuleRules()
            applyStaticAnalysis()
            alignCoroutines()
            registerUnitTestTask(DEFAULT_ANDROID_UNIT_TEST_TASK)
            registerDesignSystemResourceCheck()
            registerReleaseAudioCheck()
            registerReleaseTestHookCheck()
            registerScreenshotPluginCheck()
            configureReleaseOptimization()
            enforceReleaseOptimization()
            configureReleaseSigning()
            configureAppVersion()

            extensions.configure<ApplicationExtension> {
                compileSdk = ProjectConfig.COMPILE_SDK

                defaultConfig {
                    minSdk = ProjectConfig.MIN_SDK
                    targetSdk = ProjectConfig.TARGET_SDK
                }

                compileOptions {
                    sourceCompatibility = ProjectConfig.JAVA_VERSION
                    targetCompatibility = ProjectConfig.JAVA_VERSION
                }

                // AndroidX ships these native libraries already built. Stripping them needs the NDK, which the
                // project doesn't install, so AGP packages them as they are anyway; this only stops it warning.
                packaging.jniLibs.keepDebugSymbols +=
                    setOf("**/libandroidx.graphics.path.so", "**/libdatastore_shared_counter.so")
            }

            extensions.configure<ApplicationAndroidComponentsExtension> {
                finalizeDsl { it.enforceNoProductFlavors(path) }
            }
        }
    }
}
