package com.liora.android.extensions

import android.content.Context
import android.content.res.AssetManager
import android.util.Log
import com.liora.android.data.apple.AppleMusicAccountRepository
import com.liora.android.data.apple.AppleMusicPlaylistRepository
import com.liora.android.data.canvas.SpotifyCanvasRepository
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.data.spotify.SpotifyPlaylistRepository
import com.liora.android.extensions.art.AnimatedArtworkCache
import com.liora.android.extensions.audio.AudioSourceAdapter
import com.liora.android.extensions.audio.DownloadManager
import com.liora.android.extensions.install.ExtensionInstaller
import com.liora.android.extensions.install.PackageValidator
import com.liora.android.extensions.model.AnimatedArtwork
import com.liora.android.extensions.model.ExtensionException
import com.liora.android.extensions.model.ExtensionManifest
import com.liora.android.extensions.model.ProviderType
import com.liora.android.extensions.model.RegistryExtension
import com.liora.android.extensions.net.HttpClient
import com.liora.android.extensions.net.UrlConnectionHttpClient
import com.liora.android.extensions.provider.ProviderEntry
import com.liora.android.extensions.provider.ProviderManager
import com.liora.android.extensions.provider.ProviderRegistry
import com.liora.android.extensions.repository.CatalogEntry
import com.liora.android.extensions.repository.RepositoryManager
import com.liora.android.extensions.repository.RepositoryStore
import com.liora.android.extensions.runtime.ExtensionHostApi
import com.liora.android.extensions.session.AccountManager
import com.liora.android.extensions.session.SessionStore
import com.liora.android.extensions.runtime.JsExtensionRuntime
import com.liora.android.extensions.youtube.YoutubeResolver
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * El sistema de extensiones de Liora, en un solo sitio.
 *
 * Aquí viven las cuatro piezas del circuito:
 *
 * - **Repositorios**: las direcciones que el usuario añade y los registros que
 *   se descargan de ellas.
 * - **Catálogo**: la lista de extensiones disponibles, con su versión, sus
 *   capacidades y sus permisos.
 * - **Instalación**: descarga, verificación por SHA-256, validación del
 *   manifiesto y activación atómica.
 * - **Proveedores**: las extensiones cargadas y en marcha, y el uso que Liora
 *   hace de ellas.
 *
 * El núcleo de la app solo conoce este contrato: el interior de cada
 * extensión es asunto suyo.
 */
