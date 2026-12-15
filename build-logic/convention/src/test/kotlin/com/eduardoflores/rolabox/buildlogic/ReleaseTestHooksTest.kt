package com.eduardoflores.rolabox.buildlogic

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The release test hook check, over APKs built in the test: a planted hook fails it, wherever it is. */
class ReleaseTestHooksTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = mapOf(
        "classes.dex" to "dex\n035\u0000rolabox_theme".toByteArray(),
        "AndroidManifest.xml" to "com.eduardoflores.rolabox.MainActivity".toByteArray(Charsets.UTF_16LE),
        "lib/arm64-v8a/libfoo.so" to ByteArray(64) { it.toByte() },
    )

    @Test
    fun `a release without hooks passes`() {
        assertEquals(emptyList<String>(), releaseTestHooks(apk(app)))
    }

    @Test
    fun `a hook in the code fails, in any dex file`() {
        val code = byteArrayOf(0, 27) + "rolabox_testhook_no_account".toByteArray() + byteArrayOf(0)

        assertEquals(listOf("classes2.dex"), releaseTestHooks(apk(app + ("classes2.dex" to code))))
    }

    @Test
    fun `a hook in the manifest fails, in either encoding`() {
        listOf(Charsets.UTF_8, Charsets.UTF_16LE).forEach { charset ->
            val manifest = "rolabox_testhook_receiver".toByteArray(charset)

            assertEquals(listOf("AndroidManifest.xml"), releaseTestHooks(apk(app + ("AndroidManifest.xml" to manifest))))
        }
    }

    @Test
    fun `the app's hook has the name the check looks for`() {
        // The tests run in build-logic/convention, two folders below the project.
        val hook = File("../../app/src/debug/java/com/eduardoflores/rolabox/testhook/NoAccountLaunch.kt")
        assertTrue(hook.readText().contains("\"${TEST_HOOK_MARKER}_no_account\""))
    }

    private fun apk(entries: Map<String, ByteArray>): File {
        val file = folder.newFile()
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }
}
