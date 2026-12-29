package com.eduardoflores.rolabox.device.podcasts.network.impl

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.raise.either
import com.eduardoflores.rolabox.common.firestore.asLoggedRemoteError
import com.eduardoflores.rolabox.common.sync.api.RemoteError
import com.eduardoflores.rolabox.common.sync.api.SyncTimestamp
import com.eduardoflores.rolabox.common.util.NonFatalReport
import com.eduardoflores.rolabox.common.util.catchNamed
import com.eduardoflores.rolabox.device.podcasts.api.EpisodeKey
import com.eduardoflores.rolabox.device.podcasts.api.SyncedEpisodeProgress
import com.eduardoflores.rolabox.device.podcasts.network.api.EpisodeProgressNetworkDataSource
import com.eduardoflores.rolabox.device.podcasts.network.api.ProgressChanges
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import dagger.Lazy
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.tasks.await

/**
 * Stores where the user is in each episode in `users/{uid}/podcastProgress/{progressKey}`, as [progressDocumentOf]
 * writes it, with `syncedAt`, the server's time of the write, which [changesSince] reads by. The fields are checked by
 * `firebase/firestore.rules`, so they change only together with the rules. Sync never deletes a document: only deleting
 * the account does, every one.
 *
 * Firestore is created on the first sync, never before, so no-account mode never creates it.
 */
internal class FirestoreEpisodeProgressNetworkDataSource @Inject constructor(
    private val firestore: Lazy<FirebaseFirestore>,
    private val report: NonFatalReport,
) : EpisodeProgressNetworkDataSource {
    override suspend fun changesSince(userId: String, since: SyncTimestamp?): Either<RemoteError, ProgressChanges> =
        catchNamed({ it.asLoggedRemoteError(report) }) {
            val all = firestore.get().progressOf(userId)
            val changed = since?.let { all.whereGreaterThan(SYNCED_AT, Timestamp(Date(it.epochMillis))) } ?: all
            val documents = changed.get(Source.SERVER).await().documents
            ProgressChanges(
                progress = documents.mapNotNull { progressOf(it.data) }.toMap(),
                readUpTo = documents.mapNotNull { it.getTimestamp(SYNCED_AT) }.maxOrNull()
                    ?.let { SyncTimestamp(it.toDate().time) },
            )
        }

    override suspend fun merge(
        userId: String,
        keys: Set<EpisodeKey>,
        merge: (remote: SyncedEpisodeProgress) -> SyncedEpisodeProgress,
    ): Either<RemoteError, SyncedEpisodeProgress> = catchNamed({ it.asLoggedRemoteError(report) }) {
        val db = firestore.get()
        val documents = db.progressOf(userId)
        keys.chunked(EPISODES_PER_TRANSACTION).fold(emptyMap()) { done, chunk ->
            done + db.runTransaction { transaction ->
                val remote = chunk.mapNotNull { key ->
                    progressOf(transaction.get(documents.document(progressKeyOf(key))).data)
                }.toMap()
                val merged = merge(remote).filterKeys { it in chunk }
                merged.forEach { (key, progress) ->
                    if (remote[key] != progress) {
                        transaction.set(
                            documents.document(progressKeyOf(key)),
                            progressDocumentOf(key, progress) + (SYNCED_AT to FieldValue.serverTimestamp()),
                        )
                    }
                }
                merged
            }.await()
        }
    }

    // Listed from the server, so offline fails here and deletes nothing. Each batch waits for the server too:
    // offline, Firestore would queue it and never fail it, which would read as done.
    override suspend fun delete(userId: String): Either<RemoteError, Unit> =
        catchNamed({ it.asLoggedRemoteError(report) }) {
            val db = firestore.get()
            val listed = db.progressOf(userId).get(Source.SERVER).await().documents
            either {
                listed.chunked(MAX_WRITES_PER_BATCH).forEach { chunk ->
                    withinServerTimeout {
                        db.batch().apply { chunk.forEach { delete(it.reference) } }.commit().await()
                    }.bind()
                }
            }
        }.flatMap { it }

    private fun FirebaseFirestore.progressOf(userId: String): CollectionReference =
        collection("users").document(userId).collection("podcastProgress")

    private companion object {
        // Each is a read and a write, and another phone's write to any of them starts them all over.
        const val EPISODES_PER_TRANSACTION = 100

        // Firestore's limit of writes in one batch.
        const val MAX_WRITES_PER_BATCH = 500
    }
}
