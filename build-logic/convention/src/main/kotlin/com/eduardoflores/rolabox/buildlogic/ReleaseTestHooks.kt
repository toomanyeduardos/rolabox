package com.eduardoflores.rolabox.buildlogic

import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import java.io.File
import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.configure

/**
 * How the name of every test hook begins, such as the extra that launches past Sign in. R8 renames a hook's classes, but
 * it keeps a string that is read at run time, so this is what a release is searched for.
 */
internal const val TEST_HOOK_MARKER = "rolabox_testhook"

/**
 * Fails a release build that contains a test hook, which belongs in a debug source set. It inspects what was
 * packaged, the APK and the bundle, so a hook that arrives through any module is caught. It runs after
 * `assembleRelease` and `bundleRelease`, and `check` runs it on the APK.
 */
internal fun Project.registerReleaseTestHookCheck() {
    extensions.configure<ApplicationAndroidComponentsExtension> {
        onVariants(selector().withBuildType("release")) { variant ->
            val name = variant.name.replaceFirstChar(Char::uppercase)
            val apkCheck = tasks.register("check${name}ApkTestHooks", CheckReleaseTestHooksTask::class.java) {
                group = "verification"
                description = "Checks that the ${variant.name} APK contains no test hook."
                archives.from(variant.artifacts.get(SingleArtifact.APK))
                marker.set(layout.buildDirectory.file("intermediates/check${name}ApkTestHooks/ok"))
            }
            val bundleCheck = tasks.register("check${name}BundleTestHooks", CheckReleaseTestHooksTask::class.java) {
                group = "verification"
                description = "Checks that the ${variant.name} bundle contains no test hook."
                archives.from(variant.artifacts.get(SingleArtifact.BUNDLE))
                marker.set(layout.buildDirectory.file("intermediates/check${name}BundleTestHooks/ok"))
            }
            tasks.matching { it.name == "assemble$name" }.configureEach { finalizedBy(apkCheck) }
            tasks.matching { it.name == "bundle$name" }.configureEach { finalizedBy(bundleCheck) }
            tasks.matching { it.name == "check" }.configureEach { dependsOn(apkCheck) }
        }
    }
}

@CacheableTask
internal abstract class CheckReleaseTestHooksTask : DefaultTask() {
    /** APKs and bundles, or folders that hold them. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val archives: ConfigurableFileCollection

    @get:OutputFile
    abstract val marker: RegularFileProperty

    @TaskAction
    fun check() {
        val packages = archives.files.flatMap { file ->
            if (file.isDirectory) file.walk().filter { it.extension == "apk" || it.extension == "aab" }.toList() else listOf(file)
        }
        val violations = packages.flatMap { archive -> releaseTestHooks(archive).map { "${archive.name}: $it" } }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "A release must contain no test hook (ADR-009 rule 9). \"$TEST_HOOK_MARKER\" is in:\n" +
                    violations.joinToString("\n") { "  - $it" } +
                    "\nMove the hook to a debug source set (ADR-009 rule 8).",
            )
        }
        marker.get().asFile.writeText("ok")
    }
}

/**
 * The entries of an APK or bundle that contain [TEST_HOOK_MARKER]. Code holds its strings in UTF-8, and a compiled
 * manifest or resource table may hold them in UTF-16.
 */
internal fun releaseTestHooks(archive: File): List<String> {
    val markers = listOf(TEST_HOOK_MARKER.toByteArray(Charsets.UTF_8), TEST_HOOK_MARKER.toByteArray(Charsets.UTF_16LE))
    return ZipFile(archive).use { zip ->
        zip.entries().asSequence().filterNot { it.isDirectory }.filter { entry ->
            val bytes = zip.getInputStream(entry).use { it.readBytes() }
            markers.any(bytes::contains)
        }.map { it.name }.sorted().toList()
    }
}

// One byte per character, both ways, so searching the text is searching the bytes.
private fun ByteArray.contains(part: ByteArray): Boolean =
    String(this, Charsets.ISO_8859_1).contains(String(part, Charsets.ISO_8859_1))
