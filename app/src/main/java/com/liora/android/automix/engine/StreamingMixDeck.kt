package com.liora.android.automix.engine

import android.content.Context
import android.net.Uri
import com.liora.android.automix.analysis.LocalAudioDecoder
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicBoolean

class StreamingMixDeck(
    private val context: Context,
    private val uri: Uri,
    private val rate: Int,
    private val requiredFrames: Long,
    private val source: MixDeckSource = MixDeckSource(),
    private val seekEnabled: Boolean = true,
    private val mediaDataSource: android.media.MediaDataSource? = null,
) : AutoCloseable {
    init {
        require(requiredFrames > 0)
        require(source.cueFrame <= rate * 3600L)
    }

    val ring = PcmRingBuffer()

    @Volatile
    var actualFrames: Long = requiredFrames
        private set

    private val stopped = AtomicBoolean()
    private val job = Job()

    private class WindowComplete : RuntimeException()

    private val thread = Thread({
        var published = 0L
        var streamCursor = 0L // Frames recibidos desde cueFrame antes de expandir loops
        var converter: StreamingPcmConverter? = null

        val hasLoop = source.loopStartFrame != null &&
                source.loopEndFrame != null &&
                source.loopRepeats > 0 &&
                source.loopEndFrame > source.loopStartFrame

        val relLoopStart = if (hasLoop) (source.loopStartFrame!! - source.cueFrame).coerceAtLeast(0L) else 0L
        val relLoopEnd = if (hasLoop) (source.loopEndFrame!! - source.cueFrame).coerceAtLeast(relLoopStart + 1L) else 0L
        val loopLengthFrames = (relLoopEnd - relLoopStart).toInt()
        val loopBuffer = if (hasLoop) FloatArray(loopLengthFrames * 2) else null
        var loopCapturedFrames = 0
        var loopEmitted = false

        fun writeAll(data: FloatArray, start: Int, framesCount: Int) {
            val frames = minOf(framesCount.toLong(), requiredFrames - published).toInt()
            var offset = 0
            while (offset < frames) {
                if (stopped.get()) throw InterruptedException()
                val n = ring.write(data, start + offset, frames - offset)
                offset += n
                if (n == 0) Thread.sleep(2)
            }
            published += frames
            if (published >= requiredFrames) throw WindowComplete()
        }

        fun emitLoopRepeats() {
            val buf = loopBuffer ?: return
            if (loopCapturedFrames < loopLengthFrames || loopEmitted) return
            loopEmitted = true
            val xfade = source.loopCrossfadeFrames.coerceIn(0, loopLengthFrames / 4)
            // Suavizar la costura entre el final del loop y su inicio
            if (xfade > 0) {
                for (i in 0 until xfade) {
                    val alpha = i.toFloat() / xfade.toFloat()
                    val headIdx = i * 2
                    val tailIdx = (loopLengthFrames - xfade + i) * 2
                    buf[headIdx] = buf[tailIdx] * (1f - alpha) + buf[headIdx] * alpha
                    buf[headIdx + 1] = buf[tailIdx + 1] * (1f - alpha) + buf[headIdx + 1] * alpha
                }
            }
            repeat(source.loopRepeats) {
                writeAll(buf, 0, loopLengthFrames)
            }
        }

        try {
            fun publish(data: FloatArray, start: Int, count: Int) {
                if (!hasLoop) {
                    writeAll(data, start, count)
                    return
                }
                var idx = 0
                while (idx < count) {
                    val framePos = streamCursor + idx
                    if (framePos in relLoopStart until relLoopEnd && loopCapturedFrames < loopLengthFrames) {
                        val copyCount = minOf(
                            count - idx,
                            (relLoopEnd - framePos).toInt(),
                            loopLengthFrames - loopCapturedFrames,
                        )
                        System.arraycopy(
                            data,
                            (start + idx) * 2,
                            loopBuffer!!,
                            loopCapturedFrames * 2,
                            copyCount * 2,
                        )
                        writeAll(data, start + idx, copyCount)
                        loopCapturedFrames += copyCount
                        idx += copyCount
                        if (loopCapturedFrames >= loopLengthFrames) {
                            emitLoopRepeats()
                        }
                    } else {
                        val step = if (framePos < relLoopStart) {
                            minOf(count - idx, (relLoopStart - framePos).toInt())
                        } else {
                            count - idx
                        }
                        writeAll(data, start + idx, step)
                        idx += step
                    }
                }
                streamCursor += count
            }

            runBlocking(job) {
                LocalAudioDecoder(context).decode(
                    uri = uri,
                    onFormat = { format ->
                        converter = StreamingPcmConverter(
                            format.sampleRate,
                            format.channels,
                            rate,
                            discardOutputFrames = source.cueFrame,
                            inputStartFrame = format.firstFrame,
                        ) { data, count -> publish(data, 0, count) }
                    },
                    onPcm = { data, count ->
                        if (stopped.get()) throw InterruptedException()
                        requireNotNull(converter).accept(data, count)
                    },
                    seekToUs = if (seekEnabled) source.cueFrame * 1_000_000L / rate else 0L,
                    mediaDataSource = mediaDataSource,
                )
                converter?.finish()
            }

            // Si el archivo físico terminó antes de completar la ventana, rellenar con silencio
            if (published < requiredFrames) {
                actualFrames = published
                val silenceChunkFrames = 512
                val silenceBuffer = FloatArray(silenceChunkFrames * 2)
                while (published < requiredFrames) {
                    if (stopped.get()) throw InterruptedException()
                    val toWrite = minOf(silenceChunkFrames.toLong(), requiredFrames - published).toInt()
                    val written = ring.write(silenceBuffer, 0, toWrite)
                    if (written == 0) Thread.sleep(2) else published += written
                }
            }

            ring.finish()
        } catch (_: WindowComplete) {
            ring.finish()
        } catch (_: InterruptedException) {
            ring.finish("Preparación cancelada")
        } catch (error: Exception) {
            ring.finish(error.message ?: "No se pudo preparar un deck")
        } catch (error: LinkageError) {
            ring.finish("No se pudo preparar el decodificador: ${error.message}")
        }
    }, "LioraAutoMix-decoder").apply { isDaemon = true }

    fun start() = thread.start()

    override fun close() {
        stopped.set(true)
        job.cancel()
        thread.interrupt()
    }

    fun awaitClosed() {
        thread.join(2000)
    }
}