package com.liora.android.data.lyrics

import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * La red de las letras de los proveedores comunitarios.
 *
 * Un cliente propio con plazos cortos: una letra que llega después del segundo
 * estribillo ya no sirve, y los proveedores que quedan detrás son la mejor
 * respuesta. No se comparten el pool ni las cookies con el resto de la app.
 */
internal object LyricsHttp {

    /** Con lo que se presentan estos proveedores; no es un navegador. */
    const val UserAgent = "Liora (https://github.com/liora)"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(8, TimeUnit.SECONDS)
            .connectTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    /** El cuerpo de un GET con éxito, o null ante cualquier fallo. */
    fun get(url: String, userAgent: String = UserAgent): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/html;q=0.9, */*;q=0.8")
            .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            .build()
        client.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    }.getOrNull()
}
