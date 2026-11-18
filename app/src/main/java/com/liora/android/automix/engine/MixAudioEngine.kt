package com.liora.android.automix.engine

import android.content.Context
import android.net.Uri
import android.os.Process
import android.os.SystemClock
import com.liora.android.automix.dsp.MixDspPlan
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import android.media.AudioManager

/**
 * Motor de render de dos decks con una sola salida PCM (AudioTrack).
 *
 * El códec y la conversión viven en hilos productores; el mixer y el DSP
 * corren en el hilo de salida. La sesión de Media3 sigue siendo la dueña de la
 * cola; este motor solo cubre una transición A → B y devuelve a ExoPlayer la
 * posición exacta de B que ya consumió.
 */
class MixAudioEngine(
    context: Context,
    uriA: Uri,
    uriB: Uri,
    val timeline: MixTimeline,
    dspPlan: MixDspPlan? = null,
    sourceA: MixDeckSource = MixDeckSource(),
    sourceB: MixDeckSource = MixDeckSource(),
    private val audioSessionId: Int = AudioManager.AUDIO_SESSION_ID_GENERATE,
) : AutoCloseable {
    private val a = StreamingMixDeck(
        context.applicationContext,
        uriA,
        timeline.sampleRate,
        timeline.aFrames,
        sourceA,
    )
    private val b = StreamingMixDeck(
        context.applicationContext,
        uriB,
        timeline.sampleRate,
        timeline.bFrames,
        sourceB,
    )
    private val mixer = TwoDeckMixer(a.ring, b.ring, timeline, dspPlan = dspPlan)
    val dspEnabled = dspPlan != null
    val dspLatencyFrames get() = mixer.dspLatencyFrames

    @Volatile
    var status = "Preparando dos fuentes PCM"
        private set

    @Volatile
    var error: String? = null
        private set

    @Volatile
    var playedFrames = 0L
        private set

    @Volatile
    var submittedFrames = 0L
        private set

    @Volatile
    var underruns = 0
        private set

    @Volatile
    var stopped = false
        private set

    @Volatile
    var prepared = false
        private set

    @Volatile
    var outputDescription = "AudioTrack"
        private set

    private val stop = AtomicBoolean()
    private val pause = AtomicBoolean()
    private val focusPause = AtomicBoolean()
    private val playRequested = AtomicBoolean()
    private val preparedLatch = CountDownLatch(1)
    private var started = false

    val isPaused: Boolean get() = pause.get() || focusPause.get()

    private val thread = Thread(::runOutput, "LioraAutoMix-output").apply { isDaemon = true }

    fun start() {
        begin(autoPlay = true)
    }

    /**
     * Prellena los rings sin reclamar el reloj de salida. La producción usa
     * esto mientras Media3 sigue reproduciendo A.
     */
    fun prepare() {
        begin(autoPlay = false)
    }

    private fun begin(autoPlay: Boolean) {
        check(!started && !stop.get())
        started = true
        playRequested.set(autoPlay)
        a.start()
        b.start()
        thread.start()
    }

    fun awaitPrepared(timeoutMs: Long = 30_000L): Boolean =
        preparedLatch.await(timeoutMs, TimeUnit.MILLISECONDS) &&
                prepared && error == null && !stop.get()

    fun playPrepared() {
        check(started && prepared && !stop.get())
        playRequested.set(true)
    }

    fun setPaused(value: Boolean) {
        pause.set(value)
    }

    fun setFocusPaused(value: Boolean) {
        focusPause.set(value)
    }

    override fun close() {
        stop.set(true)
        if (!started) {
            a.close()
            b.close()
            stopped = true
        }
    }

    fun awaitStopped() {
        if (started) thread.join(4000)
    }

    /** Final natural; no usa el límite de apagado de 4 s. Nunca en main. */
    fun awaitCompletion() {
        if (started) thread.join()
    }

    private fun runOutput() {
        var track: MixPcmOutput? = null
        try {
            val output = AudioTrackMixOutput(timeline.sampleRate, audioSessionId)
            track = output
            outputDescription = output.description
            val pcm = FloatArray(mixer.blockFrames * 2)
            val preparedAt = SystemClock.elapsedRealtime()


            // 1. Calienta ambos productores antes del prefill de salida.
            val readyA = minOf(a.ring.capacityFrames.toLong(), timeline.aFrames)
            val readyB = minOf(b.ring.capacityFrames.toLong(), timeline.bFrames)
            while (
                !stop.get() &&
                (a.ring.availableFrames < readyA || b.ring.availableFrames < readyB)
            ) {
                a.ring.failure?.let { error(it) }
                b.ring.failure?.let { error(it) }
                check(!a.ring.ended || a.ring.availableFrames >= readyA) {
                    "Fuente A demasiado corta"
                }
                check(!b.ring.ended || b.ring.availableFrames >= readyB) {
                    "Fuente B demasiado corta"
                }
                check(SystemClock.elapsedRealtime() - preparedAt < 30_000) {
                    "La preparación PCM agotó el tiempo"
                }
                Thread.sleep(5)
            }

            // 2. Prellena el buffer de AudioTrack mientras sigue detenido para que
            // al llamar playPrepared() suene al instante sin hueco con ExoPlayer.
            val prefillFrames = (
                    output.bufferSizeInFrames / mixer.blockFrames * mixer.blockFrames
                    ).coerceAtLeast(mixer.blockFrames)
            val prefillStarted = SystemClock.elapsedRealtime()
            while (!stop.get() && submittedFrames < prefillFrames && mixer.frame < timeline.endFrame) {
                val count = mixer.render(pcm)
                if (count < 0) {
                    mixer.error?.let { error(it) }
                    break
                }
                if (count == 0) {
                    check(SystemClock.elapsedRealtime() - prefillStarted < 15_000) {
                        "Un decoder dejó de entregar audio en la precarga"
                    }
                    Thread.sleep(2)
                    continue
                }
                var offset = 0
                while (offset < count * 2) {
                    val written = output.write(pcm, offset, count * 2 - offset)
                    check(written >= 0) { "Error de salida PCM: $written" }
                    offset += written
                    if (written == 0) Thread.sleep(2)
                }
                submittedFrames += count
            }

            // 3. Ahora sí marcamos el motor como listo y esperamos el disparo exacto.
            prepared = !stop.get()
            preparedLatch.countDown()
            while (!stop.get() && !playRequested.get()) {
                status = "Transición lista"
                Thread.sleep(2)
            }
            if (stop.get()) {
                status = "Prueba detenida"
                return
            }

            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            var playing = false
            var hasStarted = false
            var outputStage = "preparación"

            fun readOutputState() {
                playedFrames = output.playedFrames
                underruns = output.underrunCount
            }

            fun startOutput() {
                outputStage = if (hasStarted) "reanudación" else "arranque"
                output.play()
                playing = true
                hasStarted = true
                readOutputState()
            }

            if (submittedFrames > 0) {
                startOutput()
            }

            var stopRamp = -1
            val rampFrames = (timeline.sampleRate / 100).coerceAtLeast(1)
            var starvationStart = 0L

            while (true) {
                output.checkHealthy()
                if (stop.get() && (!hasStarted || isPaused)) break
                if (stop.get() && stopRamp < 0) stopRamp = rampFrames
                if (isPaused && !stop.get()) {
                    if (playing) {
                        readOutputState()
                        output.pause()
                        playing = false
                        readOutputState()
                    }
                    status = if (pause.get()) "Pausado" else "Pausado por otra aplicación"
                    Thread.sleep(10)
                    continue
                }
                val count = mixer.render(pcm)
                if (count < 0) {
                    mixer.error?.let { error(it) }
                    break
                }
                if (count == 0) {
                    if (stop.get()) break
                    if (starvationStart == 0L) starvationStart = SystemClock.elapsedRealtime()
                    if (playing) {
                        output.pause()
                        playing = false
                    }
                    status = "Esperando PCM · reloj de ambos decks detenido"
                    check(SystemClock.elapsedRealtime() - starvationStart < 15_000) {
                        "Un decoder dejó de entregar audio"
                    }
                    Thread.sleep(2)
                    continue
                }
                starvationStart = 0L
                if (stopRamp >= 0) {
                    for (i in 0 until count) {
                        val gain = (stopRamp.toFloat() / rampFrames).coerceIn(0f, 1f)
                        pcm[i * 2] *= gain
                        pcm[i * 2 + 1] *= gain
                        stopRamp = (stopRamp - 1).coerceAtLeast(0)
                    }
                }
                if (!playing && hasStarted) startOutput()
                var offset = 0
                val writeStarted = SystemClock.elapsedRealtime()
                while (offset < count * 2) {
                    val written = output.write(pcm, offset, count * 2 - offset)
                    check(written >= 0) { "Error de salida PCM: $written" }
                    offset += written
                    if (written == 0) {
                        check(SystemClock.elapsedRealtime() - writeStarted < 2000) {
                            "La salida dejó de consumir PCM"
                        }
                        Thread.sleep(2)
                    }
                }
                submittedFrames += count
                if (
                    !playing &&
                    (submittedFrames >= prefillFrames ||
                            mixer.frame >= timeline.endFrame ||
                            stopRamp == 0)
                ) {
                    startOutput()
                }
                readOutputState()
                status = if (playing) {
                    "Mezclando A → B · una salida"
                } else {
                    "Preparando salida PCM"
                }
                if (stopRamp == 0) break
            }

            outputStage = "drenaje final"
            output.finish()
            var deadline = SystemClock.elapsedRealtime() + 2000
            while (
                hasStarted &&
                playedFrames < submittedFrames &&
                SystemClock.elapsedRealtime() < deadline
            ) {
                output.checkHealthy()
                if (stop.get() && isPaused) break
                if (isPaused) {
                    if (playing) {
                        output.pause()
                        playing = false
                    }
                    status = if (pause.get()) "Pausado" else "Pausado por otra aplicación"
                    deadline = SystemClock.elapsedRealtime() + 2000
                    Thread.sleep(10)
                    continue
                }
                if (!playing) startOutput()
                readOutputState()
                Thread.sleep(5)
            }
            if (!stop.get()) {
                check(playedFrames >= submittedFrames) {
                    "La salida no confirmó el final del audio"
                }
            }
            status = if (stop.get()) "Prueba detenida" else "Transición finalizada"
        } catch (failure: Exception) {
            error = failure.message ?: "Falló la salida de AutoMix"
            status = "Error: $error"
        } catch (failure: LinkageError) {
            error = "No se pudo cargar el motor de audio: ${failure.message}"
            status = "Error: $error"
        } finally {
            preparedLatch.countDown()
            a.close()
            b.close()
            try {
                track?.close()
            } catch (failure: Exception) {
                if (error == null) {
                    error = failure.message ?: "No se pudo cerrar la salida de AutoMix"
                    status = "Error: $error"
                }
            } finally {
                a.awaitClosed()
                b.awaitClosed()
                stopped = true
            }
        }
    }
}