package com.liora.android.extensions.youtube

import com.liora.android.extensions.session.AuthAccount
import com.liora.android.extensions.session.AuthChannel
import com.liora.android.extensions.session.AuthShell
import com.liora.android.extensions.session.cookieValue
import com.liora.android.extensions.session.hasApiSid
import com.liora.android.extensions.session.normalizeDataSyncId
import com.liora.android.extensions.session.sapisidOf
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import java.security.MessageDigest
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** Un fallo de autenticación que la pantalla de cuentas puede enseñar. */
class YtMusicAuthException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Las peticiones que identifican una sesión de YouTube Music.
 *
 * Se hace con un cliente propio y no con el [InnerTube] compartido a
 * propósito: una sesión candidata se prueba **antes** de guardarla, y para eso
 * hay que hablar con Google con una cookie que todavía no es la de la app. El
 * cliente compartido no se toca hasta que la prueba sale bien.
 *
 * Las peticiones van firmadas con `SAPISIDHASH` y llevan `X-Goog-AuthUser` y
 * `X-Goog-PageId` cuando toca. Sin esa firma, YouTube responde como si la
 * petición fuera anónima.
 */
class YtMusicAuthClient {

    private val http by lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    followRedirects(false)
                    followSslRedirects(false)
                }
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 25_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 25_000
            }
            followRedirects = false
        }
    }

    /** La shell de la página, leída como texto. */
    suspend fun shell(cookie: String): AuthShell? {
        if (cookie.isBlank()) return null
        val response = try {
            http.get("$MUSIC_ORIGIN/") {
                commonHeaders(this, cookie, authUser = "0", pageId = null, visitorData = null)
            }
        } catch (error: Exception) {
            throw YtMusicAuthException("No se pudo leer la página de YouTube Music", error)
        }
        if (response.status.value !in 200..299) return null
        val text = runCatching { response.bodyAsText() }.getOrNull() ?: return null
        val loggedIn = LOGGED_IN.find(text) != null
        return AuthShell(
            loggedIn = loggedIn,
            pageId = stringField(text, "DELEGATED_SESSION_ID"),
            dataSyncId = normalizeDataSyncId(stringField(text, "DATASYNC_ID")),
            authUser = stringField(text, "SESSION_INDEX"),
            visitorData = stringField(text, "VISITOR_DATA"),
            clientVersion = stringField(text, "INNERTUBE_CLIENT_VERSION"),
        )
    }

    /**
     * El menú de la cuenta: nombre, correo/foto y prueba de que la sesión vale.
     *
     * Devuelve `null` cuando la respuesta no trae la cabecera de la cuenta, que
     * es exactamente lo que hace una cookie caducada o un canal que no existe.
     */
    suspend fun accountMenu(
        cookie: String,
        authUser: String?,
        pageId: String?,
        dataSyncId: String?,
        visitorData: String?,
        clientVersion: String?,
    ): AuthAccount? {
        if (cookie.isBlank() || !hasApiSid(cookie)) {
            throw YtMusicAuthException("La sesión no trae una cookie con la que firmar")
        }
        val root = postMusic(
            endpoint = "account/account_menu",
            cookie = cookie,
            authUser = authUser,
            pageId = pageId,
            dataSyncId = dataSyncId,
            visitorData = visitorData,
            clientVersion = clientVersion,
        )
        val header = collectObjects(root, "activeAccountHeaderRenderer").firstOrNull()
            ?: return null
        val name = textOf(header.opt("accountName"))
        if (name.isBlank()) return null
        val email = textOf(header.opt("email"))
            .ifBlank { textOf(header.opt("channelHandle")) }
        return AuthAccount(
            name = name,
            email = email,
            avatar = bestThumbnail(header.opt("accountPhoto")),
        )
    }

    /** Los canales que YouTube enumera para esta sesión. */
    suspend fun accountsList(
        cookie: String,
        authUser: String?,
        pageId: String?,
        dataSyncId: String?,
        visitorData: String?,
        clientVersion: String?,
    ): List<AuthChannel> {
        if (cookie.isBlank()) return emptyList()
        val root = postMusic(
            endpoint = "account/accounts_list",
            cookie = cookie,
            authUser = authUser,
            pageId = pageId,
            dataSyncId = dataSyncId,
            visitorData = visitorData,
            clientVersion = clientVersion,
        )
        return parseChannels(root)
    }

    /**
     * La lista del selector de youtube.com, como segunda vía.
     *
     * `accounts_list` no siempre contesta con todos los canales; el endpoint
     * del avatar de youtube.com sí suele hacerlo. La respuesta viene detrás
     * del prefijo XSSI `)]}'`, que hay que quitar antes de leer el JSON.
     */
    suspend fun accountSwitcher(
        cookie: String,
        authUser: String?,
        pageId: String?,
        dataSyncId: String?,
        visitorData: String?,
        clientVersion: String?,
    ): List<AuthChannel> {
        if (cookie.isBlank()) return emptyList()
        val response = try {
            http.get("$YOUTUBE_ORIGIN/getAccountSwitcherEndpoint") {
                commonHeaders(
                    builder = this,
                    cookie = cookie,
                    authUser = authUser,
                    pageId = pageId,
                    visitorData = visitorData,
                    origin = YOUTUBE_ORIGIN,
                    clientVersion = clientVersion,
                )
            }
        } catch (error: Exception) {
            throw YtMusicAuthException("No se pudo leer el selector de canales", error)
        }
        if (response.status.value !in 200..299) {
            throw YtMusicAuthException(
                "El selector de canales respondió ${response.status.value}",
            )
        }
        val raw = runCatching { response.bodyAsText() }.getOrNull().orEmpty()
        val body = raw.substringAfter(")]}'", raw).trim()
        val root = runCatching { JSONObject(body) }.getOrElse {
            val array = runCatching { JSONArray(body) }.getOrNull()
                ?: throw YtMusicAuthException("El selector de canales no devolvió JSON")
            return parseChannels(array)
        }
        return parseChannels(root)
    }

    fun close() {
        runCatching { http.close() }
    }

    // -------------------------------------------------------------- peticiones

    private suspend fun postMusic(
        endpoint: String,
        cookie: String,
        authUser: String?,
        pageId: String?,
        dataSyncId: String?,
        visitorData: String?,
        clientVersion: String?,
    ): JSONObject {
        val version = clientVersion?.takeIf { it.isNotBlank() }
            ?: YouTubeClient.WEB_REMIX.clientVersion
        val response = try {
            http.post("$MUSIC_ORIGIN/youtubei/v1/$endpoint?prettyPrint=false") {
                commonHeaders(
                    builder = this,
                    cookie = cookie,
                    authUser = authUser,
                    pageId = pageId,
                    visitorData = visitorData,
                    clientVersion = version,
                )
                contentType(ContentType.Application.Json)
                setBody(requestBody(pageId, dataSyncId, visitorData, version).toString())
            }
        } catch (error: Exception) {
            throw YtMusicAuthException("YouTube Music no respondió ($endpoint)", error)
        }
        val raw = runCatching { response.bodyAsText() }.getOrNull().orEmpty()
        if (response.status.value !in 200..299) {
            throw YtMusicAuthException(
                "YouTube Music respondió ${response.status.value} al comprobar la cuenta",
            )
        }
        val root = runCatching { JSONObject(raw) }.getOrElse {
            throw YtMusicAuthException("YouTube Music no devolvió JSON válido", it)
        }
        if (root.has("error")) {
            throw YtMusicAuthException("YouTube Music rechazó la sesión")
        }
        return root
    }

    private fun requestBody(
        pageId: String?,
        dataSyncId: String?,
        visitorData: String?,
        clientVersion: String,
    ): JSONObject {
        val language = Locale.getDefault().language.takeIf { it.isNotBlank() } ?: "en"
        val country = Locale.getDefault().country.takeIf { it.isNotBlank() } ?: "US"
        return JSONObject().apply {
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", clientVersion)
                    put("hl", language)
                    put("gl", country)
                    visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
                })
                put("user", JSONObject().apply {
                    put("lockedSafetyMode", false)
                    // Un `onBehalfOfUser` inventado hace que Google conteste
                    // 401; solo se manda el que la página dijo que era.
                    (pageId ?: normalizeDataSyncId(dataSyncId))?.let {
                        put("onBehalfOfUser", it)
                    }
                })
                put("request", JSONObject().apply { put("useSsl", true) })
            })
        }
    }

    private fun commonHeaders(
        builder: io.ktor.client.request.HttpRequestBuilder,
        cookie: String,
        authUser: String?,
        pageId: String?,
        visitorData: String?,
        origin: String = MUSIC_ORIGIN,
        clientVersion: String? = null,
    ) {
        val version = clientVersion?.takeIf { it.isNotBlank() }
            ?: YouTubeClient.WEB_REMIX.clientVersion
        builder.header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
        builder.header("User-Agent", USER_AGENT)
        builder.header("X-Origin", origin)
        builder.header("Origin", origin)
        builder.header("Referer", "$origin/")
        builder.header("X-YouTube-Client-Name", YouTubeClient.WEB_REMIX.clientId)
        builder.header("X-YouTube-Client-Version", version)
        builder.header("Cookie", cookie)
        builder.header("X-Goog-AuthUser", authUser?.takeIf { it.isNotBlank() } ?: "0")
        pageId?.takeIf { it.isNotBlank() }?.let { builder.header("X-Goog-PageId", it) }
        visitorData?.takeIf { it.isNotBlank() }?.let {
            builder.header("X-Goog-Visitor-Id", it)
        }
        sapisidOf(cookie)?.let { sapisid ->
            builder.header("Authorization", sapisidHash(sapisid, origin))
        }
    }

    // ----------------------------------------------------------------- parseo

    private fun parseChannels(root: Any?): List<AuthChannel> =
        collectObjects(root, "accountItem").mapNotNull { item ->
            val name = textOf(item.opt("accountName"))
            if (name.isBlank()) return@mapNotNull null
            val pageId = findString(item, "pageId")
            val dataSyncId = normalizeDataSyncId(findString(item, "datasyncIdToken"))
            if (pageId == null && dataSyncId == null) return@mapNotNull null
            AuthChannel(
                name = name,
                handle = textOf(item.opt("channelHandle"))
                    .ifBlank { textOf(item.opt("accountByline")) },
                avatar = bestThumbnail(item.opt("accountPhoto")),
                pageId = pageId,
                dataSyncId = dataSyncId,
                isSelected = item.optBoolean("isSelected", false) ||
                    item.optString("isSelected").equals("true", ignoreCase = true),
            )
        }.distinctBy { it.pageId ?: it.dataSyncId ?: it.name }

    /** Busca todos los objetos que aparecen bajo [key], a cualquier profundidad. */
    private fun collectObjects(root: Any?, key: String): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        fun visit(value: Any?) {
            when (value) {
                is JSONObject -> {
                    value.optJSONObject(key)?.let { out += it }
                    val keys = value.keys()
                    while (keys.hasNext()) visit(value.opt(keys.next()))
                }
                is JSONArray -> for (index in 0 until value.length()) visit(value.opt(index))
            }
        }
        visit(root)
        return out
    }

    /** El primer valor de texto que haya bajo [key], a cualquier profundidad. */
    private fun findString(root: Any?, key: String): String? {
        when (root) {
            is JSONObject -> {
                val direct = root.opt(key)
                when (direct) {
                    is String -> if (direct.isNotBlank()) return direct
                    is JSONObject, is JSONArray -> firstString(direct)?.let { return it }
                }
                val keys = root.keys()
                while (keys.hasNext()) {
                    findString(root.opt(keys.next()), key)?.let { return it }
                }
            }
            is JSONArray -> for (index in 0 until root.length()) {
                findString(root.opt(index), key)?.let { return it }
            }
        }
        return null
    }

    private fun firstString(root: Any?): String? {
        return when (root) {
            is String -> root.takeIf { it.isNotBlank() }
            is JSONObject -> {
                val ownText = textOf(root).takeIf { it.isNotBlank() }
                if (ownText != null) {
                    ownText
                } else {
                    val keys = root.keys()
                    var found: String? = null
                    while (keys.hasNext() && found == null) {
                        found = firstString(root.opt(keys.next()))
                    }
                    found
                }
            }
            is JSONArray -> {
                var found: String? = null
                var index = 0
                while (index < root.length() && found == null) {
                    found = firstString(root.opt(index))
                    index++
                }
                found
            }
            else -> null
        }
    }

    /** Texto de un `runs`, `simpleText`, `text` o una cadena suelta. */
    private fun textOf(value: Any?): String = when (value) {
        is String -> value
        is JSONObject -> value.optString("simpleText")
            .ifBlank { value.optString("text") }
            .ifBlank { textOf(value.opt("runs")) }
        is JSONArray -> buildString {
            for (index in 0 until value.length()) append(textOf(value.opt(index)))
        }
        else -> ""
    }

    private fun bestThumbnail(value: Any?): String? {
        val obj = value as? JSONObject ?: return null
        obj.optString("url").takeIf { it.isNotBlank() }?.let { return it }
        val thumbnails = obj.optJSONArray("thumbnails") ?: return null
        var best: String? = null
        var bestArea = -1
        for (index in 0 until thumbnails.length()) {
            val item = thumbnails.optJSONObject(index) ?: continue
            val url = item.optString("url").takeIf { it.isNotBlank() } ?: continue
            val area = item.optInt("width", 0) * item.optInt("height", 0)
            if (area >= bestArea) {
                best = url
                bestArea = area
            }
        }
        return best
    }

    // ------------------------------------------------------------------ firma

    private fun sapisidHash(sapisid: String, origin: String): String {
        val timestamp = System.currentTimeMillis() / 1000L
        val payload = "$timestamp $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.ROOT, it) }
        return "SAPISIDHASH ${timestamp}_$digest"
    }

    private companion object {
        const val MUSIC_ORIGIN = "https://music.youtube.com"
        const val YOUTUBE_ORIGIN = "https://www.youtube.com"

        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; SM-A125F) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        val LOGGED_IN = Regex("\"LOGGED_IN\"\\s*:\\s*(?:true|\"true\")")

        fun stringField(text: String, key: String): String? {
            val quoted = Regex("\"$key\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
                .find(text)?.groupValues?.getOrNull(1)
            if (quoted != null) return unescape(quoted).takeIf { it.isNotBlank() }
            val plain = Regex("\"$key\"\\s*:\\s*([^,}\\]\\s]+)")
                .find(text)?.groupValues?.getOrNull(1) ?: return null
            return plain.trim().trim('"').takeIf { it.isNotBlank() && it != "null" }
        }

        fun unescape(value: String): String = value
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
    }
}
