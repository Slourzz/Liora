package com.liora.android.extensions.youtube.potoken

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.MainThread
import androidx.collection.ArrayMap
import com.liora.android.extensions.ExtLog
import com.liora.android.extensions.net.Ipv4FirstDns
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Dispatchers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class PoTokenWebView private constructor(
    context: Context,
    private val continuation: Continuation<PoTokenWebView>,
) : PoTokenMinter {
    private val webView = WebView(context.applicationContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    // Protege la continuación de inicialización: los errores pueden llegar por
    // varios caminos y un segundo resume lanzaría IllegalStateException.
    private val initResumed = AtomicBoolean(false)

    @Volatile
    private var closed = false

    /**
     * Se marca cuando el renderer muere o una acuñación agota el tiempo. El
     * callback de render-gone no llega siempre, así que quien llama comprueba
     * esto para recrear de inmediato.
     */
    @Volatile
    override var isDead: Boolean = false
        private set
    private val poTokenContinuations =
        Collections.synchronizedMap(ArrayMap<String, Continuation<String>>())

    // Hace única la clave de cada llamada a generatePoToken.
    private val requestCounter = java.util.concurrent.atomic.AtomicLong()
    private val exceptionHandler = CoroutineExceptionHandler { _, t ->
        onInitializationErrorCloseAndCancel(t)
    }
    private lateinit var expirationInstant: Instant
    private val http = OkHttpClient.Builder()
        .dns(Ipv4FirstDns)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    //region Inicialización
    init {
        val webViewSettings = webView.settings
        webViewSettings.javaScriptEnabled = true
        webViewSettings.userAgentString = USER_AGENT
        // El WebView no necesita internet: las peticiones las hace la app.
        webViewSettings.blockNetworkLoads = true

        webView.addJavascriptInterface(this, JS_INTERFACE)

        webView.webChromeClient = object : QuietWebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                val msg = m.message()
                when (m.messageLevel()) {
                    ConsoleMessage.MessageLevel.ERROR -> ExtLog.e("$TAG: JS: $msg")
                    ConsoleMessage.MessageLevel.WARNING -> ExtLog.w("$TAG: JS: $msg")
                    else -> ExtLog.i("$TAG: JS: $msg")
                }

                if (msg.contains("Uncaught")) {
                    val fmt = "\"$msg\", source: ${m.sourceId()} (${m.lineNumber()})"
                    if (initResumed.get()) {
                        // Tras la inicialización, un error no capturado viene del
                        // JS remoto de Google: es transitorio, no un WebView roto.
                        ExtLog.e("$TAG: Uncaught JavaScript error after initialization")
                        isDead = true
                        val exception = PoTokenException(fmt)
                        close()
                        popAllPoTokenContinuations().forEach { (_, cont) ->
                            runCatching { cont.resumeWithException(exception) }
                        }
                    } else {
                        val exception = BadWebViewException(fmt)
                        ExtLog.e("$TAG: This WebView implementation is unavailable")
                        onInitializationErrorCloseAndCancel(exception)
                        popAllPoTokenContinuations().forEach { (_, cont) ->
                            runCatching { cont.resumeWithException(exception) }
                        }
                    }
                }
                // Gestionado: WebView no lo repite en logcat.
                return true
            }
        }

        webView.webViewClient = object : WebViewClient() {
            @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.O)
            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail
            ): Boolean {
                val didCrash = runCatching { detail.didCrash() }.getOrNull()
                ExtLog.e("$TAG: PoToken WebView render process gone (didCrash=$didCrash)")
                isDead = true
                // Transitorio (el sistema puede matarlo por memoria), no un
                // WebView roto: no se debe desactivar poTokens para la sesión.
                val exception = PoTokenException("WebView render process gone (didCrash=$didCrash)")
                onInitializationErrorCloseAndCancel(exception)
                popAllPoTokenContinuations().forEach { (_, cont) ->
                    runCatching { cont.resumeWithException(exception) }
                }
                // Consumir el evento evita que el sistema mate el proceso.
                return true
            }
        }
    }

    /**
     * Se llama justo después de crear el [PoTokenWebView] para inicializarlo:
     * carga BotGuard, lo ejecuta y obtiene un token de integridad.
     */
    private fun loadHtmlAndObtainBotguard() {
        ExtLog.i("$TAG: loadHtmlAndObtainBotguard() called")

        scope.launch(exceptionHandler) {
            val html = PO_TOKEN_HTML
            // Llama a downloadAndRunBotguard() cuando la página termina de cargar.
            val data =
                html.replaceFirst("</script>", "\n$JS_INTERFACE.downloadAndRunBotguard()</script>")
            webView.loadDataWithBaseURL("https://www.youtube.com", data, "text/html", "utf-8", null)
        }
    }

    @JavascriptInterface
    fun downloadAndRunBotguard() {
        ExtLog.i("$TAG: downloadAndRunBotguard() called")

        makeBotguardServiceRequest(
            "https://www.youtube.com/api/jnn/v1/Create",
            "[ \"$REQUEST_KEY\" ]",
        ) { responseBody ->
            val parsedChallengeData = parseChallengeData(responseBody)
            webView.evaluateJavascript(
                """try {
                    data = $parsedChallengeData
                    runBotGuard(data).then(function (result) {
                        this.webPoSignalOutput = result.webPoSignalOutput
                        $JS_INTERFACE.onRunBotguardResult(result.botguardResponse)
                    }, function (error) {
                        $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                    })
                } catch (error) {
                    $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                }""",
                null,
            )
        }
    }

    @JavascriptInterface
    fun onJsInitializationError(error: String) {
        ExtLog.e("$TAG: PO-token JavaScript initialization failed")
        onInitializationErrorCloseAndCancel(buildExceptionForJsError(error))
    }

    @JavascriptInterface
    fun onRunBotguardResult(botguardResponse: String) {
        ExtLog.i("$TAG: botguardResponse received")
        makeBotguardServiceRequest(
            "https://www.youtube.com/api/jnn/v1/GenerateIT",
            "[ \"$REQUEST_KEY\", \"$botguardResponse\" ]",
        ) { responseBody ->
            ExtLog.i("$TAG: GenerateIT response received")
            try {
                val (integrityToken, expirationTimeInSeconds) = parseIntegrityTokenData(responseBody)
                ExtLog.i("$TAG: Parsed integrity token; expires in $expirationTimeInSeconds sec")

                // Deja 10 minutos de margen.
                expirationInstant = Instant.now()
                    .plusSeconds(expirationTimeInSeconds)
                    .minus(10, ChronoUnit.MINUTES)

                webView.evaluateJavascript(
                    """try {
                        this.integrityToken = $integrityToken
                        createPoTokenMinter(webPoSignalOutput, integrityToken).then(function() {
                            $JS_INTERFACE.onMinterCreated()
                        }).catch(function(error) {
                            $JS_INTERFACE.onJsInitializationError(error + "\n" + (error.stack || ''))
                        })
                    } catch (error) {
                        $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                    }""",
                    null,
                )
            } catch (e: Exception) {
                ExtLog.e("$TAG: Failed to parse integrity token data type=${e::class.simpleName ?: "unknown"}")
                onInitializationErrorCloseAndCancel(
                    PoTokenException("parseIntegrityTokenData failed: ${e.message}"),
                )
            }
        }
    }

    @JavascriptInterface
    fun onMinterCreated() {
        ExtLog.i("$TAG: poToken minter created successfully, initialization complete")
        if (initResumed.compareAndSet(false, true)) {
            continuation.resume(this)
        }
    }
    //endregion

    //region Obtención de poTokens
    override suspend fun generatePoToken(identifier: String): String {
        if (isDead || closed) {
            // Fallar rápido: el reintento de PoTokenGenerator recrea el WebView.
            throw PoTokenException("PoToken WebView is dead/closed — instance must be recreated")
        }
        // La clave es única por llamada, no el identificador: dos llamadas
        // concurrentes para el mismo vídeo no deben pisarse la continuación.
        val requestKey = "$identifier#${requestCounter.incrementAndGet()}"
        return try {
            withTimeout(GENERATE_TIMEOUT_MS) {
                generatePoTokenInternal(identifier, requestKey)
            }
        } catch (e: TimeoutCancellationException) {
            isDead = true
            popPoTokenContinuation(requestKey)
            ExtLog.e("$TAG: PO-token generation timed out after ${GENERATE_TIMEOUT_MS}ms")
            throw PoTokenException("poToken generation timed out after ${GENERATE_TIMEOUT_MS}ms")
        }
    }

    private suspend fun generatePoTokenInternal(identifier: String, requestKey: String): String {
        return withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { cont ->
                ExtLog.i("$TAG: PO-token generation requested")
                addPoTokenEmitter(requestKey, cont)
                // La IIFE captura requestKey/u8Identifier por llamada: con
                // globales, una llamada concurrente podría reasignarlos.
                webView.evaluateJavascript(
                    """(function() {
                        var requestKey = "$requestKey"
                        try {
                            var u8Identifier = ${stringToU8(identifier)}
                            obtainPoToken(u8Identifier).then(function(poTokenU8) {
                                $JS_INTERFACE.onObtainPoTokenResult(requestKey, poTokenU8.join(","))
                            }).catch(function(error) {
                                $JS_INTERFACE.onObtainPoTokenError(requestKey, error + "\n" + (error.stack || ''))
                            })
                        } catch (error) {
                            $JS_INTERFACE.onObtainPoTokenError(requestKey, error + "\n" + error.stack)
                        }
                    })()""",
                    null,
                )
            }
        }
    }

    @JavascriptInterface
    fun onObtainPoTokenError(requestKey: String, error: String) {
        ExtLog.e("$TAG: PO-token JavaScript callback failed")
        // Siempre transitorio: el minter ya se creó, así que incluso un
        // "SyntaxError" viene de los datos del challenge, no del WebView.
        popPoTokenContinuation(requestKey)?.resumeWithException(PoTokenException(error))
    }

    @JavascriptInterface
    fun onObtainPoTokenResult(requestKey: String, poTokenU8: String) {
        ExtLog.i("$TAG: Encoded PO-token result received")
        val poToken = try {
            u8ToBase64(poTokenU8)
        } catch (t: Throwable) {
            popPoTokenContinuation(requestKey)?.resumeWithException(t)
            return
        }

        val byteCount = if (poTokenU8.isBlank()) 0 else poTokenU8.count { it == ',' } + 1
        ExtLog.i("$TAG: PO token decoded bytes=$byteCount")
        popPoTokenContinuation(requestKey)?.resume(poToken)
    }

    override val isExpired: Boolean
        get() = Instant.now().isAfter(expirationInstant)
    //endregion

    //region Varios emisores
    private fun addPoTokenEmitter(identifier: String, continuation: Continuation<String>) {
        poTokenContinuations[identifier] = continuation
    }

    private fun popPoTokenContinuation(identifier: String): Continuation<String>? {
        return poTokenContinuations.remove(identifier)
    }

    private fun popAllPoTokenContinuations(): Map<String, Continuation<String>> {
        val result = poTokenContinuations.toMap()
        poTokenContinuations.clear()
        return result
    }
    //endregion

    //region Utilidades
    private fun makeBotguardServiceRequest(
        url: String,
        data: String,
        handleResponseBody: (String) -> Unit,
    ) {
        scope.launch(exceptionHandler) {
            val started = System.currentTimeMillis()
            try {
                ExtLog.i("$TAG: Botguard request start ${url.substringAfterLast('/')}")
                val response = withContext(Dispatchers.IO) {
                    val request = Request.Builder()
                        .url(url)
                        .post(data.toRequestBody("application/json+protobuf".toMediaType()))
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/json")
                        .header("x-goog-api-key", GOOGLE_API_KEY)
                        .header("x-user-agent", "grpc-web-javascript/0.1")
                        .build()
                    http.newCall(request).execute().use { result ->
                        result.code to result.body.string()
                    }
                }
                ExtLog.i(
                    "$TAG: Botguard response ${url.substringAfterLast('/')} " +
                            "code=${response.first} len=${response.second.length} " +
                            "en ${System.currentTimeMillis() - started} ms",
                )
                if (response.first !in 200..299 || response.second.isEmpty()) {
                    onInitializationErrorCloseAndCancel(
                        PoTokenException(
                            "Invalid botguard response (code=${response.first}, empty body)",
                        ),
                    )
                } else {
                    handleResponseBody(response.second)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                ExtLog.w(
                    "$TAG: Botguard request failed ${url.substringAfterLast('/')} tras " +
                            "${System.currentTimeMillis() - started} ms: " +
                            "${t::class.simpleName}: ${t.message}",
                )
                onInitializationErrorCloseAndCancel(
                    PoTokenException("Botguard request failed: ${t.message}"),
                )
            }
        }
    }

    private fun onInitializationErrorCloseAndCancel(error: Throwable) {
        close()
        if (initResumed.compareAndSet(false, true)) {
            // La continuación pudo cancelarse por el timeout de inicio.
            runCatching { continuation.resumeWithException(error) }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()

        if (Looper.myLooper() == Looper.getMainLooper()) {
            destroyWebView()
        } else {
            mainHandler.post { destroyWebView() }
        }
    }

    @MainThread
    private fun destroyWebView() {
        runCatching {
            webView.clearHistory()
            webView.clearCache(true)
            webView.loadUrl("about:blank")
            webView.onPause()
            webView.removeAllViews()
            webView.destroy()
        }.onFailure {
            ExtLog.w("$TAG: PO-token WebView teardown failed type=${it::class.simpleName ?: "unknown"}")
        }
    }

    companion object {
        private const val TAG = "PoTokenWebView"
        private const val GOOGLE_API_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw"
        private const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.3"
        private const val JS_INTERFACE = "PoTokenWebView"

        private const val INIT_TIMEOUT_MS = 40_000L
        private const val GENERATE_TIMEOUT_MS = 10_000L

        suspend fun getNewPoTokenGenerator(context: Context): PoTokenWebView {
            var created: PoTokenWebView? = null
            try {
                return withTimeout(INIT_TIMEOUT_MS) {
                    withContext(Dispatchers.Main.immediate) {
                        suspendCancellableCoroutine { cont ->
                            val potWv = PoTokenWebView(context, cont)
                            created = potWv
                            potWv.loadHtmlAndObtainBotguard()
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                ExtLog.e("$TAG: PoTokenWebView init timed out after ${INIT_TIMEOUT_MS}ms")
                closeQuietly(created)
                throw PoTokenException("PoTokenWebView init timed out after ${INIT_TIMEOUT_MS}ms")
            } catch (e: CancellationException) {
                closeQuietly(created)
                throw e
            }
        }

        private fun closeQuietly(potWv: PoTokenWebView?) {
            if (potWv == null) return
            Handler(Looper.getMainLooper()).post {
                potWv.initResumed.set(true)
                potWv.close()
            }
        }
    }
}
