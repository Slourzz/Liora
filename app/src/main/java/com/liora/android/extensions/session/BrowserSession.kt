package com.liora.android.extensions.session

import android.webkit.CookieManager
import android.webkit.WebStorage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume

/** Cookie jar independiente del almacén cifrado de sesiones de Liora. */
object BrowserSession {
    private val GOOGLE_ORIGINS = listOf(
        "https://music.youtube.com", "https://www.youtube.com", "https://youtube.com",
        "https://accounts.google.com", "https://www.google.com", "https://google.com",
    )
    private val YOUTUBE_ORIGINS = listOf(
        "https://music.youtube.com", "https://www.youtube.com", "https://youtube.com",
    )

    fun installGoogleCookies(cookieHeader: String) {
        clearGoogleCookies()
        val manager = runCatching { CookieManager.getInstance() }.getOrElse { return }
        manager.setAcceptCookie(true)
        val entries = cookieHeader.split(';').mapNotNull { entry ->
            val name = entry.substringBefore('=').trim()
            val value = entry.substringAfter('=', "").trim()
            if (name.isEmpty() || value.isEmpty()) null else "$name=$value; Path=/; Secure"
        }
        YOUTUBE_ORIGINS.forEach { origin -> entries.forEach { manager.setCookie(origin, it) } }
        runCatching { manager.flush() }
    }

    /** Variante para abrir el login después de que el WebView confirme los borrados. */
    suspend fun clearGoogleCookiesAndWait() {
        val manager = runCatching { CookieManager.getInstance() }.getOrElse { return }
        manager.setAcceptCookie(true)
        val writes = buildList {
            GOOGLE_ORIGINS.forEach { origin ->
                val host = origin.substringAfter("://")
                val jar = runCatching { manager.getCookie(origin) }.getOrNull().orEmpty()
                jar.split(';').forEach cookieEntry@{ entry ->
                    val name = entry.substringBefore('=').trim()
                    if (name.isBlank()) return@cookieEntry
                    val expired = "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Max-Age=0"
                    add(origin to "$expired; Path=/")
                    add(origin to "$expired; Path=/; Domain=$host")
                    add(origin to "$expired; Path=/; Domain=.$host")
                    add(origin to "$expired; Path=/accounts")
                    add(origin to "$expired; Path=/ServiceLogin")
                }
            }
        }
        withTimeout(8_000L) {
            coroutineScope {
                writes.map { (url, value) -> async { manager.setCookieAwait(url, value) } }.awaitAll()
            }
        }
        deleteGoogleWebStorage()
        manager.flush()
    }

    /** Instala la sesión del selector de canales y espera a que el jar quede listo. */
    suspend fun installGoogleCookiesAndWait(cookieHeader: String) {
        clearGoogleCookiesAndWait()
        val manager = runCatching { CookieManager.getInstance() }.getOrElse { return }
        manager.setAcceptCookie(true)
        val entries = cookieHeader.split(';').mapNotNull { entry ->
            val name = entry.substringBefore('=').trim()
            val value = entry.substringAfter('=', "").trim()
            if (name.isEmpty() || value.isEmpty()) null else "$name=$value; Path=/; Secure"
        }
        withTimeout(8_000L) {
            coroutineScope {
                YOUTUBE_ORIGINS.flatMap { origin -> entries.map { origin to it } }
                    .map { (url, value) -> async { manager.setCookieAwait(url, value) } }
                    .awaitAll()
            }
        }
        manager.flush()
    }

    fun clearGoogleCookies() {
        val manager = runCatching { CookieManager.getInstance() }.getOrElse { return }
        manager.setAcceptCookie(true)
        GOOGLE_ORIGINS.forEach { origin ->
            val host = origin.substringAfter("://")
            val jar = runCatching { manager.getCookie(origin) }.getOrNull().orEmpty()
            jar.split(';').forEach { entry ->
                val name = entry.substringBefore('=').trim()
                if (name.isBlank()) return@forEach
                val expired = "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Max-Age=0"
                manager.setCookie(origin, "$expired; Path=/")
                manager.setCookie(origin, "$expired; Path=/; Domain=$host")
                manager.setCookie(origin, "$expired; Path=/; Domain=.$host")
                manager.setCookie(origin, "$expired; Path=/accounts")
                manager.setCookie(origin, "$expired; Path=/ServiceLogin")
            }
        }
        deleteGoogleWebStorage()
        runCatching { manager.flush() }
    }

    private fun deleteGoogleWebStorage() {
        runCatching {
            val storage = WebStorage.getInstance()
            GOOGLE_ORIGINS.forEach { origin -> storage.deleteOrigin(origin) }
        }
    }

    private suspend fun CookieManager.setCookieAwait(url: String, value: String): Boolean =
        suspendCancellableCoroutine { continuation ->
            setCookie(url, value) { success ->
                if (continuation.isActive) continuation.resume(success)
            }
        }
}
