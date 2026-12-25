package com.liora.android.data.video

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Los vídeos de YouTube que Liora ya reprodujo, guardados con la pista.
 *
 * No es una caché temporal: vive en `filesDir/videos`, no caduca y el
 * limpiador de caché no la toca. La primera vez que una canción suena en modo
 * vídeo se descarga el archivo mientras se reproduce; a partir de ahí se abre
 * desde el teléfono, sin volver a resolver ni pedir nada al CDN.
 *
 * La descarga se publica solo cuando termina (archivo temporal + renombrado),
 * así una reproducción nunca encuentra un vídeo a medias.
 */
class VideoStore(context: Context) {

    private val appContext = context.applicationContext

    /**
     * Descargas en vuelo. Vive fuera de la reproducción: salir de la canción o
     * cambiar de pista no cancela lo que ya se estaba bajando, porque el vídeo
     * se guarda para la próxima vez.
     */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** El archivo de vídeo de [trackId], exista o no. */
    fun file(trackId: String): File = File(directory(), "${nameOf(trackId)}.mp4")

    /**
     * El vídeo guardado de [trackId], solo si está completo y es usable.
     *
     * Al publicar una descarga se escribe un archivo `.len` con el tamaño
     * exacto recibido. Si el archivo en disco no coincide (descarga cortada,
     * copia a medias) se descarta y se vuelve a bajar. Así la pista no puede
     * cortarse a la mitad por usar un vídeo truncado.
     */
    fun existing(trackId: String): File? = existing(trackId, requireKnownType = false)

    /**
     * El vídeo guardado que puede usarse tal cual en reproducción.
     *
     * Además de estar completo, exige que el tipo de vídeo se conozca y no sea
     * una pista ATV: los archivos antiguos sin tipo se descartan porque pudieron
     * guardarse de una carátula estática y volverían a mostrarse como si fueran
     * el videoclip.
     */
    fun existingForPlayback(trackId: String): File? =
        existing(trackId, requireKnownType = true)

    private fun existing(trackId: String, requireKnownType: Boolean): File? {
        val candidate = file(trackId)
        if (!candidate.isFile || candidate.length() < MinBytes) return null
        val expected = metaFile(candidate)
            .takeIf { it.isFile }
            ?.let { runCatching { it.readText().trim().toLongOrNull() }.getOrNull() }
            ?: -1L
        val complete = expected > 0L && candidate.length() == expected &&
            (!isMp4(candidate) || isCompleteMp4(candidate))
        if (!complete) {
            Log.w("LioraVideo", "Vídeo incompleto para $trackId; se descarta y se vuelve a bajar")
            deleteFiles(candidate)
            return null
        }
        val typeMarker = typeFile(candidate)
        val savedType = if (typeMarker.isFile) {
            runCatching { typeMarker.readText().trim() }.getOrDefault("").takeIf { it.isNotBlank() }
        } else {
            null
        }
        if (MusicVideoTypes.isStaticArtTrack(savedType)) {
            Log.w("LioraVideo", "Vídeo de carátula estática para $trackId; se descarta")
            deleteFiles(candidate)
            return null
        }
        // Un archivo sin tipo (o con el tipo en blanco que dejaban las versiones
        // anteriores) pudo ser una portada estática: no se reutiliza a ciegas.
        if (requireKnownType && savedType == null) {
            Log.w("LioraVideo", "Vídeo sin tipo conocido para $trackId; se vuelve a resolver")
            deleteFiles(candidate)
            return null
        }
        return candidate
    }

    /** Suelta el vídeo guardado (se vuelve a bajar cuando haga falta). */
    fun delete(trackId: String) {
        deleteFiles(file(trackId))
    }

    /**
     * Lanza la descarga sin frenar la reproducción. Si esa pista ya se está
     * bajando, la segunda llamada no duplica la petición.
     */
    fun saveInBackground(
        trackId: String,
        url: String,
        headers: Map<String, String>,
        musicVideoType: String? = null,
    ) {
        if (existing(trackId) != null) return
        scope.launch { save(trackId, url, headers, musicVideoType) }
    }

