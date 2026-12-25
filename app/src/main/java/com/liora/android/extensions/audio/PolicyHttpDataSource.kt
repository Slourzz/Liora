package com.liora.android.extensions.audio

import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import com.liora.android.extensions.net.NetworkPolicy
import com.liora.android.extensions.net.hostOf
import com.liora.android.extensions.session.SessionStore
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Las cabeceras que una fuente de audio necesita.
 *
 * Viven aquí, y no en el `MediaItem`, porque son un dato del origen de datos:
 * un mismo `MediaItem` puede reproducirse con cabeceras o sin ellas, y dos
 * fuentes distintas no pueden mezclarse. La tabla se vacía cuando cambia la
 * pista, así que una cabecera de una fuente nunca llega a otra.
 */
object ProviderSourceRegistry {

    private val headers = mutableMapOf<String, Map<String, String>>()

    /** Anota las cabeceras de una URL concreta. */
    @Synchronized
    fun register(url: String, values: Map<String, String>) {
        if (values.isEmpty()) return
        headers[url] = values
    }

    /** Las cabeceras de una URL, si las tiene. */
    @Synchronized
    fun headersFor(url: String): Map<String, String>? = headers[url]

    /** Olvida todas las cabeceras. */
    @Synchronized
    fun clear() = headers.clear()

    /** Olvida las cabeceras de una URL. */
    @Synchronized
    fun forget(url: String) {
        headers.remove(url)
    }
}

/**
 * Un origen de datos HTTP que sigue la política de red de Liora.
 *
 * Media3, por su cuenta, sigue las redirecciones a su manera y se lleva las
 * cabeceras a donde apunte la redireccion. Aquí no: cada salto se comprueba
 * contra la política, una cabecera sensible no viaja a otro dominio, y no se
 * puede bajar de https a http.
 */
