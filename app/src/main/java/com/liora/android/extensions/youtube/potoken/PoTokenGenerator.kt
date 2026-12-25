package com.liora.android.extensions.youtube.potoken

import android.util.Base64
import com.liora.android.extensions.ExtLog
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

interface PoTokenMinter {
    val isExpired: Boolean
    val isDead: Boolean
    suspend fun generatePoToken(identifier: String): String
    fun close()
}

class PoTokenGenerator(
    private val createMinter: suspend () -> PoTokenMinter,
    private val available: () -> Boolean = { true },
) {
    private val TAG = "PoTokenGenerator"

    private var webViewBadImpl = false
    @Volatile
    private var lastFailureAtMs: Long = 0L
    @Volatile
    private var lastRefreshFailedAtMs: Long = 0L

    private val webPoTokenGenLock = Mutex()

    /**
     * Evita que varias resoluciones pidan un warm-up a la vez: si ya hay uno
     * en marcha, las demás llamadas vuelven de inmediato en lugar de crear
     * otro WebView que compita por la CPU y la red.
     */
    private val warmUpLock = Mutex()
    private var webPoTokenSessionId: String? = null
    private var webPoTokenStreamingPot: String? = null
    private var webPoTokenGenerator: PoTokenMinter? = null

    private fun isInFailureCooldown(): Boolean {
        val last = lastFailureAtMs
        if (last <= 0L) return false
        return (System.currentTimeMillis() - last) < FAILURE_COOLDOWN_MS
    }

    private fun recordFailure() {
        lastFailureAtMs = System.currentTimeMillis()
    }

    suspend fun getWebClientPoToken(
        videoId: String,
        sessionId: String,
        authenticated: Boolean = false,
    ): PoTokenResult? {
        val supported = available()
        val inCooldown = isInFailureCooldown()
        ExtLog.i(
            "$TAG: WebView state supported=$supported badImpl=$webViewBadImpl cooldown=$inCooldown " +
                    "session=${if (authenticated) "auth" else "anon"} visitorLen=${sessionId.length}",
        )
        if (!supported || webViewBadImpl || inCooldown) {
            return null
        }
        return try {
            withTimeout(POTOKEN_TIMEOUT_MS) {
                getWebClientPoToken(
                    videoId,
                    sessionId,
                    forceRecreate = false,
                    authenticated = authenticated,
                )
            }
        } catch (e: TimeoutCancellationException) {
            ExtLog.w("$TAG: poToken generation timed out after ${POTOKEN_TIMEOUT_MS}ms; cooldown ${FAILURE_COOLDOWN_MS}ms")
            recordFailure()
            clearGenerator()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: BadWebViewException) {
            ExtLog.e("$TAG: Could not obtain PO token because WebView is unavailable")
            webViewBadImpl = true
            null
        } catch (e: Exception) {
            ExtLog.e("$TAG: PO token generation failed (${e::class.simpleName}): ${e.message}", e)
            recordFailure()
            clearGenerator()
            null
        }
    }

    suspend fun warmUp(sessionId: String) {
        if (!available() || webViewBadImpl || isInFailureCooldown() || sessionId.isBlank()) return
        if (!warmUpLock.tryLock()) return
        try {
            val current = webPoTokenGenerator
            if (current != null && !current.isExpired && !current.isDead &&
                webPoTokenSessionId == sessionId
            ) {
                return
            }
            var failure: Throwable? = null
            for (attempt in 0 until WARMUP_ATTEMPTS) {
                try {
                    withTimeout(POTOKEN_TIMEOUT_MS) {
                        ensureGenerator(sessionId, forceRecreate = false)
                    }
                    return
                } catch (e: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    failure = e
                } catch (e: CancellationException) {
                    throw e
                } catch (e: BadWebViewException) {
                    ExtLog.e("$TAG: Could not warm up PO token because WebView is unavailable")
                    webViewBadImpl = true
                    return
                } catch (e: Exception) {
                    failure = e
                }
                clearGenerator()
                if (attempt < WARMUP_ATTEMPTS - 1) {
                    ExtLog.w(
                        "$TAG: warm-up falló (${failure?.let { it::class.simpleName }}: " +
                                "${failure?.message}); reintentando",
                    )
                    delay(WARMUP_RETRY_DELAY_MS)
                }
            }
            ExtLog.w(
                "$TAG: poToken warmUp failed (${failure?.let { it::class.simpleName }}): " +
                        "${failure?.message}",
            )
            recordFailure()
            clearGenerator()
        } finally {
            warmUpLock.unlock()
        }
    }

    suspend fun close() {
        clearGenerator()
    }

    private suspend fun clearGenerator() {
        webPoTokenGenLock.withLock {
            try {
                webPoTokenGenerator?.close()
            } catch (error: Exception) {
                ExtLog.e("$TAG: PO token WebView cleanup failed type=${error::class.simpleName ?: "unknown"}")
            }
            webPoTokenGenerator = null
            webPoTokenStreamingPot = null
            webPoTokenSessionId = null
        }
    }

    private companion object {
        const val POTOKEN_TIMEOUT_MS = 8_000L
        const val FAILURE_COOLDOWN_MS = 30_000L
        const val WARMUP_ATTEMPTS = 2
        const val WARMUP_RETRY_DELAY_MS = 1_500L
        const val REFRESH_TIMEOUT_MS = 8_000L
        const val REFRESH_COOLDOWN_MS = 30_000L
    }

    /**
     * Invalida el generador actual y pide un PoToken fresco una sola vez tras
     * un rechazo del extractor/CDN. Respeta un cooldown para no entrar en
     * bucle si el WebView está fallando.
     */
    suspend fun refreshIfAllowed(
        sessionId: String,
        cooldownMs: Long = REFRESH_COOLDOWN_MS,
        timeoutMs: Long = REFRESH_TIMEOUT_MS,
    ): Boolean {
        if (sessionId.isBlank() || !available() || webViewBadImpl) return false
        val now = System.currentTimeMillis()
        if (lastRefreshFailedAtMs > 0L && now - lastRefreshFailedAtMs < cooldownMs) {
            ExtLog.w("$TAG: refresh de PO token en cooldown; se omite")
            return false
        }
        return try {
            ExtLog.w("$TAG: refrescando PO token tras rechazo (timeout ${timeoutMs}ms)")
            val refreshed = withTimeoutOrNull(timeoutMs) {
                clearGenerator()
                lastFailureAtMs = 0L
                ensureGenerator(sessionId, forceRecreate = true)
                true
            } ?: false
            if (refreshed) {
                lastRefreshFailedAtMs = 0L
                ExtLog.i("$TAG: PO token refrescado correctamente")
            } else {
                lastRefreshFailedAtMs = System.currentTimeMillis()
                recordFailure()
                clearGenerator()
                ExtLog.w("$TAG: refresh de PO token agotó ${timeoutMs}ms")
            }
            refreshed
        } catch (e: CancellationException) {
            throw e
        } catch (e: BadWebViewException) {
            ExtLog.e("$TAG: refresh falló: WebView no disponible")
            webViewBadImpl = true
            lastRefreshFailedAtMs = System.currentTimeMillis()
            false
        } catch (e: Exception) {
            lastRefreshFailedAtMs = System.currentTimeMillis()
            recordFailure()
            clearGenerator()
            ExtLog.w("$TAG: refresh falló (${e::class.simpleName}): ${e.message}")
            false
        }
    }

    private fun decodedTokenBytes(token: String): Int {
        if (token.isBlank()) return 0
        return runCatching {
            Base64.decode(token, Base64.URL_SAFE or Base64.NO_WRAP).size
        }.getOrElse { token.length * 3 / 4 }
    }

    private suspend fun getWebClientPoToken(
        videoId: String,
        sessionId: String,
        forceRecreate: Boolean,
        authenticated: Boolean,
    ): PoTokenResult {
        val (poTokenGenerator, streamingPot, hasBeenRecreated) =
            ensureGenerator(sessionId, forceRecreate)

        val playerPot = try {
            poTokenGenerator.generatePoToken(videoId)
        } catch (throwable: Throwable) {
            if (hasBeenRecreated || isInFailureCooldown()) {
                throw throwable
            } else {
                ExtLog.e("$TAG: PO-token generation failed; recreating WebView")
                return getWebClientPoToken(
                    videoId = videoId,
                    sessionId = sessionId,
                    forceRecreate = true,
                    authenticated = authenticated,
                )
            }
        }
        ExtLog.i(
            "$TAG: PO token generado session=${if (authenticated) "auth" else "anon"} " +
                    "visitorLen=${sessionId.length} " +
                    "playerBytes=${decodedTokenBytes(playerPot)} " +
                    "streamingBytes=${decodedTokenBytes(streamingPot)}",
        )
        return PoTokenResult(
            playerRequestToken = streamingPot,
            streamingDataToken = playerPot,
            visitorData = sessionId,
        )
    }

    private suspend fun ensureGenerator(
        sessionId: String,
        forceRecreate: Boolean,
    ): Triple<PoTokenMinter, String, Boolean> = webPoTokenGenLock.withLock {
        val current = webPoTokenGenerator
        val shouldRecreate =
            forceRecreate || current == null || current.isExpired ||
                    current.isDead || webPoTokenSessionId != sessionId
        if (shouldRecreate) {
            ExtLog.i("$TAG: Creating new PoTokenWebView forceRecreate=$forceRecreate")
            val creationStarted = System.currentTimeMillis()
            webPoTokenGenerator?.close()
            webPoTokenGenerator = null
            webPoTokenStreamingPot = null
            webPoTokenSessionId = null
            val newGenerator = createMinter()
            val newStreamingPot = try {
                newGenerator.generatePoToken(sessionId)
            } catch (t: Throwable) {
                runCatching { newGenerator.close() }
                throw t
            }
            webPoTokenGenerator = newGenerator
            webPoTokenStreamingPot = newStreamingPot
            webPoTokenSessionId = sessionId
            lastFailureAtMs = 0L
            ExtLog.i(
                "$TAG: Streaming PO token generado en " +
                        "${System.currentTimeMillis() - creationStarted} ms",
            )
        }
        Triple(webPoTokenGenerator!!, webPoTokenStreamingPot!!, shouldRecreate)
    }

    fun asTokenProvider(): TokenProvider = object : TokenProvider {
        override val capabilities = TokenProviderCapabilities(
            providers = setOf(PoTokenProviderKind.WEB_BOTGUARD),
            usesWebView = true,
        )

        override suspend fun getPoToken(
            videoId: String,
            visitorData: String,
            cookie: String?,
        ): PoTokenResult? = getWebClientPoToken(
            videoId = videoId,
            sessionId = visitorData,
            authenticated = cookie?.contains("SAPISID", ignoreCase = true) == true,
        )

        override suspend fun close() {
            this@PoTokenGenerator.close()
        }
    }
}