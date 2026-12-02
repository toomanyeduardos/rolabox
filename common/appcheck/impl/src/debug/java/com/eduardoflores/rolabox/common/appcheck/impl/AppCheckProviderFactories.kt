package com.eduardoflores.rolabox.common.appcheck.impl

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug builds aren't installed from Play, so they use the debug provider (ADR-048, rule 3). It logs a secret under
 * the `DebugAppCheckProvider` tag, which is registered in the Firebase console (README, "Building with Firebase").
 */
internal fun appCheckProviderFactory(): AppCheckProviderFactory = DebugAppCheckProviderFactory.getInstance()
