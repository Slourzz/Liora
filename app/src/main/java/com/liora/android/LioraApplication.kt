package com.liora.android

import android.app.Application
import com.liora.android.automix.AutoMixManager
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.extensions.ExtensionsService
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * La aplicación comparte una única instancia del sistema de extensiones.
 *
 * La actividad, el reproductor y el servicio de descargas tienen que ver los
 * mismos proveedores: cargar Rhino dos veces duplicaría los runtimes y una
 * descarga que empezara en segundo plano podría no encontrar la extensión que
 * abrió la búsqueda en primer plano.
 */
class LioraApplication : Application() {

    lateinit var prefs: LioraPrefs
        private set

    lateinit var extensions: ExtensionsService
        private set

    /** El gestor de AutoMix, publicado por PlaybackService cuando se inicia. */
    var autoMixManager: AutoMixManager? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadStarted = AtomicBoolean(false)
    private val loadFinished = CompletableDeferred<Unit>()

    override fun onCreate() {
        super.onCreate()
        prefs = LioraPrefs(this)
        extensions = ExtensionsService(this, prefs)
        ensureExtensionsLoaded()
    }

    /**
     * Carga las extensiones instaladas una sola vez.
     *
     * Se puede llamar desde la interfaz y desde el servicio: gane quien gane,
     * la segunda llamada espera a la misma carga en lugar de empezar otra.
     */
    fun ensureExtensionsLoaded() {
        if (!loadStarted.compareAndSet(false, true)) return
        scope.launch {
            runCatching { extensions.loadInstalled() }
            loadFinished.complete(Unit)
        }
    }

    /** Espera a que los proveedores estén listos antes de resolver o bajar. */
    suspend fun awaitExtensionsLoaded() {
        ensureExtensionsLoaded()
        loadFinished.await()
    }
}
