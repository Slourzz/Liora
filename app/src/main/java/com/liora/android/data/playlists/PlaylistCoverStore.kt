package com.liora.android.data.playlists

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Las portadas elegidas para una playlist.
 *
 * No se guarda la URI de la galería: el permiso puede caducar y la foto puede
 * desaparecer. Se copia una versión pequeña dentro de Liora, en la carpeta
 * privada de la app, y la playlist guarda esa ruta.
 */
object PlaylistCoverStore {

    private const val FOLDER = "playlists/covers"
    private const val MAX_SIDE = 1200

    suspend fun import(context: Context, uri: Uri, playlistId: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

                var sample = 1
                while (bounds.outWidth / sample > MAX_SIDE || bounds.outHeight / sample > MAX_SIDE) {
                    sample *= 2
                }
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                val bitmap = resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                } ?: return@runCatching null

                val folder = File(context.filesDir, FOLDER).apply { mkdirs() }
                // Un nombre nuevo en cada importación: si el usuario cancela,
                // borrar la copia temporal no puede llevarse por delante la
                // portada que ya tenía la playlist.
                val file = File(folder, "cover_${playlistId}_${System.currentTimeMillis()}.jpg")
                file.outputStream().use { output ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
                }
                bitmap.recycle()
                file.absolutePath
            }.getOrNull()
        }

    /** Borra la portada anterior cuando la playlist se elimina o cambia. */
    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }
}
