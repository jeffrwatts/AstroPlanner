package com.jeffrwatts.astroplanner.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs a request and its JSON decoding on a background thread. Ktor decodes a response body in the
 * caller's coroutine context, and ViewModel coroutines run on the main thread, so without this a
 * large file (the 5 MB photometry index) is decoded on the main thread and the screen stops
 * responding while it is.
 */
internal suspend fun <T> decodeOffMain(request: suspend () -> T): T = withContext(Dispatchers.Default) { request() }
