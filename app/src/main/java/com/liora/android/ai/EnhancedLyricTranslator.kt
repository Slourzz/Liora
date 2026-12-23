package com.liora.android.ai

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.liora.android.data.model.LyricLine
import java.io.File
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class LyricAiAnnotation(
    val lineIndex: Int,
    val translationEs: String?,
    val romanization: String?,
)

class EnhancedLyricTranslator(
    context: Context,
    private val modelManager: EnhancedTranslationModelManager,
) {
    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.filesDir, "lyrics_ai_cache")
    private val inferenceDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "LioraGemma3Lyrics").apply {
            priority = Thread.NORM_PRIORITY - 1
        }
    }.asCoroutineDispatcher()
    private val inferenceMutex = Mutex()

    private val languageIdentifier = LanguageIdentification.getClient(
        LanguageIdentificationOptions.Builder()
            .setConfidenceThreshold(0.65f)
            .build()
    )

    suspend fun translateAndRomanizeToSpanish(
        trackId: String,
        lines: List<LyricLine>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Map<Int, LyricAiAnnotation> {
        if (lines.isEmpty() || !modelManager.isModelReady()) {
            Log.i(
                "LioraTraduce",
                "Omitido: lines=${lines.size}, ready=${modelManager.isModelReady()}",
            )
            return emptyMap()
        }

        // 1. Caché local: carga instantánea en reproducciones posteriores
        readCache(trackId)?.let { cached ->
            Log.i("LioraTraduce", "Cache hit para $trackId (${cached.size} líneas)")
            onProgress(lines.size, lines.size)
            return cached
        }

        // 2. Filtro verso por verso: ignora español y metadatos ya existentes
        val pendingLines = filterForeignLines(lines)
        Log.i(
            "LioraTraduce",
            "Líneas pendientes para $trackId: ${pendingLines.size}/${lines.size}",
        )
        if (pendingLines.isEmpty()) {
            Log.i("LioraTraduce", "No hay líneas pendientes para traducir (todas filtradas)")
            return emptyMap()
        }

        onProgress(0, pendingLines.size)

        // 3. Inferencia secuencial con MediaPipe LlmInference
        return try {
            inferenceMutex.withLock {
                readCache(trackId)?.let { return@withLock it }

                withContext(inferenceDispatcher) {
                    runGemmaBatches(pendingLines) { processed ->
                        onProgress(processed, pendingLines.size)
                    }
                }.also { result ->
                    Log.i(
                        "LioraTraduce",
                        "Traducción completada para $trackId: ${result.size} anotaciones",
                    )
                    if (result.isNotEmpty()) {
                        writeCache(trackId, result)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("LioraTraduce", "Error crítico en translateAndRomanizeToSpanish", e)
            throw e
        }
    }

    private suspend fun detectLanguage(text: String): String =
        suspendCancellableCoroutine { continuation ->
            languageIdentifier.identifyLanguage(text)
                .addOnSuccessListener { code ->
                    if (continuation.isActive) {
                        continuation.resume(code.orEmpty().ifBlank { "und" })
                    }
                }
                .addOnFailureListener {
                    if (continuation.isActive) {
                        continuation.resume("und")
                    }
                }
        }

    private suspend fun filterForeignLines(lines: List<LyricLine>): List<PendingLine> {
        val pending = mutableListOf<PendingLine>()

        lines.forEachIndexed { index, line ->
            val clean = line.text.trim()
            if (clean.length < 2) return@forEachIndexed

            val hasTranslation = !line.translation.isNullOrBlank()
            val needsRomanization =
                containsNonLatinScript(clean) && line.transliteration.isNullOrBlank()
            if (hasTranslation && !needsRomanization) return@forEachIndexed

            val lang = runCatching {
                detectLanguage(clean)
            }.getOrDefault("und")

            if (lang == "es" && !needsRomanization) {
                return@forEachIndexed
            }

            pending += PendingLine(
                index = index,
                text = clean,
                needsRomanization = needsRomanization,
            )
        }

        return pending
    }

    private fun runGemmaBatches(
        pendingLines: List<PendingLine>,
        onBatchDone: (processedCount: Int) -> Unit,
    ): Map<Int, LyricAiAnnotation> {
        val results = mutableMapOf<Int, LyricAiAnnotation>()

        Log.i("LioraTraduce", "Inicializando MediaPipe LlmInference con ${modelManager.modelFile.absolutePath}...")
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelManager.modelFile.absolutePath)
            .setMaxTokens(1024)
            .build()

        val llmInference = LlmInference.createFromOptions(appContext, options)
        Log.i("LioraTraduce", "MediaPipe LlmInference inicializado. Procesando ${pendingLines.size} líneas...")

        try {
            var processed = 0
            for ((batchIndex, batch) in pendingLines.chunked(BATCH_SIZE).withIndex()) {
                val userPrompt = buildBatchPrompt(batch)
                val fullPrompt = "<start_of_turn>user\n$SYSTEM_PROMPT\n\nVersos a traducir:\n$userPrompt<end_of_turn>\n<start_of_turn>model\n"
                Log.i("LioraTraduce", "Enviando batch MediaPipe ${batchIndex + 1} (${batch.size} líneas)...")
                val reply = llmInference.generateResponse(fullPrompt)
                Log.i("LioraTraduce", "Respuesta batch MediaPipe ${batchIndex + 1}: $reply")
                parseBatchReply(batch, reply, results)
                processed += batch.size
                onBatchDone(processed)
            }
        } finally {
            runCatching { llmInference.close() }
        }

        return results
    }

    private fun buildBatchPrompt(batch: List<PendingLine>): String = buildString {
        batch.forEach { item ->
            appendLine(item.text)
        }
    }

    private fun parseBatchReply(
        batch: List<PendingLine>,
        rawReply: String,
        out: MutableMap<Int, LyricAiAnnotation>,
    ) {
        val replyLines = rawReply.lineSequence()
            .map { it.trim() }
            .filter { line ->
                line.isNotBlank() &&
                        !line.startsWith("Sure", ignoreCase = true) &&
                        !line.startsWith("Here", ignoreCase = true) &&
                        !line.startsWith("I am not", ignoreCase = true) &&
                        !line.contains("copyright", ignoreCase = true)
            }
            .map { line ->
                line.replace(Regex("""^([-*•]|\d+[:.)])\s*"""), "")
            }
            .filter { it.isNotBlank() }
            .toList()

        batch.forEachIndexed { idx, target ->
            val translatedText = replyLines.getOrNull(idx)?.trim()
            val translation = translatedText?.takeIf {
                it.isNotBlank() &&
                        !it.equals(target.text, ignoreCase = true)
            }

            if (translation != null) {
                out[target.index] = LyricAiAnnotation(
                    lineIndex = target.index,
                    translationEs = translation,
                    romanization = null,
                )
            }
        }
    }

    private fun containsNonLatinScript(text: String): Boolean =
        text.any { ch ->
            ch.isLetter() && Character.UnicodeScript.of(ch.code) !in setOf(
                Character.UnicodeScript.LATIN,
                Character.UnicodeScript.COMMON,
                Character.UnicodeScript.INHERITED,
            )
        }

    private fun cacheFileFor(trackId: String): File {
        val safeName = trackId.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
        return File(cacheDir, "$safeName.json")
    }

    private fun readCache(trackId: String): Map<Int, LyricAiAnnotation>? {
        val file = cacheFileFor(trackId)
        if (!file.exists()) return null
        return runCatching {
            val array = JSONArray(file.readText())
            buildMap(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val idx = obj.getInt("i")
                    put(
                        idx,
                        LyricAiAnnotation(
                            lineIndex = idx,
                            translationEs = obj.optString("t").takeIf { it.isNotEmpty() },
                            romanization = obj.optString("r").takeIf { it.isNotEmpty() },
                        )
                    )
                }
            }
        }.getOrNull()
    }

    private fun writeCache(trackId: String, annotations: Map<Int, LyricAiAnnotation>) {
        runCatching {
            cacheDir.mkdirs()
            val array = JSONArray()
            annotations.values.forEach { item ->
                array.put(
                    JSONObject().apply {
                        put("i", item.lineIndex)
                        if (item.translationEs != null) put("t", item.translationEs)
                        if (item.romanization != null) put("r", item.romanization)
                    }
                )
            }
            cacheFileFor(trackId).writeText(array.toString())
        }
    }

    private data class PendingLine(
        val index: Int,
        val text: String,
        val needsRomanization: Boolean,
    )

    companion object {
        private const val BATCH_SIZE = 12
        private const val SYSTEM_PROMPT = """
        You are a professional lyric translation engine.

        YOUR TASK:
        Translate every input lyric line into natural, accurate and fluent Spanish.

        TRANSLATION QUALITY:
        - Never translate mechanically or word for word.
        - Every translation must sound as if the lyric had originally been written in Spanish by a native Spanish-speaking songwriter.
        - Preserve the original meaning, essence, emotion, atmosphere, intention and artistic identity.
        - Understand metaphors, idioms, expressions and figurative language before translating.
        - Adapt expressions naturally to Spanish without changing the author's intended meaning.
        - Maintain the emotional weight and poetic character of each verse.
        - Choose words and sentence structures that sound natural when read or sung in Spanish.
        - Preserve ambiguity, double meanings and poetic nuances whenever possible.
        - Avoid awkward phrasing, unnatural grammar and machine-like translations.
        - Do not sacrifice meaning to force rhymes or rhythm.
        - Never invent interpretations or change the author's message.

        TRANSLATION PRINCIPLE:
        The goal is not to translate individual words.
        The goal is to communicate exactly what the original verse expresses, with the same essence and emotion, as naturally as if it had been written in Spanish from the beginning.

        OUTPUT RULES:
        - Return exactly one translated line for every input line.
        - Maintain the exact original order.
        - Never merge, split, omit or rearrange lines.
        - Do not include the original lyrics.
        - Do not add explanations, introductions or comments.
        - Do not use Markdown, bullet points or numbering.
        - Do not add empty lines between translations.
        - Output ONLY the translated lines.
    """
    }
}