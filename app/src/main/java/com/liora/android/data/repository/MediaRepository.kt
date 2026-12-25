package com.liora.android.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.AtomicFile
import com.liora.android.data.model.Song
import com.liora.android.data.model.normalizeArtistName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Lee la biblioteca local desde MediaStore y conserva un índice privado en disco.
 *
 * Al iniciar, la UI puede pintar primero [getCachedLocalSongs] y después recibir
 * [refreshLocalSongs] cuando MediaStore termina de verificar los cambios. El
 * índice contiene solo metadatos y URIs; nunca copia ni descarga audio.
 */
class MediaRepository(context: Context) {

    private val appContext = context.applicationContext

    /** Snapshot local: sirve para el primer frame de Biblioteca/Home tras abrir. */
    suspend fun getCachedLocalSongs(): List<Song>? = withContext(Dispatchers.IO) {
        readCache()
    }

    /** Consulta MediaStore y actualiza el snapshot, siempre fuera del hilo UI. */
    suspend fun refreshLocalSongs(): List<Song> = withContext(Dispatchers.IO) {
        queryMediaStore().also(::writeCache)
    }

    /** Compatibilidad con llamadas existentes: una lectura normal también refresca. */
    suspend fun getLocalSongs(): List<Song> = refreshLocalSongs()

    private fun queryMediaStore(): List<Song> {
        val songList = mutableListOf<Song>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(ALBUM_ARTIST_COLUMN)
        }.toTypedArray()

        // Excluye tonos de llamada, alarmas, notificaciones y sonidos del sistema.
        val selection = buildString {
            append("${MediaStore.Audio.Media.IS_MUSIC} != 0")
            append(" AND ${MediaStore.Audio.Media.IS_RINGTONE} = 0")
            append(" AND ${MediaStore.Audio.Media.IS_ALARM} = 0")
            append(" AND ${MediaStore.Audio.Media.IS_NOTIFICATION} = 0")
            append(" AND ${MediaStore.Audio.Media.DURATION} >= 10000")
        }

