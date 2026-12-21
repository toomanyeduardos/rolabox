package com.eduardoflores.rolabox.common.appcheck.impl

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug builds aren't installed from Play, so they use the debug provider. It logs its secret, which is
 * registered in the Firebase console (README, "App Check").
 *
 * When local.properties has the QA account's secret, it's stored first, where the provider looks for its own, so every
 * install and every cleared app uses that one registered secret instead of a new one.
 */
internal fun appCheckProviderFactory(): AppCheckProviderFactory {
    val secret = BuildConfig.APP_CHECK_DEBUG_SECRET
    if (secret.isNotEmpty()) storeDebugSecret(FirebaseApp.getInstance(), secret)
    return DebugAppCheckProviderFactory.getInstance()
}

/**
 * Writes the secret where firebase-appcheck-debug's StorageHelper reads it. The provider reads it on a background
 * thread once it's created, and `apply` puts the value in the shared in-memory copy at once, so the provider sees
 * it.
 */
private fun storeDebugSecret(app: FirebaseApp, secret: String) {
    val store = app.applicationContext.getSharedPreferences(
        "com.google.firebase.appcheck.debug.store.${app.persistenceKey}",
        Context.MODE_PRIVATE,
    )
    store.edit().putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", secret).apply()
}
