package com.liora.android.data.downloads

import com.liora.android.extensions.model.ProviderTrack
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lo que se está descargando ahora mismo.
 *
 * El servicio de descargas vive en el mismo proceso que la app, así que este
 * pequeño bus es el puente entre los dos: la pantalla de Descargas ve el
 * progreso en vivo y el servicio puede seguir bajando aunque la actividad ya
 * no esté delante.
 */
object DownloadBus {

    private val _active = MutableStateFlow<Map<String, ActiveDownload>>(emptyMap())
    val active = _active.asStateFlow()

    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress = _progress.asStateFlow()

    private val _activeCollections = MutableStateFlow<Set<String>>(emptySet())
    val activeCollections = _activeCollections.asStateFlow()

    /** Mensajes para el snackbar: terminó una canción, falló, se canceló… */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages = _messages.asSharedFlow()

    /** Avisa de que el historial guardado cambió y hay que releerlo. */
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    val changes = _changes.asSharedFlow()

    fun addTasks(tasks: Collection<ActiveDownload>) {
        _active.value = _active.value + tasks.associateBy(ActiveDownload::key)
        _progress.value = _progress.value + tasks.associate { task -> task.key to 0f }
    }

    fun updateProgress(key: String, value: Float) {
        _progress.value = _progress.value + (key to value.coerceIn(0f, 1f))
    }

    fun removeTask(key: String) {
        _active.value = _active.value - key
        _progress.value = _progress.value - key
    }

    fun removeTasks(keys: Collection<String>) {
        _active.value = _active.value - keys.toSet()
        _progress.value = _progress.value - keys.toSet()
    }

    fun addCollection(key: String) {
        _activeCollections.value = _activeCollections.value + key
    }

    fun removeCollection(key: String) {
        _activeCollections.value = _activeCollections.value - key
    }

    fun postMessage(message: String) {
        _messages.tryEmit(message)
    }

    fun notifyChanged() {
        _changes.tryEmit(Unit)
    }
}

/**
 * El encargo completo de una descarga.
 *
 * Viaja como JSON en el Intent del servicio: si Android tiene que recrear el
 * proceso, el servicio puede volver a empezar sin depender de la actividad.
 */
data class DownloadJob(
    val id: String,
    val collectionKey: String? = null,
    val album: String,
    val artist: String,
    val kind: DownloadKind,
    val isCollection: Boolean,
    val tracks: List<ProviderTrack>,
) {
    fun toJson(): String {
        val array = JSONArray()
        tracks.forEach { track ->
            array.put(
                JSONObject()
                    .put("id", track.id)
                    .put("title", track.title)
                    .put("artist", track.artist)
                    .put("album", track.album)
                    .put("durationMs", track.durationMs)
                    .put("artworkUrl", track.artworkUrl.orEmpty())
                    .put("providerId", track.providerId),
            )
        }
        return JSONObject()
            .put("id", id)
            .put("collectionKey", collectionKey.orEmpty())
            .put("album", album)
            .put("artist", artist)
            .put("kind", kind.name)
            .put("isCollection", isCollection)
            .put("tracks", array.toString())
            .toString()
    }

    companion object {
        fun fromJson(raw: String?): DownloadJob? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val json = JSONObject(raw)
                val tracksRaw = json.optString("tracks")
                val array = JSONArray(tracksRaw)
                val tracks = buildList {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val id = item.optString("id")
                        if (id.isBlank()) continue
                        add(
                            ProviderTrack(
                                id = id,
                                title = item.optString("title"),
                                artist = item.optString("artist"),
                                album = item.optString("album"),
                                durationMs = item.optLong("durationMs", 0L),
                                artworkUrl = item.optString("artworkUrl").ifBlank { null },
                                providerId = item.optString("providerId"),
                            ),
                        )
                    }
                }
                DownloadJob(
                    id = json.optString("id").ifBlank { tracks.firstOrNull()?.id.orEmpty() },
                    collectionKey = json.optString("collectionKey").ifBlank { null },
                    album = json.optString("album"),
                    artist = json.optString("artist"),
                    kind = runCatching {
                        DownloadKind.valueOf(json.optString("kind"))
                    }.getOrDefault(DownloadKind.SONG),
                    isCollection = json.optBoolean("isCollection", false),
                    tracks = tracks,
                )
            }.getOrNull()
        }
    }
}
