package com.liora.android.data.apple

import android.util.Log
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Los dos tokens que la web de Apple Music usa para identificar una cuenta. */
data class AppleMusicSession(
    val developerToken: String,
    val userToken: String,
)

/**
 * Comprueba que una sesión de Apple Music sirva de verdad para la API de
 * cuenta. La lectura de playlists privadas llegará después; aquí solo se
 * valida el par de tokens antes de guardarlo.
 */
class AppleMusicAccountRepository {

    /**
     * Pide el storefront de la cuenta. Apple contesta 200 cuando el token de
     * desarrollador y el token de usuario son válidos y 401/403 cuando no.
     */
    suspend fun validate(session: AppleMusicSession): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val developerToken = session.developerToken.trim()
                val userToken = session.userToken.trim()
                require(developerToken.isNotEmpty() && userToken.isNotEmpty()) {
                    "La sesión de Apple Music está incompleta."
                }

                val connection = (URI.create(VALIDATE_URL).toURL().openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    setRequestProperty("Authorization", "Bearer $developerToken")
                    setRequestProperty("Media-User-Token", userToken)
                    setRequestProperty("Origin", "https://music.apple.com")
                    setRequestProperty("Referer", "https://music.apple.com/")
                    setRequestProperty("Accept", "application/json")
                }

                try {
                    val status = connection.responseCode
                    Log.d(TAG, "Validación de cuenta Apple Music: HTTP $status")
                    when (status) {
                        HttpURLConnection.HTTP_OK -> Unit
                        401, 403 -> error("Apple Music rechazó la sesión. Vuelve a conectar tu cuenta.")
                        429 -> error("Apple Music pidió esperar un momento. Inténtalo de nuevo en unos segundos.")
                        else -> error("Apple Music respondió con error ($status).")
                    }
                } finally {
                    connection.disconnect()
                }
            }
        }

    private companion object {
        const val TAG = "LioraApple"
        const val VALIDATE_URL = "https://amp-api.music.apple.com/v1/me/storefront"
    }
}
