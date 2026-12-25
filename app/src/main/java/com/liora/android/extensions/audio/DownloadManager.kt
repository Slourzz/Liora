package com.liora.android.extensions.audio

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.liora.android.extensions.model.AudioSource
import com.liora.android.extensions.model.DownloadResult
import com.liora.android.extensions.model.ExtensionException
import com.liora.android.extensions.net.HttpClient
import com.liora.android.extensions.net.NetworkPolicy
import com.liora.android.extensions.net.hostOf
import com.liora.android.extensions.provider.ProviderEntry
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Un fichero ya descargado y publicado.
 *
 * @property uri dónde está, si se publicó en la carpeta del usuario.
 * @property location una frase para la interfaz: dónde quedó.
 */
data class DownloadedFile(
    val displayName: String,
    val bytes: Long,
    val uri: Uri?,
    val location: String,
    val format: String?,
)

/**
 * Dónde va una descarga.
 *
 * La app arma la jerarquía con el artista y el álbum de la colección. Si la
 * carpeta elegida está en el almacenamiento principal, [relativeRoot] es su
 * ruta (`Music`, `Download/Liora`…) y se publica con MediaStore para que la
 * biblioteca la vea. Si está en una tarjeta SD, [treeUri] conserva el árbol SAF
 * y se escribe directamente allí.
 */
data class DownloadDestination(
    val relativeRoot: String? = null,
    val treeUri: Uri? = null,
    val artist: String = "",
    val album: String = "",
    val trackNumber: Int? = null,
)

/**
 * Publica un fichero ya descargado.
 *
 * Se separa del gestor para que la parte comprobable (la descarga y sus
 * comprobaciones) se pueda probar sin un dispositivo.
 */
interface DownloadPublisher {
    /**
     * Publica el temporal con el nombre indicado.
     *
     * @return la URI (si se publica en la carpeta del usuario) y una frase
     *   con dónde ha quedado.
     */
    fun publish(temp: File, displayName: String, mimeType: String): Pair<Uri?, String>
}

/**
 * Un publicador que además sabe colocar el archivo dentro de la jerarquía
 * artista / álbum elegida. Los publicadores antiguos siguen funcionando con la
 * firma de [DownloadPublisher]; el gestor usa esta variante cuando existe.
 */
interface FolderedDownloadPublisher : DownloadPublisher {
    fun publish(
        temp: File,
        displayName: String,
        mimeType: String,
        destination: DownloadDestination,
    ): Pair<Uri?, String>
}

/**
 * Las descargas de audio que hacen los proveedores.
 *
 * El fichero se descarga a un temporal y **solo se publica cuando está
 * comprobado**: que el proveedor haya dicho `success: true` no vale. Se
 * comprueba que el fichero existe, que no está vacío, que el tamaño es el que
 * el proveedor dijo (si lo dijo) y que el contenido es de verdad un fichero de
 * audio. Un fallo deja intacta la descarga anterior.
 */