        val cursor = appContext.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            "${MediaStore.Audio.Media.TITLE} ASC",
        ) ?: throw IllegalStateException("MediaStore no devolvió resultados de consulta")

        cursor.use {
            val idColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumArtistColumn = it.getColumnIndex(ALBUM_ARTIST_COLUMN)
            val albumColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val albumIdColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            // DATA está obsoleto pero sigue informando la ruta real en muchos dispositivos.
            val dataColumn = it.getColumnIndex(MediaStore.Audio.Media.DATA)
            val modifiedColumn = it.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)

            while (it.moveToNext()) {
                val id = it.getLong(idColumn)
                val title = it.getString(titleColumn) ?: "Desconocido"
                val rawArtist = it.getString(artistColumn).orEmpty()
                val rawAlbumArtist = if (albumArtistColumn >= 0) it.getString(albumArtistColumn).orEmpty() else ""
                val albumArtist = normalizeArtistName(rawAlbumArtist)
                val duration = it.getLong(durationColumn)
                val albumId = it.getLong(albumIdColumn)
                val path = if (dataColumn >= 0) it.getString(dataColumn).orEmpty() else ""
                val folder = path.substringBeforeLast('/', "").ifEmpty { UnknownFolder }
                val artist = normalizeArtistName(rawArtist).ifBlank { albumArtist }
                val rawAlbum = it.getString(albumColumn).orEmpty()
                val album = if (rawAlbum.equals(Anonymous, ignoreCase = true) || rawAlbum.isBlank()) {
                    folder
                } else {
                    rawAlbum
                }
                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id,
                )
                val albumArtUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    albumId,
                )

                songList += Song(
                    id = id,
                    title = title,
                    artist = artist,
                    album = album,
                    duration = duration,
                    contentUri = contentUri,
                    albumArtUri = albumArtUri,
                    folder = folder,
                    systemSound = looksLikeSystemSound(title, rawArtist),
                    dateModified = if (modifiedColumn >= 0) it.getLong(modifiedColumn) else 0L,
                    albumArtist = albumArtist,
                )
            }
        }

        return withAlbumArtistFallback(songList)
    }

    /** Recupera intérprete solo cuando los metadatos del mismo álbum lo confirman. */
    private fun withAlbumArtistFallback(songs: List<Song>): List<Song> {
        // En algunos dispositivos MediaStore deja ARTIST vacío en una pista,
        // aunque las demás canciones del mismo álbum sí traigan el autor. Solo
        // heredamos el dato cuando hay un album_artist claro o un único artista
        // distinto en ese mismo álbum/carpeta; nunca elegimos al azar en discos
        // recopilatorios con varios intérpretes.
        fun key(song: Song) = "${song.folder.trim().lowercase(Locale.ROOT)}::${song.album.trim().lowercase(Locale.ROOT)}"
        val albumArtistHints = songs
            .groupBy(::key)
            .mapValues { (_, albumSongs) ->
                albumSongs.firstNotNullOfOrNull { candidate ->
                    normalizeArtistName(candidate.albumArtist).takeIf(String::isNotBlank)
                } ?: albumSongs.map { it.displayArtist }
                    .filter(String::isNotBlank)
                    .distinctBy { it.lowercase(Locale.ROOT) }
                    .singleOrNull()
                    .orEmpty()
            }
        return songs.map { song ->
            if (song.displayArtist.isNotBlank()) song
            else albumArtistHints[key(song)]?.takeIf(String::isNotBlank)?.let { inherited ->
                song.copy(artist = inherited, albumArtist = inherited)
            } ?: song
        }
    }

    private fun readCache(): List<Song>? {
        val file = cacheFile()
        if (!file.exists()) return null
        return runCatching {
            val root = AtomicFile(file).openRead().bufferedReader().use { JSONObject(it.readText()) }
            if (root.optInt("version") != CACHE_VERSION) return null
            val items = root.optJSONArray("songs") ?: return null
            buildList(items.length()) {
                for (index in 0 until items.length()) {
                    val item = items.optJSONObject(index) ?: continue
                    val content = item.optString("contentUri").takeIf(String::isNotBlank) ?: continue
                    add(
                        Song(
                            id = item.optLong("id"),
                            title = item.optString("title", "Desconocido"),
                            artist = normalizeArtistName(item.optString("artist")),
                            album = item.optString("album"),
                            duration = item.optLong("duration"),
                            contentUri = Uri.parse(content),
                            albumArtUri = item.optString("albumArtUri")
                                .takeIf(String::isNotBlank)?.let(Uri::parse),
                            folder = item.optString("folder", UnknownFolder),
                            systemSound = item.optBoolean("systemSound", false),
                            dateModified = item.optLong("dateModified", 0L),
                            albumArtist = normalizeArtistName(item.optString("albumArtist")),
                        ),
                    )
                }
            }
        }.getOrNull()?.let(::withAlbumArtistFallback)
    }

    private fun writeCache(songs: List<Song>) {
        val file = cacheFile()
        runCatching {
            file.parentFile?.mkdirs()
            val root = JSONObject()
                .put("version", CACHE_VERSION)
                .put("savedAt", System.currentTimeMillis())
                .put("songs", JSONArray().apply {
                    songs.forEach { song ->
                        put(
                            JSONObject()
                                .put("id", song.id)
                                .put("title", song.title)
                                .put("artist", normalizeArtistName(song.artist))
                                .put("albumArtist", normalizeArtistName(song.albumArtist))
                                .put("album", song.album)
                                .put("duration", song.duration)
                                .put("contentUri", song.contentUri.toString())
                                .put("albumArtUri", song.albumArtUri?.toString().orEmpty())
                                .put("folder", song.folder)
                                .put("systemSound", song.systemSound)
                                .put("dateModified", song.dateModified),
                        )
                    }
                })
            val atomic = AtomicFile(file)
            val output = atomic.startWrite()
            try {
                output.write(root.toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
                atomic.finishWrite(output)
            } catch (error: Exception) {
                atomic.failWrite(output)
                throw error
            }
        }
    }

    private fun cacheFile(): File = File(appContext.filesDir, "library/local-songs-v2.json")

    private fun looksLikeSystemSound(title: String, artist: String): Boolean {
        val name = title.lowercase()
        if (SystemSoundHints.none { name.contains(it) }) return false
        val author = artist.lowercase()
        return author.isBlank() || author == Anonymous ||
            author.contains("xiaomi") || author.contains("miui")
    }

    private companion object {
        const val CACHE_VERSION = 3
        const val ALBUM_ARTIST_COLUMN = "album_artist"
        const val UnknownFolder = "Otras"
        const val Anonymous = "<unknown>"
        val SystemSoundHints = listOf(
            "alarm", "alarma", "ringtone", "timbre", "notification", "notificaci", "miui",
        )
    }
}
