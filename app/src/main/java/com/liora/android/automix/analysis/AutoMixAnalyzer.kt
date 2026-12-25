package com.liora.android.automix.analysis

import android.content.Context
import android.net.Uri
import okhttp3.OkHttpClient
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sqrt

object AutoMixAnalyzer {
    private const val TAIL_WINDOW_US = 30_000_000L
    private const val HEAD_WINDOW_US = 20_000_000L

    private val beatTracker by lazy { BeatTracker() }
    private val vocalTracker by lazy { VocalTracker() }

    private class StopAnalysis : RuntimeException()

    suspend fun resolveUri(context: Context, uri: Uri): Uri {
        val scheme = uri.scheme?.lowercase()
        if (scheme == "liora" && uri.host == "resolve") {
            val providerId = uri.pathSegments.getOrNull(0)
            val trackIdSegment = uri.pathSegments.getOrNull(1)
            if (providerId != null && trackIdSegment != null) {
                val app = context.applicationContext as? com.liora.android.LioraApplication
                val resolved = runCatching {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val source = app?.extensions?.providers?.audioSource(trackIdSegment, providerId = providerId)
                        source?.let { app.extensions.audio.resolve(it) }
                    }
                }.getOrNull()
                if (resolved != null) {
                    if (resolved.headers.isNotEmpty()) {
                        com.liora.android.extensions.audio.ProviderSourceRegistry.register(resolved.url, resolved.headers)
                    }
                    return Uri.parse(resolved.url)
                }
            }
        }
        return uri
    }

    suspend fun analyze(
        context: Context,
        trackId: String,
        uri: Uri,
        durationUs: Long,
        fromEnd: Boolean,
        headers: Map<String, String> = emptyMap(),
        client: OkHttpClient? = null,
        totalSizeBytes: Long = -1L,
    ): TrackAnalysis {
        require(uri.scheme in listOf("content", "file", "http", "https", "liora")) {
            "AutoMix solo analiza audio local o remoto"
        }
        // Asegura que la descarga de pesos ONNX esté iniciada en segundo plano
        AutomixModels.install(context, autoDownload = true)

        val resolvedUri = resolveUri(context, uri)

        val effectiveHeaders = if (resolvedUri.scheme in listOf("http", "https")) {
            headers.ifEmpty { com.liora.android.extensions.audio.ProviderSourceRegistry.headersFor(resolvedUri.toString()).orEmpty() }
        } else {
            headers
        }

        val isLocal = resolvedUri.scheme in listOf("content", "file")
        android.util.Log.d("LioraAutoMix", "Analyzing trackId=$trackId, uri=$resolvedUri, isLocal=$isLocal, durationUs=$durationUs")
        val mediaDataSource = if (resolvedUri.scheme in listOf("http", "https")) {
            val httpClient = client ?: OkHttpClient.Builder()
                .fastFallback(true)
                .build()
            OkHttpMediaDataSource(
                baseClient = httpClient,
                url = resolvedUri.toString(),
                headers = effectiveHeaders,
                totalSizeBytes = totalSizeBytes,
                cacheKey = trackId,
            )
        } else {
            null
        }

        val decoder = LocalAudioDecoder(context)
        val knownDuration = durationUs.takeIf { it > 0 }
            ?: decoder.playableDurationUs(resolvedUri, mediaDataSource)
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
        if (endUs > 0 && endUs <= startUs) {
            mediaDataSource?.close()
            return empty(trackId, knownDuration)
        }

        var meter: BandMeter? = null
        var decodedFrames = 0L
        var formatDurationUs = knownDuration
        var skipFrames = 0L
        var featureStartUs = startUs
        try {
            decoder.decode(
                uri = resolvedUri,
                onFormat = { format ->
                    formatDurationUs = maxOf(formatDurationUs, format.durationUs)
                    val desired = if (startUs > 0) {
                        (startUs * format.sampleRate + 999_999L) / 1_000_000L
                    } else {
                        0L
                    }
                    skipFrames = (desired - format.firstFrame).coerceAtLeast(0L)
                    featureStartUs = (format.firstFrame + skipFrames) *
                            1_000_000L / format.sampleRate
                    val maxWindowSec = if (fromEnd) 31 else 21
                    meter = BandMeter(format.sampleRate, format.channels, maxWindowSec * format.sampleRate)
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
                mediaDataSource = mediaDataSource,
            )
        } catch (_: StopAnalysis) {
            // Ventana completa
        } finally {
            mediaDataSource?.close()
        }
        val active = meter ?: return empty(trackId, knownDuration)
        active.finish()
        val finalDuration = maxOf(formatDurationUs, knownDuration)

        // Inferencia neuronal ONNX (si los modelos ya están descargados)
        val neural = runNeuralPass(active, featureStartUs)

        return TrackAnalysis(
            trackId = trackId,
            durationUs = finalDuration,
            sampleRate = active.rate,
            channels = active.channels,
            bpm = neural?.bpm,
            bpmConfidence = neural?.bpmConfidence ?: 0f,
            loudnessDb = active.loudnessDb(),
            featureStartUs = featureStartUs,
            featureHopUs = active.hopUs,
            energyEnvelope = active.energy.toFloatArray(),
            lowEnergy = active.low.toFloatArray(),
            midEnergy = active.mid.toFloatArray(),
            highEnergy = active.high.toFloatArray(),
            beats = neural?.beats,
            beatSource = if (neural?.beats != null) BeatSource.BEAT_THIS_SMALL else BeatSource.CLASSIC,
            downbeatsUs = neural?.downbeatsUs ?: longArrayOf(),
            vocalProbability = neural?.vocalProbability ?: FloatArray(0),
        )
    }

    private data class NeuralResult(
        val bpm: Float?,
        val bpmConfidence: Float,
        val beats: BeatGrid?,
        val downbeatsUs: LongArray,
        val vocalProbability: FloatArray,
    )

    private fun runNeuralPass(meter: BandMeter, featureStartUs: Long): NeuralResult? {
        val frames = meter.pcmFrames
        if (frames <= 0) return null

        val left = meter.leftPcm.copyOf(frames)
        val right = meter.rightPcm.copyOf(frames)
        val mono = FloatArray(frames) { i -> (left[i] + right[i]) * 0.5f }

        val offsetSec = featureStartUs / 1_000_000.0
        val pcm22k = MelSpectrogram.resample(mono, meter.rate.toDouble(), MelSpectrogram.SAMPLE_RATE)
        val grid = pcm22k?.let { beatTracker.track(it, offsetSeconds = offsetSec) }

        val rawVocals = vocalTracker.track(left, right, meter.rate.toDouble())
        val alignedVocals = if (rawVocals != null && rawVocals.isNotEmpty() && meter.energy.isNotEmpty()) {
            val targetSize = meter.energy.size
            val hopSec = meter.hopUs / 1_000_000.0
            FloatArray(targetSize) { idx ->
                val tSec = idx * hopSec
                val vFrame = (tSec * VocalSpectrogram.FRAME_RATE).toInt().coerceIn(0, rawVocals.lastIndex)
                rawVocals[vFrame]
            }
        } else {
            FloatArray(0)
        }

        if (grid == null && alignedVocals.isEmpty()) return null

        val beatGrid = grid?.let { g ->
            val times = LongArray(g.beats.size) { i -> (g.beats[i] * 1_000_000.0).roundToLong() }
            val confs = FloatArray(g.beats.size) { g.beatConfidence.toFloat() }
            BeatGrid(times, confs)
        }
        val downbeats = grid?.let { g ->
            LongArray(g.downbeats.size) { i -> (g.downbeats[i] * 1_000_000.0).roundToLong() }
        } ?: longArrayOf()

        return NeuralResult(
            bpm = grid?.bpm?.toFloat(),
            bpmConfidence = grid?.beatConfidence?.toFloat() ?: 0f,
            beats = beatGrid,
            downbeatsUs = downbeats,
            vocalProbability = alignedVocals,
        )
    }

    private fun empty(trackId: String, durationUs: Long) = TrackAnalysis(
        trackId = trackId,
        durationUs = durationUs,
        sampleRate = 0,
        channels = 0,
    )

    private class BandMeter(val rate: Int, val channels: Int, maxPcmFrames: Int) {
        private val hopFrames = (rate / 20).coerceAtLeast(1)
        val hopUs: Long = hopFrames * 1_000_000L / rate
        val energy = ArrayList<Float>(1024)
        val low = ArrayList<Float>(1024)
        val mid = ArrayList<Float>(1024)
        val high = ArrayList<Float>(1024)

        val leftPcm = FloatArray(maxPcmFrames)
        val rightPcm = FloatArray(maxPcmFrames)
        var pcmFrames = 0
            private set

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
                val l = samples[index]
                val r = if (channels > 1) samples[index + 1] else l
                if (pcmFrames < leftPcm.size) {
                    leftPcm[pcmFrames] = l
                    rightPcm[pcmFrames] = r
                    pcmFrames++
                }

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