package com.cse489.landmarks.data.remote

import com.google.gson.JsonParseException
import org.json.JSONObject
import retrofit2.HttpException
import java.io.IOException

/** An HTTP error from the API, with the server's {"error": "..."} code if present. */
class ApiException(
    val httpCode: Int,
    val errorKey: String?,
    message: String
) : Exception(message) {
    val isInvalidKey: Boolean get() = errorKey == "invalid_or_expired_key"
}

/** Runs an API call and converts Retrofit's HttpException into an ApiException. */
suspend fun <T> apiCall(block: suspend () -> T): T = try {
    block()
} catch (e: HttpException) {
    throw e.toApiException()
}

fun HttpException.toApiException(): ApiException {
    val raw = try { response()?.errorBody()?.string() } catch (_: Exception) { null }
    val key = raw?.let {
        try { JSONObject(it).optString("error").ifBlank { null } } catch (_: Exception) { null }
    }
    return ApiException(code(), key, friendlyMessage(code(), key))
}

private fun friendlyMessage(code: Int, key: String?): String {
    val suffix = key?.let { " ($it)" } ?: ""
    return when {
        key == "invalid_or_expired_key" ->
            "The server rejected your API key (invalid_or_expired_key). Check API_KEY in ApiConfig.kt."
        key == "job_not_found" -> "The server could not find this visit job."
        code == 400 -> "The request was missing required fields$suffix."
        code == 403 -> "The server refused the request (HTTP 403)$suffix."
        code == 404 -> "Not found on the server$suffix."
        code >= 500 -> "Server error ($code). Please try again later."
        else -> "Request failed with HTTP $code$suffix."
    }
}

/** Human-readable message for any error shown in dialogs/snackbars. */
fun Throwable.userMessage(): String = when (this) {
    is ApiException -> message ?: "Request failed."
    is IOException -> "No internet connection. Showing saved data where possible."
    is JsonParseException -> "The server sent an unexpected response."
    else -> message ?: javaClass.simpleName
}
