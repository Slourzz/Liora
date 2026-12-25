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
import com.liora.android.automix.dsp.MixSpatialProcessor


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
    private val spatialEnabled: () -> Boolean = { false },
    private val onEndingSoon: (() -> Unit)? = null,
    private val mediaIdA: String = uriA.toString(),
    private val mediaIdB: String = uriB.toString(),
) : AutoCloseable {
    private val httpClient = okhttp3.OkHttpClient.Builder()
        .fastFallback(true)
        .build()

    private val dataSourceA = if (uriA.scheme in listOf("http", "https")) {
        com.liora.android.automix.analysis.OkHttpMediaDataSource(
            baseClient = httpClient,
            url = uriA.toString(),
            headers = com.liora.android.extensions.audio.ProviderSourceRegistry.headersFor(uriA.toString()).orEmpty(),
            totalSizeBytes = -1L,
            cacheKey = mediaIdA,
        )
    } else null

    private val dataSourceB = if (uriB.scheme in listOf("http", "https")) {
        com.liora.android.automix.analysis.OkHttpMediaDataSource(
            baseClient = httpClient,
            url = uriB.toString(),
            headers = com.liora.android.extensions.audio.ProviderSourceRegistry.headersFor(uriB.toString()).orEmpty(),
            totalSizeBytes = -1L,
            cacheKey = mediaIdB,
        )
    } else null

    private val a = StreamingMixDeck(
        context.applicationContext,
        uriA,
        timeline.sampleRate,
        timeline.aFrames,
        sourceA,
        mediaDataSource = dataSourceA,
    )
    private val b = StreamingMixDeck(
        context.applicationContext,
        uriB,
        timeline.sampleRate,
        timeline.bFrames,
        sourceB,
        mediaDataSource = dataSourceB,
    )
    private val mixer = TwoDeckMixer(
        a.ring,
        b.ring,
        timeline,
        dspPlan = dspPlan,
        aRealFrames = { a.actualFrames },
        bRealFrames = { b.actualFrames },
    )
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

    @Volatile
    private var initialSkipMs = 0L

    fun playPrepared(skipMs: Long = 0L) {
        check(started && prepared && !stop.get())
        initialSkipMs = skipMs.coerceIn(0L, 200L)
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
        dataSourceA?.close()
        dataSourceB?.close()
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
            val spatial = MixSpatialProcessor(timeline.sampleRate)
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
            val startRampFrames = (timeline.sampleRate * 12 / 1000).coerceAtLeast(1)
            val endRampFrames = (timeline.sampleRate * 25 / 1000).coerceAtLeast(1)
            var startFrameCounter = 0L
            val endingLeadFrames = (timeline.sampleRate * 65 / 1000).coerceAtLeast(1)
            var endingNotified = false

            fun applyEdgeRamps(buffer: FloatArray, count: Int) {
                if (startFrameCounter < startRampFrames) {
                    for (i in 0 until count) {
                        if (startFrameCounter >= startRampFrames) break
                        val t = (startFrameCounter.toFloat() / startRampFrames).coerceIn(0f, 1f)
                        val gain = kotlin.math.sin(t * Math.PI * 0.5).toFloat()
                        buffer[i * 2] *= gain
                        buffer[i * 2 + 1] *= gain
                        startFrameCounter++
                    }
                }
                val framesToEnd = timeline.endFrame - mixer.frame
                if (framesToEnd < endRampFrames + count) {
                    for (i in 0 until count) {
                        val remaining = (framesToEnd + count - i).coerceAtLeast(0L)
                        if (remaining < endRampFrames) {
                            val t = (remaining.toFloat() / endRampFrames).coerceIn(0f, 1f)
                            val gain = kotlin.math.sin(t * Math.PI * 0.5).toFloat()
                            buffer[i * 2] *= gain
                            buffer[i * 2 + 1] *= gain
                        }
                    }
                }
            }

            // Marcamos el motor como listo sin pre-escribir AudioTrack todavía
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

            if (initialSkipMs > 0L) {
                val skipFrames = (timeline.sampleRate * initialSkipMs / 1000L).toInt()
                var skipped = 0
                val trash = FloatArray(mixer.blockFrames * 2)
                while (skipped < skipFrames && mixer.frame < timeline.endFrame) {
                    val n = mixer.render(trash)
                    if (n <= 0) break
                    skipped += n
                }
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
                spatial.process(pcm, count, spatialEnabled())
                applyEdgeRamps(pcm, count)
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
                    (submittedFrames >= mixer.blockFrames ||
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
                if (!endingNotified && !stop.get() && (submittedFrames - playedFrames) <= endingLeadFrames) {
                    endingNotified = true
                    onEndingSoon?.invoke()
                }
                Thread.sleep(5)
            }
            output.finish()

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
            dataSourceA?.close()
            dataSourceB?.close()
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