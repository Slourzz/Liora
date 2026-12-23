package com.liora.android.automix.analysis

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object AutomixModels {

    class Model(val fileName: String, val bytes: Long, val sha256: String)

    private const val RELEASE_URL =
        "https://github.com/kushagrasinghx/BitChord/releases/latest/download/model_"

    val BEAT = Model(
        fileName = "beat_this_final0_q8.onnx",
        bytes = 23_138_816L,
        sha256 = "7801f9c1adfd5ff193f37ececa3320bf1fda1ddee2bf7de341cea4c25ffd0acd",
    )

    val VOCALS = Model(
        fileName = "vocals_umxhq_int8.onnx",
        bytes = 9_054_206L,
        sha256 = "a2be987b55a29bc149d3a6ae99b08175d81f85ee292a8ea21f96c3a473bc94cb",
    )

    private val ALL = listOf(BEAT, VOCALS)
    val totalBytes: Long = ALL.sumOf { it.bytes }

    sealed interface State {
        data object Ready : State
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object Failed : State
    }

    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state.asStateFlow()

    private const val TAG = "LioraAutomixModels"
    private const val RETRY_AFTER_MS = 2 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    @Volatile private var modelsDir: File? = null
    private var job: Job? = null
    private var failedAt = 0L

    fun install(context: Context, autoDownload: Boolean = false) {
        synchronized(lock) {
            if (modelsDir == null) {
                modelsDir = File(context.applicationContext.filesDir, "automix_models").apply { mkdirs() }
            }
        }
        if (ALL.all(::isPresent)) {
            _state.value = State.Ready
        } else if (autoDownload) {
            request(force = false)
        }
    }

    fun path(model: Model): String {
        val file = fileFor(model) ?: throw FileNotFoundException("AutomixModels.install no fue llamado")
        if (isPresent(model)) return file.absolutePath
        request(force = false)
        throw FileNotFoundException("${model.fileName} aún no se ha descargado")
    }

    fun download() = request(force = true)

    fun delete(): Boolean {
        synchronized(lock) {
            if (job?.isActive == true) return false
            for (model in ALL) {
                fileFor(model)?.let { file ->
                    file.delete()
                    File(file.parentFile, "${model.fileName}.part").delete()
                }
            }
            failedAt = 0L
            _state.value = State.Missing
        }
        return true
    }

    private fun fileFor(model: Model): File? = modelsDir?.let { File(it, model.fileName) }

    private fun isPresent(model: Model): Boolean = fileFor(model)?.length() == model.bytes

    private fun request(force: Boolean) {
        synchronized(lock) {
            if (modelsDir == null || job?.isActive == true) return
            if (ALL.all(::isPresent)) {
                _state.value = State.Ready
                return
            }
            if (!force && failedAt != 0L && SystemClock.elapsedRealtime() - failedAt < RETRY_AFTER_MS) return
            job = scope.launch { fetchMissing() }
        }
    }

    private fun fetchMissing() {
        val missing = ALL.filterNot(::isPresent)
        val total = missing.sumOf { it.bytes }.toFloat()
        var done = 0L
        _state.value = State.Downloading(0f)
        try {
            for (model in missing) {
                fetch(model) { read ->
                    _state.value = State.Downloading(((done + read) / total).coerceIn(0f, 1f))
                }
                done += model.bytes
            }
            synchronized(lock) { failedAt = 0L }
            _state.value = State.Ready
            Log.i(TAG, "Modelos ONNX de AutoMix listos")
        } catch (e: Exception) {
            Log.w(TAG, "Error descargando modelos ONNX", e)
            synchronized(lock) { failedAt = SystemClock.elapsedRealtime() }
            _state.value = State.Failed
        }
    }

    private fun fetch(model: Model, progress: (Long) -> Unit) {
        val target = fileFor(model) ?: return
        val part = File(target.parentFile, "${model.fileName}.part")
        val url = URL(RELEASE_URL + model.fileName)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        try {
            if (conn.responseCode !in 200..299) {
                throw IOException("HTTP ${conn.responseCode} para ${model.fileName}")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var read = 0L
            conn.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        read += n
                        if (read > model.bytes) throw IOException("${model.fileName} excede el tamaño esperado")
                        if (read - lastReport >= 256 * 1024) {
                            lastReport = read
                            progress(read)
                        }
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (read != model.bytes || hash != model.sha256) {
                part.delete()
                throw IOException("${model.fileName} falló verificación ($read bytes, sha256 $hash)")
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                throw IOException("No se pudo mover ${model.fileName}")
            }
            progress(model.bytes)
        } finally {
            conn.disconnect()
        }
    }
}