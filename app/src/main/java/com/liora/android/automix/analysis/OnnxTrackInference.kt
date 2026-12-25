package com.liora.android.automix.analysis

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.roundToInt

data class NeuralTrackFeatures(
    val bpm: Float?,
    val bpmConfidence: Float,
    val beats: BeatGrid?,
    val downbeatsUs: LongArray,
    val vocalProbability: FloatArray,
)

object OnnxTrackInference {
    private const val BEAT_THIS_RATE = 22050
    private const val BEAT_THIS_FPS = 50.0 // 20 ms por frame

    fun runInference(
        beatSession: OrtSession?,
        vocalSession: OrtSession?,
        monoSamples: FloatArray,
        sampleRate: Int,
        windowStartUs: Long,
        targetHopUs: Long,
        targetFrameCount: Int,
    ): NeuralTrackFeatures {
        val resampled22k = resampleMono(monoSamples, sampleRate, BEAT_THIS_RATE)

        var detectedBpm: Float? = null
        var bpmConf = 0f
        var beatGrid: BeatGrid? = null
        var downbeats = longArrayOf()

        if (beatSession != null && resampled22k.isNotEmpty()) {
            val beatResult = inferBeatsAndDownbeats(beatSession, resampled22k, windowStartUs)
            detectedBpm = beatResult.first
            bpmConf = beatResult.second
            beatGrid = beatResult.third
            downbeats = beatResult.fourth
        }

        val vocalCurve = if (vocalSession != null && resampled22k.isNotEmpty()) {
            inferVocals(vocalSession, resampled22k, targetFrameCount)
        } else {
            FloatArray(0)
        }

        return NeuralTrackFeatures(
            bpm = detectedBpm,
            bpmConfidence = bpmConf,
            beats = beatGrid,
            downbeatsUs = downbeats,
            vocalProbability = vocalCurve,
        )
    }

    private fun inferBeatsAndDownbeats(
        session: OrtSession,
        audio22k: FloatArray,
        windowStartUs: Long,
    ): Quadruple<Float?, Float, BeatGrid?, LongArray> {
        val env = AutomixModelManager.getEnvironment()
        val inputName = session.inputNames.first()
        // Forma estándar [batch=1, samples] (si tu modelo espera espectrograma Mel, se adapta aquí)
        val shape = longArrayOf(1L, audio22k.size.toLong())
        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(audio22k), shape)

        return tensor.use { inputTensor ->
            session.run(mapOf(inputName to inputTensor)).use { outputs ->
                val beatLogits = extract1DFloatArray(outputs[0].value)
                val downbeatLogits = if (outputs.size() > 1) {
                    extract1DFloatArray(outputs[1].value)
                } else {
                    FloatArray(0)
                }

                val beats = pickPeaks(beatLogits, windowStartUs, threshold = 0.5f)
                val downbeats = pickPeaks(downbeatLogits, windowStartUs, threshold = 0.5f)
                val (bpm, conf) = estimateBpmFromBeats(beats.timesUs)
                Quadruple(bpm, conf, beats, downbeats.timesUs)
            }
        }
    }

    private fun inferVocals(
        session: OrtSession,
        audio22k: FloatArray,
        targetFrameCount: Int,
    ): FloatArray {
        val env = AutomixModelManager.getEnvironment()
        val inputName = session.inputNames.first()
        val shape = longArrayOf(1L, audio22k.size.toLong())
        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(audio22k), shape)

        return tensor.use { inputTensor ->
            session.run(mapOf(inputName to inputTensor)).use { outputs ->
                val rawProbs = extract1DFloatArray(outputs[0].value)
                    .map { sigmoid(it) }
                    .toFloatArray()
                resampleCurve(rawProbs, targetFrameCount)
            }
        }
    }

    private fun pickPeaks(
        logits: FloatArray,
        windowStartUs: Long,
        threshold: Float,
    ): BeatGrid {
        val times = ArrayList<Long>()
        val confs = ArrayList<Float>()
        val minDistanceFrames = (BEAT_THIS_FPS * 0.22).roundToInt() // Máx ~270 BPM
        var lastPeak = -minDistanceFrames

        for (i in 1 until logits.lastIndex) {
            val p = sigmoid(logits[i])
            if (p >= threshold && p >= sigmoid(logits[i - 1]) && p > sigmoid(logits[i + 1])) {
                if (i - lastPeak >= minDistanceFrames) {
                    val timeUs = windowStartUs + ((i / BEAT_THIS_FPS) * 1_000_000.0).toLong()
                    times.add(timeUs)
                    confs.add(p)
                    lastPeak = i
                }
            }
        }
        return BeatGrid(times.toLongArray(), confs.toFloatArray())
    }

    private fun estimateBpmFromBeats(timesUs: LongArray): Pair<Float?, Float> {
        if (timesUs.size < 4) return null to 0f
        val intervals = DoubleArray(timesUs.size - 1) { (timesUs[it + 1] - timesUs[it]) / 1_000_000.0 }
        val sorted = intervals.sorted()
        val medianSec = sorted[sorted.size / 2]
        if (medianSec <= 0.1) return null to 0f
        val bpm = (60.0 / medianSec).toFloat()
        // Confianza basada en qué tan consistentes son los intervalos respecto a la mediana
        val inliers = intervals.count { kotlin.math.abs(it - medianSec) / medianSec < 0.05 }
        val confidence = (inliers.toFloat() / intervals.size).coerceIn(0f, 1f)
        return bpm to confidence
    }

    private fun resampleMono(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (srcRate == dstRate || input.isEmpty()) return input
        val ratio = srcRate.toDouble() / dstRate
        val outLen = (input.size / ratio).toInt()
        return FloatArray(outLen) { i ->
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, input.lastIndex)
            val frac = (pos - idx).toFloat()
            val next = (idx + 1).coerceAtMost(input.lastIndex)
            input[idx] * (1f - frac) + input[next] * frac
        }
    }

    private fun resampleCurve(src: FloatArray, targetLen: Int): FloatArray {
        if (src.isEmpty() || targetLen <= 0) return FloatArray(0)
        if (src.size == targetLen) return src
        return FloatArray(targetLen) { i ->
            val idx = ((i.toDouble() / targetLen) * src.size).toInt().coerceIn(0, src.lastIndex)
            src[idx]
        }
    }

    private fun sigmoid(x: Float): Float = (1f / (1f + exp(-x)))

    @Suppress("UNCHECKED_CAST")
    private fun extract1DFloatArray(value: Any?): FloatArray = when (value) {
        is FloatArray -> value
        is Array<*> -> (value.firstOrNull() as? FloatArray) ?: FloatArray(0)
        else -> FloatArray(0)
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}