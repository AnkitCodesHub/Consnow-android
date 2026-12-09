package com.Consnow.features.auth.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AuthErrorMessageTest {

    private val generic = "Something went wrong. Please try again."

    @Test fun `wrong password never shows server JSON`() = assertEquals(
        "Incorrect email or password.",
        authErrorMessage(401, """{"statusCode":401,"message":"Invalid credentials"}"""),
    )

    @Test fun `email already used`() = assertEquals(
        "An account with this email already exists.",
        authErrorMessage(409, """{"statusCode":409,"message":"Email already registered"}"""),
    )

    @Test fun `too many attempts`() = assertEquals(
        "Too many attempts. Please wait a moment and try again.",
        authErrorMessage(429, """{"statusCode":429}"""),
    )

    @Test fun `server fault`() = assertEquals(
        "Consnow is having trouble right now. Please try again.",
        authErrorMessage(502, "<html>Bad gateway</html>"),
    )

    @Test fun `validation list shows the first line, capitalised`() = assertEquals(
        "Email must be an email",
        authErrorMessage(400, """{"message":["email must be an email","password is too short"]}"""),
    )

    @Test fun `validation single string`() = assertEquals(
        "Name should not be empty",
        authErrorMessage(400, """{"message":"name should not be empty"}"""),
    )

    @Test fun `unreadable or missing body is generic`() {
        assertEquals(generic, authErrorMessage(400, "not json"))
        assertEquals(generic, authErrorMessage(400, null))
        assertEquals(generic, authErrorMessage(400, """{"message":[]}"""))
        assertEquals(generic, authErrorMessage(400, """{"message":{"a":1}}"""))
    }

    @Test fun `other codes are generic`() =
        assertEquals(generic, authErrorMessage(418, """{"message":"teapot"}"""))
}
