package com.liora.android.data.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import com.liora.android.data.identification.SearchNameSimilarity
import com.liora.android.data.model.Song
import com.liora.android.data.prefs.CoverProvider
import com.liora.android.data.prefs.LioraPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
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
    private const val MAX_CARD_PX = 1088

    /** Resolución con la que se guarda la portada de una pista. */
    private const val MasterPx = MAX_CARD_PX

    /** Maestro remoto moderado: alcanza para el player y se reduce para las tarjetas. */
    private const val REMOTE_HD_PX = 512

    /** Tamaño de la portada que viaja en la notificación multimedia. */
    private const val NOTIFICATION_PX = 512

    /** Calidad del JPEG que se entrega a Media3; prima el tamaño del Binder. */
    private const val NOTIFICATION_QUALITY = 86

    /** Calidad con la que se archiva la portada de una pista en disco. */
    private const val STORED_QUALITY = 92

    /** Cuánto tiene que votar el segundo tono, y cuánto distar del primero. */
    private const val SECOND_WEIGHT = 0.20f
    private const val SECOND_HUE_GAP = 30f

    /** Calidad que se le pide a iTunes para la portada. */
    private const val HD_QUALITY = "600x600bb"

    private const val TIMEOUT_MS = 5000
    private const val CACHE_MS = 30L * 24 * 60 * 60 * 1000

    private const val PREFS = "liora_artwork"
    private const val KEY_URL_PREFIX = "url_"
    private const val TAG = "LioraArt"

    /** Marcador para "esta portada ya se buscó y no tiene color útil". */
    private val NoSeed = Color.Transparent

    /** Proveedor de portadas activo en este proceso. */
    @Volatile
    private var currentCoverProvider: CoverProvider = CoverProvider.YouTubeMusic

    /**
     * Sube cada vez que cambia el proveedor de portadas. La interfaz lo observa
     * para volver a pedir las carátulas ya pintadas sin reiniciar la app.
     */
    private val _coverRevision = MutableStateFlow(0)
    val coverRevision: StateFlow<Int> = _coverRevision.asStateFlow()

    /** Búsqueda de portada en YouTube Music, instalada al arrancar la app. */
    @Volatile
    private var youtubeCoverSearch: (suspend (title: String, artist: String, album: String) -> String?)? = null

    /** Canciones cuyo proveedor no dio portada en esta sesión. */
    private val providerMisses = java.util.Collections.synchronizedSet(mutableSetOf<String>())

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
            val lock = artworkLocks.computeIfAbsent(key) { Mutex() }
            lock.withLock {
                // La portada vive con la pista, igual que sus letras: una vez
                // guardada no caduca ni la borra el limpiador de caché.
                storedArtwork(context, song, sizePx)?.let { return@withLock it }

                // Migra sin red la portada que dejó la versión anterior en su
                // caché de 512 px.
                ArtworkDiskCache.readBitmap(context, "songs", key, sizePx)?.let { legacy ->
                    storeArtwork(context, song, legacy)
                    return@withLock legacy
                }

                val provider = currentCoverProvider
                val bitmap = providerArtwork(context, song, provider, MasterPx)
                    ?: embeddedArtwork(context, song, MasterPx)
                    ?: indexedArtwork(context, song.albumArtUri, MasterPx)
                    ?: remoteArtwork(context, song, MasterPx)

                if (bitmap != null) {
                    // Se guarda el maestro en buena resolución; las peticiones
                    // pequeñas se decodifican de ahí sin volver a la red.
                    storeArtwork(context, song, bitmap)
                    if (sizePx < MasterPx) {
                        decodeFile(permanentFile(context, song), sizePx)?.let { scaled ->
                            bitmap.recycle()
                            return@withLock scaled
                        }
                    }
                }
                bitmap
            }
        }

    // ------------------------------------------------------- portadas guardadas

    /** Carpeta donde cada pista guarda su portada, como sus letras. */
    private fun permanentFolder(context: Context): File = File(context.filesDir, "portadas")

    private fun permanentFile(context: Context, song: Song): File =
        File(permanentFolder(context), "${song.id}.img")

    /** Huella de la pista al lado de la portada, para detectar archivos reemplazados. */
    private fun permanentStamp(context: Context, song: Song): File =
        File(permanentFolder(context), "${song.id}.key")

    /** La portada guardada de [song], decodificada al tamaño pedido. */
    private fun storedArtwork(context: Context, song: Song, sizePx: Int): Bitmap? {
        val file = permanentFile(context, song)
        if (!file.isFile) return null

        val stamp = permanentStamp(context, song)
        val expected = artworkDiskKey(song)
        val saved = runCatching { stamp.readText() }.getOrNull()
        if (saved != expected) {
            // El archivo de esta pista ya no es el mismo: su portada no vale.
            file.delete()
            stamp.delete()
            return null
        }

        val bitmap = decodeFile(file, sizePx)
        if (bitmap == null) {
            file.delete()
            stamp.delete()
        }
        return bitmap
    }

    /** Publica la portada junto a la pista, sin caducidad ni recorte. */
    private fun storeArtwork(context: Context, song: Song, bitmap: Bitmap) {
        val encoded = runCatching {
            ByteArrayOutputStream().use { output ->
                val format =
                    if (bitmap.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                val quality = if (format == Bitmap.CompressFormat.PNG) 100 else STORED_QUALITY
                if (bitmap.compress(format, quality, output)) output.toByteArray() else null
            }
        }.getOrNull() ?: return

        runCatching {
            val folder = permanentFolder(context)
            folder.mkdirs()
            val file = permanentFile(context, song)
            val temporary = File(folder, file.name + ".tmp")
            FileOutputStream(temporary).use { output ->
                output.write(encoded)
                output.fd.sync()
            }
            if (!temporary.renameTo(file)) {
                file.delete()
                check(temporary.renameTo(file)) { "No se pudo guardar la portada" }
            }
            permanentStamp(context, song).writeText(artworkDiskKey(song))
        }
    }

    /** Cuántas pistas tienen ya su portada guardada. */
    fun storedCount(context: Context): Int =
        permanentFolder(context).listFiles()?.count { it.isFile && it.extension == "img" } ?: 0

    /** Borra todas las portadas guardadas; se vuelven a buscar cuando hagan falta. */
    fun clearStored(context: Context) {
        runCatching { permanentFolder(context).deleteRecursively() }
    }

    /**
     * Consulta sincrónica de la portada ya residente en RAM.
     * Permite que una fila que vuelve a entrar en pantalla pinte la imagen
     * durante el primer frame, sin mostrar otra vez el placeholder.
     */
    fun peekDisplayArtwork(song: Song, sizePx: Int): Bitmap? {        val key = "${artworkDiskKey(song)}@$sizePx"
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

    /** Color dominante ya calculado, sin suspender ni tocar disco. */
    fun peekSeedColor(song: Song?): Color? {
        if (song == null) return null
        return seeds.get(seedKey(song))?.takeIf { it != NoSeed }
    }

    /**
     * Color dominante sacado de un bitmap que ya está en pantalla.
     * Solo muestrea píxeles ([dominantColors] ya salta de 64 en 64): no
     * decodifica nada y nunca recicla un bitmap que pertenece a la caché de
     * visualización.
     */
    fun seedColorForBitmap(song: Song, bitmap: Bitmap): Color? {
        val key = seedKey(song)
        seeds.get(key)?.let { return it.takeIf { color -> color != NoSeed } }
        val color = runCatching { dominantColor(bitmap) }.getOrNull()
        seeds.put(key, color ?: NoSeed)
        return color
    }

    /**
     * Busca en la caché de visualización cualquier tamaño ya cargado de esta
     * portada, para sacar el color de ahí sin volver a tocar disco.
     */
    private fun cachedDisplayBitmap(song: Song): Bitmap? {
        val prefix = "${artworkDiskKey(song)}@"
        return displays.snapshot().entries
            .firstOrNull { it.key.startsWith(prefix) }?.value
    }

    /** Color dominante de la portada de [song], o null si no hay una útil. */
    suspend fun seedColor(context: Context, song: Song?): Color? = withContext(Dispatchers.IO) {
        if (song == null) return@withContext null

        val key = seedKey(song)
        seeds.get(key)?.let { return@withContext it.takeIf { color -> color != NoSeed } }

        // Atajo: si cualquier tamaño de esta portada ya está en pantalla, el
        // color se muestrea de ese bitmap en memoria (sin decodificar los
        // 96 px ni reciclar el bitmap cacheado, que sigue pintándose).
        cachedDisplayBitmap(song)?.let { cached ->
            return@withContext seedColorForBitmap(song, cached)
        }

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

    /** Portada de la tienda de iTunes. La copia definitiva la guarda la pista. */
    private fun remoteArtwork(context: Context, song: Song, sizePx: Int): Bitmap? {
        val key = artKey(song)

        // Si el proveedor dio su portada, esa es la buena: es la de esa
        // version exacta. Buscar en iTunes por titulo y artista podria
        // devolver la portada de la cancion original para una cover. La URI
        // guardada en la canción cubre las sesiones recuperadas tras cerrar
        // la app, cuando ya no está la ficha del proveedor en memoria.
        val providerUrl = song.albumArtUri
            ?.takeIf { it.scheme.equals("http", ignoreCase = true) ||
                it.scheme.equals("https", ignoreCase = true) }
            ?.toString()
        val url = knownArtwork.get(key) ?: providerUrl ?: remoteUrl(context, key, song)
        if (url.isNullOrEmpty()) return null
        val bytes = downloadArtwork(url) ?: return null
        return decodeBytes(bytes, sizePx)
    }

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
        if (url.contains("i.ytimg.com") || url.contains("img.youtube.com")) return
        if (url.contains("i.scdn.co") || url.contains("spotify.com") || url.contains("spotifycdn.com")) return
        knownArtwork.put(artKey(song), ArtworkUrl.highResolution(url, REMOTE_HD_PX))
    }

    /** Sincroniza el proveedor guardado sin invalidar nada (arranque de la app). */
    fun refreshCoverProvider(context: Context) {
        currentCoverProvider = LioraPrefs(context.applicationContext).coverProvider
    }

    /**
     * Instala la búsqueda de portadas de YouTube Music.
     *
     * El resolutor nativo vive en el sistema de extensiones, que se construye
     * después de este repositorio; la aplicación conecta ambos al arrancar.
     */
    fun installYoutubeCoverSearch(
        search: suspend (title: String, artist: String, album: String) -> String?,
    ) {
        youtubeCoverSearch = search
    }

    /**
     * Aplica un proveedor de portadas nuevo.
     *
     * Vacía todas las cachés (RAM, disco y URLs guardadas) para que toda la
     * biblioteca se vuelva a pintar con las carátulas del proveedor elegido, y
     * sube [coverRevision] para que la interfaz vuelva a pedirlas.
     */
    fun clearCache(context: Context) {
        displays.evictAll()
        seeds.evictAll()
        notifications.evictAll()
        knownArtwork.evictAll()
        providerMisses.clear()
        displayLocks.clear()
        artworkLocks.clear()
        _coverRevision.value = _coverRevision.value + 1

        val appContext = context.applicationContext
        Thread {
            runCatching { clearStored(appContext) }
            runCatching { File(appContext.filesDir, "artwork-cache").deleteRecursively() }
        }.start()
    }

    fun onCoverProviderChanged(context: Context, provider: CoverProvider) {
        if (currentCoverProvider == provider) return
        currentCoverProvider = provider
        android.util.Log.d(TAG, "Proveedor de portadas activo: $provider")

        displays.evictAll()
        seeds.evictAll()
        notifications.evictAll()
        knownArtwork.evictAll()
        providerMisses.clear()
        displayLocks.clear()
        artworkLocks.clear()
        _coverRevision.value = _coverRevision.value + 1

        val appContext = context.applicationContext
        Thread {
            // Las portadas guardadas son del proveedor anterior: se sueltan
            // para que la próxima vez se busquen con el nuevo.
            runCatching { clearStored(appContext) }
            runCatching { File(appContext.filesDir, "artwork-cache/songs").deleteRecursively() }
            runCatching {
                val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val editor = prefs.edit()
                prefs.all.keys
                    .filter { it.startsWith(KEY_URL_PREFIX) }
                    .forEach { editor.remove(it) }
                editor.apply()
            }
        }.start()
    }

    /**
     * Portada del proveedor elegido para [song].
     *
     * La imagen definitiva se guarda con la pista; aquí solo se resuelve la
     * dirección y se bajan sus bytes. Si la búsqueda falla, el fallo se anota
     * solo para esta sesión y se devuelve null para que el llamador pueda caer
     * en la portada de siempre.
     */
    private suspend fun providerArtwork(
        context: Context,
        song: Song,
        provider: CoverProvider,
        sizePx: Int,
    ): Bitmap? {
        val cacheKey = "${provider.name}|${artKey(song)}"
        if (providerMisses.contains(cacheKey)) return null

        val url = providerUrl(context, provider, song)
        if (url.isNullOrEmpty()) {
            providerMisses.add(cacheKey)
            android.util.Log.d(TAG, "Sin portada de $provider para \"${song.title}\"")
            return null
        }

        val bytes = downloadArtwork(url)
        if (bytes == null) {
            providerMisses.add(cacheKey)
            return null
        }

        return decodeBytes(bytes, sizePx)
    }

    /** Pregunta al proveedor elegido y guarda su URL para no repetir la búsqueda. */
    private suspend fun providerUrl(
        context: Context,
        provider: CoverProvider,
        song: Song,
    ): String? {
        val key = "${provider.name}_${artKey(song)}"
        val cached = savedUrl(context, key)
        if (cached != null) {
            return cached.takeIf { it.isNotBlank() }
        }

        return when (provider) {
            CoverProvider.AppleMusic -> {
                val outcome = searchITunesSong(song)
                if (outcome.answered) {
                    saveUrl(context, key, outcome.url.orEmpty())
                }
                outcome.url
            }

            CoverProvider.YouTubeMusic -> {
                val url = youtubeCoverSearch
                    ?.invoke(song.title, song.artist, song.album)
                    ?.takeIf { it.isNotBlank() }
                saveUrl(context, key, url.orEmpty())
                url
            }
        }
    }

    /** Dirección de la portada en iTunes, guardada para no repetir la búsqueda. */
    private fun remoteUrl(context: Context, key: String, song: Song): String? {
        val cached = savedUrl(context, key)
        if (cached != null) {
            return cached.takeIf { it.isNotBlank() }
        }

        val outcome = searchITunes(song)
        if (outcome.answered) {
            saveUrl(context, key, outcome.url.orEmpty())
        }
        return outcome.url
    }

    /** Lee una URL guardada, si sigue dentro del plazo de caché. */
    private fun savedUrl(context: Context, key: String): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_URL_PREFIX + key, null) ?: return null
        val separator = saved.indexOf('|')
        if (separator <= 0) return null
        val stamp = saved.substring(0, separator).toLongOrNull() ?: 0L
        if (System.currentTimeMillis() - stamp >= CACHE_MS) return null
        return saved.substring(separator + 1)
    }

    /** Guarda una URL con su marca de tiempo; vacía significa "no hay portada". */
    private fun saveUrl(context: Context, key: String, url: String) {
        val saved = "${System.currentTimeMillis()}|$url"
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_URL_PREFIX + key, saved)
            .apply()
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

    /**
     * Busca la canción exacta en iTunes y devuelve su portada.
     *
     * A diferencia de [searchITunes], aquí se consulta `entity=song`: el
     * proveedor de portadas tiene que devolver la carátula de esa pista, no la
     * del álbum. Se prueban varias consultas (artista principal, título y
     * álbum, solo el título, sin paréntesis) y se queda con el resultado que
     * mejor puntúa. Si iTunes conoce la canción, siempre devuelve una portada:
     * el ajuste es explícito y el usuario espera ver la del proveedor.
     */
    private fun searchITunesSong(song: Song): SearchOutcome {
        val title = song.title.trim()
        if (title.isBlank()) return SearchOutcome(answered = false, url = null)

        val primaryArtist = song.artist
            .split(',', '&', '/')
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()
        val queries = buildList {
            if (primaryArtist.isNotBlank()) add("$primaryArtist $title")
            if (song.artist.isNotBlank() && song.artist.trim() != primaryArtist) {
                add("${song.artist.trim()} $title")
            }
            if (song.album.isNotBlank()) add("$title ${song.album.trim()}")
            add(title)
            cleanTitle(title)
                .takeIf { it.isNotBlank() && it != title }
                ?.let(::add)
        }.distinct()

        var answered = false
        var best: String? = null
        var bestScore = -1.0
        var bestQuery = ""

        for (query in queries) {
            val address = "https://itunes.apple.com/search?term=" +
                URLEncoder.encode(query, "UTF-8") + "&entity=song&media=music&limit=15"
            val body = readText(address) ?: continue
            answered = true
            val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull()
                ?: continue

            for (index in 0 until results.length()) {
                val result = results.optJSONObject(index) ?: continue
                val cover = result.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: continue
                val score = SearchNameSimilarity.score(
                    title = title,
                    artist = song.artist,
                    candidateTitle = result.optString("trackName"),
                    candidateArtist = result.optString("artistName"),
                )
                if (score > bestScore && score >= SearchNameSimilarity.MatchThreshold) {
                    bestScore = score
                    best = cover.replace("100x100bb", HD_QUALITY)
                    bestQuery = query
                }
            }
            // Una coincidencia clara no necesita seguir preguntando.
            if (bestScore >= 0.90) break
        }

        android.util.Log.d(
            TAG,
            "Apple Music \"${song.artist}\" - \"$title\": " +
                if (best != null) "portada ($bestQuery, $bestScore)" else "sin resultado",
        )
        return SearchOutcome(answered = answered, url = best)
    }

    /** Quita paréntesis, corchetes y coletillas para una segunda consulta. */
    private fun cleanTitle(title: String): String = title
        .replace(Regex("\\([^)]*\\)"), " ")
        .replace(Regex("\\[[^]]*\\]"), " ")
        .replace(Regex("\\s+-\\s+.*$"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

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
        currentCoverProvider.name,
    ).joinToString("|")

    /** La caché de color también cambia cuando cambia el proveedor. */
    private fun seedKey(song: Song): String = "${currentCoverProvider.name}|${artKey(song)}"

    internal fun artKey(song: Song): String {
        val artist = song.artist.ifBlank { "?" }.trim().lowercase()
        val title = song.title.trim().lowercase()
        return "$artist|$title"
    }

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
