package com.liora.android.data.lyrics

import android.content.Context
import android.util.Log
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.liora.android.ai.EnhancedTranslationRuntime
import com.liora.android.data.model.LyricLine
import com.liora.android.data.model.Song
import com.liora.android.data.prefs.LioraPrefs
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.charset.StandardCharsets
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * En qué punto va la traducción de la letra.
 */
sealed interface LyricsTranslationProgress {
    /** Se está traduciendo: [done] líneas de [total]. */
    data class Translating(val done: Int, val total: Int) : LyricsTranslationProgress
}

/** Resultado completo con traducción y romanización alineadas con cada verso. */
data class LyricsTranslationBatchResult(
    val translations: List<String>,
    val transliterations: List<String?>,
    /**
     * Traducción de las voces en off / coros de fondo (`background`) de cada
     * línea, en el mismo orden: `backgroundTranslations[linea][fondo]`.
     */
    val backgroundTranslations: List<List<String>> = emptyList(),
)

class LyricsTranslationRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = LioraPrefs(appContext)
    private val cacheDirectory = File(appContext.filesDir, "letras/traducciones")

    /**
     * Traduce [lines] al idioma [target] y devuelve el texto traducido de cada
     * línea, en el mismo orden.
     */
    suspend fun translate(
        song: Song,
        lines: List<LyricLine>,
        target: String,
        onProgress: (LyricsTranslationProgress) -> Unit = {},
    ): List<String> = translateWithTransliteration(
        song = song,
        lines = lines,
        target = target,
        onProgress = onProgress,
    ).translations

    /**
     * Traduce y romaniza [lines]:
     * - Si "Traducción mejorada" está activa y Gemma 3 1B está descargado,
     *   procesa localmente al español omitiendo versos que ya estén en español.
     * - Si está desactivada (o el modelo aún no se descarga), usa Unison.
     */
    suspend fun translateWithTransliteration(
        song: Song,
        lines: List<LyricLine>,
        target: String,
        onProgress: (LyricsTranslationProgress) -> Unit = {},
    ): LyricsTranslationBatchResult = withContext(Dispatchers.IO) {
        val texts = lines.map { it.text.trim() }
        if (texts.none { it.isNotEmpty() }) {
            return@withContext LyricsTranslationBatchResult(
                translations = emptyList(),
                transliterations = emptyList(),
            )
        }

        val runtime = EnhancedTranslationRuntime.get(appContext)
        val useEnhanced = prefs.lyricsEnhancedTranslation && runtime.modelManager.isModelReady()
        Log.i("LioraTraduce", "translateWithTransliteration: useEnhanced=$useEnhanced (pref=${prefs.lyricsEnhancedTranslation}, ready=${runtime.modelManager.isModelReady()})")

        if (useEnhanced) {
            onProgress(LyricsTranslationProgress.Translating(0, texts.size))
            val trackKey = "${song.id}_${fingerprint(texts)}"
            val annotations = runtime.translator.translateAndRomanizeToSpanish(
                trackId = trackKey,
                lines = lines,
            ) { done, total ->
                onProgress(LyricsTranslationProgress.Translating(done, total))
            }
            onProgress(LyricsTranslationProgress.Translating(texts.size, texts.size))

            // Si un verso ya estaba en español, se conserva el original (igual que Unison)
            val translations = List(lines.size) { index ->
                annotations[index]?.translationEs
                    ?: lines[index].translation
                    ?: lines[index].text
            }
            val transliterations = List(lines.size) { index ->
                annotations[index]?.romanization
                    ?: lines[index].transliteration
            }
            return@withContext LyricsTranslationBatchResult(
                translations = translations,
                transliterations = transliterations,
            )
        }

        Log.i("LioraTraduce", "Ejecutando traductor estándar (ML Kit / Unison)...")

        // Flujo estándar con ML Kit / Unison cuando "Traducción mejorada" está desactivada
        readCache(song, target, texts)?.let { cached ->
            return@withContext LyricsTranslationBatchResult(
                translations = cached,
                transliterations = lines.map { it.transliteration },
                backgroundTranslations = translateBackgroundTexts(lines, target),
            )
        }

        // Las voces en off / coros de fondo también se traducen: se recogen
        // junto a los versos para que toda la letra quede en el idioma final.
        val (backgroundSlots, backgroundTexts, groupedBackgrounds) = collectBackgroundTexts(lines)

        onProgress(LyricsTranslationProgress.Translating(0, texts.size))
        val translated = translateTexts(texts, target)
        val backgroundFlattened = if (backgroundTexts.isEmpty()) {
            emptyList()
        } else {
            translateTexts(backgroundTexts, target)
        }
        onProgress(LyricsTranslationProgress.Translating(texts.size, texts.size))

        writeCache(song, target, texts, translated)

        LyricsTranslationBatchResult(
            translations = translated,
            transliterations = lines.map { it.transliteration },
            backgroundTranslations = groupBackgroundTranslations(
                backgroundSlots,
                backgroundFlattened,
                groupedBackgrounds,
            ),
        )
    }

    /**
     * Recoge los textos de las voces en off / coros de fondo (`background`) y
     * devuelve sus posiciones, sus textos planos y el mapa vacío por línea.
     */
    private fun collectBackgroundTexts(
        lines: List<LyricLine>,
    ): Triple<List<Pair<Int, Int>>, List<String>, List<MutableList<String>>> {
        val slots = mutableListOf<Pair<Int, Int>>()
        val texts = mutableListOf<String>()
        val grouped = lines.map { line -> MutableList(line.background.size) { "" } }
        lines.forEachIndexed { lineIndex, line ->
            line.background.forEachIndexed { bgIndex, background ->
                val text = background.text.trim()
                if (text.isNotEmpty()) {
                    slots += lineIndex to bgIndex
                    texts += text
                }
            }
        }
        return Triple(slots, texts, grouped)
    }

    /** Reparte las traducciones planas de fondo en su línea y posición. */
    private fun groupBackgroundTranslations(
        slots: List<Pair<Int, Int>>,
        flattened: List<String>,
        grouped: List<MutableList<String>>,
    ): List<List<String>> {
        slots.forEachIndexed { position, (lineIndex, bgIndex) ->
            if (lineIndex in grouped.indices && bgIndex in grouped[lineIndex].indices) {
                grouped[lineIndex][bgIndex] = flattened.getOrElse(position) { "" }
            }
        }
        return grouped
    }

    /** Traduce las voces en off de una letra ya cacheada. */
    private suspend fun translateBackgroundTexts(
        lines: List<LyricLine>,
        target: String,
    ): List<List<String>> {
        val (slots, texts, grouped) = collectBackgroundTexts(lines)
        if (texts.isEmpty()) return emptyList()
        return groupBackgroundTranslations(slots, translateTexts(texts, target), grouped)
    }

    /**
     * Traduce [texts] con ML Kit y completa con Unison lo que quede en blanco,
     * para que ninguna línea se quede en el idioma original.
     */
    private suspend fun translateTexts(texts: List<String>, target: String): List<String> = try {
        // ML Kit traduce mejor en lotes y con el idioma de origen real: si la
        // letra no está en inglés, fijar inglés deja líneas sin traducir.
        val mlkitResults = withTimeoutOrNull(MlKitTimeoutMs) {
            requestMlKitTranslation(texts, TranslateLanguage.SPANISH)
        } ?: emptyList()

        val missing = texts.indices.filter { mlkitResults.getOrNull(it).isNullOrBlank() }
        if (missing.isEmpty()) {
            mlkitResults.mapIndexed { index, value -> value.ifBlank { texts[index] } }
        } else {
            Log.i("LioraTraduce", "ML Kit dejó ${missing.size} líneas; se piden a Unison...")
            val fallback = runCatching {
                requestTranslation(missing.map { texts[it] }, target)
            }.getOrDefault(emptyList())
            val merged = mlkitResults.mapIndexed { index, value ->
                value.ifBlank { texts.getOrElse(index) { "" } }
            }.toMutableList()
            missing.forEachIndexed { position, index ->
                merged[index] = fallback.getOrNull(position)?.takeIf { it.isNotBlank() }
                    ?: texts[index]
            }
            merged
        }
    } catch (e: Exception) {
        Log.w("LioraTraduce", "Excepción en ML Kit (${e.message}), usando Unison...", e)
        requestTranslation(texts, target)
    }

    private suspend fun requestMlKitTranslation(
        lines: List<String>,
        targetLangCode: String = TranslateLanguage.SPANISH,
    ): List<String> {
        val sourceLanguage = detectSourceLanguage(lines)
        if (sourceLanguage.equals(targetLangCode, ignoreCase = true)) {
            // La letra ya está en el idioma destino: no se toca.
            Log.i("LioraTraduce", "La letra ya está en $targetLangCode; no se traduce.")
            return lines
        }
        return suspendCancellableCoroutine { continuation ->
            Log.i("LioraTraduce", "Iniciando traducción con ML Kit (${lines.size} líneas)...")

            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceLanguage)
                .setTargetLanguage(targetLangCode)
                .build()
            val translator = Translation.getClient(options)
            val conditions = DownloadConditions.Builder().build()

            translator.downloadModelIfNeeded(conditions)
                .addOnSuccessListener {
                    Log.i("LioraTraduce", "Modelo ML Kit listo. Traduciendo versos...")
                    if (lines.isEmpty()) {
                        if (continuation.isActive) continuation.resume(emptyList())
                        return@addOnSuccessListener
                    }
                    val results = MutableList(lines.size) { "" }
                    // Traducir en lotes reduce las llamadas y evita que el tiempo
                    // deje a la letra a medias: un lote son varias líneas unidas
                    // con saltos de línea, que el traductor respeta.
                    val batches = lines.indices.chunked(TranslateBatchSize)
                    val totalBatches = batches.size
                    var completedBatches = 0

                    fun finish() {
                        if (continuation.isActive) {
                            Log.i("LioraTraduce", "Traducción ML Kit completada exitosamente")
                            continuation.resume(results)
                        }
                    }

                    fun completeBatch() {
                        completedBatches++
                        if (completedBatches == totalBatches) finish()
                    }

                    /*
                     * ML Kit no siempre respeta los saltos de línea del lote:
                     * a veces devuelve todo el lote como un solo párrafo. Si eso
                     * pasa, la traducción de varias líneas acabaría entera en
                     * la primera y el resto se quedaría sin traducir. Cuando el
                     * número de partes no coincide, se traduce verso a verso.
                     */
                    fun translateIndividually(batchIndices: List<Int>, position: Int) {
                        if (position >= batchIndices.size) {
                            completeBatch()
                            return
                        }
                        val index = batchIndices[position]
                        val line = lines[index]
                        if (line.isBlank()) {
                            results[index] = line
                            translateIndividually(batchIndices, position + 1)
                            return
                        }
                        translator.translate(line)
                            .addOnSuccessListener { text ->
                                results[index] = text.trim()
                                translateIndividually(batchIndices, position + 1)
                            }
                            .addOnFailureListener { err ->
                                Log.w(
                                    "LioraTraduce",
                                    "Error traduciendo el verso ${index + 1} con ML Kit: ${err.message}",
                                )
                                // Se deja en blanco: el llamador lo reintentará con Unison.
                                results[index] = ""
                                translateIndividually(batchIndices, position + 1)
                            }
                    }

                    batches.forEach { batchIndices ->
                        val joined = batchIndices.joinToString("\n") { lines[it] }
                        if (joined.isBlank()) {
                            batchIndices.forEach { results[it] = lines[it] }
                            completeBatch()
                            return@forEach
                        }
                        translator.translate(joined)
                            .addOnSuccessListener { translatedText ->
                                val parts = translatedText.split('\n')
                                if (parts.size == batchIndices.size) {
                                    batchIndices.forEachIndexed { position, index ->
                                        results[index] = parts.getOrNull(position)?.trim().orEmpty()
                                    }
                                    completeBatch()
                                } else {
                                    Log.w(
                                        "LioraTraduce",
                                        "ML Kit devolvió ${parts.size} líneas para " +
                                            "${batchIndices.size} versos; traduciendo uno a uno",
                                    )
                                    translateIndividually(batchIndices, 0)
                                }
                            }
                            .addOnFailureListener { err ->
                                Log.w("LioraTraduce", "Error traduciendo lote con ML Kit: ${err.message}")
                                // Se deja en blanco: el llamador lo reintentará con Unison.
                                batchIndices.forEach { results[it] = "" }
                                completeBatch()
                            }
                    }
                }
                .addOnFailureListener { exception ->
                    Log.e("LioraTraduce", "Error descargando o preparando modelo ML Kit", exception)
                    if (continuation.isActive) {
                        continuation.resume(emptyList())
                    }
                }
        }
    }

    /**
     * Detecta el idioma de la letra para no fijar inglés a la fuerza: una
     * canción que no está en inglés quedaría sin traducir con el modelo
     * inglés→español.
     */
    private suspend fun detectSourceLanguage(lines: List<String>): String {
        val sample = lines.filter { it.isNotBlank() }.joinToString(" ").take(400)
        if (sample.isBlank()) return TranslateLanguage.ENGLISH
        val detected = runCatching {
            suspendCancellableCoroutine { continuation ->
                val identifier = LanguageIdentification.getClient(
                    LanguageIdentificationOptions.Builder()
                        .setConfidenceThreshold(0.4f)
                        .build()
                )
                identifier.identifyLanguage(sample)
                    .addOnSuccessListener { code ->
                        if (continuation.isActive) {
                            continuation.resume(
                                code?.takeIf { it.isNotBlank() && it != "und" }
                                    ?: TranslateLanguage.ENGLISH,
                            )
                        }
                    }
                    .addOnFailureListener {
                        if (continuation.isActive) continuation.resume(TranslateLanguage.ENGLISH)
                    }
            }
        }.getOrDefault(TranslateLanguage.ENGLISH)
        return TranslateLanguage.fromLanguageTag(detected) ?: TranslateLanguage.ENGLISH
    }

    // ------------------------------------------------------------- petición

    private fun requestTranslation(lines: List<String>, target: String): List<String> {
        val endpoint = URI.create("$BaseUrl/translate").toURL()
        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = ConnectTimeoutMs
            readTimeout = ReadTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }

        try {
            val payload = JSONObject()
                .put("lines", JSONArray(lines))
                .put("to", target)
            connection.outputStream.use { output ->
                output.write(payload.toString().toByteArray(StandardCharsets.UTF_8))
            }

            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                throw LyricsTranslationException(reasonFor(status))
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return parseTranslation(body, lines)
        } catch (error: LyricsTranslationException) {
            throw error
        } catch (error: Exception) {
            throw LyricsTranslationException(NoConnectionMessage)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseTranslation(body: String, original: List<String>): List<String> {
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: throw LyricsTranslationException(InvalidResponseMessage)

        if (root.has("success") && !root.optBoolean("success", true)) {
            throw LyricsTranslationException(
                root.optString("error").takeIf { it.isNotBlank() } ?: InvalidResponseMessage,
            )
        }
        val data = root.optJSONObject("data") ?: root
        val array = data.optJSONArray("lines")
            ?: throw LyricsTranslationException(InvalidResponseMessage)

        val translated = mutableListOf<String>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            val text = item?.optString("translation").orEmpty()
            translated += if (text.isBlank()) original.getOrElse(index) { "" } else text
        }
        while (translated.size < original.size) {
            translated += original[translated.size]
        }
        return translated
    }

    private fun reasonFor(status: Int): String = when (status) {
        400 -> "El servicio no entendió la letra que le mandamos."
        413, 422 -> "La letra es demasiado larga para traducirla de una vez."
        429 -> "El servicio está recibiendo demasiadas peticiones. Inténtalo en un momento."
        502, 503, 504 -> "El servicio de traducción no está disponible ahora mismo."
        else -> "No se pudo traducir la letra (el servicio respondió $status)."
    }

    // ------------------------------------------------------------- guardado

    private fun cacheFile(song: Song, target: String) =
        File(cacheDirectory, "${song.id}_$target.json")

    private fun readCache(song: Song, target: String, texts: List<String>): List<String>? {
        val file = cacheFile(song, target)
        if (!file.isFile) return null
        val payload = runCatching { JSONObject(file.readText(StandardCharsets.UTF_8)) }
            .getOrNull() ?: return null
        if (payload.optInt("version", 0) != CacheVersion) return null
        if (payload.optInt("fingerprint", 0) != fingerprint(texts)) return null
        val array = payload.optJSONArray("lines") ?: return null
        if (array.length() != texts.size) return null
        return buildList {
            for (index in 0 until array.length()) add(array.optString(index))
        }
    }

    private fun writeCache(
        song: Song,
        target: String,
        texts: List<String>,
        translated: List<String>,
    ) {
        runCatching {
            cacheDirectory.mkdirs()
            val array = JSONArray().also { json ->
                translated.forEach { json.put(it) }
            }
            val payload = JSONObject()
                .put("version", CacheVersion)
                .put("songId", song.id)
                .put("language", target)
                .put("fingerprint", fingerprint(texts))
                .put("lines", array)
            cacheFile(song, target).writeText(payload.toString(), StandardCharsets.UTF_8)
        }
    }

    private fun fingerprint(texts: List<String>): Int = texts.fold(7) { acc, text ->
        acc * 31 + text.hashCode()
    }

    private companion object {
        const val CacheVersion = 2

        /** Tiempo máximo para el traductor de ML Kit antes de pasar a Unison. */
        const val MlKitTimeoutMs = 60_000L

        /** Líneas por lote al traducir con ML Kit. */
        const val TranslateBatchSize = 8

        const val BaseUrl = "https://unison.boidu.dev"
        const val ConnectTimeoutMs = 10_000
        const val ReadTimeoutMs = 20_000
        const val NoConnectionMessage =
            "No se pudo contactar con el servicio de traducción. Revisa la conexión."
        const val InvalidResponseMessage =
            "El servicio de traducción devolvió una respuesta que no se entiende."
    }
}

class LyricsTranslationException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)