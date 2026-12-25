package com.liora.android.automix.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import kotlin.math.roundToInt

/** Propiedad exclusiva del hilo de render de AutoMix, incluido su cierre. */
internal interface MixPcmOutput : AutoCloseable {
    val bufferSizeInFrames: Int
    val playedFrames: Long
    val underrunCount: Int
    val description: String

    fun play()
    fun pause()
    /** No bloqueante; cuenta muestras intercaladas, no frames. */
    fun write(data: FloatArray, offset: Int, samples: Int): Int
    fun finish() {}
    fun checkHealthy() {}
}

internal class AudioTrackMixOutput(
    rate: Int,
    audioSessionId: Int = AudioManager.AUDIO_SESSION_ID_GENERATE,
) : MixPcmOutput {
    private val track: AudioTrack
    private var lastHead = 0L
    private var wraps = 0L
    private var contentSamplesWritten = 0L
    private var finishedContentFrames: Long? = null
    private var pcm16Scratch = ShortArray(4096)
    private val terminalSilence = ShortArray(2048)
    private val terminalGuardFrames = maxOf(4096, rate / 10)

    init {
        val minimum = AudioTrack.getMinBufferSize(
            rate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        check(minimum > 0) { "El dispositivo no admite la salida PCM 16-bit solicitada" }
        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minimum, 4096 * 4))
        if (audioSessionId > 0) {
            builder.setSessionId(audioSessionId)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_NONE)
        }
        track = builder.build()
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            error("No se pudo abrir la salida de AutoMix")
        }
        runCatching { track.setVolume(1.0f) }
    }

    override val bufferSizeInFrames: Int get() = track.bufferSizeInFrames

    override val underrunCount: Int get() = track.underrunCount

    override val description = "AudioTrack · PCM 16-bit estéreo · $rate Hz"

    override val playedFrames: Long
        get() {
            val head = track.playbackHeadPosition.toLong() and 0xffffffffL
            if (head < lastHead) wraps += 1L shl 32
            lastHead = head
            return minOf(wraps + head, finishedContentFrames ?: Long.MAX_VALUE)
        }

    override fun play() = track.play()

    override fun pause() = track.pause()

    override fun write(data: FloatArray, offset: Int, samples: Int): Int {
        check(finishedContentFrames == null) { "La salida ya está drenando el final" }
        if (pcm16Scratch.size < samples) {
            pcm16Scratch = ShortArray(samples)
        }
        for (i in 0 until samples) {
            val scaled = (data[offset + i].coerceIn(-1f, 1f) * 32767f).roundToInt()
            pcm16Scratch[i] = scaled.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val written = track.write(pcm16Scratch, 0, samples, AudioTrack.WRITE_NON_BLOCKING)
        if (written > 0) contentSamplesWritten += written
        return written
    }

    override fun finish() {
        if (finishedContentFrames != null) return
        check(contentSamplesWritten % 2L == 0L) { "Salida estéreo incompleta" }
        finishedContentFrames = contentSamplesWritten / 2L
        var guardSamples = 0
        val targetSamples = terminalGuardFrames * 2
        val deadline = SystemClock.elapsedRealtime() + 1000L
        while (guardSamples < targetSamples) {
            val count = minOf(terminalSilence.size, targetSamples - guardSamples)
            val written = track.write(
                terminalSilence,
                0,
                count,
                AudioTrack.WRITE_NON_BLOCKING,
            )
            check(written >= 0) { "Error al drenar la salida PCM: $written" }
            guardSamples += written
            if (written == 0) {
                check(SystemClock.elapsedRealtime() < deadline) {
                    "La salida no aceptó el silencio de drenaje"
                }
                Thread.sleep(2)
            }
        }
    }

    override fun checkHealthy() {
        check(track.state == AudioTrack.STATE_INITIALIZED) { "La salida PCM se cerró" }
    }

    override fun close() {
        runCatching {
            track.pause()
            track.flush()
        }
        track.release()
    }
}