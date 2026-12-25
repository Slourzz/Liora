package com.liora.android.ai

import android.content.Context
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ModelDownloadState {
    data object NotDownloaded : ModelDownloadState
    data class Downloading(
        val progress: Float,
        val downloadedMb: Int,
        val totalMb: Int,
    ) : ModelDownloadState
    data class Ready(val sizeMb: Int) : ModelDownloadState
    data class Error(val message: String) : ModelDownloadState
}

class EnhancedTranslationModelManager(
    context: Context,
    private val httpClient: HttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modelsDir = File(context.filesDir, "ai_models")
    private var downloadJob: Job? = null

    val modelFile: File = File(modelsDir, MODEL_FILE_NAME)

    private val _state = MutableStateFlow<ModelDownloadState>(ModelDownloadState.NotDownloaded)
    val state: StateFlow<ModelDownloadState> = _state.asStateFlow()

    init {
        refreshState()
    }

    fun isModelReady(): Boolean =
        modelFile.exists() && modelFile.length() > MIN_VALID_BYTES

    fun refreshState(ignoreActiveJob: Boolean = false) {
        if (!ignoreActiveJob && downloadJob?.isActive == true) return
        _state.value = if (isModelReady()) {
            ModelDownloadState.Ready(sizeMb = (modelFile.length() / BYTES_PER_MB).toInt())
        } else {
            ModelDownloadState.NotDownloaded
        }
    }

    fun startDownload() {
        if (downloadJob?.isActive == true) return
        if (isModelReady()) {
            refreshState()
            return
        }

        downloadJob = scope.launch {
            modelsDir.mkdirs()
            val tempFile = File(modelsDir, "$MODEL_FILE_NAME.tmp")
            _state.value = ModelDownloadState.Downloading(0f, 0, APPROX_SIZE_MB)

            try {
                httpClient.prepareGet(MODEL_DOWNLOAD_URL).execute { response ->
                    if (!response.status.isSuccess()) {
                        throw IllegalStateException("Error HTTP ${response.status.value} al descargar")
                    }
                    val contentLen = response.contentLength() ?: -1L
                    val totalBytes = if (contentLen > 0L) contentLen else APPROX_SIZE_MB * BYTES_PER_MB
                    val channel = response.bodyAsChannel()
                    var downloadedBytes = 0L

                    tempFile.outputStream().use { out ->
                        val buffer = ByteArray(16 * 1024)
                        while (!channel.isClosedForRead) {
                            val read = channel.readAvailable(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            downloadedBytes += read

                            val progress = (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 0.99f)
                            _state.value = ModelDownloadState.Downloading(
                                progress = progress,
                                downloadedMb = (downloadedBytes / BYTES_PER_MB).toInt(),
                                totalMb = (totalBytes / BYTES_PER_MB).toInt(),
                            )
                        }
                    }
                }

                if (!tempFile.exists() || tempFile.length() <= MIN_VALID_BYTES) {
                    throw IllegalStateException("Archivo incompleto o vacío")
                }

                if (modelFile.exists()) modelFile.delete()
                if (!tempFile.renameTo(modelFile)) {
                    tempFile.copyTo(modelFile, overwrite = true)
                    tempFile.delete()
                }
                if (!isModelReady()) {
                    throw IllegalStateException("No se pudo guardar el modelo en almacenamiento interno")
                }
                refreshState(ignoreActiveJob = true)
            } catch (_: CancellationException) {
                tempFile.delete()
                _state.value = ModelDownloadState.NotDownloaded
            } catch (e: Exception) {
                tempFile.delete()
                _state.value = ModelDownloadState.Error(
                    e.localizedMessage ?: "Error al descargar el modelo"
                )
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    fun deleteModel() {
        cancelDownload()
        modelFile.delete()
        File(modelsDir, "$MODEL_FILE_NAME.tmp").delete()
        _state.value = ModelDownloadState.NotDownloaded
    }

    companion object {
        private const val MODEL_FILE_NAME = "gemma-2b-it-gpu-int4.bin"
        private const val MODEL_DOWNLOAD_URL =
            "https://github.com/Slourzz/Liora-Extensions/releases/download/gemma2b/gemma-2b-it-gpu-int4.bin"
        private const val APPROX_SIZE_MB = 584
        private const val BYTES_PER_MB = 1024L * 1024L
        private const val MIN_VALID_BYTES = 100L * BYTES_PER_MB
    }
}