package com.liora.android.debug

import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.util.Printer
import android.view.Window
import androidx.metrics.performance.FrameDataApi24
import androidx.metrics.performance.JankStats
import androidx.metrics.performance.PerformanceMetricsState
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Diagnóstico de jank para builds debuggable de Liora.
 *
 * JankStats informa qué frames fueron lentos. El watchdog toma una muestra de
 * la pila del hilo principal mientras un mensaje de UI sigue ejecutándose; si
 * encuentra código de Liora, informa el archivo y la línea de esa muestra.
 *
 * La pila es una pista del trabajo activo, no una atribución causal universal:
 * los cuellos de botella de RenderThread/GPU no tienen por qué bloquear el hilo
 * principal y deben analizarse con las secciones de Trace/Perfetto añadidas.
 */
object LioraJankDiagnostics {
    private const val TAG = "LioraJank"
    // Umbral = dos intervalos de refresco: ~33,3 ms a 60 Hz, 22,2 ms a 90 Hz.
    @Volatile
    private var slowDispatchThresholdNs = 33_333_333L
    private const val WATCHDOG_INTERVAL_MS = 8L
    private const val MAX_APP_STACK_FRAMES = 12

    private val mainLooper = Looper.getMainLooper()
    private val mainThread = mainLooper.thread
    private val mainHandler = Handler(mainLooper)
    private val started = AtomicBoolean(false)
    private val dispatchStartedAtNs = AtomicLong(0L)
    private val nextDispatchId = AtomicLong(0L)
    private val activeDispatchId = AtomicLong(0L)
    private val reportedDispatchId = AtomicLong(0L)
    private val dispatchDescription = AtomicReference("")
    private val uiStates = ConcurrentHashMap<String, String>()

    @Volatile
    private var currentScreen: String = "unknown"

    @Volatile
    private var stateUpdater: ((String, String) -> Unit)? = null

    @Volatile
    private var jankStats: JankStats? = null

    @Volatile
    private var watchdogThread: HandlerThread? = null

    @Volatile
    private var watchdogHandler: Handler? = null

    private val mainLooperPrinter = Printer { message ->
        when {
            message.startsWith(">>>>> Dispatching") -> {
                dispatchDescription.set(message.take(240))
                activeDispatchId.set(nextDispatchId.incrementAndGet())
                dispatchStartedAtNs.set(SystemClock.elapsedRealtimeNanos())
            }

            message.startsWith("<<<<< Finished") -> {
                val startedAt = dispatchStartedAtNs.getAndSet(0L)
                val dispatchId = activeDispatchId.getAndSet(0L)
                if (startedAt != 0L) {
                    val elapsedNs = SystemClock.elapsedRealtimeNanos() - startedAt
                    if (elapsedNs >= slowDispatchThresholdNs) {
                        val stackWasCaptured = reportedDispatchId.get() == dispatchId
                        val elapsedMs = elapsedNs / 1_000_000.0
                        Log.w(
                            TAG,
                            "SLOW_UI_DISPATCH ${formatMs(elapsedMs)} ms; " +
                                "screen=$currentScreen; stackCaptured=$stackWasCaptured; " +
                                "${dispatchDescription.get()}"
                        )
                    }
                }
            }
        }
    }

