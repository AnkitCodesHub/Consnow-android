package com.Consnow.features.auth.domain

import com.Consnow.core.common.Result
import com.Consnow.features.auth.domain.usecase.LoginUseCase
import com.Consnow.features.auth.domain.usecase.RegisterUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginUseCaseTest {

    private class FakeAuthRepository : AuthRepository {
        var login: Pair<String, String>? = null
        var registered = false
        override suspend fun register(name: String, email: String, password: String): Result<Unit> {
            registered = true
            return Result.Success(Unit)
        }
        override suspend fun login(email: String, password: String): Result<Unit> {
            login = email to password
            return Result.Success(Unit)
        }
        override suspend fun logout() {}
        override suspend fun isLoggedIn() = false
        override fun observeLoggedIn(): Flow<Boolean> = flowOf(false)
        override suspend fun refreshTokenIfStale() {}
    }

    private val repo = FakeAuthRepository()

    @Test fun `short password is sent to the server to decide`() = runTest {
        assertTrue(LoginUseCase(repo)("a@b.com", "abc") is Result.Success)
        assertEquals("a@b.com" to "abc", repo.login)
    }

    @Test fun `empty password is rejected without a network call`() = runTest {
        val result = LoginUseCase(repo)("a@b.com", "")
        assertEquals("Password is required", (result as Result.Error).message)
        assertEquals(null, repo.login)
    }

    @Test fun `email is still trimmed and lowercased`() = runTest {
        LoginUseCase(repo)("  A@B.com ", "secret12")
        assertEquals("a@b.com", repo.login?.first)
    }

    @Test fun `sign up still needs 8 characters`() = runTest {
        val result = RegisterUseCase(repo)("Ann", "a@b.com", "1234567")
        assertTrue(result is Result.Error)
        assertEquals(false, repo.registered)
    }
}
