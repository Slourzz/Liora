package com.liora.android.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.liora.android.data.art.ArtworkDiskCache
import java.net.HttpURLConnection
import java.net.URL

/**
 * Las portadas que traen los proveedores.
 *
 * Los proveedores (YouTube Music, por ejemplo) dan la dirección de la portada
 * en su respuesta. La app la baja aquí, la guarda en disco y también en
 * memoria, para que al abrir la lista otra vez —o tras cerrar la app— no
 * vuelva a pedirla.
 *
 * La descarga es directa: son imágenes públicas de la web del proveedor, y
 * la app no guarda ninguna credencial para pedirlas.
 */
object ProviderArtworkLoader {

    /** Bucket dentro de `artwork-cache`; comparte límite y caducidad con las demás portadas. */
    private const val DiskBucket = "providers"

    /** Las portadas ya bajadas, por dirección y resolución. */
    private val cache = LruCache<String, Bitmap>(48)

    /** La portada de esa dirección, o null si no se pudo bajar. */
    fun load(context: Context, url: String, maxSizePx: Int = 256): Bitmap? {
        if (url.isBlank()) return null
        // La caché se separa por resolución: el mini player pide 128 px y el
        // hero del inicio pide 1024. Con una sola clave, la primera versión
        // pequeña se reutilizaba en el hero y se veía borrosa al ampliarla.
        val key = "$url@$maxSizePx"
        cache.get(key)?.let { return it }
        val appContext = context.applicationContext
        return try {
            // Primero el disco: la imagen original se guarda una sola vez por
            // URL y se recorta al tamaño pedido al leerla.
            val cachedBytes = ArtworkDiskCache.readBytes(appContext, DiskBucket, url)
            val bitmap = cachedBytes?.let { decode(it, maxSizePx) }
                ?: download(url)?.let { bytes ->
                    decode(bytes, maxSizePx)?.also {
                        ArtworkDiskCache.writeBytes(appContext, DiskBucket, url, bytes)
                    }
                }
                ?: return null
            cache.put(key, bitmap)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    /** Baja la imagen original de la URL pública del proveedor. */
    private fun download(url: String): ByteArray? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Liora/1.0 (Android)")
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    /** Reduce la imagen para no cargar más píxeles de los que se pintan. */
    private fun decode(bytes: ByteArray, maxSizePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxSizePx)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /** Reduce la imagen para no cargar más pixeles de los que se pintan. */
    private fun sampleSize(width: Int, height: Int, maxSize: Int): Int {
        if (width <= 0 || height <= 0 || maxSize >= 1024) return 1
        var sample = 1
        while (width / (sample * 2) >= maxSize && height / (sample * 2) >= maxSize) {
            sample *= 2
        }
        return sample
    }

    /** Devuelve la portada de la caché si ya está bajada, o null si no. */
    fun peek(url: String, maxSizePx: Int = 256): Bitmap? {
        if (url.isBlank()) return null
        return cache.get("$url@$maxSizePx")
    }
}
