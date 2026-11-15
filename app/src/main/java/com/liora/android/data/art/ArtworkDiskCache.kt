package com.liora.android.data.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/** Caché de portadas privada y persistente entre ejecuciones de Liora. */
internal object ArtworkDiskCache {

    private const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000
    private const val SONG_LIMIT_BYTES = 192L * 1024 * 1024
    private const val PROVIDER_LIMIT_BYTES = 128L * 1024 * 1024
    private const val LOCAL_LIMIT_BYTES = 64L * 1024 * 1024
    private const val JPEG_QUALITY = 92
    private val songWrites = AtomicInteger()
    private val providerWrites = AtomicInteger()

    fun readBitmap(context: Context, bucket: String, key: String, maxSizePx: Int): Bitmap? {
        val file = cacheFile(context, bucket, key)
        if (!isUsable(file)) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            file.delete()
            return null
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxSizePx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, options)?.also {
            file.setLastModified(System.currentTimeMillis())
        }
    }

    fun readBytes(context: Context, bucket: String, key: String): ByteArray? {
        val file = cacheFile(context, bucket, key)
        if (!isUsable(file)) return null
        return runCatching { file.readBytes() }.getOrNull()?.also {
            file.setLastModified(System.currentTimeMillis())
        }
    }

    fun writeBitmap(context: Context, bucket: String, key: String, bitmap: Bitmap) {
        val encoded = runCatching {
            ByteArrayOutputStream().use { output ->
                val format = if (bitmap.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                val quality = if (format == Bitmap.CompressFormat.PNG) 100 else JPEG_QUALITY
                if (bitmap.compress(format, quality, output)) output.toByteArray() else null
            }
        }.getOrNull() ?: return
        writeBytes(context, bucket, key, encoded)
    }

    fun writeBytes(context: Context, bucket: String, key: String, bytes: ByteArray) {
        val file = cacheFile(context, bucket, key)
        runCatching {
            file.parentFile?.mkdirs()
            val temporary = File(file.parentFile, file.name + ".tmp")
            FileOutputStream(temporary).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            if (!temporary.renameTo(file)) {
                file.delete()
                check(temporary.renameTo(file)) { "No se pudo publicar la portada en caché" }
            }
            file.setLastModified(System.currentTimeMillis())
            val counter = if (bucket == "providers") providerWrites else songWrites
            // Evita listar miles de archivos en cada portada durante el scroll.
            if (counter.incrementAndGet() % 64 == 0) trim(context, bucket)
        }
    }

    private fun cacheFile(context: Context, bucket: String, key: String): File =
        File(File(File(context.filesDir, "artwork-cache"), bucket), "${sha256(key)}.img")

    private fun isUsable(file: File): Boolean {
        if (!file.isFile) return false
        if (System.currentTimeMillis() - file.lastModified() > MAX_AGE_MS) {
            file.delete()
            return false
        }
        return true
    }

    private fun trim(context: Context, bucket: String) {
        val directory = File(File(context.filesDir, "artwork-cache"), bucket)
        val files = directory.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }
            ?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        val limit = when (bucket) {
            "providers" -> PROVIDER_LIMIT_BYTES
            "local" -> LOCAL_LIMIT_BYTES
            else -> SONG_LIMIT_BYTES
        }
        if (total <= limit) return
        for (file in files) {
            if (total <= limit) break
            val length = file.length()
            if (file.delete()) total -= length
        }
    }

    private fun sampleSize(width: Int, height: Int, maxSizePx: Int): Int {
        if (width <= 0 || height <= 0 || maxSizePx <= 0) return 1
        var sample = 1
        while (width / (sample * 2) >= maxSizePx && height / (sample * 2) >= maxSizePx) {
            sample *= 2
        }
        return sample
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
}
