package com.liora.android.extensions.session

import com.liora.android.extensions.youtube.YtMusicAuthClient
import com.liora.android.extensions.youtube.YtMusicAuthException
import com.liora.android.extensions.youtube.YoutubeResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Las cuentas de YouTube Music y el canal con el que se habla con YouTube.
 *
 * La regla de oro: una sesión candidata se prueba contra el menú de cuentas
 * **antes** de guardarla. Si la prueba falla, la sesión que estaba activa no se
 * toca. Así un inicio de sesión a medias, una cookie caducada o un canal que ya
 * no existe no pueden dejar la app con una identidad rota que responda 401 a
 * todo.
 *
 * El almacén ([SessionStore]) sigue siendo el dueño de los datos; este gestor
 * coordina la validación, el cambio de identidad y el aviso al resolutor de
 * YouTube para que no reutilice respuestas de la cuenta anterior.
 */
class AccountManager(
    private val store: SessionStore,
    private val youtube: YoutubeResolver,
    private val authClient: YtMusicAuthClient = YtMusicAuthClient(),
) {

    private val _accounts = MutableStateFlow(store.youtubeAccounts())
    val accounts: StateFlow<List<GoogleAccountSession>> = _accounts.asStateFlow()

    private val _session = MutableStateFlow(store.activeYoutubeSession())
    val session: StateFlow<YoutubeSession?> = _session.asStateFlow()

    // ------------------------------------------------------------- consulta

    /** Vuelve a leer el almacén sin forzar un cambio de sesión. */
    fun reload() {
        _accounts.value = store.youtubeAccounts()
        _session.value = store.activeYoutubeSession()
    }

    /** ¿Hay alguna cuenta guardada? */
    fun hasAccounts(): Boolean = store.youtubeAccounts().isNotEmpty()

    /**
     * Deja las cookies de [accountId] en el navegador interno para que el
     * usuario pueda elegir un canal en la página real de YouTube.
     *
     * Devuelve false si la cuenta ya no existe.
     */
    suspend fun prepareNewLogin() {
        // Espera las confirmaciones del CookieManager: abrir Google antes de
        // terminar el borrado es lo que deja el WebView con cookies mezcladas.
        BrowserSession.clearGoogleCookiesAndWait()
    }

    suspend fun prepareChannelSwitcher(accountId: String): Boolean {
        val account = store.youtubeAccount(accountId) ?: return false
        BrowserSession.installGoogleCookiesAndWait(account.cookie)
        return true
    }

    /** Restaura en el WebView la cuenta activa cuando se cancela un login. */
    fun restoreBrowserSession() {
        val account = store.activeYoutubeAccount()
        if (account == null) BrowserSession.clearGoogleCookies()
        else BrowserSession.installGoogleCookies(account.cookie)
    }

    // --------------------------------------------------------------- alta

    /**
     * Valida una sesión capturada en el navegador y la guarda.
     *
     * [mode] distingue un inicio de sesión nuevo de un cambio de canal dentro
     * de la cuenta que ya estaba activa. [accountId] solo se usa en el segundo
     * caso y evita crear una cuenta nueva para la misma persona.
     */
    suspend fun applyCaptured(
        captured: CapturedSession,
        mode: WebSessionMode,
        accountId: String? = null,
    ): Result<Unit> = try {
        if (!captured.loggedIn) {
            throw YtMusicAuthException("La página no ha confirmado una sesión iniciada")
        }
        if (!hasApiSid(captured.cookie)) {
            throw YtMusicAuthException("Iniciar sesión no ha dejado una cookie con la que firmar")
        }

        // La prueba de vida: si el menú de cuentas no contesta con una
        // cabecera de cuenta, la pareja cookie/canal no sirve.
        val accountInfo = validate(captured)

        val existing = store.youtubeAccounts()
        val targetId = when (mode) {
            WebSessionMode.SWITCH_CHANNEL -> accountId
                ?: store.activeYoutubeAccountId()
                ?: accountIdFor(captured.cookie)
            WebSessionMode.SIGN_IN -> existing.firstOrNull { previous ->
                accountInfo.email.isNotBlank() &&
                    previous.email.equals(accountInfo.email, ignoreCase = true)
            }?.accountId ?: accountIdFor(captured.cookie)
        }
        val previous = existing.firstOrNull { it.accountId == targetId }
        if (mode == WebSessionMode.SWITCH_CHANNEL && accountId != null && previous == null) {
            throw YtMusicAuthException(
                "La cuenta que abrió el selector ya no está guardada. Vuelve a abrirlo desde Ajustes.",
            )
        }
        if (mode == WebSessionMode.SWITCH_CHANNEL && previous != null) {
            // Si Google sí devuelve un correo para ambas capturas, no permitas
            // asociar otra cuenta al registro original. Algunos canales de
            // marca solo exponen @handle; en ese caso no hay correo comparable.
            val oldEmail = previous.email.takeIf { it.contains('@') && !it.startsWith('@') }
            val newEmail = accountInfo.email.takeIf { it.contains('@') && !it.startsWith('@') }
            if (oldEmail != null && newEmail != null &&
                !oldEmail.equals(newEmail, ignoreCase = true)
            ) {
                throw YtMusicAuthException(
                    "El navegador seleccionó otra cuenta de Google. Cancela y añade esa cuenta por separado.",
                )
            }
        }

        val capturedProfile = profileFromCaptured(accountInfo, captured, previous)
        val channels = runCatching { listChannels(captured) }.getOrDefault(emptyList())
        val profiles = mergeProfiles(
            previous = previous?.profiles.orEmpty(),
            captured = capturedProfile,
            channels = channels,
            authUser = captured.authUser,
        )

        val account = GoogleAccountSession(
            accountId = targetId,
            cookie = captured.cookie,
            name = accountInfo.name.ifBlank {
                previous?.name?.takeIf { it.isNotBlank() } ?: "YouTube"
            },
            email = accountInfo.email.ifBlank { previous?.email.orEmpty() },
            avatar = accountInfo.avatar ?: previous?.avatar,
            sapisid = sapisidOf(captured.cookie) ?: previous?.sapisid,
            profiles = profiles,
            activeProfileId = capturedProfile.profileId,
            visitorData = captured.visitorData?.takeIf { it.isNotBlank() } ?: previous?.visitorData,
            clientVersion = captured.clientVersion?.takeIf { it.isNotBlank() }
                ?: previous?.clientVersion,
        )

        // Nada se ha escrito hasta este punto: la validación ya pasó.
        store.upsertYoutubeAccount(account, activate = true)
        publish()
        Result.success(Unit)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        Result.failure(error)
    }

    /**
     * Cambia el canal activo sin volver a pasar por el navegador.
     *
     * El canal elegido también se valida: un `dataSyncId` caducado responde
     * 401 y es mejor saberlo antes de guardarlo que descubrirlo con cada
     * canción.
     */
    suspend fun selectProfile(accountId: String, profileId: String): Result<Unit> = try {
        val account = store.youtubeAccount(accountId)
            ?: throw YtMusicAuthException("La cuenta ya no está guardada")
        val profile = account.profiles.firstOrNull { it.profileId == profileId }
            ?: throw YtMusicAuthException("El canal ya no está guardado")

        val alreadyActive = store.activeYoutubeAccountId() == accountId &&
            store.activeYoutubeProfileId() == profileId
        if (!alreadyActive) {
            validateProfile(account, profile)
            if (!store.selectYoutubeProfile(accountId, profileId)) {
                throw YtMusicAuthException("No se pudo activar el canal")
            }
            publish()
        } else {
            reload()
        }
        Result.success(Unit)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        Result.failure(error)
    }

    /**
     * Vuelve a enumerar los canales de una cuenta.
     *
     * La lista que responde Google manda, pero nunca borra el canal activo si
     * la respuesta viene incompleta.
     */
    suspend fun refreshProfiles(accountId: String? = null): Result<Unit> = try {
        val id = accountId ?: store.activeYoutubeAccountId()
            ?: return Result.success(Unit)
        val account = store.youtubeAccount(id)
            ?: return Result.success(Unit)
        val active = account.profiles.firstOrNull { it.profileId == account.activeProfileId }
            ?: account.profiles.firstOrNull()
        if (active != null) validateProfile(account, active)

        val channels = listChannels(
            cookie = account.cookie,
            authUser = active?.authUser,
            pageId = active?.pageId,
            dataSyncId = active?.dataSyncId,
            visitorData = account.visitorData,
            clientVersion = account.clientVersion,
        )
        if (channels.isNotEmpty()) {
            val detected = profilesFromChannels(channels, active?.authUser)
            val merged = mergeDetectedProfiles(account.profiles, detected)
            val activeId = account.activeProfileId
                ?.takeIf { saved -> merged.any { it.profileId == saved } }
                ?: merged.firstOrNull()?.profileId
            val activate = store.activeYoutubeAccountId() == id
            store.upsertYoutubeAccount(
                account.copy(profiles = merged, activeProfileId = activeId),
                activate = activate,
            )
            reload()
        }
        Result.success(Unit)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        Result.failure(error)
    }

    // -------------------------------------------------------------- borrado

    /** Quita una cuenta y activa otra, si queda alguna. */
    fun removeAccount(accountId: String): Boolean {
        if (store.youtubeAccount(accountId) == null) return false
        store.removeYoutubeAccount(accountId)
        restoreBrowserSession()
        publish()
        return true
    }

    /** Cierra todas las sesiones de YouTube Music y limpia el navegador. */
    fun signOut() {
        store.signOutYoutube()
        BrowserSession.clearGoogleCookies()
        publish()
    }

    /** Libera el cliente HTTP de validación. */
    fun close() {
        authClient.close()
    }

    // ------------------------------------------------------------ validación

    /**
     * Prueba una captura contra `account_menu`.
     *
     * Se reintenta una vez: justo después de volver de Google, la cookie puede
     * tardar un instante en valer para todas las rutas.
     */
    private suspend fun validate(captured: CapturedSession): AuthAccount {
        var lastError: Exception? = null
        repeat(2) { attempt ->
            try {
                val account = authClient.accountMenu(
                    cookie = captured.cookie,
                    authUser = captured.authUser,
                    pageId = captured.pageId,
                    dataSyncId = captured.dataSyncId,
                    visitorData = captured.visitorData,
                    clientVersion = captured.clientVersion,
                )
                if (account != null) return account
                lastError = YtMusicAuthException(
                    "YouTube no ha confirmado la cuenta; puede que la sesión ya no valga",
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: YtMusicAuthException) {
                lastError = error
            }
            if (attempt == 0) delay(750L)
        }
        throw lastError ?: YtMusicAuthException("No se pudo comprobar la cuenta")
    }

    /** La misma prueba, con un canal ya guardado. */
    private suspend fun validateProfile(
        account: GoogleAccountSession,
        profile: YouTubeProfile,
    ) {
        authClient.accountMenu(
            cookie = account.cookie,
            authUser = profile.authUser,
            pageId = profile.pageId,
            dataSyncId = profile.dataSyncId,
            visitorData = account.visitorData,
            clientVersion = account.clientVersion,
        ) ?: throw YtMusicAuthException(
            "YouTube no ha confirmado el canal «${profile.name}»",
        )
    }

    // -------------------------------------------------------------- perfiles

    private fun profileFromCaptured(
        info: AuthAccount,
        captured: CapturedSession,
        previous: GoogleAccountSession?,
    ): YouTubeProfile {
        val name = info.name.ifBlank {
            previous?.name?.takeIf { it.isNotBlank() } ?: "Personal"
        }
        val dataSyncId = normalizeDataSyncId(captured.dataSyncId)
        return YouTubeProfile(
            profileId = profileIdFor(captured.pageId, dataSyncId, name),
            name = name,
            handle = info.email.takeIf { it.startsWith("@") }.orEmpty(),
            avatar = info.avatar ?: previous?.avatar,
            pageId = captured.pageId,
            dataSyncId = dataSyncId,
            authUser = captured.authUser?.takeIf { it.isNotBlank() } ?: "0",
            isBrandAccount = captured.pageId != null,
        )
    }

    private fun profilesFromChannels(
        channels: List<AuthChannel>,
        authUser: String?,
    ): List<YouTubeProfile> = channels.mapNotNull { channel ->
        val dataSyncId = normalizeDataSyncId(channel.dataSyncId)
        if (channel.pageId == null && dataSyncId == null) return@mapNotNull null
        YouTubeProfile(
            profileId = profileIdFor(channel.pageId, dataSyncId, channel.name),
            name = channel.name,
            handle = channel.handle,
            avatar = channel.avatar,
            pageId = channel.pageId,
            dataSyncId = dataSyncId,
            authUser = authUser?.takeIf { it.isNotBlank() } ?: "0",
            isBrandAccount = channel.pageId != null,
        )
    }

    /**
     * Junta el canal capturado con los que enumera Google.
     *
     * El capturado manda porque es el que acaba de confirmar el menú de
     * cuentas. Los canales enumerados se añaden si no son el mismo. Los
     * perfiles provisionales (sin id real) se descartan cuando Google ya
     * conoce canales de verdad, pero un perfil real que la respuesta omita se
     * conserva.
     */
    private fun mergeProfiles(
        previous: List<YouTubeProfile>,
        captured: YouTubeProfile,
        channels: List<AuthChannel>,
        authUser: String?,
    ): List<YouTubeProfile> {
        val detected = profilesFromChannels(channels, authUser)
        val result = mutableListOf(captured)
        for (profile in detected) {
            if (!sameProfile(profile, captured)) result += profile
        }
        for (profile in previous) {
            if (sameProfile(profile, captured)) continue
            if (result.any { sameProfile(it, profile) }) continue
            if (detected.isNotEmpty() && profile.profileId.startsWith("profile:")) continue
            result += profile
        }
        return result
    }

    private fun mergeDetectedProfiles(
        previous: List<YouTubeProfile>,
        detected: List<YouTubeProfile>,
    ): List<YouTubeProfile> {
        if (detected.isEmpty()) return previous
        val result = detected.toMutableList()
        for (profile in previous) {
            if (result.any { sameProfile(it, profile) }) continue
            if (profile.profileId.startsWith("profile:")) continue
            result += profile
        }
        return result
    }

    /** ¿Los dos perfiles son la misma identidad de YouTube? */
    private fun sameProfile(a: YouTubeProfile, b: YouTubeProfile): Boolean {
        if (!a.pageId.isNullOrBlank() || !b.pageId.isNullOrBlank()) {
            return !a.pageId.isNullOrBlank() && a.pageId == b.pageId
        }
        if (!a.dataSyncId.isNullOrBlank() || !b.dataSyncId.isNullOrBlank()) {
            return !a.dataSyncId.isNullOrBlank() && a.dataSyncId == b.dataSyncId
        }
        return a.profileId == b.profileId
    }

    // -------------------------------------------------------------- canales

    private suspend fun listChannels(captured: CapturedSession): List<AuthChannel> {
        val list = runCatching {
            authClient.accountsList(
                cookie = captured.cookie,
                authUser = captured.authUser,
                pageId = captured.pageId,
                dataSyncId = captured.dataSyncId,
                visitorData = captured.visitorData,
                clientVersion = captured.clientVersion,
            )
        }.getOrDefault(emptyList())
        if (list.isNotEmpty()) return list
        return runCatching {
            authClient.accountSwitcher(
                cookie = captured.cookie,
                authUser = captured.authUser,
                pageId = captured.pageId,
                dataSyncId = captured.dataSyncId,
                visitorData = captured.visitorData,
                clientVersion = captured.clientVersion,
            )
        }.getOrDefault(emptyList())
    }

    private suspend fun listChannels(
        cookie: String,
        authUser: String?,
        pageId: String?,
        dataSyncId: String?,
        visitorData: String?,
        clientVersion: String?,
    ): List<AuthChannel> {
        val list = runCatching {
            authClient.accountsList(
                cookie = cookie,
                authUser = authUser,
                pageId = pageId,
                dataSyncId = dataSyncId,
                visitorData = visitorData,
                clientVersion = clientVersion,
            )
        }.getOrDefault(emptyList())
        if (list.isNotEmpty()) return list
        return runCatching {
            authClient.accountSwitcher(
                cookie = cookie,
                authUser = authUser,
                pageId = pageId,
                dataSyncId = dataSyncId,
                visitorData = visitorData,
                clientVersion = clientVersion,
            )
        }.getOrDefault(emptyList())
    }

    // --------------------------------------------------------------- estado

    /**
     * Publica el estado nuevo y avisa al resolutor.
     *
     * El orden importa: el almacén ya está escrito, la sesión se aplica al
     * motor y solo entonces la interfaz ve el cambio.
     */
    private fun publish() {
        val session = store.activeYoutubeSession()
        youtube.onSessionChanged(session)
        _accounts.value = store.youtubeAccounts()
        _session.value = session
    }
}