class PolicyHttpDataSource(
    private val policy: NetworkPolicy,
    /**
     * Las sesiones de cuenta disponibles.
     *
     * Some servers (the video one of YouTube, for example) do not give the
     * audio to a request that is not signed in: the session has to travel
     * with the request, and the app is the one that holds it.
     */
    private val sessions: SessionStore? = null,
) : DataSource {

    private var call: Call? = null
    private var response: Response? = null
    private var stream: InputStream? = null
    private var currentUrl: String = ""
    private var originUri: String = ""
    private var redirects = 0

    private val responseHeaders: MutableMap<String, List<String>> = mutableMapOf()

    // Estado para descargar por tramos acotados. Algunos clientes de YouTube
    // (TVHTML5, por ejemplo) rechazan con 403 un `Range: bytes=N-` abierto y
    // solo sirven rangos con final explícito; ahí se pide un tramo, y cuando
    // se agota se abre el siguiente de forma transparente para Media3.
    private var chunkedRanges = false
    private var absolutePosition = 0L
    private var totalEndExclusive = -1L
    private var specEndExclusive = -1L
    private var chunkEndExclusive = -1L
    private var lastChunkWasFinal = false
    private var currentChunkRemaining = -1L
    private var currentDataSpec: DataSpec? = null

    override fun addTransferListener(transferListener: TransferListener) = Unit

    override fun open(dataSpec: DataSpec): Long {
        currentDataSpec = dataSpec
        currentUrl = dataSpec.uri.toString()
        originUri = currentUrl
        redirects = 0
        val start = dataSpec.position.coerceAtLeast(0L)
        val requestedLength =
            if (dataSpec.length == C.LENGTH_UNSET.toLong()) -1L else dataSpec.length
        val providerHeaders = ProviderSourceRegistry.headersFor(dataSpec.uri.toString()).orEmpty()
        val providerRequestsRange = providerHeaders.keys.any { it.equals("Range", ignoreCase = true) }
        val isGoogleVideo = hostOf(currentUrl).endsWith(".googlevideo.com")
        chunkedRanges = providerRequestsRange || isGoogleVideo
        absolutePosition = start
        totalEndExclusive = if (requestedLength >= 0L) start + requestedLength else -1L
        specEndExclusive = if (requestedLength >= 0L) start + requestedLength else -1L
        chunkEndExclusive = -1L
        lastChunkWasFinal = false

        val open = openChunk(start, requestedLength)
        absolutePosition = start
        responseHeaders.clear()
        responseHeaders.putAll(open.headers.toMultimap())
        val end = if (specEndExclusive >= 0L) specEndExclusive else totalEndExclusive
        return when {
            end >= 0L -> (end - start).coerceAtLeast(0L)
            !chunkedRanges && currentChunkRemaining >= 0L -> currentChunkRemaining
            else -> C.LENGTH_UNSET.toLong()
        }
    }

    /**
     * Abre una petición HTTP para el tramo que empieza en [start].
     *
     * Fija [chunkEndExclusive] y, si la respuesta lo declara, el tamaño total
     * del recurso en [totalEndExclusive].
     */
    private fun openChunk(start: Long, remainingLength: Long): Response {
        val dataUri = originUri
        var stripCookiesOnRetry = false
        while (true) {
            policy.rejectionReason(currentUrl)?.let { throw IOException(it) }
            val isSameHost = hostOf(currentUrl) == hostOf(dataUri)
            val isGoogleVideoHost = hostOf(currentUrl).endsWith(".googlevideo.com")
            val providerHeaders = ProviderSourceRegistry.headersFor(dataUri).orEmpty()
            val headers = if (isSameHost) {
                providerHeaders
            } else {
                // A otro dominio no viajan las cabeceras sensibles.
                providerHeaders.filterKeys { it.lowercase() !in policy.sensitiveHeaders }
            }
            val withSession = sessionHeaders(currentUrl, headers)
            val sent = LinkedHashMap<String, String>()
            for ((key, value) in withSession) {
                if (key.equals("Range", ignoreCase = true)) continue
                if (isGoogleVideoHost && (
                            key.equals("Cookie", ignoreCase = true) ||
                                    key.equals("Authorization", ignoreCase = true) ||
                                    key.equals("Origin", ignoreCase = true) ||
                                    key.equals("Referer", ignoreCase = true)
                            )
                ) {
                    continue
                }
                if (stripCookiesOnRetry && (
                            key.equals("Cookie", ignoreCase = true) ||
                                    key.equals("Authorization", ignoreCase = true) ||
                                    key.equals("Origin", ignoreCase = true) ||
                                    key.equals("Referer", ignoreCase = true)
                            )
                ) {
                    continue
                }
                sent[key] = value
            }

            // Final del tramo que se va a pedir. Los clientes que exigen rangos
            // acotados usan tramos de 512 KiB (el mismo tamaño con el que se
            // verifica el CDN); pedir un tramo mayor puede devolver 403.
            val chunkSize = if (start == 0L) FIRST_CHUNK_BYTES else CHUNK_BYTES
            val wantedEnd = when {
                chunkedRanges -> {
                    val byChunk = start + chunkSize - 1L
                    if (remainingLength >= 0L) {
                        minOf(byChunk, start + remainingLength - 1L)
                    } else {
                        byChunk
                    }
                }
                remainingLength >= 0L -> start + remainingLength - 1L
                else -> start + chunkSize - 1L
            }
            val rawRange = if (chunkedRanges) {
                // Siempre con final explícito: es lo que acepta googlevideo.
                "bytes=$start-${wantedEnd.coerceAtLeast(start)}"
            } else {
                rangeFor(start, remainingLength)
            }
            val effectiveRange = rawRange ?: if (isGoogleVideoHost) {
                "bytes=$start-${start + chunkSize - 1L}"
            } else {
                null
            }
            effectiveRange?.let { sent["Range"] = it }

            val requestBuilder = Request.Builder()
                .url(currentUrl)
                .header("Accept-Encoding", "identity")
            for ((key, value) in sent) requestBuilder.header(key, value)
            val request = requestBuilder.build()

            val startedAt = System.currentTimeMillis()
            val newCall = httpClient.newCall(request)
            val newResponse = try {
                newCall.execute()
            } catch (error: IOException) {
                com.liora.android.extensions.ExtLog.w(
                    "Fuente ${hostOf(currentUrl)} falló tras " +
                            "${System.currentTimeMillis() - startedAt} ms: ${error.message}",
                )
                newCall.cancel()
                throw error
            }
            val status = newResponse.code
            com.liora.android.extensions.ExtLog.i(
                "Fuente ${hostOf(currentUrl)} respondió $status en " +
                        "${System.currentTimeMillis() - startedAt} ms " +
                        "(${sent["Range"] ?: "sin rango"})",
            )
            val location = newResponse.header("Location")
            if (status in 300..399 && !location.isNullOrBlank()) {
                redirects++
                if (redirects > policy.maxRedirects) {
                    newResponse.close()
                    throw IOException("Demasiadas redirecciones desde $dataUri")
                }
                val next = URI(currentUrl).resolve(location).toString()
                newResponse.close()
                currentUrl = next
                continue
            }

            if (status == 403 && !stripCookiesOnRetry && sent.containsKey("Cookie")) {
                newResponse.close()
                stripCookiesOnRetry = true
                continue
            }

            if (status !in 200..299) {
                com.liora.android.extensions.ExtLog.w(
                    "La fuente respondió $status (${hostOf(currentUrl)}), " +
                            "rango: ${sent["Range"] ?: "sin rango"}, " +
                            "con sesión: ${sent.containsKey("Cookie")}, " +
                            "enRegistro: ${providerHeaders.size}, " +
                            "mismoHost: $isSameHost, " +
                            "cabeceras: ${sent.keys.joinToString()}",
                )
                newResponse.close()
                val failedSpec = (currentDataSpec ?: DataSpec.Builder().setUri(currentUrl).build())
                    .buildUpon()
                    .setUri(currentUrl)
                    .setPosition(start)
                    .setLength(if (remainingLength >= 0L) remainingLength else C.LENGTH_UNSET.toLong())
                    .build()
                throw HttpDataSource.InvalidResponseCodeException(
                    status,
                    newResponse.message.takeIf { it.isNotBlank() },
                    null,
                    newResponse.headers.toMultimap(),
                    failedSpec,
                    ByteArray(0),
                )
            }

            val body = newResponse.body
                ?: throw IOException("La fuente de audio respondió sin cuerpo")
            val input = body.byteStream()
            var length = body.contentLength()
            val contentRange = parseContentRange(newResponse.header("Content-Range"))
            if (contentRange?.total != null) {
                totalEndExclusive = contentRange.total
            }
            if (status == 206) {
                if (length < 0L && remainingLength >= 0L) length = remainingLength
                chunkEndExclusive = contentRange?.endInclusive?.plus(1L)
                    ?: if (length >= 0L) start + length else -1L
                lastChunkWasFinal = contentRange?.total != null &&
                        chunkEndExclusive >= (contentRange.total)
            } else if (start > 0L) {
                // El servidor ignoró el Range y mandó el fichero entero:
                // se saltan los bytes ya reproducidos.
                skipFully(input, start)
                if (length >= 0L) length = (length - start).coerceAtLeast(0L)
                chunkEndExclusive = if (length >= 0L) start + length else -1L
                lastChunkWasFinal = true
            } else {
                chunkEndExclusive = if (length >= 0L) start + length else -1L
                lastChunkWasFinal = true
            }

            call = newCall
            response = newResponse
            stream = input
            currentChunkRemaining = if (length >= 0L) length else -1L
            return newResponse
        }
    }

    /**
     * La cabecera `Range` que corresponde a lo que pide Media3 cuando la
     * fuente no exige rangos acotados.
     */
    private fun rangeFor(start: Long, remainingLength: Long): String? {
        if (start <= 0L && remainingLength < 0L) return null
        val end = if (remainingLength >= 0L) start + remainingLength - 1L else null
        return if (end != null && end >= start) {
            "bytes=$start-$end"
        } else {
            "bytes=$start-"
        }
    }

    /** Lee `Content-Range: bytes inicio-fin/total` (total puede ser `*`). */
    private fun parseContentRange(value: String?): ContentRange? {
        if (value.isNullOrBlank()) return null
        val match = CONTENT_RANGE.matchEntire(value.trim()) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull()
        return ContentRange(start, end, total)
    }

    private data class ContentRange(val start: Long, val endInclusive: Long, val total: Long?)

    /** Descarta exactamente [count] bytes del flujo. */
    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        val scratch = ByteArray(8 * 1024)
        while (remaining > 0L) {
            val read = input.read(scratch, 0, minOf(scratch.size.toLong(), remaining).toInt())
            if (read < 0) throw IOException("La fuente terminó antes de la posición pedida")
            remaining -= read
        }
    }

    private fun closeChunk() {
        runCatching { stream?.close() }
        runCatching { response?.close() }
        runCatching { call?.cancel() }
        stream = null
        response = null
        call = null
    }

    private fun hasMoreData(): Boolean {
        if (!chunkedRanges) return false
        val limit = if (specEndExclusive >= 0L) specEndExclusive else totalEndExclusive
        if (limit >= 0L) return absolutePosition < limit
        if (lastChunkWasFinal) return false
        return chunkEndExclusive < 0L || absolutePosition < chunkEndExclusive
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        while (true) {
            val input = stream ?: throw IOException("El origen de datos no está abierto")
            val read = input.read(buffer, offset, length)
            if (read > 0) {
                absolutePosition += read
                return read
            }
            if (read == 0) return 0
            // Fin del tramo: si queda recurso, se solicita el siguiente sin que
            // Media3 tenga que saber que la descarga va por partes.
            if (hasMoreData()) {
                val nextStart = absolutePosition
                closeChunk()
                val limit = if (specEndExclusive >= 0L) specEndExclusive else totalEndExclusive
                val remaining = if (limit >= 0L) limit - nextStart else -1L
                openChunk(nextStart, remaining)
                continue
            }
            return C.RESULT_END_OF_INPUT
        }
    }

    override fun getUri(): android.net.Uri? = android.net.Uri.parse(currentUrl)

    /**
     * Las cabeceras con la sesión de cuenta, si la hay para ese dominio.
     *
     * La cookie solo se manda a los dominios del servicio con el que se
     * inició sesión: mandarla a otro sitio sería regalarla.
     */
    private fun sessionHeaders(url: String, headers: Map<String, String>): Map<String, String> {
        val store = sessions ?: return headers
        val host = hostOf(url)
        val service = when {
            host == "music.youtube.com" || host == "youtube.com" ||
                    host == "www.youtube.com" || host == "youtubei.googleapis.com" ||
                    host.endsWith(".googlevideo.com") -> SessionStore.YOUTUBE
            else -> null
        } ?: return headers
        if (service == SessionStore.YOUTUBE) {
            if (host.endsWith(".googlevideo.com")) {
                return headers.filterKeys {
                    !it.equals("Cookie", ignoreCase = true) &&
                            !it.equals("Authorization", ignoreCase = true)
                }
            }
            val sessionHeaders = store.youtubeHeaders("https://music.youtube.com")
            if (sessionHeaders.isEmpty()) return headers
            val result = headers.toMutableMap()
            result.putAll(sessionHeaders)
            return result
        }
        val cookie = store.cookieHeader(service) ?: return headers
        val result = headers.toMutableMap()
        result["Cookie"] = cookie
        store.authorizationHeader(service, "https://music.youtube.com")?.let {
            result["Authorization"] = it
        }
        return result
    }

    override fun getResponseHeaders(): Map<String, List<String>> = responseHeaders

    override fun close() {
        runCatching { stream?.close() }
        runCatching { response?.close() }
        runCatching { call?.cancel() }
        stream = null
        response = null
        call = null
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 5_000L
        private const val READ_TIMEOUT_MS = 12_000L
        /** Primer bloque más chico para arrancar rápido; los siguientes de 512 KiB. */
        private const val CHUNK_BYTES = 512L * 1024L
        private const val FIRST_CHUNK_BYTES = CHUNK_BYTES
        private val CONTENT_RANGE = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""")

        private val ipv4FirstDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                val addresses = Dns.SYSTEM.lookup(hostname)
                return addresses.sortedBy { if (it is Inet4Address) 0 else 1 }
            }
        }

        private val httpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(true)
                .fastFallback(true) // Happy Eyeballs nativo en OkHttp 5+
                .dns(ipv4FirstDns)
                .build()
        }
    }
}

/**
 * La fábrica de orígenes de datos del reproductor.
 *
 * Para lo local (ficheros, `content://`) sigue usando el comportamiento
 * normal de Media3; para lo HTTP usa la fuente con política, con las
 * cabeceras que el proveedor autorizó para esa URL.
 */
class ProviderDataSourceFactory(
    context: android.content.Context,
    private val policy: NetworkPolicy = NetworkPolicy(),
    private val sessions: SessionStore? = null,
) : DataSource.Factory {

    private val defaultFactory = DefaultDataSource.Factory(context)

    override fun createDataSource(): DataSource = ProviderDataSource(policy, defaultFactory, sessions)
}

/** Elige entre la fuente normal y la que lleva la política. */
class ProviderDataSource(
    private val policy: NetworkPolicy,
    private val defaultFactory: DataSource.Factory,
    private val sessions: SessionStore? = null,
) : DataSource {

    private var delegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) = Unit

    override fun open(dataSpec: DataSpec): Long {
        val scheme = dataSpec.uri.scheme?.lowercase()
        val chosen: DataSource = if (scheme == "http" || scheme == "https") {
            PolicyHttpDataSource(policy, sessions)
        } else {
            defaultFactory.createDataSource()
        }
        delegate = chosen
        return chosen.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        delegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): android.net.Uri? = delegate?.getUri()

    override fun getResponseHeaders(): Map<String, List<String>> =
        delegate?.getResponseHeaders() ?: emptyMap()

    override fun close() {
        delegate?.close()
        delegate = null
    }
}