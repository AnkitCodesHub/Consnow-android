package com.Consnow.features.auth.domain

import kotlinx.coroutines.withTimeoutOrNull

/** The order of everything that happens on sign out. */
class LogoutCleanup(
    private val unregisterPush: suspend () -> Unit,
    private val stopTracking: () -> Unit,
    private val clearSession: suspend () -> Unit,
    private val clearLocalData: () -> Unit,
) {
    suspend fun run() {
        // Best effort, and first: it needs the session that is about to be cleared
        withTimeoutOrNull(PUSH_TIMEOUT_MS) { runCatching { unregisterPush() } }
        runCatching { stopTracking() }
        clearSession()
        clearLocalData()
    }

    private companion object {
        const val PUSH_TIMEOUT_MS = 3_000L
    }
}
