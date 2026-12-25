package com.liora.android.automix.analysis

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

enum class AutomixOnnxModel(val fileName: String, val downloadUrl: String) {
    BEAT_THIS_SMALL(
        fileName = "beat_this_small.onnx",
        // Reemplaza con el mirror/release de tu repositorio o el de BitChord
        downloadUrl = "https://github.com/Slourzz/Liora/releases/download/models-v1/beat_this_small.onnx",
    ),
    VOCAL_TRACKER(
        fileName = "vocal_tracker.onnx",
        downloadUrl = "https://github.com/Slourzz/Liora/releases/download/models-v1/vocal_tracker.onnx",
    ),
}

object AutomixModelManager {
    private val env: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }
    private val sessions = mutableMapOf<AutomixOnnxModel, OrtSession>()
    private val mutex = Mutex()

    fun getEnvironment(): OrtEnvironment = env

    fun modelFile(context: Context, model: AutomixOnnxModel): File {
        val dir = File(context.filesDir, "automix_models").apply { mkdirs() }
        return File(dir, model.fileName)
    }

    suspend fun getOrLoadSession(
        context: Context,
        model: AutomixOnnxModel,
        autoDownload: Boolean = true,
    ): OrtSession? = mutex.withLock {
        sessions[model]?.let { return it }

        val file = modelFile(context, model)
        if (!file.exists() || file.length() == 0L) {
            if (!autoDownload) return null
            val downloaded = downloadModel(model.downloadUrl, file)
            if (!downloaded) return null
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val opts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(2)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                env.createSession(file.absolutePath, opts).also { sessions[model] = it }
            }.getOrNull()
        }
    }

    private suspend fun downloadModel(urlStr: String, target: File): Boolean =
        withContext(Dispatchers.IO) {
            val temp = File(target.parentFile, "${target.name}.tmp")
            runCatching {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                }
                if (conn.responseCode !in 200..299) return@runCatching false
                conn.inputStream.use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                }
                if (target.exists()) target.delete()
                temp.renameTo(target)
            }.getOrElse {
                temp.delete()
                false
            }
        }

    fun closeAll() {
        sessions.values.forEach { runCatching { it.close() } }
        sessions.clear()
    }
}