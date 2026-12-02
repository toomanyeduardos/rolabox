package com.eduardoflores.rolabox.common.appcheck.impl

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import com.google.firebase.appcheck.FirebaseAppCheck

/**
 * Installs App Check's provider when the process starts, after `FirebaseApp` and before `Application.onCreate`
 * (ADR-048, rule 4). It's a provider only to run that early, and holds no data.
 *
 * Automatic refresh is off (rule 1): a token is fetched only when Firestore or Auth asks for one, right before a
 * request of their own, so App Check sends nothing in no-account mode (ADR-008, rule 6).
 */
internal class AppCheckInitProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(appCheckProviderFactory(), false)
        return false
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        0
}
