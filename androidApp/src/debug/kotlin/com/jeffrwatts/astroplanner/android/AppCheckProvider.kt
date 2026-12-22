package com.jeffrwatts.astroplanner.android

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug builds are installed from Android Studio, not Play, so Play Integrity would always fail.
 * The debug provider logs a token on first launch (tag `DebugAppCheckProvider`); adding it under
 * App Check → Manage debug tokens in the Firebase console lets this install through.
 */
internal fun appCheckProviderFactory(): AppCheckProviderFactory = DebugAppCheckProviderFactory.getInstance()
