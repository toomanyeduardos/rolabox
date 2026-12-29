package com.eduardoflores.rolabox.device.podcasts.network.impl

import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.sync.api.SyncedValue
import com.eduardoflores.rolabox.common.testing.FakeNonFatalReport
import com.eduardoflores.rolabox.device.podcasts.api.DirectoryId
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.SyncedProgress
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Lazy
import java.util.Date
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreEpisodeProgressNetworkDataSourceTest {
    private var created = false
    private val firestore = Lazy<FirebaseFirestore> {
        created = true
        throw FirestoreCreated()
    }
    private val dataSource = FirestoreEpisodeProgressNetworkDataSource(firestore, FakeNonFatalReport())

    // Firestore is created by the first call, which only the progress's Syncer makes.
    @Test
    fun creatingTheDataSource_doesNotCreateFirestore() = assertFalse(created)

    @Test
    fun eachCall_createsFirestore() {
        assertThrows(FirestoreCreated::class.java) { runBlocking { dataSource.changesSince(USER, null) } }
        assertThrows(FirestoreCreated::class.java) { runBlocking { dataSource.merge(USER, setOf(KEY)) { it } } }
        assertThrows(FirestoreCreated::class.java) { runBlocking { dataSource.delete(USER) } }
        assertTrue(created)
    }

    // The rules accept only this form, and both phones must name the same document.
    @Test
    fun theDocumentsName_isTheShowsKey_andTheSha256OfTheEpisodes() {
        assertEquals(
            "itunes-1_ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            progressKeyOf(EpisodeKey(DirectoryId.itunes(1), "abc")),
        )
        assertTrue(progressKeyOf(KEY).matches(Regex("itunes-[0-9]+_[0-9a-f]{64}")))
    }

    @Test
    fun aDocument_hasTheFieldsOfTheRules_andNoPlayedUntilItIs() {
        val partly = SyncedProgress(SyncedValue(12.minutes, SyncTimestamp(5)), playedAt = null)
        val position = mapOf("value" to 720_000L, "updatedAt" to at(5))
        val expected =
            mapOf("showKey" to "itunes-1", "episodeKey" to "https://example.com/?p=1", "position" to position)

        assertEquals(expected, progressDocumentOf(KEY, partly))
        assertEquals(
            expected + ("played" to mapOf("value" to true, "updatedAt" to at(7))),
            progressDocumentOf(KEY, partly.copy(playedAt = SyncTimestamp(7))),
        )
    }

    @Test
    fun aDocument_isReadAsItWasWritten() {
        val played = SyncedProgress(SyncedValue(12.minutes, SyncTimestamp(5)), SyncTimestamp(7))

        assertEquals(KEY to played, progressOf(progressDocumentOf(KEY, played)))
        assertEquals(
            KEY to played.copy(playedAt = null),
            progressOf(progressDocumentOf(KEY, played.copy(playedAt = null))),
        )
    }

    @Test
    fun aDocumentThatIsntThere_orCantBeRead_isNone() {
        val document = progressDocumentOf(KEY, SyncedProgress(SyncedValue(12.minutes, SyncTimestamp(5)), null))

        assertNull(progressOf(null))
        listOf("showKey", "episodeKey", "position").forEach { assertNull(progressOf(document - it)) }
        assertNull(progressOf(document + ("position" to mapOf("value" to "12", "updatedAt" to at(5)))))
        assertNull(progressOf(document + ("position" to mapOf("value" to 12L))))
    }

    private fun at(millis: Long) = Timestamp(Date(millis))

    private class FirestoreCreated : RuntimeException()

    private companion object {
        const val USER = "alice"
        val KEY = EpisodeKey(DirectoryId.itunes(1), "https://example.com/?p=1")
    }
}
