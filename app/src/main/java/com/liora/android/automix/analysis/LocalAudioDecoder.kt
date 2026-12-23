package com.liora.android.automix.analysis

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToLong

data class DecodedAudioFormat(
    val sampleRate: Int,
    val channels: Int,
    val durationUs: Long,
    val firstFrame: Long = 0,
)

/**
 * Decodificador secuencial para archivos locales.
 *
 * No abre AudioTrack, no pide foco y no toca la sesión de Media3. Lo usan el
 * analizador de AutoMix y los dos decks del motor. Solo acepta URI `content`
 * o `file`; las fuentes de proveedores quedan fuera de AutoMix.
 */
class LocalAudioDecoder(private val context: Context) {
    private fun setDataSourceSafely(extractor: MediaExtractor, uri: Uri) {
        try {
            extractor.setDataSource(context, uri, null)
        } catch (e: Exception) {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            if (pfd != null) {
                pfd.use { extractor.setDataSource(it.fileDescriptor) }
            } else {
                throw e
            }
        }
    }

    fun createExtractor(uri: Uri, mediaDataSource: android.media.MediaDataSource?): MediaExtractor {
        if (uri.scheme in listOf("http", "https")) {
            require(mediaDataSource != null) { "Streaming HTTP requiere OkHttpMediaDataSource" }
        }
        android.util.Log.i(
            "LioraAutoMix",
            "createExtractor: uri=${uri.scheme}://${uri.host}, usingCustomSource=${mediaDataSource != null}"
        )
        return MediaExtractor().apply {
            if (mediaDataSource != null) {
                setDataSource(mediaDataSource)
            } else {
                setDataSource(context, uri, null)
            }
        }
    }

    /** Sondeo rápido de duración para una pista aún sin analizar. */
    fun playableDurationUs(uri: Uri, mediaDataSource: android.media.MediaDataSource? = null): Long? {
        require(uri.scheme in listOf("content", "file", "http", "https"))
        val extractor = createExtractor(uri, mediaDataSource)
        try {
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: return null
            val format = extractor.getTrackFormat(track)
            if (!format.containsKey(MediaFormat.KEY_DURATION)) return null
            val duration = format.getLong(MediaFormat.KEY_DURATION)
            if (duration <= 0) return null
            val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            if (rate <= 0) return null
            val delay = if (format.containsKey(MediaFormat.KEY_ENCODER_DELAY)) {
                format.getInteger(MediaFormat.KEY_ENCODER_DELAY).coerceAtLeast(0)
            } else {
                0
            }
            val padding = if (format.containsKey(MediaFormat.KEY_ENCODER_PADDING)) {
                format.getInteger(MediaFormat.KEY_ENCODER_PADDING).coerceAtLeast(0)
            } else {
                0
            }
            val playable = duration - (delay.toLong() + padding) * 1_000_000L / rate
            return playable.takeIf { it > 0 }
        } finally {
            extractor.release()
        }
    }