    /**
     * Descarga completa del stream de vídeo. Si ya hay una descarga en curso
     * para la misma pista, la segunda espera y no duplica la petición.
     */
    suspend fun save(
        trackId: String,
        url: String,
        headers: Map<String, String>,
        musicVideoType: String? = null,
    ) =
        withContext(Dispatchers.IO) {
            if (existing(trackId) != null) return@withContext
            val lock = locks.computeIfAbsent(trackId) { Mutex() }
            lock.withLock {
                if (existing(trackId) != null) return@withLock

                val target = file(trackId)
                val temporary = File(target.parentFile, "${target.name}.part")
                runCatching {
                    target.parentFile?.mkdirs()
                    val connection = open(url, headers)
                    try {
                        val code = connection.responseCode
                        if (code !in 200..299) error("HTTP $code")
                        if (connection.contentLengthLong > MaxBytes) error("vídeo demasiado grande")
                        val expectedBytes = connection.contentLengthLong

                        var written = 0L
                        var tooBig = false
                        connection.inputStream.use { input ->
                            FileOutputStream(temporary).use { output ->
                                val buffer = ByteArray(BufferBytes)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    written += read
                                    if (written > MaxBytes) {
                                        tooBig = true
                                        break
                                    }
                                    output.write(buffer, 0, read)
                                }
                                output.fd.sync()
                            }
                        }
                        if (tooBig) error("vídeo demasiado grande")
                        if (written < MinBytes) error("descarga incompleta")
                        if (expectedBytes > 0L && written != expectedBytes) {
                            error("descarga incompleta ($written/$expectedBytes bytes)")
                        }
                        if (!isCompleteMp4(temporary)) error("MP4 incompleto")
                        if (!temporary.renameTo(target)) {
                            target.delete()
                            check(temporary.renameTo(target)) { "No se pudo publicar el vídeo" }
                        }
                        runCatching {
                            typeFile(target).writeText(musicVideoType?.trim().orEmpty())
                        }
                        runCatching { metaFile(target).writeText(written.toString()) }
                        Log.i("LioraVideo", "Vídeo guardado para $trackId (${written / 1024 / 1024} MB, tipo=${musicVideoType ?: "desconocido"})")
                    } finally {
                        connection.disconnect()
                    }
                }.onFailure { error ->
                    temporary.delete()
                    Log.w("LioraVideo", "No se pudo guardar el vídeo de $trackId: ${error.message}")
                }
            }
        }

    /** Cuántos vídeos hay guardados. */
    fun count(): Int =
        directory().listFiles()?.count { it.isFile && it.extension == "mp4" } ?: 0

    /** Suma de lo que ocupan los vídeos guardados, en bytes. */
    fun usageBytes(): Long =
        directory().listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L

    /** Borra todos los vídeos guardados. */
    fun clear() {
        runCatching { directory().deleteRecursively() }
    }

    private fun directory(): File = File(appContext.filesDir, DirectoryName)

    private fun open(url: String, headers: Map<String, String>): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = ConnectTimeoutMs
            readTimeout = ReadTimeoutMs
            instanceFollowRedirects = true
            // Los enlaces de googlevideo exigen el mismo agente con el que se
            // resolvieron; los encabezados del proveedor mandan.
            setRequestProperty("User-Agent", "Liora/1.0 (Android)")
            headers.forEach { (header, value) ->
                if (!header.equals("Range", ignoreCase = true) &&
                    !header.equals("Host", ignoreCase = true)
                ) {
                    runCatching { setRequestProperty(header, value) }
                }
            }
        }

    /** Un nombre de archivo seguro a partir del id de la pista. */
    private fun nameOf(trackId: String): String =
        trackId.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)

    private fun metaFile(video: File): File = File(video.parentFile, "${video.name}.len")

    private fun typeFile(video: File): File = File(video.parentFile, "${video.name}.type")

    private fun deleteFiles(video: File) {
        runCatching { video.delete() }
        runCatching { metaFile(video).delete() }
        runCatching { typeFile(video).delete() }
    }

    /** ¿El archivo es un MP4? (los streams VP9 de YouTube llegan en WebM). */
    private fun isMp4(file: File): Boolean = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val head = ByteArray(8)
            if (raf.read(head) < 8) return@use false
            String(head, 4, 4, Charsets.US_ASCII) == "ftyp"
        }
    }.getOrDefault(false)

    /**
     * Comprueba que el MP4 está completo recorriendo sus cajas de nivel
     * superior: cada caja declara su tamaño y el final de la última debe
     * coincidir con el tamaño real del archivo. Un archivo truncado declara
     * una caja `mdat` más grande de lo que hay en disco y se detecta aquí.
     */
    private fun isCompleteMp4(file: File): Boolean = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            if (length < 8L) return@use false
            var offset = 0L
            var boxes = 0
            var sawMoov = false
            var sawMedia = false
            val header = ByteArray(16)
            while (offset < length) {
                if (++boxes > MaxBoxes || length - offset < 8L) return@use false
                raf.seek(offset)
                raf.readFully(header, 0, 8)
                var size = readUInt32(header, 0)
                val type = String(header, 4, 4, Charsets.US_ASCII)
                var headerSize = 8L
                if (size == 1L) {
                    if (length - offset < 16L) return@use false
                    raf.readFully(header, 8, 8)
                    size = readUInt64(header, 8)
                    headerSize = 16L
                } else if (size == 0L) {
                    size = length - offset
                }
                if (size < headerSize || offset + size > length) return@use false
                when (type) {
                    "moov" -> sawMoov = true
                    "mdat", "moof" -> sawMedia = true
                }
                offset += size
            }
            sawMoov && sawMedia && offset == length
        }
    }.getOrDefault(false)

    private fun readUInt32(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)

    private fun readUInt64(bytes: ByteArray, offset: Int): Long {
        var value = 0L
        for (i in 0 until 8) value = (value shl 8) or (bytes[offset + i].toLong() and 0xFF)
        return value
    }

    private companion object {
        const val DirectoryName = "videos"
        const val MinBytes = 64L * 1024
        const val MaxBytes = 512L * 1024 * 1024
        const val BufferBytes = 256 * 1024
        const val ConnectTimeoutMs = 15_000
        const val ReadTimeoutMs = 30_000
        const val MaxBoxes = 4_096

        /** Una descarga a la vez por pista, aunque se prepare varias veces. */
        val locks = ConcurrentHashMap<String, Mutex>()
    }
}
