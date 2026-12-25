package com.liora.android.extensions.youtube.potoken

class PoTokenException(message: String) : Exception(message)

/** Se lanza cuando el WebView que ofrece el sistema no sirve. */
class BadWebViewException(message: String) : Exception(message)

fun buildExceptionForJsError(error: String): Exception {
    return if (error.contains("SyntaxError")) {
        BadWebViewException(error)
    } else {
        PoTokenException(error)
    }
}