    private val watchdogRunnable = object : Runnable {
        override fun run() {
            val startedAt = dispatchStartedAtNs.get()
            if (startedAt != 0L) {
                val elapsedNs = SystemClock.elapsedRealtimeNanos() - startedAt
                val dispatchId = activeDispatchId.get()

                if (
                    elapsedNs >= slowDispatchThresholdNs &&
                    dispatchId != 0L &&
                    reportedDispatchId.get() != dispatchId
                ) {
                    // Thread.stackTrace consulta la pila del hilo principal desde
                    // este hilo observador, sin bloquearlo ni hacer I/O en él.
                    val stack = mainThread.stackTrace
                    if (
                        dispatchStartedAtNs.get() == startedAt &&
                        activeDispatchId.get() == dispatchId
                    ) {
                        reportedDispatchId.set(dispatchId)
                        logSampledMainThreadStack(elapsedNs, stack)
                    }
                }
            }
            watchdogHandler?.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    /** Inicia el monitor. Debe llamarse cuando la Activity ya tiene Window activa. */
    fun start(window: Window) {
        val decorView = window.decorView
        val context = decorView.context
        val isDebuggable =
            (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) return

        val refreshRate = decorView.display?.refreshRate?.takeIf { it > 0f } ?: 60f
        slowDispatchThresholdNs = (2_000_000_000.0 / refreshRate).toLong()

        if (!started.compareAndSet(false, true)) {
            jankStats?.isTrackingEnabled = true
            return
        }

        try {
            val holder = PerformanceMetricsState.getHolderForHierarchy(window.decorView)
            stateUpdater = { key, value -> holder.state?.putState(key, value) }
            holder.state?.putState("Activity", "MainActivity")
            uiStates.forEach { (key, value) -> holder.state?.putState(key, value) }

            jankStats = JankStats.createAndTrack(
                window,
                JankStats.OnFrameListener { frameData ->
                    if (frameData.isJank) {
                        // UI duration excludes RenderThread. On API 24+, the CPU
                        // duration includes both UI and RenderThread (but not GPU).
                        val uiMs = frameData.frameDurationUiNanos / 1_000_000.0
                        val cpuMs = (frameData as? FrameDataApi24)
                            ?.frameDurationCpuNanos
                            ?.div(1_000_000.0)
                        val renderThreadMs = cpuMs?.let { (it - uiMs).coerceAtLeast(0.0) }
                        val cpuDetails = if (cpuMs != null) {
                            "; cpuNonGpu=${formatMs(cpuMs)} ms" +
                                "; renderThreadCpuApprox=${formatMs(renderThreadMs ?: 0.0)} ms"
                        } else {
                            ""
                        }
                        Log.w(
                            TAG,
                            "FRAME_JANK ui=${formatMs(uiMs)} ms$cpuDetails; " +
                                "screen=$currentScreen; states=${uiStates.entries.joinToString { "${it.key}=${it.value}" }}"
                        )
                    }
                }
            )
            jankStats?.isTrackingEnabled = true
        } catch (error: Throwable) {
            // El watchdog de Looper sigue siendo útil aunque FrameMetrics/JankStats
            // no pueda inicializarse en una ventana concreta.
            Log.e(TAG, "No se pudo iniciar JankStats; queda activo el watchdog", error)
        }

        installMainThreadWatchdog()
        Log.i(
            TAG,
            "Diagnóstico activado (solo build debuggable); " +
                "refresh=${formatMs(refreshRate.toDouble())} Hz; " +
                "umbralUI=${formatMs(slowDispatchThresholdNs / 1_000_000.0)} ms; " +
                "filtro: adb logcat -s $TAG"
        )
    }

    /** Actualiza el contexto que JankStats adjunta a los frames y que Logcat imprime. */
    fun setUiState(key: String, value: String) {
        val previousValue = uiStates.put(key, value)
        if (previousValue == value) return
        if (key == "Screen") currentScreen = value

        val update = Runnable { stateUpdater?.invoke(key, value) }
        if (Looper.myLooper() === mainLooper) {
            update.run()
        } else {
            mainHandler.post(update)
        }
    }

    /** Pausa los observadores mientras la Activity está en segundo plano. */
    fun stop() {
        if (!started.compareAndSet(true, false)) return

        jankStats?.isTrackingEnabled = false
        jankStats = null
        stateUpdater = null
        uninstallMainThreadWatchdog()
    }

    private fun installMainThreadWatchdog() {
        // Liora no instala otro Printer de Looper. setMessageLogging sustituye
        // cualquier Printer previo, por eso se limita a builds debuggable.
        mainLooper.setMessageLogging(mainLooperPrinter)

        val thread = HandlerThread("Liora-JankWatchdog", Process.THREAD_PRIORITY_DEFAULT)
        thread.start()
        watchdogThread = thread
        val handler = Handler(thread.looper)
        watchdogHandler = handler
        handler.post(watchdogRunnable)
    }

    private fun uninstallMainThreadWatchdog() {
        mainLooper.setMessageLogging(null)
        watchdogHandler?.removeCallbacks(watchdogRunnable)
        watchdogHandler = null
        watchdogThread?.quitSafely()
        watchdogThread = null
        dispatchStartedAtNs.set(0L)
        activeDispatchId.set(0L)
        reportedDispatchId.set(0L)
    }

    private fun logSampledMainThreadStack(elapsedNs: Long, stack: Array<StackTraceElement>) {
        val appFrames = stack.filter {
            it.className.startsWith("com.liora.android.") && it.lineNumber > 0
        }.take(MAX_APP_STACK_FRAMES)

        val elapsedMs = formatMs(elapsedNs / 1_000_000.0)
        if (appFrames.isEmpty()) {
            Log.w(
                TAG,
                "SLOW_UI_STACK ${elapsedMs} ms; screen=$currentScreen; " +
                    "no aparece un frame Kotlin de Liora en la pila. " +
                    "Si el jank persiste, revisar RenderThread/GPU con Perfetto."
            )
            return
        }

        val stackText = appFrames.joinToString(separator = "\n") { frame ->
            "  at ${frame.className}.${frame.methodName}(${frame.fileName ?: "?"}:${frame.lineNumber})"
        }
        Log.w(
            TAG,
            "SLOW_UI_STACK ${elapsedMs} ms; screen=$currentScreen; " +
                "dispatch=${dispatchDescription.get()}\n$stackText"
        )
    }

    private fun formatMs(value: Double): String = String.format(Locale.US, "%.2f", value)
}