class DownloadManager(
    /** Donde se deja el temporal mientras se comprueba. */
    private val tempDir: File,
    /** Donde se guarda cuando el sistema no deja publicar en la carpeta del usuario. */
    private val fallbackDir: File,
    private val publisher: DownloadPublisher,
    /**
     * El cliente con el que la app baja el archivo fuera del hilo de la
     * extensión. Es lo que permite reproducir mientras se descarga.
     */
    private val http: HttpClient? = null,
    /**
     * Resuelve la URL de descarga sin pasar por JavaScript. Si no se indica,
     * se usa el contrato antiguo de la extensión.
     */
    private val sourceResolver: (suspend (ProviderEntry, String, String?) -> AudioSource?)? = null,
) {

    /** Las descargas que el usuario ha cancelado, por proveedor. */
    private val cancelled = ConcurrentHashMap<String, AtomicBoolean>()

    constructor(
        context: Context,
        http: HttpClient? = null,
        sourceResolver: (suspend (ProviderEntry, String, String?) -> AudioSource?)? = null,
    ) : this(
        tempDir = File(context.applicationContext.cacheDir, "extensiones/descargas")
            .apply { mkdirs() },
        fallbackDir = File(context.applicationContext.filesDir, "descargas")
            .apply { mkdirs() },
        publisher = InternalDownloadPublisher(context),
        http = http,
        sourceResolver = sourceResolver,
    )

    /**
     * Descarga una pista desde un proveedor y la publica.
     *
     * @param displayName el nombre que tendrá el fichero (sin ruta).
     * @param destination la carpeta artista/álbum y el árbol SAF, si lo hay.
     * @param onProgress se llama con (escritos, total) mientras baja.
     */
    suspend fun download(
        provider: ProviderEntry,
        trackId: String,
        quality: String?,
        displayName: String,
        destination: DownloadDestination = DownloadDestination(),
        onProgress: (written: Long, total: Long) -> Unit = { _, _ -> },
    ): DownloadedFile = withContext(Dispatchers.IO) {
        val safeName = sanitize(displayName)
        if (safeName.isEmpty()) {
            throw ExtensionException.CorruptPackage("El nombre del fichero no es válido")
        }

        val temp = File(tempDir, "$safeName.partial")
        temp.delete()
        val cancelFlag = AtomicBoolean(false)
        cancelled[provider.extensionId] = cancelFlag

        val result = try {
            downloadFromProvider(
                provider = provider,
                trackId = trackId,
                quality = quality,
                target = temp,
                cancelFlag = cancelFlag,
                onProgress = onProgress,
            )
        } catch (cancel: CancellationException) {
            temp.delete()
            throw cancel
        } catch (error: Exception) {
            temp.delete()
            throw when (error) {
                is ExtensionException -> error
                else -> ExtensionException.ProviderFailure(
                    provider.extensionId,
                    error.message ?: "la descarga falló",
                    error,
                )
            }
        } finally {
            cancelled.remove(provider.extensionId, cancelFlag)
        }

        try {
            if (!result.success) {
                throw ExtensionException.ProviderFailure(
                    provider.extensionId,
                    result.error ?: "la descarga falló",
                )
            }
            if (!temp.exists() || temp.length() <= 0L) {
                throw ExtensionException.ProviderFailure(
                    provider.extensionId,
                    "el proveedor dijo que terminó pero no dejó ningún fichero",
                )
            }
            if (result.bytesWritten > 0L && result.bytesWritten != temp.length()) {
                throw ExtensionException.ProviderFailure(
                    provider.extensionId,
                    "el fichero descargado no coincide con lo que dijo el proveedor " +
                        "(${temp.length()} bytes de ${result.bytesWritten})",
                )
            }
            val format = AudioFormat.detect(temp)
                ?: throw ExtensionException.ProviderFailure(
                    provider.extensionId,
                    "el fichero descargado no parece audio (no se reconoce su formato)",
                )

            val finalName = withAudioExtension(safeName, format)
            val mimeType = result.mimeType ?: format.mimeType
            val published = if (publisher is FolderedDownloadPublisher) {
                publisher.publish(temp, finalName, mimeType, destination)
            } else {
                publisher.publish(temp, finalName, mimeType)
            }
            DownloadedFile(
                displayName = finalName,
                bytes = temp.length(),
                uri = published.first,
                location = published.second,
                format = format.label,
            )
        } finally {
            // El temporal se borra siempre: si la publicacion va bien ya no
            // hace falta, y si va mal no debe quedar a medias.
            temp.delete()
        }
    }

    /**
     * Descarga una fuente nativa de Liora (por ejemplo, YouTube Music) sin
     * inventar una ProviderEntry de extensión. La política de red sigue
     * limitando el destino a los dominios que declara el motor integrado.
     */
    suspend fun downloadNative(
        providerId: String,
        trackId: String,
        quality: String?,
        displayName: String,
        destination: DownloadDestination = DownloadDestination(),
        allowedDomains: List<String>,
        sourceResolver: suspend (String, String?) -> AudioSource?,
        onProgress: (written: Long, total: Long) -> Unit = { _, _ -> },
    ): DownloadedFile = withContext(Dispatchers.IO) {
        val safeName = sanitize(displayName)
        if (safeName.isEmpty()) throw ExtensionException.CorruptPackage("El nombre del fichero no es válido")
        val appHttp = http ?: throw ExtensionException.ProviderFailure(
            providerId,
            "El cliente de red no está disponible para descargar",
        )
        if (allowedDomains.isEmpty()) throw ExtensionException.ProviderFailure(
            providerId,
            "El motor nativo no declaró dominios de descarga",
        )

        val temp = File(tempDir, "${safeName}_${trackId.hashCode()}.partial")
        temp.delete()
        try {
            var source = sourceResolver(trackId, quality)
                ?: throw ExtensionException.ProviderFailure(providerId, "No se pudo resolver la fuente de audio")
            validateNativeSource(providerId, source, allowedDomains)

            val job = currentCoroutineContext()[Job]
            var attempt = 0
            var outcome: com.liora.android.extensions.net.DownloadOutcome? = null
            while (outcome == null) {
                temp.delete()
                try {
                    outcome = temp.outputStream().use { output ->
                        appHttp.download(
                            url = source.url,
                            target = output,
                            headers = source.headers,
                            policy = NetworkPolicy(allowedDomains = allowedDomains, requireHttps = true),
                            onProgress = onProgress,
                            shouldCancel = { job?.isActive == false },
                        )
                    }
                } catch (error: java.io.IOException) {
                    if (attempt++ >= 3 || job?.isActive == false) throw error
                    kotlinx.coroutines.delay(400L * attempt)
                    source = sourceResolver(trackId, quality) ?: throw error
                    validateNativeSource(providerId, source, allowedDomains)
                }
            }
            if (outcome.bytesWritten <= 0L || !temp.exists() || temp.length() <= 0L) {
                throw ExtensionException.ProviderFailure(providerId, "La descarga no devolvió audio")
            }
            if (outcome.looksTruncated) {
                throw ExtensionException.ProviderFailure(
                    providerId,
                    "La descarga se cortó: llegaron ${outcome.bytesWritten} de ${outcome.expectedBytes} bytes",
                )
            }
            val format = AudioFormat.detect(temp)
                ?: throw ExtensionException.ProviderFailure(providerId, "El archivo descargado no parece audio")
            val finalName = withAudioExtension(safeName, format)
            val mimeType = source.mimeType ?: format.mimeType
            val published = if (publisher is FolderedDownloadPublisher) {
                publisher.publish(temp, finalName, mimeType, destination)
            } else {
                publisher.publish(temp, finalName, mimeType)
            }
            DownloadedFile(
                displayName = finalName,
                bytes = temp.length(),
                uri = published.first,
                location = published.second,
                format = format.label,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } finally {
            temp.delete()
        }
    }

    /**
     * Consigue el archivo en el temporal.
     *
     * Primero se pide solo la URL (una llamada corta) y la app baja el
     * archivo con su propio cliente HTTP. Así el hilo único de la extensión
     * queda libre y se puede seguir buscando o reproduciendo. Solo si el
     * proveedor no ofrece URL se usa su descargador clásico.
     */
    private suspend fun downloadFromProvider(
        provider: ProviderEntry,
        trackId: String,
        quality: String?,
        target: File,
        cancelFlag: AtomicBoolean,
        onProgress: (written: Long, total: Long) -> Unit,
    ): DownloadResult {
        val appHttp = http
        if (appHttp != null) {
            val resolve: suspend () -> AudioSource? = {
                sourceResolver?.invoke(provider, trackId, quality)
                    ?: runCatching { provider.runtime.getDownloadUrl(trackId, quality) }.getOrNull()
            }

            var source = resolve()
            if (source != null) {
                fun validate(candidate: AudioSource) {
                    if (!candidate.url.startsWith("https://", ignoreCase = true)) {
                        throw ExtensionException.ProviderFailure(
                            provider.extensionId,
                            "La descarga no apunta a una dirección https válida",
                        )
                    }
                    val domain = hostOf(candidate.url)
                    if (!provider.allowsDomain(domain)) {
                        throw ExtensionException.ProviderFailure(
                            provider.extensionId,
                            "La extensión no tiene permiso para descargar de '$domain'",
                        )
                    }
                }
                validate(source)
                val job = currentCoroutineContext()[Job]
                var attempt = 0
                var outcome: com.liora.android.extensions.net.DownloadOutcome? = null
                while (outcome == null) {
                    val active = source!!
                    try {
                        outcome = target.outputStream().use { output ->
                            appHttp.download(
                                url = active.url,
                                target = output,
                                headers = active.headers,
                                policy = NetworkPolicy(
                                    allowedDomains = provider.allowedDomains,
                                    requireHttps = true,
                                ),
                                onProgress = onProgress,
                                shouldCancel = {
                                    cancelFlag.get() || job?.isActive == false
                                },
                            )
                        }
                    } catch (error: java.io.IOException) {
                        if (attempt++ >= 3 || cancelFlag.get() || job?.isActive == false) {
                            throw error
                        }
                        kotlinx.coroutines.delay(400L * attempt)
                        source = resolve() ?: throw error
                        validate(source!!)
                    }
                }
                val finalSource = source!!
                if (outcome.bytesWritten <= 0L) {
                    throw ExtensionException.ProviderFailure(
                        provider.extensionId,
                        "La descarga no devolvió datos",
                    )
                }
                if (outcome.looksTruncated) {
                    throw ExtensionException.ProviderFailure(
                        provider.extensionId,
                        "La descarga se ha cortado: venían ${outcome.expectedBytes} bytes " +
                            "y han llegado ${outcome.bytesWritten}",
                    )
                }
                return DownloadResult(
                    success = true,
                    filePath = target.absolutePath,
                    bytesWritten = outcome.bytesWritten,
                    mimeType = finalSource.mimeType ?: outcome.contentType,
                )
            }
        }
        return provider.runtime.download(trackId, quality, target.absolutePath, onProgress)
    }

    /** Comprueba que la URL de una fuente nativa es https y está permitida. */
    private fun validateNativeSource(
        providerId: String,
        source: AudioSource,
        allowedDomains: List<String>,
    ) {
        if (!source.url.startsWith("https://", ignoreCase = true)) {
            throw ExtensionException.ProviderFailure(providerId, "La fuente no utiliza HTTPS")
        }
        val domain = hostOf(source.url)
        val allowed = allowedDomains.any { rule ->
            val normalized = rule.trim().lowercase()
            normalized == domain ||
                (normalized.startsWith("*.") && domain.endsWith(normalized.substring(1)))
        }
        if (!allowed) {
            throw ExtensionException.ProviderFailure(
                providerId,
                "La fuente apunta a un dominio no permitido: $domain",
            )
        }
    }

    /** Cancela la descarga en curso de un proveedor. */
    fun cancel(provider: ProviderEntry) {
        cancelled.values.forEach { it.set(true) }
        provider.runtime.cancelDownloads()
    }

    /** Los ficheros ya descargados por el gestor. */
    fun downloaded(): List<File> = fallbackDir.listFiles()
        ?.filter { it.isFile && !it.name.startsWith(".") }
        ?.sortedBy { it.lastModified() }
        ?: emptyList()

    /** Quita un fichero descargado. */
    fun delete(file: File): Boolean = file.delete()

    /**
     * Un nombre de fichero seguro: sin rutas, sin separadores ni cosas raras.
     * No se toca la extensión que ya traiga el nombre.
     */
    private fun sanitize(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = base.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim()
        if (cleaned.isEmpty() || cleaned.startsWith(".") || cleaned == "..") return ""
        return cleaned.take(120)
    }

    /** Le pone la extensión real del audio cuando el nombre no la trae. */
    private fun withAudioExtension(name: String, format: AudioFormat): String {
        val extension = name.substringAfterLast('.', "").lowercase()
        val known = AudioFormat.entries.any { it.label.equals(extension, ignoreCase = true) }
        return if (known) name else "$name.${format.label}"
    }
}

/**
 * Guarda las descargas dentro de la aplicación, como hace Spotify.
 *
 * No se publican en la carpeta pública de Música ni dependen de permisos de
 * almacenamiento: quedan en `files/descargas/Artista/Álbum`. Liora las
 * reproduce desde ahí y las borra desde su propio menú de descargas.
 */
class InternalDownloadPublisher(context: Context) : FolderedDownloadPublisher {

    private val root = File(context.applicationContext.filesDir, "descargas")
        .apply { mkdirs() }

    override fun publish(
        temp: File,
        displayName: String,
        mimeType: String,
    ): Pair<Uri?, String> = publish(temp, displayName, mimeType, DownloadDestination())

    override fun publish(
        temp: File,
        displayName: String,
        mimeType: String,
        destination: DownloadDestination,
    ): Pair<Uri?, String> {
        val folders = listOf(destination.artist, destination.album)
            .map(::safeFolder)
            .filter { it.isNotBlank() }
        var parent = root
        for (folder in folders) {
            parent = File(parent, folder).apply { mkdirs() }
        }
        val target = File(parent, displayName)
        try {
            temp.copyTo(target, overwrite = true)
        } catch (error: Exception) {
            runCatching { target.delete() }
            throw ExtensionException.ProviderFailure(
                "liora",
                error.message ?: "no se pudo guardar la descarga en Liora",
                error,
            )
        }
        val shown = (folders + displayName).joinToString("/")
        return Uri.fromFile(target) to "En Liora/$shown"
    }

    /** Un nombre de carpeta seguro, igual que el de los ficheros. */
    private fun safeFolder(value: String): String {
        val cleaned = value
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
        return cleaned.take(80)
    }
}

/**
 * Publica el fichero en la carpeta de Música del usuario.
 *
 * Se conserva para instalaciones antiguas y para publicar manualmente, pero
 * las descargas nuevas de Liora se guardan dentro de la app con
 * [InternalDownloadPublisher].
 */
class MediaStoreDownloadPublisher(context: Context) : FolderedDownloadPublisher {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    override fun publish(
        temp: File,
        displayName: String,
        mimeType: String,
    ): Pair<Uri?, String> = publish(temp, displayName, mimeType, DownloadDestination())

    override fun publish(
        temp: File,
        displayName: String,
        mimeType: String,
        destination: DownloadDestination,
    ): Pair<Uri?, String> {
        if (destination.treeUri != null && destination.relativeRoot == null) {
            return publishToTree(temp, displayName, mimeType, destination)
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return publishToLegacyFile(temp, displayName, destination)
        }

        val relativePath = relativeDirectory(destination)
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            put(MediaStore.Audio.Media.TITLE, displayName.substringBeforeLast('.'))
            put(MediaStore.Audio.Media.ARTIST, destination.artist.ifBlank { "Artista desconocido" })
            put(MediaStore.Audio.Media.ALBUM, destination.album.ifBlank { "Álbum desconocido" })
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values)
            ?: throw ExtensionException.ProviderFailure(
                "liora",
                "el sistema no ha permitido guardar el fichero",
            )
        try {
            resolver.openOutputStream(uri)?.use { output ->
                temp.inputStream().use { input -> input.copyTo(output) }
            } ?: throw ExtensionException.ProviderFailure(
                "liora",
                "no se ha podido escribir el fichero en la carpeta del usuario",
            )
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (error: Exception) {
            // Si la publicacion falla, se borra la fila: no queda un fichero a
            // medias en la carpeta del usuario.
            runCatching { resolver.delete(uri, null, null) }
            throw ExtensionException.ProviderFailure(
                "liora",
                error.message ?: "no se ha podido publicar la descarga",
                error,
            )
        }
        return uri to "$relativePath/$displayName"
    }

    /**
     * Escribe en un árbol SAF (tarjeta SD, almacenamiento de otro proveedor).
     * La carpeta ya incluye artista y álbum para que quede ordenada igual.
     */
    private fun publishToTree(
        temp: File,
        displayName: String,
        mimeType: String,
        destination: DownloadDestination,
    ): Pair<Uri?, String> {
        val tree = destination.treeUri
            ?: throw ExtensionException.ProviderFailure("liora", "No hay carpeta de descargas")
        var parent = DocumentFile.fromTreeUri(appContext, tree)
            ?: throw ExtensionException.ProviderFailure(
                "liora",
                "No se puede abrir la carpeta de descargas elegida",
            )
        val folders = listOf(destination.artist, destination.album)
            .map(::safeFolder)
            .filter { it.isNotBlank() }
        for (name in folders) {
            parent = parent.findFile(name)?.takeIf { it.isDirectory }
                ?: parent.createDirectory(name)
                ?: throw ExtensionException.ProviderFailure(
                    "liora",
                    "No se pudo crear la carpeta '$name'",
                )
        }

        parent.findFile(displayName)?.delete()
        val file = parent.createFile(mimeType, displayName)
            ?: throw ExtensionException.ProviderFailure(
                "liora",
                "No se pudo crear el archivo en la carpeta elegida",
            )
        try {
            resolver.openOutputStream(file.uri)?.use { output ->
                temp.inputStream().use { input -> input.copyTo(output) }
            } ?: throw ExtensionException.ProviderFailure(
                "liora",
                "No se pudo escribir en la carpeta elegida",
            )
        } catch (error: Exception) {
            runCatching { file.delete() }
            throw ExtensionException.ProviderFailure(
                "liora",
                error.message ?: "no se ha podido publicar la descarga",
                error,
            )
        }
        return file.uri to (folders + displayName).joinToString("/")
    }

    /** Android 9 y anteriores: archivo directo en la carpeta pública de Música. */
    private fun publishToLegacyFile(
        temp: File,
        displayName: String,
        destination: DownloadDestination,
    ): Pair<Uri?, String> {
        val segments = relativeSegments(
            root = destination.relativeRoot,
            artist = destination.artist,
            album = destination.album,
        )
        val first = segments.firstOrNull()?.lowercase()
        val (publicRoot, folders) = when (first) {
            Environment.DIRECTORY_MUSIC.lowercase() ->
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC) to
                    segments.drop(1)

            Environment.DIRECTORY_DOWNLOADS.lowercase(), "download" ->
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) to
                    segments.drop(1)

            else -> Environment.getExternalStorageDirectory() to segments
        }
        val relative = folders.joinToString("/")
        val target = File(publicRoot, if (relative.isBlank()) displayName else "$relative/$displayName")
        val written = runCatching {
            target.parentFile?.mkdirs()
            temp.copyTo(target, overwrite = true)
            true
        }.getOrDefault(false)
        if (written) {
            val shown = target.absolutePath
                .substringAfter(Environment.getExternalStorageDirectory().absolutePath)
                .trimStart('/')
            return null to shown
        }

        // Sin permiso de escritura pública, la app conserva el archivo en su
        // carpeta y lo dice con claridad.
        val fallback = File(appContext.filesDir, "extensiones/descargas").apply { mkdirs() }
        val fallbackTarget = File(fallback, displayName)
        temp.copyTo(fallbackTarget, overwrite = true)
        return null to "la carpeta de la app (${fallbackTarget.absolutePath})"
    }

    private fun relativeDirectory(destination: DownloadDestination): String =
        relativeSegments(
            root = destination.relativeRoot,
            artist = destination.artist,
            album = destination.album,
        ).joinToString("/")

    /**
     * La ruta relativa, separando cada tramo. La raíz puede venir con barras
     * (`Music/Liora`), y no se debe convertir en un nombre de carpeta único.
     */
    private fun relativeSegments(
        root: String?,
        artist: String,
        album: String,
    ): List<String> = buildList {
        val rootSegments = root
            ?.trim('/')
            ?.takeIf { it.isNotBlank() }
            ?.split('/')
            ?: listOf(Environment.DIRECTORY_MUSIC)
        rootSegments.forEach { part ->
            safeFolder(part).takeIf { it.isNotBlank() }?.let(::add)
        }
        safeFolder(artist).takeIf { it.isNotBlank() }?.let(::add)
        safeFolder(album).takeIf { it.isNotBlank() }?.let(::add)
    }

    /** Un nombre de carpeta seguro; si no hay dato, se usa un nombre claro. */
    private fun safeFolder(value: String): String {
        val cleaned = value
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
        return cleaned.take(80)
    }
}

