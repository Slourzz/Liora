package com.liora.android.automix.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock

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

internal class AudioTrackMixOutput(rate: Int) : MixPcmOutput {
    private val track: AudioTrack
    private var lastHead = 0L
    private var wraps = 0L
    private var contentSamplesWritten = 0L
    private var finishedContentFrames: Long? = null
    private val terminalSilence = FloatArray(2048)
    private val terminalGuardFrames = maxOf(4096, rate / 10)

    init {
        val minimum = AudioTrack.getMinBufferSize(
            rate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT,
        )
        check(minimum > 0) { "El dispositivo no admite la salida PCM float solicitada" }
        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minimum, 4096 * 8))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        track = builder.build()
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            error("No se pudo abrir la salida de AutoMix")
        }
    }

    override val bufferSizeInFrames: Int get() = track.bufferSizeInFrames

    override val underrunCount: Int get() = track.underrunCount

    override val description = "AudioTrack · PCM float estéreo · $rate Hz"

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
        val written = track.write(data, offset, samples, AudioTrack.WRITE_NON_BLOCKING)
        if (written > 0) contentSamplesWritten += written
        return written
    }

    override fun finish() {
        if (finishedContentFrames != null) return
        check(contentSamplesWritten % 2L == 0L) { "Salida estéreo incompleta" }
        // El contador de underrun puede avanzar cuando el hardware pide su
        // siguiente ráfaga justo tras el último frame real. Se alimenta un
        // colchón de silencio acotado y se para cuando drena el contenido.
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
