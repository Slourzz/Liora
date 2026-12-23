package com.liora.android.data.canvas

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import android.util.LruCache
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.extensions.model.AnimatedArtwork
import com.liora.android.extensions.net.Ipv4FirstDns
import com.liora.android.extensions.youtube.potoken.QuietWebChromeClient
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Canvas de Spotify sin pasar por la API de Paxsenix.
 *
 * Spotify no publica el Canvas en su API abierta: el reproductor web lo pide
 * con el token de la sesión del oyente. Este repositorio hace lo mismo que la
 * web, pero desde Android:
 *
 * 1. El usuario inicia sesión en Spotify dentro de la app; de ahí sale la
 *    cookie `sp_dc`, que se guarda en [LioraPrefs.spotifySessionCookie].
 * 2. Con esa cookie se abre la web del reproductor en un WebView oculto y se
 *    lee el token que la propia página acuña (no se firma a mano, porque
 *    Spotify rechaza los tokens falsificados).
 * 3. Se busca la pista con Pathfinder (la misma consulta que usa el buscador
 *    de la web) o con la API REST de respaldo.
 * 4. Se pide el canvas de la pista con la consulta GraphQL `canvas`. Si la
 *    respuesta no trae un MP4 reproducible, se prueba el endpoint antiguo
 *    `canvaz-cache`, que entrega el `.cnvs.mp4`.
 *
 * Todo falla en silencio: si no hay cookie, no hay red o la pista no tiene
 * canvas, se devuelve null y Liora sigue con la carátula normal.
 */
