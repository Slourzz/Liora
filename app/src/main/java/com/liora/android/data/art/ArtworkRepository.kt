package com.liora.android.data.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import com.liora.android.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Portadas de Liora, en tres pasos:
 *
 * 1. La que viene dentro del archivo, en sus etiquetas (ID3, FLAC o MP4).
 * 2. La que el teléfono tiene indexada para ese álbum (MediaStore).
 * 3. Si no hay ninguna, la que publica la tienda de iTunes, en tamaño grande
 *    (600x600). La dirección y la imagen se guardan 30 días en el teléfono
 *    para no volver a pedirlas.
 *
 * De la portada también se saca su color dominante, que es con el que el
 * estilo Dinámico tiñe la app.
 */
object ArtworkRepository {

    /** Tamaño con el que se analiza el color de una portada. */
    private const val SEED_PX = 96

    /** Tamaño habitual que se entrega al reproductor. */
    private const val DISPLAY_PX = 512

    /** Techo para tarjetas grandes; las miniaturas normales quedan mucho abajo. */
    private const val MAX_CARD_PX = 768

    /** Maestro remoto moderado: alcanza para el player y se reduce para las tarjetas. */
    private const val REMOTE_HD_PX = 512

    /** Tamaño de la portada que viaja en la notificación multimedia. */
    private const val NOTIFICATION_PX = 512

    /** Calidad del JPEG que se entrega a Media3; prima el tamaño del Binder. */
    private const val NOTIFICATION_QUALITY = 86

    /** Por debajo de este ancho, una portada guardada se vuelve a pedir. */
    private const val MIN_REMOTE_WIDTH = 320

    /** Cuánto tiene que votar el segundo tono, y cuánto distar del primero. */
    private const val SECOND_WEIGHT = 0.20f
    private const val SECOND_HUE_GAP = 30f

    /** Calidad que se le pide a iTunes para la portada. */
    private const val HD_QUALITY = "600x600bb"

    private const val TIMEOUT_MS = 5000
    private const val CACHE_MS = 30L * 24 * 60 * 60 * 1000

    private const val PREFS = "liora_artwork"
    private const val KEY_URL_PREFIX = "url_"

    /** Marcador para "esta portada ya se buscó y no tiene color útil". */
    private val NoSeed = Color.Transparent

    /** Colores ya sacados, por artista y álbum. */
    private val seeds = LruCache<String, Color>(24)

    /**
     * Portadas listas para pintar, por canción y tamaño.
     * La caché se mide en bytes (no en número de entradas): así una portada
     * de 512 px no pesa lo mismo que una miniatura de 96 px.
     */
    private val displayCacheLimitBytes = (
        Runtime.getRuntime().maxMemory() / 12L
    ).coerceIn(12L * 1024 * 1024, 40L * 1024 * 1024).toInt()

    private val displays = object : LruCache<String, Bitmap>(displayCacheLimitBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            value.allocationByteCount.coerceAtLeast(1)
    }

    /**
     * Portadas ya comprimidas para la notificación, por canción y tamaño.
     *
     * Media3 copia estos bytes en la sesión cada vez que cambia la pista. Se
     * guardan aquí para no volver a leer y comprimir la misma imagen, que es
     * justo lo que ocurre al abrir la app con una sesión que sigue sonando.
     */
    private val notifications = LruCache<String, ByteArray>(16)

    /** Evita que varias filas pidan/decodifiquen simultáneamente la misma portada. */
    private val artworkLocks = ConcurrentHashMap<String, Mutex>()
    private val displayLocks = ConcurrentHashMap<String, Mutex>()
    /** Evita ráfagas de decodificación cuando una lista compone muchas filas. */
    private val displayLoadSemaphore = Semaphore(permits = 3)

    /**
     * Calcula la resolución adecuada para una tarjeta ya medida.
     * Usa el lado mayor, añade un 15 % para mantener nitidez al escalar y
     * redondea en bloques de 32 px para reutilizar variantes entre tarjetas.
     */
    fun displaySizeForCard(widthPx: Int, heightPx: Int): Int {
        val longestSide = max(widthPx, heightPx)
        if (longestSide <= 0) return 0
        val withSharpnessMargin = (longestSide * 1.15f).roundToInt()
        val bucketed = ((withSharpnessMargin + 31) / 32) * 32
        return bucketed.coerceIn(96, MAX_CARD_PX)
    }