    suspend fun decode(
        uri: Uri,
        onFormat: (DecodedAudioFormat) -> Unit,
        onPcm: (FloatArray, Int) -> Unit,
        onProgress: suspend (Float) -> Unit = {},
        // Análisis/mezcla: el seek conserva el reloj PCM absoluto.
        seekToUs: Long = 0,
        mediaDataSource: android.media.MediaDataSource? = null,
    ) {
        require(uri.scheme in listOf("content", "file", "http", "https")) {
            "AutoMix analiza archivos locales o streaming HTTP"
        }
        require(seekToUs in 0..3_600_000_000L)
        val extractor = createExtractor(uri, mediaDataSource)
        var codec: MediaCodec? = null
        try {
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: error("El archivo no contiene una pista de audio compatible")
            extractor.selectTrack(track)
            val inputFormat = extractor.getTrackFormat(track)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            // El reloj de Opus incluye el pre-skip de OpusHead. Se lee del
            // stream en vez de asumir los 312 frames habituales.
            val opusMagic = "OpusHead".toByteArray(Charsets.US_ASCII)
            val opusPreSkip = if (mime == "audio/opus") {
                inputFormat.getByteBuffer("csd-0")?.duplicate()?.let { head ->
                    if (head.remaining() >= 12 &&
                        opusMagic.indices.all { i ->
                            head.get(head.position() + i) == opusMagic[i]
                        }
                    ) {
                        (head.get(head.position() + 10).toInt() and 255) or
                                ((head.get(head.position() + 11).toInt() and 255) shl 8)
                    } else {
                        null
                    }
                }
            } else {
                null
            }
            val encoderDelay = if (mime != "audio/opus" && inputFormat.containsKey(MediaFormat.KEY_ENCODER_DELAY)) {
                inputFormat.getInteger(MediaFormat.KEY_ENCODER_DELAY).coerceAtLeast(0)
            } else {
                0
            }
            // Preroll real de códecs y del sinc. Los formatos sin seek
            // conservan la decodificación secuencial, no un reloj inventado.
            val seek = (seekToUs - 2_000_000L).coerceAtLeast(0L)
            val canSeek = mime in setOf(
                "audio/raw",
                "audio/mpeg",
                "audio/flac",
                "audio/mp4a-latm",
            ) || (mime == "audio/opus" && opusPreSkip != null)
            if (seek > 0 && canSeek) {
                extractor.seekTo(seek, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }
            val sought = seek > 0 && canSeek && extractor.sampleTime > 0
            val duration = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var rate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            require(channels in 1..2) { "Análisis multicanal pendiente: $channels canales" }
            var announced = false
            val scratch = FloatArray(32_768)
            var decodedFrames = 0L
            var framesToTrim = if (!sought) encoderDelay else 0
            var lastProgress = -1f

            suspend fun accept(buffer: ByteBuffer, ptsUs: Long) {
                if (!announced) {
                    val origin = if (sought) {
                        require(ptsUs >= 0 && ptsUs < seekToUs) {
                            "El decoder no conservó un inicio anterior al cue"
                        }
                        ((ptsUs * (rate / 1_000_000.0)).roundToLong() - encoderDelay + (opusPreSkip ?: 0))
                            .coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    onFormat(DecodedAudioFormat(rate, channels, duration, origin))
                    announced = true
                }
                buffer.order(ByteOrder.LITTLE_ENDIAN)
                val bytes = when (encoding) {
                    AudioFormat.ENCODING_PCM_8BIT -> 1
                    AudioFormat.ENCODING_PCM_16BIT -> 2
                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
                    AudioFormat.ENCODING_PCM_32BIT,
                    AudioFormat.ENCODING_PCM_FLOAT -> 4
                    else -> error("PCM no compatible: $encoding")
                }
                require(buffer.remaining() % (bytes * channels) == 0) {
                    "Bloque PCM incompleto"
                }
                while (buffer.hasRemaining()) {
                    currentCoroutineContext().ensureActive()
                    val count = minOf(
                        scratch.size / channels * channels,
                        buffer.remaining() / bytes,
                    )
                    for (i in 0 until count) {
                        scratch[i] = when (encoding) {
                            AudioFormat.ENCODING_PCM_FLOAT -> buffer.float
                            AudioFormat.ENCODING_PCM_8BIT ->
                                ((buffer.get().toInt() and 255) - 128) / 128f
                            AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                                val v = (buffer.get().toInt() and 255) or
                                        ((buffer.get().toInt() and 255) shl 8) or
                                        (buffer.get().toInt() shl 16)
                                v / 8388608f
                            }
                            AudioFormat.ENCODING_PCM_32BIT ->
                                (buffer.int / 2147483648.0).toFloat()
                            else -> buffer.short / 32768f
                        }
                        require(scratch[i].isFinite()) { "Muestras PCM no finitas" }
                    }
                    val frameCount = count / channels
                    if (framesToTrim > 0) {
                        val trim = minOf(framesToTrim, frameCount)
                        framesToTrim -= trim
                        val remainingFrames = frameCount - trim
                        if (remainingFrames <= 0) continue
                        val remainingSamples = remainingFrames * channels
                        scratch.copyInto(scratch, destinationOffset = 0, startIndex = trim * channels, endIndex = count)
                        decodedFrames += remainingFrames
                        require(decodedFrames <= rate * 3_600L) {
                            "Límite del analizador: 60 minutos"
                        }
                        onPcm(scratch, remainingSamples)
                    } else {
                        decodedFrames += frameCount
                        require(decodedFrames <= rate * 3_600L) {
                            "Límite del analizador: 60 minutos"
                        }
                        onPcm(scratch, count)
                    }
                }
                val progress = if (duration > 0) {
                    (decodedFrames * 1_000_000.0 / rate / duration)
                        .toFloat().coerceIn(0f, 0.99f)
                } else {
                    0f
                }
                if (progress - lastProgress >= 0.02f) {
                    onProgress(progress)
                    lastProgress = progress
                }
            }

            if (mime == "audio/raw") {
                encoding = if (inputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                    inputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                } else {
                    encoding
                }
                val buffer = ByteBuffer.allocateDirect(262_144)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    buffer.clear()
                    val count = extractor.readSampleData(buffer, 0)
                    if (count < 0) break
                    require(count <= buffer.capacity()) {
                        "Bloque del extractor demasiado grande"
                    }
                    buffer.position(0)
                    buffer.limit(count)
                    accept(buffer, extractor.sampleTime)
                    extractor.advance()
                }
            } else {
                var decoder = MediaCodec.createDecoderByType(mime)
                codec = decoder
                inputFormat.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_FLOAT)
                try {
                    decoder.configure(inputFormat, null, null, 0)
                } catch (_: IllegalArgumentException) {
                    decoder.release()
                    decoder = MediaCodec.createDecoderByType(mime)
                    codec = decoder
                    inputFormat.setInteger(
                        MediaFormat.KEY_PCM_ENCODING,
                        AudioFormat.ENCODING_PCM_16BIT,
                    )
                    decoder.configure(inputFormat, null, null, 0)
                }
                decoder.start()
                val info = MediaCodec.BufferInfo()
                var inputEnded = false
                var outputEnded = false
                var lastActivity = SystemClock.elapsedRealtime()
                while (!outputEnded) {
                    currentCoroutineContext().ensureActive()
                    if (!inputEnded) {
                        val index = decoder.dequeueInputBuffer(10_000)
                        if (index >= 0) {
                            val input = requireNotNull(decoder.getInputBuffer(index))
                            input.clear()
                            val count = extractor.readSampleData(input, 0)
                            if (count < 0) {
                                decoder.queueInputBuffer(
                                    index,
                                    0,
                                    0,
                                    0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputEnded = true
                            } else {
                                decoder.queueInputBuffer(
                                    index,
                                    0,
                                    count,
                                    extractor.sampleTime,
                                    0,
                                )
                                extractor.advance()
                            }
                            lastActivity = SystemClock.elapsedRealtime()
                        }
                    }
                    when (val index = decoder.dequeueOutputBuffer(info, 10_000)) {
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val output = decoder.outputFormat
                            val nextRate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            val nextChannels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            require(
                                !announced || (rate == nextRate && channels == nextChannels),
                            ) { "Cambio de formato PCM a mitad del archivo" }
                            rate = nextRate
                            channels = nextChannels
                            require(channels in 1..2)
                            encoding = if (output.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                output.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            } else {
                                AudioFormat.ENCODING_PCM_16BIT
                            }
                            lastActivity = SystemClock.elapsedRealtime()
                        }
                        else -> if (index >= 0) {
                            try {
                                if (info.size > 0 &&
                                    info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                                ) {
                                    val output = requireNotNull(decoder.getOutputBuffer(index))
                                    output.position(info.offset)
                                    output.limit(info.offset + info.size)
                                    accept(output, info.presentationTimeUs)
                                }
                                outputEnded =
                                    info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            } finally {
                                decoder.releaseOutputBuffer(index, false)
                            }
                            lastActivity = SystemClock.elapsedRealtime()
                        }
                    }
                    check(SystemClock.elapsedRealtime() - lastActivity < 15_000) {
                        "El decoder dejó de responder"
                    }
                }
            }
            check(decodedFrames > 0) { "No se pudo decodificar audio" }
            onProgress(1f)
        } finally {
            codec?.let {
                runCatching { it.stop() }
                it.release()
            }
            extractor.release()
        }
    }
}