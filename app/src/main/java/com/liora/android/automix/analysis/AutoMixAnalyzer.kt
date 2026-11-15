package com.liora.android.automix.analysis

import android.content.Context
import android.net.Uri
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Analiza solo la ventana que AutoMix necesita: la cola de A (para encontrar
 * el final audible) y la cabecera de B (para decidir la receta). No recorre la
 * canción entera ni guarda análisis en disco; el resultado vive mientras dura
 * la pareja A → B.
 */
object AutoMixAnalyzer {
    private const val TAIL_WINDOW_US = 30_000_000L
    private const val HEAD_WINDOW_US = 20_000_000L

    private class StopAnalysis : RuntimeException()

    suspend fun analyze(
        context: Context,
        trackId: String,
        uri: Uri,
        durationUs: Long,
        fromEnd: Boolean,
    ): TrackAnalysis {
        require(uri.scheme in listOf("content", "file")) {
            "AutoMix solo analiza audio local"
        }
        val decoder = LocalAudioDecoder(context)
        val knownDuration = durationUs.takeIf { it > 0 }
            ?: decoder.playableDurationUs(uri)
            ?: 0L
        val startUs = if (fromEnd) {
            (knownDuration - TAIL_WINDOW_US).coerceAtLeast(0L)
        } else {
            0L
        }
        val endUs = if (fromEnd) {
            knownDuration
        } else {
            min(HEAD_WINDOW_US, knownDuration.takeIf { it > 0 } ?: HEAD_WINDOW_US)
        }
        if (endUs > 0 && endUs <= startUs) return empty(trackId, knownDuration)

        var meter: BandMeter? = null
        var decodedFrames = 0L
        var formatDurationUs = knownDuration
        var skipFrames = 0L
        var featureStartUs = startUs
        try {
            decoder.decode(
                uri = uri,
                onFormat = { format ->
                    formatDurationUs = maxOf(formatDurationUs, format.durationUs)
                    // Un seek aterriza en el sync anterior: esos frames son
                    // preroll real del códec, no parte de la ventana.
                    val desired = if (startUs > 0) {
                        (startUs * format.sampleRate + 999_999L) / 1_000_000L
                    } else {
                        0L
                    }
                    skipFrames = (desired - format.firstFrame).coerceAtLeast(0L)
                    featureStartUs = (format.firstFrame + skipFrames) *
                        1_000_000L / format.sampleRate
                    meter = BandMeter(format.sampleRate, format.channels)
                },
                onPcm = { data, count ->
                    val active = meter ?: return@decode
                    val rate = active.rate
                    val limitFrames = if (endUs > 0) {
                        ((endUs - startUs) * rate / 1_000_000L).coerceAtLeast(0L)
                    } else {
                        Long.MAX_VALUE
                    }
                    val channels = active.channels
                    var frames = count / channels
                    var offset = 0
                    if (skipFrames > 0 && frames > 0) {
                        val skip = min(frames.toLong(), skipFrames).toInt()
                        skipFrames -= skip
                        frames -= skip
                        offset = skip * channels
                    }
                    val accepted = if (limitFrames == Long.MAX_VALUE) {
                        frames
                    } else {
                        min(frames.toLong(), (limitFrames - decodedFrames).coerceAtLeast(0L))
                            .toInt()
                    }
                    if (accepted > 0) {
                        active.accept(data, offset, accepted * channels)
                        decodedFrames += accepted
                    }
                    if (decodedFrames >= limitFrames && limitFrames != Long.MAX_VALUE) {
                        throw StopAnalysis()
                    }
                },
                seekToUs = startUs,
            )
        } catch (_: StopAnalysis) {
            // Ventana completa: el decodificador se cierra en su finally.
        }
        val active = meter ?: return empty(trackId, knownDuration)
        active.finish()
        val finalDuration = maxOf(formatDurationUs, knownDuration)
        return TrackAnalysis(
            trackId = trackId,
            durationUs = finalDuration,
            sampleRate = active.rate,
            channels = active.channels,
            bpm = null,
            bpmConfidence = 0f,
            loudnessDb = active.loudnessDb(),
            featureStartUs = featureStartUs,
            featureHopUs = active.hopUs,
            energyEnvelope = active.energy.toFloatArray(),
            lowEnergy = active.low.toFloatArray(),
            midEnergy = active.mid.toFloatArray(),
            highEnergy = active.high.toFloatArray(),
        )
    }

    private fun empty(trackId: String, durationUs: Long) = TrackAnalysis(
        trackId = trackId,
        durationUs = durationUs,
        sampleRate = 0,
        channels = 0,
    )

    /**
     * Medidor de una sola pasada. La energía es RMS por hop; las bandas salen
     * de un cruce de un polo, suficiente para comparar el carácter espectral
     * de dos canciones sin cargar un analizador completo.
     */
    private class BandMeter(val rate: Int, val channels: Int) {
        private val hopFrames = (rate / 20).coerceAtLeast(1)
        val hopUs: Long = hopFrames * 1_000_000L / rate
        val energy = ArrayList<Float>(1024)
        val low = ArrayList<Float>(1024)
        val mid = ArrayList<Float>(1024)
        val high = ArrayList<Float>(1024)

        private val lowAlpha = 1.0 - exp(-2.0 * PI * 200.0 / rate)
        private val highAlpha = 1.0 - exp(-2.0 * PI * 2_500.0 / rate)
        private var lowState = 0.0
        private var highState = 0.0
        private var energySum = 0.0
        private var lowSum = 0.0
        private var midSum = 0.0
        private var highSum = 0.0
        private var hopCount = 0
        private var totalEnergy = 0.0
        private var totalFrames = 0L

        fun accept(samples: FloatArray, offset: Int = 0, count: Int) {
            var index = offset
            val end = offset + count
            while (index < end) {
                var mono = 0.0
                for (channel in 0 until channels) {
                    mono += samples[index + channel]
                }
                mono /= channels
                index += channels

                lowState += lowAlpha * (mono - lowState)
                highState += highAlpha * (mono - highState)
                val lowBand = lowState
                val highBand = mono - highState
                val midBand = mono - lowBand - highBand

                energySum += mono * mono
                lowSum += lowBand * lowBand
                midSum += midBand * midBand
                highSum += highBand * highBand
                totalEnergy += mono * mono
                totalFrames++
                hopCount++

                if (hopCount >= hopFrames) flush()
            }
        }

        fun finish() {
            if (hopCount > 0) flush()
        }

        fun loudnessDb(): Float? {
            if (totalFrames <= 0L || totalEnergy <= 1e-18) return null
            val rms = sqrt(totalEnergy / totalFrames)
            if (!rms.isFinite() || rms <= 1e-9) return null
            return (20.0 * log10(rms)).toFloat()
        }

        private fun flush() {
            val divisor = hopCount.toDouble().coerceAtLeast(1.0)
            energy.add(sqrt(energySum / divisor).toFloat())
            low.add(sqrt(lowSum / divisor).toFloat())
            mid.add(sqrt(midSum / divisor).toFloat())
            high.add(sqrt(highSum / divisor).toFloat())
            energySum = 0.0
            lowSum = 0.0
            midSum = 0.0
            highSum = 0.0
            hopCount = 0
        }
    }
}