class ExtensionsService(
    context: Context,
    private val prefs: LioraPrefs,
    private val http: HttpClient = UrlConnectionHttpClient(),
) {
    private val appContext = context.applicationContext

    /** La raíz donde vive todo lo del sistema de extensiones. */
    private val rootDir: File get() = File(appContext.filesDir, "extensiones").apply { mkdirs() }

    /** El registro de proveedores aportados por las extensiones. */
    val registry = ProviderRegistry()

    /** Las sesiones de cuenta que el usuario ha iniciado. */
    val sessions = SessionStore(appContext)

    /** El resolutor nativo de YouTube Music, compartido por las extensiones. */
    val youtube = YoutubeResolver(sessions, appContext)

    /** Login, validación y selección de las cuentas/canales de YouTube Music. */
    val accounts = AccountManager(sessions, youtube)

    /**
     * El uso de esos proveedores.
     *
     * YouTube Music va por el motor nativo; las demás extensiones siguen
     * pasando por su runtime de JavaScript.
     */
    val providers = ProviderManager(registry, youtube)

    /** Los repositorios que el usuario ha añadido. */
    val repositories = RepositoryManager(
        rootDir = appContext.filesDir,
        http = http,
        store = object : RepositoryStore {
            override fun repositories(): List<String> = prefs.extensionRepositories
            override fun setRepositories(value: List<String>) {
                prefs.extensionRepositories = value
            }
        },
    )

    /** El instalador de extensiones. */
    val installer = ExtensionInstaller(rootDir, http, PackageValidator(appVersion()))

    /**
     * El gestor de descargas de audio.
     *
     * La URL se resuelve por el camino nativo cuando existe y el archivo se
     * baja con el cliente de la app, no con el hilo de la extensión.
     */
    val downloads = DownloadManager(
        context = appContext,
        http = http,
        sourceResolver = { provider, trackId, quality ->
            providers.downloadSource(provider, trackId, quality)
        },
    )

    /** El adaptador que traduce las fuentes de los proveedores a Media3. */
    val audio = AudioSourceAdapter(appContext)

    /** La caché de portadas animadas, compartida por toda la app. */
    private val animatedArtworkCache = AnimatedArtworkCache(appContext)

    /**
     * El Canvas original de Spotify.
     *
     * Vive aquí, junto a las extensiones, porque es otra fuente de portada
     * animada: el reproductor solo ve [AnimatedArtwork] y no le importa si
     * vino de una extensión o de la sesión de Spotify del usuario.
     */
    val spotifyCanvas = SpotifyCanvasRepository(appContext, prefs)

    /** Lee las playlists de la cuenta de Spotify para importarlas a Liora. */
    val spotifyPlaylists = SpotifyPlaylistRepository(
        getJson = spotifyCanvas::authorizedApiGet,
        postPathfinder = spotifyCanvas::authorizedPathfinderPost,
        getPublicHtml = spotifyCanvas::publicGet,
        getWebLibraryJson = spotifyCanvas::harvestLibraryJson,
    )

    /** Lee playlists y álbumes públicos de Apple Music a partir de su enlace web. */
    val appleMusicPlaylists = AppleMusicPlaylistRepository(
        getPublicHtml = spotifyCanvas::publicGet,
        developerTokenProvider = { sessions.appleMusicSession()?.developerToken },
        userTokenProvider = { sessions.appleMusicSession()?.userToken },
    )

    /** Valida la sesión de cuenta de Apple Music antes de guardarla. */
    val appleMusicAccount = AppleMusicAccountRepository()

    private val _revision = MutableStateFlow(0)

    /**
     * Sube cuando una extensión se activa o desactiva.
     *
     * La interfaz la observa para volver a resolver la portada animada de la
     * canción actual sin reiniciar la app.
     */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    // ------------------------------------------------------------- repositorios

    /** Añade un repositorio y descarga su registro. */
    suspend fun addRepository(url: String) = repositories.addRepository(url)

    /** Quita un repositorio de la lista. */
    suspend fun removeRepository(url: String) = repositories.removeRepository(url)

    /** Los repositorios añadidos. */
    fun repositories(): List<String> = repositories.repositories()

    /** El catálogo de extensiones disponibles; YouTube Music ya forma parte de Liora. */
    suspend fun catalog(): List<CatalogEntry> =
        repositories.catalog(installedVersions()).filterNot { it.id.equals(BUILTIN_YOUTUBE_ID, true) }

    // --------------------------------------------------------------- catálogo

    /** Las extensiones instaladas y su versión. */
    fun installedVersions(): Map<String, String> =
        installer.installed()
            .filterNot { it.id.equals(BUILTIN_YOUTUBE_ID, ignoreCase = true) }
            .associate { it.id to it.version }

    /** Las extensiones instaladas, con su estado. */
    fun installedEntries(): List<ProviderEntry> = registry.all()

    // ------------------------------------------------------------ instalación

    /**
     * Instala (o actualiza) una extensión del catálogo.
     *
     * La extensión queda cargada y registrada si todo va bien; si su script
     * falla al arrancar, se instala igual pero se marca con su error, para que
     * el usuario vea qué pasa sin que la app se rompa.
     */
    suspend fun install(entry: RegistryExtension): ProviderEntry = withContext(Dispatchers.IO) {
        if (entry.id.equals(BUILTIN_YOUTUBE_ID, ignoreCase = true)) {
            throw ExtensionException.NotSupported(
                BUILTIN_YOUTUBE_ID,
                "instalar como extensión (YouTube Music ya viene integrado en Liora)",
            )
        }
        val manifest = installer.install(entry)
        load(manifest)
    }

    /** Quita una extensión y la descarga del registro. */
    suspend fun uninstall(extensionId: String) = withContext(Dispatchers.IO) {
        if (isBundled(extensionId)) {
            // Una extensión de serie no debe volver sola al siguiente arranque.
            prefs.removedBundledExtensions = prefs.removedBundledExtensions + extensionId
        }
        registry.find(extensionId)?.runtime?.unload()
        registry.unregister(extensionId)
        installer.remove(extensionId)
        animatedArtworkCache.clear()
        _revision.value = _revision.value + 1
    }

    /** Activa o desactiva una extensión sin desinstalarla. */
    fun setEnabled(extensionId: String, enabled: Boolean) {
        registry.setEnabled(extensionId, enabled)
        prefs.disabledExtensions = if (enabled) {
            prefs.disabledExtensions - extensionId
        } else {
            prefs.disabledExtensions + extensionId
        }
        // Un «no hay portada animada» guardado mientras estaba apagada no
        // puede impedir que se busque ahora que está encendida.
        if (registry.find(extensionId)?.types?.contains(ProviderType.ARTWORK) == true) {
            animatedArtworkCache.clear()
        }
        _revision.value = _revision.value + 1
    }

    /** ¿Está activada una extensión? */
    fun isEnabled(extensionId: String): Boolean =
        extensionId !in prefs.disabledExtensions

    /**
     * Guarda los ajustes de una extensión y la vuelve a cargar.
     *
     * Los ajustes se quedan en la app, no en la extensión: solo se le pasan
     * al inicializarse.
     */
    suspend fun setExtensionSettings(extensionId: String, values: Map<String, String>) =
        withContext(Dispatchers.IO) {
            if (extensionId.equals(BUILTIN_YOUTUBE_ID, ignoreCase = true)) return@withContext
            prefs.extensionSettings = prefs.extensionSettings + (extensionId to values)
            registry.find(extensionId)?.runtime?.unload()
            registry.unregister(extensionId)
            installer.installed().firstOrNull { it.id == extensionId }?.let { load(it) }
        }

    /** Los ajustes que tiene puestos una extensión. */
    fun settingsOf(extensionId: String): Map<String, String> =
        prefs.extensionSettings[extensionId].orEmpty()

    /**
     * Vuelve a cargar las extensiones que usan la sesión de un servicio.
     *
     * La extensión decide en su `initialize` si hay sesión o no, así que
     * después de iniciar sesión hay que recargarla: si no, sigue creyendo
     * que no hay ninguna.
     */
    suspend fun reloadSessionUsers(service: String) = withContext(Dispatchers.IO) {
        for (manifest in installer.installed()) {
            if (manifest.id.equals(BUILTIN_YOUTUBE_ID, ignoreCase = true)) continue
            if (!manifest.permissions.allowsSession(service)) continue
            registry.find(manifest.id)?.runtime?.unload()
            registry.unregister(manifest.id)
            load(manifest)
        }
    }

    /** El manifiesto de una extensión instalada. */
    fun manifestOf(extensionId: String): ExtensionManifest? {
        if (extensionId.equals(BUILTIN_YOUTUBE_ID, ignoreCase = true)) return null
        return installer.installed().firstOrNull { it.id == extensionId }
    }

    // ------------------------------------------------------- portadas animadas

    /**
     * La portada animada de una canción, si hay una extensión activa que la
     * sepa dar.
     *
     * La búsqueda se cachea por canción: ni el reproductor ni la interfaz
     * vuelven a preguntar al proveedor cada vez que se pinta la portada.
     */
    suspend fun animatedArtwork(
        title: String,
        artist: String,
        album: String,
    ): AnimatedArtwork? {
        // Sin proveedor activo no se toca la caché: apagar la extensión debe
        // quitar la animación al instante.
        val available = providers(ProviderType.ARTWORK)
        if (available.isEmpty()) return null
        return animatedArtworkCache.resolve(title, artist, album) {
            providers.animatedArtwork(title, artist, album)
        }
    }

    /** Vacía la caché de portadas animadas. */
    fun clearAnimatedArtworkCache() = animatedArtworkCache.clear()

    // ------------------------------------------------------- extensiones de serie

    /**
     * Copia las extensiones que vienen dentro del APK, si les falta.
     *
     * Solo se siembra una extensión integrada cuando no está instalada y el
     * usuario no la ha quitado. Si cambia la versión empaquetada, se
     * actualiza sola; los ajustes y el estado activado/desactivado viven en
     * las preferencias y no se tocan.
     */
    private fun seedBundledExtensions() {
        val assets: AssetManager = appContext.assets
        val bundled = runCatching { assets.list(BUNDLED_ROOT)?.toList().orEmpty() }
            .getOrDefault(emptyList())
        var updated = false
        for (id in bundled) {
            if (id in prefs.removedBundledExtensions) continue
            val manifestText = runCatching {
                assets.open("$BUNDLED_ROOT/$id/${PackageValidator.MANIFEST_NAME}")
                    .bufferedReader()
                    .use { it.readText() }
            }.getOrNull() ?: continue
            val bundledManifest = runCatching { ExtensionManifest.parse(manifestText) }
                .getOrElse { error ->
                    Log.w("LioraExt", "La extensión integrada '$id' no es válida: ${error.message}")
                    null
                } ?: continue

            val target = installer.directoryOf(bundledManifest.id)
            val current = File(target, PackageValidator.MANIFEST_NAME)
                .takeIf { it.exists() }
                ?.let { file ->
                    runCatching { ExtensionManifest.parse(file.readText()) }.getOrNull()
                }
            if (current != null && current.version == bundledManifest.version) continue

            runCatching {
                if (target.exists()) target.deleteRecursively()
                copyAssetTree("$BUNDLED_ROOT/$id", target)
                updated = true
                Log.i("LioraExt", "Extensión integrada preparada: ${bundledManifest.id} ${bundledManifest.version}")
            }.onFailure { error ->
                Log.w("LioraExt", "No se pudo preparar la extensión integrada '$id': ${error.message}")
            }
        }
        // Una versión nueva de una extensión de serie puede cambiar lo que
        // responde: las respuestas guardadas de la anterior ya no valen.
        if (updated) animatedArtworkCache.clear()
    }

    /** Copia un directorio de assets a disco, respetando su estructura. */
    private fun copyAssetTree(assetPath: String, target: File) {
        val assets = appContext.assets
        val children = assets.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            // Es un fichero (o un directorio vacío): se copia tal cual.
            target.parentFile?.mkdirs()
            if (!target.exists() || target.isDirectory) {
                runCatching {
                    assets.open(assetPath).use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
            return
        }
        target.mkdirs()
        for (child in children) {
            copyAssetTree("$assetPath/$child", File(target, child))
        }
    }

    /** ¿Esta extensión viene dentro del APK? */
    private fun isBundled(extensionId: String): Boolean = runCatching {
        appContext.assets.list("$BUNDLED_ROOT/$extensionId")?.isNotEmpty() == true
    }.getOrDefault(false)

    /**
     * Carga las extensiones instaladas.
     *
     * Se llama al abrir la app: cada extensión se carga en su propio runtime
     * y, si falla, se anota su error sin impedir que las demás funcionen.
     */
    suspend fun loadInstalled(): List<ProviderEntry> = withContext(Dispatchers.IO) {
        seedBundledExtensions()
        val loaded = mutableListOf<ProviderEntry>()
        for (manifest in installer.installed()) {
            if (manifest.id.equals(BUILTIN_YOUTUBE_ID, ignoreCase = true)) {
                // Migración: la antigua extensión JS `ytmusic` ya no participa.
                // El motor Innertube integrado sigue usando el id estable `ytmusic`
                // para reconocer las pistas y las playlists ya guardadas.
                registry.find(manifest.id)?.runtime?.unload()
                registry.unregister(manifest.id)
                installer.remove(manifest.id)
                continue
            }
            val entry = load(manifest)
            loaded += entry
        }
        // Las extensiones ya están disponibles: quien tuviera una canción
        // sonando antes de que terminara la carga puede volver a resolver su
        // portada animada.
        _revision.value = _revision.value + 1
        loaded
    }

    /**
     * Carga una extensión concreta y la registra.
     *
     * La carga puede tardar (el script se compila y se ejecuta): se hace
     * siempre fuera del hilo de la interfaz, que si no se congela.
     */
    private suspend fun load(manifest: ExtensionManifest): ProviderEntry =
        withContext(Dispatchers.IO) { loadNow(manifest) }

    private fun loadNow(manifest: ExtensionManifest): ProviderEntry {
        val directory = installer.directoryOf(manifest.id)
        val scriptFile = File(directory, manifest.entrypoint)
        if (!scriptFile.exists()) {
            val entry = ProviderEntry(
                extensionId = manifest.id,
                displayName = manifest.displayName,
                version = manifest.version,
                types = manifest.types.toSet(),
                runtime = JsExtensionRuntime(
                    manifest,
                    "",
                    ExtensionHostApi(
                        dataDir = File(appContext.filesDir, "extensiones/datos/${manifest.id}"),
                        manifest = manifest,
                        http = http,
                        sessions = sessions,
                        youtube = youtube,
                    ),
                ),
                enabled = false,
                error = "Falta el fichero '${manifest.entrypoint}'",
            )
            registry.register(entry)
            return entry
        }

        val script = scriptFile.readText()
        val host = ExtensionHostApi(
            dataDir = File(appContext.filesDir, "extensiones/datos/${manifest.id}"),
            manifest = manifest,
            http = http,
            assetResolver = { name -> resolveAsset(name) },
            logger = { message -> Log.i("LioraExt", message) },
            sessions = sessions,
            youtube = youtube,
            // Carpetas donde la extension puede escribir: la de sus datos, la
            // de los temporales de descarga y la de las descargas ya hechas.
            extraRoots = listOf(
                File(appContext.cacheDir, "extensiones/descargas"),
                File(appContext.filesDir, "extensiones/descargas"),
            ),
        )
        val runtime = JsExtensionRuntime(
            manifest = manifest,
            script = script,
            host = host,
            settings = prefs.extensionSettings[manifest.id].orEmpty(),
        )
        val enabled = isEnabled(manifest.id)
        val entry = ProviderEntry(
            extensionId = manifest.id,
            displayName = manifest.displayName,
            version = manifest.version,
            types = manifest.types.toSet(),
            runtime = runtime,
            enabled = enabled,
            allowedDomains = manifest.permissions.network,
        )
        registry.register(entry)

        return try {
            runtime.load()
            registry.setError(manifest.id, null)
            entry.copy(enabled = enabled)
        } catch (error: ExtensionException) {
            Log.w("LioraExt", "No se pudo cargar ${manifest.id}: ${error.message}")
            registry.setError(manifest.id, error.message)
            entry.copy(enabled = false, error = error.message)
        } catch (error: Throwable) {
            Log.w("LioraExt", "No se pudo cargar ${manifest.id}", error)
            registry.setError(manifest.id, error.message ?: "error desconocido")
            entry.copy(enabled = false, error = error.message ?: "error desconocido")
        }
    }

    /** La versión de Liora que ven las extensiones. */
    private fun appVersion(): String = try {
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "1.0"
    } catch (_: Exception) {
        "1.0"
    }

    /**
     * Un recurso que trae la propia aplicación, si existe.
     *
     * Solo se expone lo que esté en `res/raw` y con un nombre sobrio: es la
     * vía por la que una extensión de demostración puede servir una pista de
     * prueba sin depender de ningún servicio.
     */
    private fun resolveAsset(name: String): File? {
        if (!name.matches(Regex("[a-z0-9_]{1,40}"))) return null
        val id = appContext.resources.getIdentifier(name, "raw", appContext.packageName)
        if (id == 0) return null
        val file = File(appContext.filesDir, "extensiones/assets/$name")
        file.parentFile?.mkdirs()
        return try {
            appContext.resources.openRawResource(id).use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            file
        } catch (_: Exception) {
            null
        }
    }

    /** Los proveedores de un tipo, para la interfaz. */
    fun providers(type: ProviderType): List<ProviderEntry> = registry.providers(type)

    private companion object {
        const val BUILTIN_YOUTUBE_ID = "ytmusic"

        /** Dónde viven las extensiones que el APK trae consigo. */
        const val BUNDLED_ROOT = "extensions"
    }

}
