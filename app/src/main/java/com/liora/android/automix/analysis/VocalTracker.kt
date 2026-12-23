package com.liora.android.automix.analysis

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.use

class VocalTracker(
    private val modelPath: () -> String = { AutomixModels.path(AutomixModels.VOCALS) },
    private val inferenceThreads: () -> Int = { 2 },
) {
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
            }.onFailure { Log.d(TAG, "VocalTracker no disponible: ${it.message}") }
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

    fun track(left: FloatArray, right: FloatArray, rate: Double): FloatArray? {
        val maxSeconds = (FIXED_FRAMES - 2) * VocalSpectrogram.HOP / VocalSpectrogram.SAMPLE_RATE
        val maxSamples = (maxSeconds * rate).toInt().coerceAtMost(left.size)
        if (maxSamples <= 0) return null

        val trimL = if (maxSamples < left.size) left.copyOf(maxSamples) else left
        val trimR = if (maxSamples < right.size) right.copyOf(maxSamples) else right

        val resampledL = MelSpectrogram.resample(trimL, rate, VocalSpectrogram.SAMPLE_RATE) ?: return null
        val resampledR = MelSpectrogram.resample(trimR, rate, VocalSpectrogram.SAMPLE_RATE) ?: return null

        val spectrogram = VocalSpectrogram.compute(resampledL, resampledR) ?: return null
        if (spectrogram.frames > FIXED_FRAMES) return null
        val active = session() ?: return null

        return runCatching {
            val bins = spectrogram.bins
            val backing = ByteBuffer
                .allocateDirect(VocalSpectrogram.CHANNELS * bins * FIXED_FRAMES * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
            fillFixedFrames(backing.asFloatBuffer(), spectrogram.values, bins, spectrogram.frames)

            val env = OrtEnvironment.getEnvironment()
            val shape = longArrayOf(1L, VocalSpectrogram.CHANNELS.toLong(), bins.toLong(), FIXED_FRAMES.toLong())

            OnnxTensor.createTensor(env, backing.asFloatBuffer(), shape).use { tensor ->
                active.run(mapOf(active.inputNames.first() to tensor)).use { outputs ->
                    val target = (outputs[0] as OnnxTensor).floatBuffer
                    reduceToBandCurve(backing.asFloatBuffer(), target, bins, spectrogram.frames)
                }
            }
        }.onFailure { Log.w(TAG, "Error en inferencia VocalTracker", it) }.getOrNull()
    }

    private fun fillFixedFrames(into: FloatBuffer, values: FloatArray, bins: Int, frames: Int) {
        if (frames == FIXED_FRAMES) {
            into.put(values)
            return
        }
        val pad = FloatArray(FIXED_FRAMES - frames)
        for (channel in 0 until VocalSpectrogram.CHANNELS) {
            for (bin in 0 until bins) {
                into.put(values, (channel * bins + bin) * frames, frames)
                into.put(pad)
            }
        }
    }

    private fun reduceToBandCurve(
        mix: FloatBuffer,
        target: FloatBuffer,
        bins: Int,
        usableFrames: Int,
    ): FloatArray {
        val lowBin = floor(LOW_HZ * VocalSpectrogram.FFT_SIZE / VocalSpectrogram.SAMPLE_RATE)
            .toInt().coerceAtLeast(0)
        val highBin = ceil(HIGH_HZ * VocalSpectrogram.FFT_SIZE / VocalSpectrogram.SAMPLE_RATE)
            .toInt().coerceAtMost(bins - 1)
        if (highBin <= lowBin || usableFrames <= 0) return FloatArray(0)

        val curve = FloatArray(usableFrames)
        for (frame in 0 until usableFrames) {
            var sum = 0.0
            var count = 0
            for (channel in 0 until VocalSpectrogram.CHANNELS) {
                for (bin in lowBin..highBin) {
                    val index = (channel * bins + bin) * FIXED_FRAMES + frame
                    val mixValue = mix.get(index)
                    if (mixValue <= 1e-6f) continue
                    sum += (target.get(index) / mixValue).coerceIn(0f, 1f)
                    count++
                }
            }
            curve[frame] = if (count > 0) (sum / count).toFloat() else 0f
        }
        return curve
    }

    fun release() {
        synchronized(lock) {
            runCatching { session?.close() }
            session = null
            sessionThreads = 0
        }
    }

    companion object {
        private const val TAG = "LioraVocalTracker"
        const val FIXED_FRAMES = 960
        private const val LOW_HZ = 200.0
        private const val HIGH_HZ = 4000.0
    }
}