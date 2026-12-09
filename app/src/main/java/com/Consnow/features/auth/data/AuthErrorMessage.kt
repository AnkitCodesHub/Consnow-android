package com.Consnow.features.auth.data

import com.google.gson.Gson
import com.google.gson.JsonObject

/** Text shown for a failed sign in / sign up. The raw server body is never shown. */
fun authErrorMessage(code: Int, errorBody: String?): String = when (code) {
    401 -> "Incorrect email or password."
    409 -> "An account with this email already exists."
    429 -> "Too many attempts. Please wait a moment and try again."
    in 500..599 -> "Consnow is having trouble right now. Please try again."
    400, 422 -> validationLine(errorBody) ?: GENERIC
    else -> GENERIC
}

private const val GENERIC = "Something went wrong. Please try again."

/** First line of the server's `message`, which is a string or a list of strings. */
private fun validationLine(body: String?): String? = runCatching {
    val message = Gson().fromJson(body, JsonObject::class.java).get("message")
    val first = if (message.isJsonArray) message.asJsonArray.first() else message
    first.asJsonPrimitive.asString.trim().replaceFirstChar { it.uppercase() }.ifEmpty { null }
}.getOrNull()
