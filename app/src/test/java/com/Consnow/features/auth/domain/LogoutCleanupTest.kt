package com.Consnow.features.auth.domain

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LogoutCleanupTest {

    private val calls = mutableListOf<String>()

    private fun cleanup(
        push: suspend () -> Unit = { calls += "push" },
        stop: () -> Unit = { calls += "stop" },
    ) = LogoutCleanup(
        unregisterPush = push,
        stopTracking = stop,
        clearSession = { calls += "session" },
        clearLocalData = { calls += "data" },
    )

    @Test fun `stops step tracking, before the session is cleared`() = runTest {
        cleanup().run()
        assertEquals(listOf("push", "stop", "session", "data"), calls)
    }

    @Test fun `offline push unregister does not block logout`() = runTest {
        cleanup(push = { throw java.io.IOException("offline") }).run()
        assertEquals(listOf("stop", "session", "data"), calls)
    }

    @Test fun `hanging push unregister times out`() = runTest {
        cleanup(push = { delay(60_000) }).run()
        assertEquals(listOf("stop", "session", "data"), calls)
    }

    @Test fun `failure to stop tracking still signs out`() = runTest {
        cleanup(stop = { throw IllegalStateException("no service") }).run()
        assertEquals(listOf("push", "session", "data"), calls)
    }
}