    /**
     * Portada de [song] lista para mostrar, o null si no se encontró.
     * Cada resolución tiene su propia variante en disco: una miniatura de
     * color/una tarjeta pequeña nunca reemplaza la imagen del reproductor.
     */
    suspend fun artwork(context: Context, song: Song, sizePx: Int = DISPLAY_PX): Bitmap? =
        withContext(Dispatchers.IO) {
            val key = artworkDiskKey(song)
            val variantKey = "$key@$sizePx"
            val lock = artworkLocks.computeIfAbsent(key) { Mutex() }
            lock.withLock {
                ArtworkDiskCache.readBitmap(context, "songs", variantKey, sizePx)?.let {
                    return@withLock it
                }
                // Migra sin red las portadas guardadas por la versión anterior,
                // que usaba una única variante maestra de 512 px por canción.
                ArtworkDiskCache.readBitmap(context, "songs", key, sizePx)?.let { legacy ->
                    ArtworkDiskCache.writeBitmap(context, "songs", variantKey, legacy)
                    return@withLock legacy
                }

                // Decodifica únicamente lo que va a pintar esta tarjeta. El
                // archivo remoto maestro mantiene una fuente más grande en disco.
                val bitmap = embeddedArtwork(context, song, sizePx)
                    ?: indexedArtwork(context, song.albumArtUri, sizePx)
                    ?: remoteArtwork(context, song, sizePx)

                if (bitmap != null) {
                    ArtworkDiskCache.writeBitmap(context, "songs", variantKey, bitmap)
                }
                bitmap
            }
        }

    /**
     * Portada para la interfaz, guardada en memoria por canción y tamaño (las
     * filas piden copias pequeñas y el reproductor, una más grande).
     */
    /**
     * Consulta sincrónica de la portada ya residente en RAM.
     * Permite que una fila que vuelve a entrar en pantalla pinte la imagen
     * durante el primer frame, sin mostrar otra vez el placeholder.
     */
    fun peekDisplayArtwork(song: Song, sizePx: Int): Bitmap? {
        val key = "${artworkDiskKey(song)}@$sizePx"
        return displays.get(key)
    }

    suspend fun displayArtwork(context: Context, song: Song, sizePx: Int): Bitmap? {
        val key = "${artworkDiskKey(song)}@$sizePx"
        displays.get(key)?.let { return it }
        val lock = displayLocks.computeIfAbsent(key) { Mutex() }
        lock.lock()
        try {
            displays.get(key)?.let { return it }
            val bitmap = displayLoadSemaphore.withPermit {
                artwork(context, song, sizePx)
            } ?: return null
            displays.put(key, bitmap)
            return bitmap
        } finally {
            lock.unlock()
        }
    }

    /**
     * Portada de [song] comprimida para los metadatos de Media3.
     *
     * La notificación del sistema no puede leer una URL de proveedor por sí
     * sola en todos los Android: los bytes viajan dentro de [MediaMetadata] y
     * el sistema pinta la carátula también con la pantalla bloqueada.
     */
    suspend fun notificationArtwork(
        context: Context,
        song: Song,
        sizePx: Int = NOTIFICATION_PX,
    ): ByteArray? = withContext(Dispatchers.IO) {
        val key = "${song.id}@${artKey(song)}@$sizePx"
        notifications.get(key)?.let { return@withContext it }

        val bitmap = artwork(context, song, sizePx) ?: return@withContext null
        val bytes = try {
            ByteArrayOutputStream().use { output ->
                if (bitmap.compress(Bitmap.CompressFormat.JPEG, NOTIFICATION_QUALITY, output)) {
                    output.toByteArray()
                } else {
                    null
                }
            }
        } finally {
            bitmap.recycle()
        }
        if (bytes != null) notifications.put(key, bytes)
        bytes
    }

