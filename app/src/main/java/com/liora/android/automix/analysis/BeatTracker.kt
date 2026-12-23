/*
 * Adapted from Orchard / BitChord (AGPL-3.0) for Liora.
 * Copyright (C) 2026 SFG545, Kushagra Singh, and Liora Contributors.
 */
package com.liora.android.automix.analysis

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class BeatTracker(
    private val modelPath: () -> String = { AutomixModels.path(AutomixModels.BEAT) },
    private val inferenceThreads: () -> Int = { 2 },
) {
    data class Grid(
        val beats: List<Double>,
        val downbeats: List<Double>,
        val bpm: Double,
        val beatInterval: Double,
        val firstBeat: Double,
        val beatConfidence: Double,
    )

    @Volatile private var session: OrtSession? = null
    @Volatile private var sessionThreads = 0
    private val lock = Any()

    private fun session(): OrtSession? {
        val threads = inferenceThreads()
        session?.takeIf { sessionThreads == threads }?.let { return it }
        synchronized(lock) {
            session?.takeIf { sessionThreads == threads }?.let { return it }
            runCatching { session?.close() }
            session = null
            return runCatching {
                val path = File(modelPath()).absolutePath
                runCatching { open(path, threads, OrtSession.SessionOptions.OptLevel.ALL_OPT) }
                    .recoverCatching { open(path, threads, OrtSession.SessionOptions.OptLevel.BASIC_OPT) }
                    .getOrThrow()
                    .also {
                        session = it
                        sessionThreads = threads
                    }
            }.onFailure { Log.d(TAG, "BeatThis! no disponible: ${it.message}") }
                .getOrNull()
        }
    }

    private fun open(path: String, threads: Int, level: OrtSession.SessionOptions.OptLevel): OrtSession {
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads)
            setOptimizationLevel(level)
            setCPUArenaAllocator(false)
            setMemoryPatternOptimization(false)
        }
        return OrtEnvironment.getEnvironment().createSession(path, options)
    }

    fun track(pcm22k: FloatArray, offsetSeconds: Double = 0.0): Grid? {
        val spectrogram = MelSpectrogram.compute(pcm22k) ?: return null
        val active = session() ?: return null

        val beatLogits = FloatArray(spectrogram.frames)
        val downbeatLogits = FloatArray(spectrogram.frames)
        if (!infer(active, spectrogram, beatLogits, downbeatLogits)) return null

        val fps = MelSpectrogram.FRAME_RATE
        val beatFrames = pickPeaks(beatLogits)
        val beats = beatFrames.map { it / fps + offsetSeconds }
        if (beats.size < MIN_BEATS) return null

        val bpm = tempoFromBeats(beats)
        if (bpm <= 0.0) return null

        val downbeats = pickPeaks(downbeatLogits)
            .map { it / fps + offsetSeconds }
            .map { time -> beats.minByOrNull { abs(it - time) } ?: beats.first() }
            .distinct()
            .sorted()

        return Grid(
            beats = beats,
            downbeats = downbeats,
            bpm = bpm,
            beatInterval = 60.0 / bpm,
            firstBeat = beats.first(),
            beatConfidence = gridConfidence(
                beats,
                beatFrames.map { frame -> beatLogits.getOrElse(frame.roundToInt()) { 0f }.toDouble() },
            ),
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun infer(
        session: OrtSession,
        spectrogram: MelSpectrogram.Spectrogram,
        beatLogits: FloatArray,
        downbeatLogits: FloatArray,
    ): Boolean = runCatching {
        val env = OrtEnvironment.getEnvironment()
        val mels = spectrogram.mels
        val name = session.inputNames.first()
        val stride = CHUNK_FRAMES - 2 * BORDER_FRAMES

        var start = 0
        while (start < spectrogram.frames) {
            val length = min(CHUNK_FRAMES, spectrogram.frames - start)
            if (length <= 2 * BORDER_FRAMES && start > 0) break

            val chunk = spectrogram.values.copyOfRange(start * mels, (start + length) * mels)
            val shape = longArrayOf(1L, length.toLong(), mels.toLong())

            OnnxTensor.createTensor(env, FloatBuffer.wrap(chunk), shape).use { tensor ->
                session.run(mapOf(name to tensor)).use { outputs ->
                    val beat = (outputs[0].value as Array<FloatArray>)[0]
                    val downbeat = (outputs[1].value as Array<FloatArray>)[0]
                    val keepFrom = if (start == 0) 0 else BORDER_FRAMES
                    val keepTo = if (start + length >= spectrogram.frames) length else length - BORDER_FRAMES
                    for (index in keepFrom until keepTo) {
                        val target = start + index
                        if (target >= beatLogits.size) break
                        beatLogits[target] = beat[index]
                        downbeatLogits[target] = downbeat[index]
                    }
                }
            }
            if (start + length >= spectrogram.frames) break
            start += stride
        }
        true
    }.onFailure { Log.w(TAG, "Error en inferencia BeatThis!", it) }.getOrDefault(false)

    fun release() {
        synchronized(lock) {
            runCatching { session?.close() }
            session = null
            sessionThreads = 0
        }
    }

    companion object {
        private const val TAG = "LioraBeatTracker"
        const val CHUNK_FRAMES = 1500
        const val BORDER_FRAMES = 6
        private const val PEAK_WINDOW = 7
        private const val MIN_BEATS = 8
        private const val MIN_TEMPO = 40.0
        private const val MAX_TEMPO = 220.0

        private fun median(values: List<Double>): Double {
            if (values.isEmpty()) return 0.0
            val sorted = values.sorted()
            return sorted[sorted.size / 2]
        }

        fun pickPeaks(logits: FloatArray): List<Double> {
            val half = PEAK_WINDOW / 2
            val peaks = ArrayList<Int>()
            for (index in logits.indices) {
                if (logits[index] <= 0f) continue
                var isMax = true
                for (offset in -half..half) {
                    val n = index + offset
                    if (n in logits.indices && logits[n] > logits[index]) {
                        isMax = false
                        break
                    }
                }
                if (isMax) peaks += index
            }
            val deduped = ArrayList<Int>()
            var i = 0
            while (i < peaks.size) {
                var mean = peaks[i].toDouble()
                var count = 1
                while (i + 1 < peaks.size && peaks[i + 1] - mean <= 1) {
                    i++
                    count++
                    mean += (peaks[i] - mean) / count
                }
                deduped += mean.roundToInt()
                i++
            }
            return deduped.map { frame ->
                if (frame <= 0 || frame + 1 >= logits.size) return@map frame.toDouble()
                val l = logits[frame - 1].toDouble()
                val c = logits[frame].toDouble()
                val r = logits[frame + 1].toDouble()
                val denom = l - 2 * c + r
                if (abs(denom) <= 1e-9) frame.toDouble()
                else frame + (0.5 * (l - r) / denom).coerceIn(-0.5, 0.5)
            }
        }

        fun tempoFromBeats(beats: List<Double>): Double {
            if (beats.size < MIN_BEATS) return 0.0
            val gaps = beats.zipWithNext { l, r -> r - l }
            val rough = median(gaps)
            if (rough <= 0.0) return 0.0
            val kept = gaps.filter { abs(it - rough) <= rough * 0.2 }
            val interval = median(if (kept.size >= 4) kept else gaps)
            if (interval <= 0.0) return 0.0
            val bpm = 60.0 / interval
            return if (bpm in MIN_TEMPO..MAX_TEMPO) bpm else 0.0
        }

        fun gridConfidence(beats: List<Double>, peakLogits: List<Double>): Double {
            if (beats.size < MIN_BEATS) return 0.0
            val gaps = beats.zipWithNext { l, r -> r - l }
            val interval = median(gaps)
            if (interval <= 0.0) return 0.0
            val regular = gaps.count { abs(it - interval) <= interval * 0.1 }.toDouble() / gaps.size
            val strength = 1.0 / (1.0 + exp(-(median(peakLogits) - 0.5)))
            return max(0.0, min(0.95, 0.35 + 0.4 * regular + 0.25 * strength))
        }
    }
}

