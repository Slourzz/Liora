package com.liora.android.automix.engine

import android.content.Context
import android.net.Uri
import com.liora.android.automix.analysis.LocalAudioDecoder
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Productor de códec/conversión. La presión de backpressure y el IO viven
 * aquí, no en el mixer. El seek de la vista previa conserva el preroll real y
 * el reloj PCM absoluto, y luego recorta en el cue exacto.
 */
class StreamingMixDeck(
    private val context: Context,
    private val uri: Uri,
    private val rate: Int,
    private val requiredFrames: Long,
    private val source: MixDeckSource = MixDeckSource(),
    private val seekEnabled: Boolean = true,
) : AutoCloseable {
    init {
        require(requiredFrames > 0)
        require(source.cueFrame <= rate * 3600L)
    }

    val ring = PcmRingBuffer()
    private val stopped = AtomicBoolean()
    private val job = Job()

    private class WindowComplete : RuntimeException()

    private val thread = Thread({
        var published = 0L
        var converter: StreamingPcmConverter? = null
        try {
            fun publish(data: FloatArray, start: Int, count: Int) {
                val frames = minOf(count.toLong(), requiredFrames - published).toInt()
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
                )
                converter?.finish()
            }
            ring.finish(
                if (published < requiredFrames) {
                    "La fuente terminó antes del final de la ventana solicitada"
                } else {
                    null
                },
            )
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