class SpotifyCanvasRepository(
    context: Context,
    private val prefs: LioraPrefs,
) {

    private val appContext = context.applicationContext

    private val http = OkHttpClient.Builder()
        .dns(Ipv4FirstDns)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** Resultados ya resueltos, incluidos los negativos breves. */
    private val cache = LruCache<String, CachedCanvas>(96)

    /** Los canvas ganados por cada canción, guardados entre reinicios. */
    private val store = SpotifyCanvasStore(appContext)

    private val tokenMutex = Mutex()
    private val lookupMutex = Mutex()

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedTokenExpiresAt = 0L

    @Volatile
    private var cachedClientId: String? = null

    @Volatile
    private var cachedClientToken: String? = null

    @Volatile
    private var clientTokenExpiresAt = 0L

    @Volatile
    private var cachedSession: SessionInfo? = null

    @Volatile
    private var cachedLibraryPayload: String? = null

    private data class SessionInfo(val clientVersion: String, val deviceId: String)

    private data class HarvestedToken(
        val token: String,
        val expiresAt: Long,
        val clientId: String?,
    )

    private data class CachedCanvas(val artwork: AnimatedArtwork?, val atMs: Long)

    /** El usuario conectó o desconectó Spotify: se tira todo lo acuñado. */
    fun invalidate() {
        cachedToken = null
        cachedTokenExpiresAt = 0L
        cachedClientId = null
        cachedClientToken = null
        clientTokenExpiresAt = 0L
        cachedSession = null
        cachedLibraryPayload = null
        cache.evictAll()
    }

    /**
     * Token de la sesión de Spotify, para consultas auxiliares de la app (por
     * ejemplo, buscar el id de una pista que los catálogos no reconocen).
     * Devuelve null si no hay sesión o no se pudo acuñar.
     */
    suspend fun sessionAccessToken(): String? {
        if (prefs.spotifySessionCookie.isBlank()) return null
        return accessToken()
    }

    /**
     * Petición GET autenticada a la API de Spotify con la sesión del usuario.
     *
     * La usa la importación de playlists. Se manda el mismo `Client-Token` que
     * el Canvas porque, sin él, `api.spotify.com` responde 429 como si la
     * cuota estuviera agotada. Devuelve null si no hay sesión o la petición
     * falla.
     */
    suspend fun authorizedApiGet(url: String): String? {
        if (prefs.spotifySessionCookie.isBlank()) return null
        val token = accessToken() ?: return null
        return withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .header("User-Agent", CANVAS_UA)
                .apply {
                    clientToken()?.let { header("Client-Token", it) }
                }
                .build()
            getBody(request)
        }
    }

    /**
     * Consulta POST autenticada a Pathfinder (api-partner.spotify.com), igual que
     * el reproductor web para biblioteca y playlists privadas.
     */
    suspend fun authorizedPathfinderPost(
        operationName: String,
        variables: JsonObject,
        fallbackHash: String,
        retry: Boolean = false,
    ): String? {
        Log.d("LioraSpotify", "PathfinderPost($operationName) cookieBlank=${prefs.spotifySessionCookie.isBlank()}")
        if (prefs.spotifySessionCookie.isBlank()) return null
        val token = accessToken()
        Log.d("LioraSpotify", "PathfinderPost($operationName) tokenNull=${token == null}")
        if (token == null) return null
        return withContext(Dispatchers.IO) {
            val hash = lookUpOperationHash(operationName, force = retry) ?: fallbackHash
            Log.d("LioraSpotify", "PathfinderPost($operationName) hash=$hash")
            val payload = buildJsonObject {
                put("operationName", operationName)
                put("variables", variables)
                putJsonObject("extensions") {
                    putJsonObject("persistedQuery") {
                        put("version", 1)
                        put("sha256Hash", hash)
                    }
                }
            }.toString()

            val request = Request.Builder()
                .url(PATHFINDER_V2)
                .post(payload.toRequestBody("application/json".toMediaType()))
                .apply { authHeaders(token).forEach { (name, value) -> header(name, value) } }
                .header("App-platform", "WebPlayer")
                .header("Accept", "application/json")
                .header("Accept-Language", "es")
                .build()

            val response = getBody(request)
            Log.d("LioraSpotify", "PathfinderPost($operationName) respLen=${response?.length} preview=${response?.take(250)}")
            if (response == null) return@withContext null
            if (!retry && response.contains("PersistedQueryNotFound", ignoreCase = true)) {
                return@withContext authorizedPathfinderPost(
                    operationName = operationName,
                    variables = variables,
                    fallbackHash = fallbackHash,
                    retry = true,
                )
            }
            response
        }
    }

    /** Petición GET pública (sin sesión) para leer playlists públicas vía Embed. */
    suspend fun publicGet(url: String): String? = withContext(Dispatchers.IO) {
        getBody(
            Request.Builder()
                .url(url)
                .header("User-Agent", CANVAS_UA)
                .build(),
        )
    }

    /**
     * Obtiene el JSON real de la biblioteca del usuario (`libraryV3`)
     * interceptando directamente la llamada que ejecuta `open.spotify.com`
     * con los parámetros y hashes oficiales del Web Player.
     */
    suspend fun harvestLibraryJson(forceRefresh: Boolean = false): String? {
        val cookie = prefs.spotifySessionCookie
        Log.e("LioraSpotify", "harvestLibraryJson(force=$forceRefresh, cookieLen=${cookie.length})")
        if (cookie.isBlank()) return null
        if (!forceRefresh) {
            cachedLibraryPayload?.let { return it }
        } else {
            cachedLibraryPayload = null
        }
        tokenMutex.withLock {
            if (!forceRefresh) {
                cachedLibraryPayload?.let { return@withLock it }
            }
            val harvested = withContext(Dispatchers.Main) {
                harvestViaWebView(cookie, waitForLibrary = true)
            }
            if (harvested != null) {
                cachedToken = harvested.token
                cachedTokenExpiresAt = harvested.expiresAt
                harvested.clientId?.let { cachedClientId = it }
            }
            Log.e("LioraSpotify", "harvestLibraryJson terminado: payloadNull=${cachedLibraryPayload == null}")
            cachedLibraryPayload
        }
        return cachedLibraryPayload
    }

    @Volatile
    private var operationHashes: Map<String, String> = emptyMap()

    @Volatile
    private var operationHashesCheckedAt = 0L

    private fun lookUpOperationHash(operationName: String, force: Boolean): String? {
        val now = System.currentTimeMillis()
        if (!force && now - operationHashesCheckedAt < HASH_FOUND_TTL_MS) {
            operationHashes[operationName]?.let { return it }
        }
        val html = getBody(
            Request.Builder()
                .url("https://open.spotify.com/")
                .header("User-Agent", CANVAS_UA)
                .build(),
        ) ?: return operationHashes[operationName]

        val found = mutableMapOf<String, String>()
        val scripts = WEB_PLAYER_SCRIPT.findAll(html).map { it.value }.distinct().take(10).toList()
        for (script in scripts) {
            val body = getBody(
                Request.Builder().url(script).header("User-Agent", CANVAS_UA).build(),
            ) ?: continue

            val idx = body.indexOf("\"libraryV3\"")
            if (idx != -1) {
                val snippet = body.substring((idx - 80).coerceAtLeast(0), (idx + 200).coerceAtMost(body.length))
                Log.e("LioraSpotify", "JS libraryV3 def: $snippet")
                val varName = Regex("""([A-Za-z0-9_$]+)=new [A-Za-z0-9_$.]+\("libraryV3"""").find(snippet)?.groupValues?.get(1)
                if (varName != null) {
                    val callIdx = body.indexOf("($varName,", idx)
                    if (callIdx != -1) {
                        val callSnippet = body.substring(callIdx, (callIdx + 600).coerceAtMost(body.length))
                        Log.e("LioraSpotify", "JS libraryV3 vars: $callSnippet")
                    }
                }
            }

            OPERATION_DECLARATION.findAll(body).forEach { match ->
                found[match.groupValues[1]] = match.groupValues[2]
            }
        }
        if (found.isNotEmpty()) {
            operationHashes = operationHashes + found
            operationHashesCheckedAt = now
        }
        return operationHashes[operationName]
    }

    /**
     * Busca en Spotify el id de una pista a partir de título/artista/álbum.
     *
     * Usa el mismo buscador Pathfinder que el reproductor web, que es el único
     * que reconoce catálogos nuevos o de artistas pequeños cuando iTunes y
     * ListenBrainz no tienen la pista. Devuelve el id sin `spotify:track:`.
     */
    suspend fun searchTrackId(
        title: String,
        artist: String,
        album: String = "",
    ): String? {
        if (title.isBlank()) return null
        val token = accessToken() ?: return null
        return withContext(Dispatchers.IO) {
            searchTrack(title, artist, album, token)
                ?.substringAfterLast(':')
                ?.takeIf { SPOTIFY_ID.matches(it) }
        }
    }

    /** El canvas de esa canción, o null si no hay sesión o no tiene clip. */
    suspend fun canvas(
        title: String,
        artist: String,
        album: String,
        spotifyTrackId: String? = null,
    ): AnimatedArtwork? {
        if (!prefs.spotifyCanvasEnabled) return null
        if (title.isBlank() && album.isBlank()) return null
        Log.d(TAG, "canvas($title / $artist)")

        val key = "$title|$artist|$album".lowercase()

        /*
         * Primero lo que ya se guardó con la canción. No caduca y no necesita
         * sesión: el vídeo se sirve desde el CDN, así que una pista que ya
         * tenía canvas lo conserva aunque se cierre Spotify o se reinicie la
         * app.
         */
        val savedKey = SpotifyCanvasStore.key(title, artist, album)
        store.url(savedKey)?.let { saved ->
            // Si el MP4 ya está en disco se sirve de ahí al instante; si no,
            // se descarga ahora (una sola vez por canción).
            val playable = localizeCanvas(savedKey, saved)
            Log.d(TAG, "canvas guardado: $playable")
            return AnimatedArtwork(url = playable, urlTall = playable, providerId = PROVIDER_ID)
        }

        if (prefs.spotifySessionCookie.isBlank()) return null

        cache.get(key)?.let { hit ->
            val ttl = if (hit.artwork != null) HIT_TTL_MS else MISS_TTL_MS
            if (System.currentTimeMillis() - hit.atMs < ttl) return hit.artwork
        }

        return lookupMutex.withLock {
            withContext(Dispatchers.IO) {
                val again = cache.get(key)
                val ttl = if (again?.artwork != null) HIT_TTL_MS else MISS_TTL_MS
                if (again != null && System.currentTimeMillis() - again.atMs < ttl) {
                    return@withContext again.artwork
                }

                var remoteUrl: String? = null
                val result = runCatching {
                    val token = accessToken() ?: return@runCatching null.also {
                        Log.d(TAG, "sin token de sesión")
                    }
                    val trackUri = spotifyTrackId
                        ?.takeIf { SPOTIFY_ID.matches(it) }
                        ?.let { "spotify:track:$it" }
                        ?: searchTrack(title, artist, album, token)
                        ?: return@runCatching null.also { Log.d(TAG, "pista no encontrada") }
                    Log.d(TAG, "pista: $trackUri")
                    val url = fetchCanvasUrl(trackUri, token)
                        ?: return@runCatching null.also { Log.d(TAG, "sin canvas") }
                    remoteUrl = url
                    Log.d(TAG, "canvas: $url")
                    val playable = localizeCanvas(savedKey, url)
                    AnimatedArtwork(
                        url = playable,
                        // Un canvas de Spotify ya es vertical; el reproductor lo
                        // recorta a la superficie que le toque.
                        urlTall = playable,
                        providerId = PROVIDER_ID,
                    )
                }.getOrElse { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    Log.d(TAG, "error: ${error.message}")
                    null
                }

                // Se guarda la dirección remota (el MP4 local se reconstruye
                // desde ella si hiciera falta): así el canvas sobrevive a
                // reinicios aunque el archivo local se borre.
                remoteUrl?.let { store.save(savedKey, it) }
                cache.put(key, CachedCanvas(result, System.currentTimeMillis()))
                result
            }
        }
    }

    /**
     * Devuelve una URL reproducible para el canvas: la del archivo local si ya
     * está descargado, o la remota (descargándola antes) si aún no lo estaba.
     *
     * Los canvas de Spotify son MP4 progresivos, así que basta con copiar el
     * cuerpo de la respuesta a disco. Si algo falla se usa la URL original,
     * de modo que el clip se sigue viendo aunque no se pueda guardar.
     */
    private suspend fun localizeCanvas(key: String, remoteUrl: String): String {
        return withContext(Dispatchers.IO) {
            store.existingVideo(key)?.let { return@withContext android.net.Uri.fromFile(it).toString() }
            runCatching {
                val target = store.videoFile(key)
                val part = java.io.File(target.parentFile, target.name + ".part")
                val request = Request.Builder().url(remoteUrl).build()
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching null
                    val body = response.body ?: return@runCatching null
                    body.byteStream().use { input ->
                        part.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                if (!part.isFile || part.length() <= 0L) {
                    part.delete()
                    return@runCatching null
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.delete()
                    return@runCatching null
                }
                android.net.Uri.fromFile(target).toString()
            }.getOrNull() ?: remoteUrl
        }
    }

    // --------------------------------------------------------------- token

    private suspend fun accessToken(): String? {
        if (prefs.spotifySessionCookie.isBlank()) return null
        val now = System.currentTimeMillis()
        cachedToken?.let { if (now < cachedTokenExpiresAt - 30_000) return it }

        return tokenMutex.withLock {
            val stillNow = System.currentTimeMillis()
            cachedToken?.let {
                if (stillNow < cachedTokenExpiresAt - 30_000) return@withLock it
            }

            val harvested = withContext(Dispatchers.Main) {
                harvestViaWebView(prefs.spotifySessionCookie)
            } ?: return@withLock null.also { Log.d(TAG, "token no acuñado") }

            Log.d(TAG, "token acuñado (${harvested.token.length} chars)")
            cachedToken = harvested.token
            cachedTokenExpiresAt = harvested.expiresAt
            harvested.clientId?.let { cachedClientId = it }
            harvested.token
        }
    }

    /**
     * La web del reproductor acuña su propio token en `/api/token`. Se carga
     * en un WebView oculto con la cookie aplicada y se escucha esa respuesta
     * antes de que la página la guarde en su almacenamiento.
     */
    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun harvestViaWebView(
        cookie: String,
        waitForLibrary: Boolean = false,
    ): HarvestedToken? {
        val deferred = CompletableDeferred<HarvestedToken?>()
        val libraryDeferred = CompletableDeferred<String?>()

        val cookieManager = CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setCookie("https://open.spotify.com/", "sp_dc=$cookie; Domain=.spotify.com; Path=/; Secure")
            setCookie("https://accounts.spotify.com/", "sp_dc=$cookie; Domain=.spotify.com; Path=/; Secure")
            flush()
        }
        // Si la web conserva un token vivo, no vuelve a pedir uno y el hook no
        // vería nada. Se limpia solo el almacenamiento de Spotify, no el de
        // las demás sesiones (YouTube Music) que comparten el WebView.
        runCatching { WebStorage.getInstance().deleteOrigin("https://open.spotify.com") }

        var webView: WebView? = null
        return try {
            webView = WebView(appContext).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.userAgentString = CANVAS_UA
                // Viewport de escritorio para que monte la biblioteca y dispare libraryV3
                measure(
                    View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
                )
                layout(0, 0, 1280, 800)

                cookieManager.setAcceptThirdPartyCookies(this, true)
                addJavascriptInterface(
                    TokenBridge(deferred, libraryDeferred) { payload ->
                        cachedLibraryPayload = payload
                    },
                    BRIDGE_NAME,
                )
                webChromeClient = QuietWebChromeClient()

                webViewClient = object : WebViewClient() {
                    override fun onLoadResource(view: WebView, url: String?) {
                        super.onLoadResource(view, url)
                        view.evaluateJavascript(HOOK_SCRIPT, null)
                    }

                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        view.evaluateJavascript(HOOK_SCRIPT, null)
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        super.onPageFinished(view, url)
                        view.evaluateJavascript(HOOK_SCRIPT, null)
                    }
                }
                loadUrl(
                    if (waitForLibrary) "https://open.spotify.com/collection/playlists"
                    else "https://open.spotify.com/",
                )
            }

            val token = withTimeoutOrNull(HARVEST_TIMEOUT_MS) { deferred.await() }
            if (waitForLibrary && cachedLibraryPayload == null) {
                withTimeoutOrNull(LIBRARY_HARVEST_TIMEOUT_MS) { libraryDeferred.await() }
            }
            token
        } catch (_: Exception) {
            null
        } finally {
            runCatching {
                webView?.removeJavascriptInterface(BRIDGE_NAME)
                webView?.stopLoading()
                webView?.destroy()
            }
        }
    }

    private class TokenBridge(
        private val deferred: CompletableDeferred<HarvestedToken?>,
        private val libraryDeferred: CompletableDeferred<String?>,
        private val onLibrary: (String) -> Unit,
    ) {
        @JavascriptInterface
        fun onTokenPayload(payload: String?) {
            if (payload.isNullOrBlank() || deferred.isCompleted) return
            runCatching {
                val json = Json { ignoreUnknownKeys = true; isLenient = true }
                val root = json.parseToJsonElement(payload).jsonObject
                val token = root["accessToken"]?.jsonPrimitive?.contentOrNull
                val anonymous = root["isAnonymous"]?.jsonPrimitive?.contentOrNull
                    ?.toBooleanStrictOrNull() ?: false
                Log.d(
                    "SpotifyCanvas",
                    "token web: vacío=${token.isNullOrBlank()} anónimo=$anonymous",
                )
                // La página acuña un token anónimo antes de aplicar la cookie;
                // ese no puede leer canvases, así que se sigue esperando.
                if (token.isNullOrBlank() || anonymous) return@runCatching
                val expiresAt = root["accessTokenExpirationTimestampMs"]
                    ?.jsonPrimitive?.contentOrNull
                    ?.toLongOrNull()
                    ?.takeIf { it > System.currentTimeMillis() }
                    ?: (System.currentTimeMillis() + DEFAULT_TOKEN_LIFETIME_MS)
                val clientId = root["clientId"]?.jsonPrimitive?.contentOrNull
                deferred.complete(HarvestedToken(token, expiresAt, clientId))
            }
        }

        @JavascriptInterface
        fun onLibraryPayload(payload: String?) {
            if (payload.isNullOrBlank()) return
            if (payload.contains("\"libraryV3\"")) {
                Log.e("LioraSpotify", "Bridge libraryV3 recibido (${payload.length} chars): ${payload.take(250)}")
                if (payload.contains("\"items\"")) {
                    onLibrary(payload)
                    if (!libraryDeferred.isCompleted) libraryDeferred.complete(payload)
                }
            }
        }
    }

    private val HOOK_SCRIPT = """
        (function () {
          if (window.__lioraTokenHook) return;
          window.__lioraTokenHook = true;
          var reportToken = function (body) {
            try { $BRIDGE_NAME.onTokenPayload(body); } catch (e) {}
          };
          var reportLibrary = function (body) {
            try { $BRIDGE_NAME.onLibraryPayload(body); } catch (e) {}
          };
          var isToken = function (u) {
            try { return String(u).indexOf('/api/token') !== -1; } catch (e) { return false; }
          };
          var isLibrary = function (u) {
            try { return String(u).indexOf('pathfinder') !== -1; } catch (e) { return false; }
          };
          var origFetch = window.fetch;
          if (origFetch) {
            window.fetch = function (input) {
              var url = (input && input.url) ? input.url : input;
              var result = origFetch.apply(this, arguments);
              if (isToken(url)) {
                try {
                  result.then(function (res) {
                    res.clone().text().then(reportToken).catch(function () {});
                  }).catch(function () {});
                } catch (e) {}
              } else if (isLibrary(url)) {
                try {
                  result.then(function (res) {
                    res.clone().text().then(reportLibrary).catch(function () {});
                  }).catch(function () {});
                } catch (e) {}
              }
              return result;
            };
          }
          var origOpen = XMLHttpRequest.prototype.open;
          XMLHttpRequest.prototype.open = function (method, url) {
            this.__lioraUrl = url;
            return origOpen.apply(this, arguments);
          };
          var origSend = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.send = function () {
            var xhr = this;
            var hitToken = isToken(xhr.__lioraUrl);
            var hitLibrary = isLibrary(xhr.__lioraUrl);
            if (hitToken || hitLibrary) {
              try {
                xhr.addEventListener('load', function () {
                  if (hitToken) {
                    try { reportToken(xhr.responseText); } catch (e) {}
                  }
                  if (hitLibrary) {
                    try { reportLibrary(xhr.responseText); } catch (e) {}
                  }
                });
              } catch (e) {}
            }
            return origSend.apply(this, arguments);
          };
        })();
    """.trimIndent()

    /**
     * Segundo encabezado que acompañó al bearer desde 2025: `Client-Token`.
     * Sin él, api.spotify.com y spclient responden 429 como si se hubiera
     * agotado la cuota. Es best-effort: si no se puede acuñar, se manda solo
     * el bearer.
     */
    @Synchronized
    private fun clientToken(): String? {
        val now = System.currentTimeMillis()
        cachedClientToken?.let { if (now < clientTokenExpiresAt - 30_000) return it }

        val clientId = cachedClientId ?: return null
        val session = session() ?: return null

        val payload = buildJsonObject {
            putJsonObject("client_data") {
                put("client_version", session.clientVersion)
                put("client_id", clientId)
                putJsonObject("js_sdk_data") {
                    put("device_brand", "unknown")
                    put("device_model", "unknown")
                    put("os", "android")
                    put("os_version", android.os.Build.VERSION.RELEASE.orEmpty())
                    put("device_id", session.deviceId)
                    put("device_type", "smartphone")
                }
            }
        }

        val request = Request.Builder()
            .url("https://clienttoken.spotify.com/v1/clienttoken")
            .post(
                payload.toString().toByteArray(Charsets.UTF_8)
                    .toRequestBody("application/json".toMediaType()),
            )
            .header("Accept", "application/json")
            .header("User-Agent", CANVAS_UA)
            .build()

        val body = runCatching {
            http.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        }.getOrNull() ?: return null

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val responseType = root["response_type"]?.jsonPrimitive?.contentOrNull
        if (responseType != "RESPONSE_GRANTED_TOKEN_RESPONSE") return null
        val granted = root["granted_token"]?.jsonObject ?: return null
        val token = granted["token"]?.jsonPrimitive?.contentOrNull ?: return null
        val ttlSeconds = granted["expires_after_seconds"]?.jsonPrimitive?.contentOrNull
            ?.toLongOrNull() ?: 3600L

        cachedClientToken = token
        clientTokenExpiresAt = now + ttlSeconds * 1000
        return token
    }

    private fun session(): SessionInfo? {
        cachedSession?.let { return it }

        val request = Request.Builder()
            .url("https://open.spotify.com")
            .header("User-Agent", CANVAS_UA)
            .build()
        val (html, deviceId) = runCatching {
            http.newCall(request).execute().use { response ->
                val body = response.body?.string()
                val spT = response.headers("Set-Cookie").firstNotNullOfOrNull { header ->
                    Regex("""sp_t=([^;]+)""").find(header)?.groupValues?.get(1)
                }
                body to spT
            }
        }.getOrNull() ?: (null to null)
        if (html == null) return null

        val configB64 = Regex("""<script id="appServerConfig" type="text/plain">([^<]+)</script>""")
            .find(html)?.groupValues?.get(1) ?: return null
        val clientVersion = runCatching {
            val configJson = String(
                Base64.decode(configB64, Base64.DEFAULT),
                Charsets.UTF_8,
            )
            json.parseToJsonElement(configJson).jsonObject["clientVersion"]
                ?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: return null

        val info = SessionInfo(
            clientVersion = clientVersion,
            deviceId = deviceId ?: java.util.UUID.randomUUID().toString(),
        )
        cachedSession = info
        return info
    }

    // -------------------------------------------------------------- búsqueda

    private fun searchTrack(
        title: String,
        artist: String,
        album: String,
        token: String,
    ): String? {
        pathfinderSearch(title, artist, album, token)?.let { return it }
        return restSearch(title, artist, album, token)
    }

    private fun pathfinderSearch(
        title: String,
        artist: String,
        album: String,
        token: String,
    ): String? {
        val clientToken = clientToken() ?: return null
        val searchTerm = listOf(title, artist, album)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val variables = buildJsonObject {
            put("searchTerm", searchTerm)
            put("offset", 0)
            put("limit", 10)
            put("numberOfTopResults", 5)
            put("includeAudiobooks", false)
            put("includePreReleases", false)
        }.toString()
        val extensions = buildJsonObject {
            putJsonObject("persistedQuery") {
                put("version", 1)
                put("sha256Hash", PATHFINDER_SEARCH_HASH)
            }
        }.toString()

        val url = okhttp3.HttpUrl.Builder()
            .scheme("https")
            .host("api-partner.spotify.com")
            .addPathSegments("pathfinder/v1/query")
            .addQueryParameter("operationName", "searchTracks")
            .addQueryParameter("variables", variables)
            .addQueryParameter("extensions", extensions)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Client-Token", clientToken)
            .header("App-platform", "WebPlayer")
            .header("Accept", "application/json")
            .header("Accept-Language", "en")
            .header("User-Agent", CANVAS_UA)
            .build()

        val body = getBody(request) ?: return null.also {
            Log.d(TAG, "pathfinder search: sin cuerpo")
        }
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val item = root["data"]?.jsonObject
            ?.get("searchV2")?.jsonObject
            ?.get("tracksV2")?.jsonObject
            ?.get("items")?.jsonArray
            ?.firstOrNull()
            ?.jsonObject?.get("item")?.jsonObject
            ?.get("data")?.jsonObject
            ?: return null.also { Log.d(TAG, "pathfinder search: sin resultados") }
        return item["uri"]?.jsonPrimitive?.contentOrNull
            ?: item["id"]?.jsonPrimitive?.contentOrNull?.let { "spotify:track:$it" }
    }

    private fun restSearch(
        title: String,
        artist: String,
        album: String,
        token: String,
    ): String? {
        val query = listOf(title, artist, album)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val url = okhttp3.HttpUrl.Builder()
            .scheme("https")
            .host("api.spotify.com")
            .addPathSegments("v1/search")
            .addQueryParameter("q", query)
            .addQueryParameter("type", "track")
            .addQueryParameter("limit", "10")
            .build()

        val request = Request.Builder()
            .url(url)
            .apply { authHeaders(token).forEach { (name, value) -> header(name, value) } }
            .build()

        val body = getBody(request) ?: return null.also {
            Log.d(TAG, "REST search: sin cuerpo")
        }
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val items = root["tracks"]?.jsonObject?.get("items")?.jsonArray ?: return null

        val wantedTitle = normalize(title)
        for (element in items) {
            val track = element as? JsonObject ?: continue
            val gotTitle = track["name"]?.jsonPrimitive?.contentOrNull ?: continue
            if (normalize(gotTitle) != wantedTitle) continue
            val artists = track["artists"]?.jsonArray
                ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
                .orEmpty()
            if (artist.isNotBlank() && artists.none { normalize(it) == normalize(artist) }) continue
            return track["uri"]?.jsonPrimitive?.contentOrNull
        }
        return null
    }

    // ---------------------------------------------------------------- canvas

    private fun fetchCanvasUrl(trackUri: String, token: String): String? {
        when (val answer = fetchViaPathfinder(trackUri, token, retry = false)) {
            is CanvasAnswer.Found -> return answer.url
            is CanvasAnswer.NoCanvas -> Log.d(TAG, "pathfinder: sin canvas (${answer.detail})")
            is CanvasAnswer.Failed -> Log.d(TAG, "pathfinder: fallo (${answer.reason})")
        }
        return fetchViaCanvaz(trackUri, token).also { url ->
            Log.d(TAG, "canvaz: ${if (url == null) "nada" else "ok"}")
        }
    }

    private sealed interface CanvasAnswer {
        data class Found(val url: String) : CanvasAnswer
        data class NoCanvas(val detail: String) : CanvasAnswer
        data class Failed(val reason: String, val staleHash: Boolean = false) : CanvasAnswer
    }

    private fun fetchViaPathfinder(
        trackUri: String,
        token: String,
        retry: Boolean,
    ): CanvasAnswer {
        val hash = canvasHash(force = retry)
        val body = buildJsonObject {
            put("operationName", "canvas")
            putJsonObject("variables") { put("trackUri", trackUri) }
            putJsonObject("extensions") {
                putJsonObject("persistedQuery") {
                    put("version", 1)
                    put("sha256Hash", hash)
                }
            }
        }.toString()

        val request = Request.Builder()
            .url(PATHFINDER_V2)
            .post(body.toRequestBody("application/json".toMediaType()))
            .apply { authHeaders(token).forEach { (name, value) -> header(name, value) } }
            .header("App-platform", "WebPlayer")
            .header("Accept", "application/json")
            .header("Accept-Language", "en")
            .build()

        val response = getBody(request) ?: return CanvasAnswer.Failed("http")
        val root = runCatching { json.parseToJsonElement(response).jsonObject }.getOrNull()
            ?: return CanvasAnswer.Failed("not JSON")
        val errors = (root["errors"] as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull }
            .orEmpty()
        val data = root["data"] as? JsonObject
        if (data == null) {
            val stale = errors.any { it.contains("PersistedQueryNotFound", ignoreCase = true) }
            if (stale && !retry) return fetchViaPathfinder(trackUri, token, retry = true)
            return CanvasAnswer.Failed(errors.joinToString("; ").ifBlank { "no data" }, stale)
        }
        val canvas = (data["trackUnion"] as? JsonObject)?.get("canvas") as? JsonObject
            ?: return CanvasAnswer.NoCanvas("canvas null")
        val url = canvas["url"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("https://") }
            ?: return CanvasAnswer.NoCanvas("no url")
        if (!VIDEO_URL.containsMatchIn(url)) return CanvasAnswer.NoCanvas("not video: $url")
        return CanvasAnswer.Found(url)
    }

    /**
     * Ruta antigua de spclient. El cuerpo es protobuf y aquí se escribe a
     * mano: son dos campos, así que no merece la pena arrastrar un compilador
     * de esquemas.
     */
    private fun fetchViaCanvaz(trackUri: String, token: String): String? {
        val requestBytes = encodeCanvasRequest(trackUri)
        val request = Request.Builder()
            .url(CANVAZ_URL)
            .post(requestBytes.toRequestBody("application/protobuf".toMediaType()))
            .apply { authHeaders(token).forEach { (name, value) -> header(name, value) } }
            .header("Accept", "application/protobuf")
            .header("Accept-Language", "en")
            .header("User-Agent", SPOTIFY_APP_UA)
            .build()

        val bytes = runCatching {
            http.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.bytes() else null
            }
        }.getOrNull() ?: return null

        val structured = decodeCanvasResponse(bytes)
            .firstOrNull { it.trackUri == trackUri }?.url
            ?: decodeCanvasResponse(bytes).firstOrNull()?.url
        if (structured != null) return structured

        // Último recurso: el MP4 está en los bytes como texto plano.
        return CANVAS_URL_REGEX.find(String(bytes, Charsets.ISO_8859_1))?.value
    }

    /** `CanvasRequest { repeated Track tracks = 1; Track { string track_uri = 1; } }` */
    private fun encodeCanvasRequest(trackUri: String): ByteArray {
        val track = ByteArrayOutputStream().apply {
            writeTag(1, 2)
            writeBytes(trackUri.toByteArray(Charsets.UTF_8))
        }.toByteArray()
        return ByteArrayOutputStream().apply {
            writeTag(1, 2)
            writeBytes(track)
        }.toByteArray()
    }

    /**
     * `CanvasResponse { repeated Canvas canvases = 1; }`,
     * `Canvas { id = 1; canvas_url = 2; ...; track_uri = 5; }`.
     */
    private fun decodeCanvasResponse(bytes: ByteArray): List<CanvasHit> {
        val hits = mutableListOf<CanvasHit>()
        var index = 0
        while (index < bytes.size) {
            val tag = readVarint(bytes, index) ?: break
            index = tag.second
            val field = (tag.first ushr 3).toInt()
            val wire = (tag.first and 0x7).toInt()
            if (field == 1 && wire == 2) {
                val (len, afterLen) = readVarint(bytes, index) ?: break
                val end = (afterLen + len).toInt().coerceAtMost(bytes.size)
                decodeCanvasHit(bytes.copyOfRange(afterLen, end))?.let(hits::add)
                index = end
            } else {
                index = skipField(bytes, index, wire) ?: break
            }
        }
        return hits
    }

    private fun decodeCanvasHit(bytes: ByteArray): CanvasHit? {
        var id: String? = null
        var url: String? = null
        var trackUri: String? = null
        var index = 0
        while (index < bytes.size) {
            val tag = readVarint(bytes, index) ?: break
            index = tag.second
            val field = (tag.first ushr 3).toInt()
            val wire = (tag.first and 0x7).toInt()
            if (wire == 2) {
                val (len, afterLen) = readVarint(bytes, index) ?: break
                val end = (afterLen + len).toInt().coerceAtMost(bytes.size)
                val value = String(bytes, afterLen, end - afterLen, Charsets.UTF_8)
                when (field) {
                    1 -> id = value
                    2 -> url = value
                    5 -> trackUri = value
                }
                index = end
            } else {
                index = skipField(bytes, index, wire) ?: break
            }
        }
        val found = url ?: return null
        return CanvasHit(id, found, trackUri)
    }

    private data class CanvasHit(val id: String?, val url: String, val trackUri: String?)

    // ------------------------------------------- hash vivo de la consulta

    @Volatile private var queryHash: String? = null
    @Volatile private var queryHashCheckedAt = 0L

    private fun canvasHash(force: Boolean): String {
        val now = System.currentTimeMillis()
        val age = now - queryHashCheckedAt
        val ttl = if (queryHash != null) HASH_FOUND_TTL_MS else HASH_MISS_TTL_MS
        if (!force && queryHashCheckedAt != 0L && age < ttl) {
            return queryHash ?: KNOWN_CANVAS_HASH
        }
        queryHashCheckedAt = now
        lookUpCanvasHash()?.let { queryHash = it }
        return queryHash ?: KNOWN_CANVAS_HASH
    }

    private fun lookUpCanvasHash(): String? {
        val html = getBody(
            Request.Builder()
                .url("https://open.spotify.com/")
                .header("User-Agent", CANVAS_UA)
                .build(),
        ) ?: return null
        val scripts = WEB_PLAYER_SCRIPT.findAll(html)
            .map { it.value }
            .distinct()
            .take(8)
            .toList()
        for (script in scripts) {
            val body = getBody(
                Request.Builder()
                    .url(script)
                    .header("User-Agent", CANVAS_UA)
                    .build(),
            ) ?: continue
            val found = OPERATION_DECLARATION.findAll(body)
                .firstOrNull { it.groupValues[1] == "canvas" }
                ?.groupValues?.get(2)
            if (found != null) return found
        }
        return null
    }

    // -------------------------------------------------------------- red

    private fun authHeaders(token: String): Map<String, String> {
        val headers = mutableMapOf(
            "Authorization" to "Bearer $token",
            "User-Agent" to CANVAS_UA,
        )
        clientToken()?.let { headers["Client-Token"] = it }
        return headers
    }

    private fun getBody(request: Request): String? = try {
        http.newCall(request).execute().use { response ->
            val text = response.body?.string()
            if (response.isSuccessful) {
                text
            } else {
                Log.w("LioraSpotify", "HTTP ${response.code} ${request.url.encodedPath} -> ${text?.take(200)}")
                null
            }
        }
    } catch (error: IOException) {
        Log.e("LioraSpotify", "IOException ${request.url.encodedPath}: ${error.message}")
        null
    }

    private fun normalize(value: String): String =
        java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
            .replace(Regex("""\p{M}+"""), "")
            .lowercase()
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()

    // ----------------------------------------------------- protobuf mínimo

    private fun ByteArrayOutputStream.writeTag(field: Int, wire: Int) {
        writeVarint(((field shl 3) or wire).toLong())
    }

    private fun ByteArrayOutputStream.writeVarint(value: Long) {
        var current = value
        while (true) {
            if (current and 0x7FL.inv() == 0L) {
                write(current.toInt())
                return
            }
            write(((current and 0x7F) or 0x80).toInt())
            current = current ushr 7
        }
    }

    private fun ByteArrayOutputStream.writeBytes(bytes: ByteArray) {
        writeVarint(bytes.size.toLong())
        write(bytes)
    }

    private fun readVarint(bytes: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var index = start
        while (index < bytes.size) {
            val b = bytes[index].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            index++
            if (b and 0x80 == 0) return result to index
            shift += 7
            if (shift > 63) return null
        }
        return null
    }

    private fun skipField(bytes: ByteArray, start: Int, wire: Int): Int? {
        var index = start
        return when (wire) {
            0 -> readVarint(bytes, index)?.second
            1 -> {
                index += 8
                index.takeIf { it <= bytes.size }
            }
            2 -> {
                val (len, afterLen) = readVarint(bytes, index) ?: return null
                (afterLen + len).toInt().takeIf { it <= bytes.size }
            }
            5 -> {
                index += 4
                index.takeIf { it <= bytes.size }
            }
            else -> null
        }
    }

    private companion object {
        const val TAG = "SpotifyCanvas"
        const val PROVIDER_ID = "spotify-canvas"
        const val BRIDGE_NAME = "LioraSpotifyTokenBridge"
        const val HARVEST_TIMEOUT_MS = 20_000L
        const val LIBRARY_HARVEST_TIMEOUT_MS = 12_000L
        const val DEFAULT_TOKEN_LIFETIME_MS = 3_600_000L
        const val HIT_TTL_MS = 6L * 60 * 60 * 1000
        const val MISS_TTL_MS = 10L * 60 * 1000
        const val HASH_FOUND_TTL_MS = 12L * 60 * 60 * 1000
        const val HASH_MISS_TTL_MS = 30L * 60 * 1000

        const val PATHFINDER_V2 = "https://api-partner.spotify.com/pathfinder/v2/query"
        const val CANVAZ_URL = "https://spclient.wg.spotify.com/canvaz-cache/v0/canvases"
        const val PATHFINDER_SEARCH_HASH =
            "bc1ca2fcd0ba1013a0fc88e6cc4f190af501851e3dafd3e1ef85840297694428"
        const val KNOWN_CANVAS_HASH =
            "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f"

        const val CANVAS_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val SPOTIFY_APP_UA = "Spotify/9.0.34.593 iOS/18.4 (iPhone15,3)"

        val SPOTIFY_ID = Regex("^[A-Za-z0-9]{22}$")
        val VIDEO_URL = Regex("""\.mp4(?:[?#]|$)""", RegexOption.IGNORE_CASE)
        val CANVAS_URL_REGEX = Regex("""https://[^"'\s\x00-\x1F]+\.cnvs\.mp4""")
        val OPERATION_DECLARATION =
            Regex("""["'](\w+)["']\s*,\s*["']query["']\s*,\s*["']([0-9a-f]{64})["']""")
        val WEB_PLAYER_SCRIPT =
            Regex("""https://open\.spotifycdn\.com/cdn/build/web-player/[A-Za-z0-9._~-]+\.js""")
    }
}