/**
 * Los formatos de audio que se reconocen de verdad.
 *
 * Se mira el principio del fichero: es la unica forma de saber si lo
 * descargado es audio o una pagina de error con extension de audio.
 */
enum class AudioFormat(val label: String, val mimeType: String) {
    MP3("mp3", "audio/mpeg"),
    FLAC("flac", "audio/flac"),
    WAV("wav", "audio/wav"),
    OGG("ogg", "audio/ogg"),
    M4A("m4a", "audio/mp4"),
    AAC("aac", "audio/aac"),
    WEBM("weba", "audio/webm"),
    ;

    companion object {
        /** El formato del fichero, o null si no se reconoce ninguno. */
        fun detect(file: File): AudioFormat? {
            if (!file.exists() || file.length() < 12) return null
            val head = ByteArray(12)
            file.inputStream().use { input -> input.read(head) }
            val text = String(head, Charsets.ISO_8859_1)
            return when {
                text.startsWith("fLaC") -> FLAC
                text.startsWith("RIFF") -> WAV
                text.startsWith("OggS") -> OGG
                text.startsWith("ID3") -> MP3
                // Un MP4/M4A empieza por el tamaño de la caja y luego "ftyp":
                // el texto no está necesariamente al principio del archivo.
                text.contains("ftyp") || text.startsWith("M4A ") -> M4A
                text.startsWith("\u00FF\u00FB") || text.startsWith("\u00FF\u00F3") ||
                    text.startsWith("\u00FF\u00F2") || text.startsWith("\u00FF\u00F1") ||
                    text.startsWith("\u00FF\u00F9") -> MP3
                // La firma EBML de WebM/Matroska.
                text.startsWith("\u001A\u0045\u00DF\u00A3") || text.contains("webm") -> WEBM
                else -> null
            }
        }
    }
}