    /** Color dominante de la portada de [song], o null si no hay una útil. */
    suspend fun seedColor(context: Context, song: Song?): Color? = withContext(Dispatchers.IO) {
        if (song == null) return@withContext null

        val key = artKey(song)
        seeds.get(key)?.let { return@withContext it.takeIf { color -> color != NoSeed } }

        val bitmap = artwork(context, song, SEED_PX)
        if (bitmap == null) {
            seeds.put(key, NoSeed)
            return@withContext null
        }

        val color = try {
            dominantColor(bitmap)
        } finally {
            bitmap.recycle()
        }
        seeds.put(key, color ?: NoSeed)
        color
    }

    // ---------------------------------------------------------------- portadas

    /** Portada incrustada en el propio archivo de audio. */
    private fun embeddedArtwork(context: Context, song: Song, sizePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, song.contentUri)
            retriever.embeddedPicture?.let { decodeBytes(it, sizePx) }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Portada que el teléfono tiene indexada para el álbum de la canción. */
    private fun indexedArtwork(context: Context, uri: Uri?, sizePx: Int): Bitmap? {
        if (uri == null) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, sizePx)
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
        }.getOrNull()
    }

    /** Portada de la tienda de iTunes, con copia local de 30 días. */
    private fun remoteArtwork(context: Context, song: Song, sizePx: Int): Bitmap? {
        val key = artKey(song)
        val file = File(artworkFolder(context), fileName(key))
        val known = knownArtwork.get(key)

        if (file.exists() && isFresh(file)) {
            // Las portadas que guardó una versión anterior podían venir de una
            // miniatura de 60 px. Se detectan por su ancho y se vuelven a pedir
            // una sola vez por sesión, ya en alta resolución.
            val tooSmall = known != null && bitmapWidth(file) in 1 until MIN_REMOTE_WIDTH
            if (!tooSmall || !healedCovers.add(key)) {
                return decodeFile(file, sizePx)
            }
        }

        // Si el proveedor dio su portada, esa es la buena: es la de esa
        // version exacta. Buscar en iTunes por titulo y artista podria
        // devolver la portada de la cancion original para una cover. La URI
        // guardada en la canción cubre las sesiones recuperadas tras cerrar
        // la app, cuando ya no está la ficha del proveedor en memoria.
        val providerUrl = song.albumArtUri
            ?.takeIf { it.scheme.equals("http", ignoreCase = true) ||
                it.scheme.equals("https", ignoreCase = true) }
            ?.toString()
        val url = known ?: providerUrl ?: remoteUrl(context, key, song)
        if (!url.isNullOrEmpty()) {
            downloadArtwork(url)?.let { bytes ->
                runCatching {
                    artworkFolder(context).mkdirs()
                    file.writeBytes(bytes)
                }
            }
        }
        return if (file.exists()) decodeFile(file, sizePx) else null
    }

    /** Las portadas que ya se intentaron mejorar en esta sesión. */
    private val healedCovers = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** Baja la portada probando primero la versión de mayor calidad. */
    private fun downloadArtwork(url: String): ByteArray? {
        for (address in ArtworkUrl.candidates(url, REMOTE_HD_PX)) {
            downloadBytes(address)?.let { return it }
        }
        return null
    }

    /** Las portadas que dio un proveedor, por canción. */
    private val knownArtwork = LruCache<String, String>(32)

    /**
     * Anota la portada de una canción.
     *
     * La de un proveedor es la de esa version exacta: una cover ("karaoke",
     * "slowed", un remix) no puede llevar la portada de la cancion original.
     */
    fun rememberArtwork(song: Song, url: String?) {
        if (url.isNullOrBlank()) return
        // Se guarda ya en alta resolución: el reproductor pinta la portada a
        // pantalla completa y la miniatura de la búsqueda no alcanza.
        knownArtwork.put(artKey(song), ArtworkUrl.highResolution(url, REMOTE_HD_PX))
    }

    /** Dirección de la portada en iTunes, guardada para no repetir la búsqueda. */
    private fun remoteUrl(context: Context, key: String, song: Song): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY_URL_PREFIX + key, null)?.let { saved ->
            val separator = saved.indexOf('|')
            val stamp = saved.substring(0, separator).toLongOrNull() ?: 0L
            if (System.currentTimeMillis() - stamp < CACHE_MS) {
                return saved.substring(separator + 1).takeIf { it.isNotEmpty() }
            }
        }

        val outcome = searchITunes(song)
        // Si la consulta no llegó a responder (sin internet, por ejemplo) no se
        // guarda nada: así se vuelve a intentar más adelante.
        if (outcome.answered) {
            val saved = "${System.currentTimeMillis()}|${outcome.url.orEmpty()}"
            prefs.edit().putString(KEY_URL_PREFIX + key, saved).apply()
        }
        return outcome.url
    }

    /** Resultado de buscar en iTunes: si respondió y, si la hay, su portada. */
    private class SearchOutcome(val answered: Boolean, val url: String?)

    /**
     * Busca el álbum en iTunes y devuelve su portada en calidad grande. Se
     * queda con el resultado cuyo álbum coincide con el de la canción. Sin
     * artista no se busca: el nombre de la carpeta no identifica un disco.
     */
    private fun searchITunes(song: Song): SearchOutcome {
        if (song.artist.isBlank()) return SearchOutcome(answered = false, url = null)

        val terms = buildList {
            add(song.artist)
            val release = if (song.album.isNotBlank()) song.album else song.title
            release.takeIf { it.isNotBlank() }?.let(::add)
        }.joinToString(" ")

        val address = "https://itunes.apple.com/search?term=" +
            URLEncoder.encode(terms, "UTF-8") + "&entity=album&limit=5"
        val body = readText(address) ?: return SearchOutcome(answered = false, url = null)
        val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull()
            ?: return SearchOutcome(answered = false, url = null)

        var firstFound: String? = null
        for (index in 0 until results.length()) {
            val result = results.optJSONObject(index) ?: continue
            val cover = result.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: continue
            val hd = cover.replace("100x100bb", HD_QUALITY)
            if (firstFound == null) firstFound = hd

            val album = result.optString("collectionName")
            if (song.album.isNotBlank() && album.contains(song.album, ignoreCase = true)) {
                return SearchOutcome(answered = true, url = hd)
            }
        }
        return SearchOutcome(answered = true, url = firstFound)
    }

    // ------------------------------------------------------------------ color

    /**
     * El color con el que una portada ya descargada tiñe una ficha.
     *
     * Es el mismo criterio que usa el estilo Dinámico para el tema; se expone
     * para que la ficha de un álbum pueda pintar su fondo sin volver a bajar
     * la imagen.
     */
    fun colorFor(bitmap: Bitmap): Color? = dominantColor(bitmap)

    /**
     * Los dos colores con más presencia de la portada: cada píxel vota en su
     * franja de tono con un peso que premia la saturación y castiga los
     * brillos extremos, y se quedan las dos franjas más votadas que no se
     * pisen entre sí. Puede haber un solo color (portadas de una sola
     * familia).
     */
    private fun dominantColors(bitmap: Bitmap): Pair<Color, Color?>? {
        val stepX = max(1, bitmap.width / 64)
        val stepY = max(1, bitmap.height / 64)

        val weight = FloatArray(12)
        val sumRed = FloatArray(12)
        val sumGreen = FloatArray(12)
        val sumBlue = FloatArray(12)
        val hsl = FloatArray(3)

        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                x += stepX

                if (android.graphics.Color.alpha(pixel) < 128) continue

                val red = android.graphics.Color.red(pixel)
                val green = android.graphics.Color.green(pixel)
                val blue = android.graphics.Color.blue(pixel)
                ColorUtils.RGBToHSL(red, green, blue, hsl)

                val lightness = hsl[2]
                if (lightness < 0.12f || lightness > 0.88f) continue

                val score = (0.1f + hsl[1] * 0.9f) *
                    (1f - abs(lightness - 0.5f) * 1.5f).coerceAtLeast(0f)
                if (score <= 0f) continue

                val bucket = (hsl[0] / 30f).toInt() % 12
                weight[bucket] += score
                sumRed[bucket] += red * score
                sumGreen[bucket] += green * score
                sumBlue[bucket] += blue * score
            }
            y += stepY
        }

        val best = weight.indices.maxByOrNull { weight[it] } ?: return null
        val first = bucketColor(best, weight, sumRed, sumGreen, sumBlue) ?: return null

        // El segundo tono: la franja con más voto que no se parezca a la
        // primera ni sea un simple rastro.
        val second = weight.indices
            .filter { it != best }
            .filter { weight[it] >= weight[best] * SECOND_WEIGHT }
            .filter { hueGap(it, best) >= SECOND_HUE_GAP }
            .maxByOrNull { weight[it] }
        return first to second?.let { bucketColor(it, weight, sumRed, sumGreen, sumBlue) }
    }

    /** El color medio de una franja de tono. */
    private fun bucketColor(
        index: Int,
        weight: FloatArray,
        sumRed: FloatArray,
        sumGreen: FloatArray,
        sumBlue: FloatArray,
    ): Color? {
        val total = weight[index]
        if (total <= 0f) return null
        return Color(
            (sumRed[index] / total).roundToInt(),
            (sumGreen[index] / total).roundToInt(),
            (sumBlue[index] / total).roundToInt(),
        )
    }

    /** Cuánto se llevan dos franjas de tono, en grados, por el lado corto. */
    private fun hueGap(first: Int, second: Int): Float {
        val raw = abs(first - second) * 30f
        return raw.coerceAtMost(360f - raw)
    }

    /**
     * Tono con más presencia de la portada, ya empujado para el tema de la
     * app.
     */
    private fun dominantColor(bitmap: Bitmap): Color? {
        val (best, _) = dominantColors(bitmap) ?: return null

        val hsl = FloatArray(3)
        ColorUtils.RGBToHSL(
            (best.red * 255f).roundToInt(),
            (best.green * 255f).roundToInt(),
            (best.blue * 255f).roundToInt(),
            hsl,
        )

        // Una portada gris no tiene color que dar: mejor la paleta de Liora.
        if (hsl[1] < 0.08f) return null

        // Un empujón para que el tema se note sin volverse fluorescente.
        hsl[1] = (hsl[1] * 1.2f).coerceIn(0.22f, 0.85f)
        hsl[2] = hsl[2].coerceIn(0.28f, 0.72f)
        return Color(ColorUtils.HSLToColor(hsl))
    }

    // ----------------------------------------------------------------- varios

    /** Incluye la URI y la fecha de MediaStore para invalidar portadas editadas. */
    private fun artworkDiskKey(song: Song): String = listOf(
        song.id.toString(),
        song.contentUri.toString(),
        song.albumArtUri?.toString().orEmpty(),
        song.dateModified.toString(),
        artKey(song),
    ).joinToString("|")

    internal fun artKey(song: Song): String {
        val artist = song.artist.ifBlank { "?" }.trim().lowercase()
        val release = if (song.album.isNotBlank()) song.album else song.title
        return "$artist|${release.trim().lowercase()}"
    }

    private fun fileName(key: String): String = "${key.hashCode().toUInt().toString(16)}.img"

    private fun artworkFolder(context: Context): File = File(context.cacheDir, "artwork")

    private fun isFresh(file: File): Boolean =
        System.currentTimeMillis() - file.lastModified() < CACHE_MS

    private fun decodeBytes(bytes: ByteArray, sizePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, sizePx)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun decodeFile(file: File, sizePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, sizePx)
        }
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    /** El ancho real del archivo guardado, sin decodificarlo entero. */
    private fun bitmapWidth(file: File): Int {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        return bounds.outWidth
    }

    private fun sampleSize(width: Int, height: Int, sizePx: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= sizePx && height / (sample * 2) >= sizePx) {
            sample *= 2
        }
        return sample
    }

    private fun openConnection(address: String): HttpURLConnection =
        (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Liora/1.0 (Android)")
        }

    private fun readText(address: String): String? {
        return try {
            val connection = openConnection(address)
            try {
                if (connection.responseCode !in 200..299) return null
                connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadBytes(address: String): ByteArray? {
        return try {
            val connection = openConnection(address)
            try {
                if (connection.responseCode !in 200..299) return null
                connection.inputStream.use { it.readBytes() }
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }
}
