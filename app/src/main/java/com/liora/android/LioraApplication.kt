package com.liora.android

import android.app.Application
import com.liora.android.automix.AutoMixManager
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.data.video.VideoStore
import com.liora.android.extensions.ExtensionsService
import com.liora.android.ui.launch.LioraLaunchGate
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

    /**
     * Los vídeos que ya se reprodujeron en modo vídeo, guardados con la pista.
     *
     * Una sola instancia para toda la aplicación: si el reproductor y la
     * interfaz pidieran dos, podrían descargar el mismo vídeo a la vez.
     */
    val videoStore: VideoStore by lazy { VideoStore(this) }

    /** El gestor de AutoMix, publicado por PlaybackService cuando se inicia. */
    var autoMixManager: AutoMixManager? = null

    /**
     * Mantiene viva la escucha del proveedor de portadas: SharedPreferences
     * guarda los listeners en débil, así que la función de baja se conserva
     * aquí mientras viva la aplicación.
     */
    private var coverProviderWatcher: (() -> Unit)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadStarted = AtomicBoolean(false)
    private val loadFinished = CompletableDeferred<Unit>()

    override fun onCreate() {
        super.onCreate()
        prefs = LioraPrefs(this)
        extensions = ExtensionsService(this, prefs)

        // Prepara en segundo plano el token de integridad de YouTube. El primer
        // vídeo necesita un WebView en frío que puede tardar decenas de
        // segundos; calentarlo al arrancar evita que la reproducción de vídeo
        // agote su tiempo de espera. Si hay intro de arranque, espera a que
        // aterrice: crear el WebView bloquea el hilo principal.
        scope.launch {
            LioraLaunchGate.awaitIntro()
            runCatching { extensions.youtube.warmUpPoToken() }
        }

        // Portadas: YouTube Music se resuelve con el motor nativo y cualquier
        // cambio del ajuste vacía las cachés y repinta la biblioteca. Al
        // arrancar no se borra nada: las portadas ya guardadas con cada pista
        // son definitivas, como sus letras.
        ArtworkRepository.refreshCoverProvider(this)
        ArtworkRepository.installYoutubeCoverSearch { title, artist, album ->
            extensions.providers.coverArtwork(title, artist, album)
        }
        coverProviderWatcher = prefs.watchCoverProvider { provider ->
            ArtworkRepository.onCoverProviderChanged(this, provider)
        }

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
