package com.akita.app.core

/**
 * Failures that the UI can explain to a human. Anything else is treated as a generic error.
 */
sealed class AkitaException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class NoNetwork(cause: Throwable? = null) :
        AkitaException("No internet connection. Check your network and try again.", cause)

    class Extraction(val detail: String, cause: Throwable? = null) :
        AkitaException(detail, cause)

    class Unavailable(val detail: String, cause: Throwable? = null) :
        AkitaException(detail, cause)

    class NotFound(what: String) : AkitaException("$what not found.")

    class Http(val code: Int, val detail: String? = null) :
        AkitaException(detail ?: "Server returned HTTP $code.")
}

/** Human-readable message for any throwable. */
fun Throwable.userMessage(): String = when (this) {
    is AkitaException -> message ?: "Something went wrong."
    is java.net.UnknownHostException -> "No internet connection. Check your network and try again."
    is java.net.SocketTimeoutException -> "The request timed out. Try again."
    is java.io.IOException -> "Network problem: ${message ?: "unknown error"}"
    else -> message?.takeIf { it.isNotBlank() && it.length < 200 } ?: "Something went wrong."
}
