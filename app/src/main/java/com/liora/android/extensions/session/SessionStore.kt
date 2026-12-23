package com.liora.android.extensions.session

import android.content.Context
import android.util.Base64
import com.liora.android.data.apple.AppleMusicSession
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

/**
 * Las sesiones de cuenta con las que la app ha iniciado sesión.
 *
 * YouTube (y otros servicios) exigen una sesión con cookies para servir el
 * audio: sin ella responden "inicia sesión para confirmar que no eres un
 * bot" y no dan ninguna fuente. Esta clase guarda esas cookies para que la
 * app pueda entregárselas al proveedor que las necesita.
 *
 * Las cookies **no** se guardan en claro: se cifran con una clave que vive
 * en el almacén de claves del propio Android (`AndroidKeyStore`), de forma que
 * un fichero copiado del almacenamiento de la app no sirve de nada.
 *
 * YouTube Music admite varias cuentas de Google y, dentro de cada una, varios
 * canales (el propio y los de marca). El registro completo se guarda como un
 * único documento cifrado; la cuenta y el canal activos se guardan aparte para
 * no tener que reescribir el documento en cada lectura. La sesión única de las
 * versiones anteriores se migra sola la primera vez.
 *
 * Aquí no hay ningún secreto escrito a mano: la sesión la consigue el
 * usuario iniciando sesión en la página real del servicio.
 */
class SessionStore(context: Context) {

    private val appContext = context.applicationContext

    private val prefs = appContext.getSharedPreferences("liora_sesiones", Context.MODE_PRIVATE)

    // ------------------------------------------------------- API de servicio

    /**
     * Guarda la sesión de un servicio.
     *
     * Para YouTube mantiene además el registro multcuenta: si la cookie ya se
     * conocía, actualiza esa cuenta; si no, crea una con un perfil personal.
     * Para el resto de servicios conserva el comportamiento de siempre.
     */
    fun save(service: String, cookies: String, sapisid: String? = null, avatarUrl: String? = null) {
        if (service == YOUTUBE) {
            saveYoutubeSession(cookies, sapisid, avatarUrl)
            return
        }
        val clean = cookies.trim()
        if (clean.isEmpty()) {
            prefs.edit()
                .remove(key(service))
                .remove(keySapisid(service))
                .remove(keyAvatar(service))
                .apply()
            return
        }
        prefs.edit()
            .putString(key(service), encrypt(clean))
            .putString(keySapisid(service), sapisid?.trim().orEmpty())
            .apply()
        avatarUrl?.trim()?.takeIf { it.isNotEmpty() }?.let {
            prefs.edit().putString(keyAvatar(service), it).apply()
        }
    }

    /** La dirección de la foto de la cuenta activa, si la hay. */
    fun avatarUrl(service: String): String? = if (service == YOUTUBE) {
        activeYoutubeAvatar()
    } else {
        prefs.getString(keyAvatar(service), null)?.takeIf { it.isNotBlank() }
    }

    /** La sesión de un servicio, o null si no hay ninguna. */
    fun load(service: String): String? = if (service == YOUTUBE) {
        activeYoutubeSession()?.cookie
    } else {
        readStored(key(service))
    }

    /** ¿Hay sesión guardada para este servicio? */
    fun has(service: String): Boolean = if (service == YOUTUBE) {
        activeYoutubeSession()?.isSignedIn == true
    } else {
        !load(service).isNullOrBlank()
    }

    /** Olvida la sesión de un servicio. */
    fun clear(service: String) {
        if (service == YOUTUBE) {
            signOutYoutube()
            return
        }
        prefs.edit().remove(key(service)).remove(keySapisid(service)).apply()
    }

    // --------------------------------------------------------- Apple Music

    /**
     * Guarda los dos tokens de la cuenta de Apple Music, cifrados con la misma
     * clave del almacén de Android que el resto de sesiones.
     */
    fun saveAppleMusicSession(session: AppleMusicSession) {
        val developer = session.developerToken.trim()
        val user = session.userToken.trim()
        if (developer.isEmpty() || user.isEmpty()) {
            clearAppleMusicSession()
            return
        }
        prefs.edit()
            .putString(KEY_APPLE_DEVELOPER_TOKEN, encrypt(developer))
            .putString(KEY_APPLE_USER_TOKEN, encrypt(user))
            .apply()
    }

    /** La sesión de Apple Music guardada, o null si falta o está incompleta. */
    fun appleMusicSession(): AppleMusicSession? {
        val developer = readStored(KEY_APPLE_DEVELOPER_TOKEN)?.trim().orEmpty()
        val user = readStored(KEY_APPLE_USER_TOKEN)?.trim().orEmpty()
        if (developer.isEmpty() || user.isEmpty()) return null
        return AppleMusicSession(developerToken = developer, userToken = user)
    }

    /** Olvida los tokens de Apple Music. */
    fun clearAppleMusicSession() {
        prefs.edit()
            .remove(KEY_APPLE_DEVELOPER_TOKEN)
            .remove(KEY_APPLE_USER_TOKEN)
            .apply()
    }

    /**
     * La cabecera `Cookie` de la sesión, si la hay.
     *
     * Se devuelve tal cual: es lo que el servidor espera.
     */
    fun cookieHeader(service: String): String? = load(service)?.takeIf { it.isNotBlank() }

    /**
     * La cabecera de autorización que YouTube espera con la sesión.
     *
     * Es el `SAPISIDHASH`: una firma de la marca de tiempo, la cookie
     * `SAPISID` y el origen. Se calcula aquí, en la app, y no en la
     * extensión: así el secreto (`SAPISID`) no sale nunca del teléfono.
     */
    fun authorizationHeader(service: String, origin: String): String? {
        val sapisid = if (service == YOUTUBE) {
            activeYoutubeSession()?.sapisid
        } else {
            prefs.getString(keySapisid(service), null)
        }?.takeIf { it.isNotBlank() } ?: return null
        val timestamp = System.currentTimeMillis() / 1000L
        val payload = "$timestamp $sapisid $origin"
        return "SAPISIDHASH ${timestamp}_${sha1(payload)}"
    }

    /**
     * Todas las cabeceras con las que se identifica una petición de YouTube.
     *
     * La cookie y la firma no bastan cuando hay varios canales: el índice de
     * sesión (`X-Goog-AuthUser`) y el canal de marca (`X-Goog-PageId`) son los
     * que le dicen a Google con quién se está hablando. Se devuelven juntas
     * para que ningún consumidor se deje una por el camino.
     */
    fun youtubeHeaders(origin: String = "https://music.youtube.com"): Map<String, String> {
        val session = activeYoutubeSession() ?: return emptyMap()
        val headers = linkedMapOf<String, String>()
        headers["Cookie"] = session.cookie
        authorizationHeader(YOUTUBE, origin)?.let { headers["Authorization"] = it }
        headers["X-Goog-AuthUser"] = session.authUser
        session.pageId?.takeIf { it.isNotBlank() }?.let { headers["X-Goog-PageId"] = it }
        session.visitorData?.takeIf { it.isNotBlank() }?.let { headers["X-Goog-Visitor-Id"] = it }
        return headers
    }

    // -------------------------------------------------------------- multcuenta

    /** Todas las cuentas de Google guardadas, en el orden en que se añadieron. */
    fun youtubeAccounts(): List<GoogleAccountSession> = synchronized(STORE_LOCK) {
        val stored = readAccounts()
        if (stored != null) return stored
        migrateLegacyYoutube()
    }

    /** Una cuenta concreta, o null si ya no está. */
    fun youtubeAccount(accountId: String): GoogleAccountSession? =
        youtubeAccounts().firstOrNull { it.accountId == accountId }

    /** El identificador de la cuenta activa, si hay alguna. */
    fun activeYoutubeAccountId(): String? {
        val accounts = youtubeAccounts()
        if (accounts.isEmpty()) return null
        val saved = prefs.getString(KEY_ACTIVE_ACCOUNT, null)
        return accounts.firstOrNull { it.accountId == saved }?.accountId
            ?: accounts.first().accountId
    }

    /** El identificador del canal activo dentro de la cuenta activa. */
    fun activeYoutubeProfileId(): String? = activeYoutubeProfile()?.profileId

    /** La cuenta activa, o la primera si la guardada ya no existe. */
    fun activeYoutubeAccount(): GoogleAccountSession? {
        val accounts = youtubeAccounts()
        if (accounts.isEmpty()) return null
        val saved = prefs.getString(KEY_ACTIVE_ACCOUNT, null)
        return accounts.firstOrNull { it.accountId == saved } ?: accounts.first()
    }

    /** El canal activo dentro de la cuenta activa. */
    fun activeYoutubeProfile(): YouTubeProfile? {
        val account = activeYoutubeAccount() ?: return null
        val saved = prefs.getString(KEY_ACTIVE_PROFILE, null)
        return account.profiles.firstOrNull { it.profileId == saved }
            ?: account.profiles.firstOrNull { it.profileId == account.activeProfileId }
            ?: account.profiles.firstOrNull()
    }

    /**
     * La identidad completa con la que hay que hablar con YouTube.
     *
     * `null` significa "sin sesión": las peticiones salen anónimas. Un objeto
     * con [YoutubeSession.isSignedIn] en falso es una sesión rota que tampoco
     * debe usarse para firmar.
     */
    fun activeYoutubeSession(): YoutubeSession? {
        val account = activeYoutubeAccount() ?: return null
        val profile = activeYoutubeProfile()
        val cookie = account.cookie
        if (cookie.isBlank()) return null
        val sapisid = account.sapisid?.takeIf { it.isNotBlank() } ?: sapisidOf(cookie)
        val profileId = profile?.profileId
            ?: profileIdFor(null, null, account.name.ifBlank { "Personal" })
        return YoutubeSession(
            accountId = account.accountId,
            profileId = profileId,
            cookie = cookie,
            sapisid = sapisid,
            visitorData = account.visitorData?.takeIf { it.isNotBlank() },
            dataSyncId = profile?.effectiveDataSyncId,
            pageId = profile?.pageId,
            authUser = profile?.authUser?.takeIf { it.isNotBlank() } ?: "0",
            name = profile?.name?.takeIf { it.isNotBlank() }
                ?: account.name.takeIf { it.isNotBlank() }
                ?: account.email,
            email = account.email,
            avatar = profile?.avatar?.takeIf { it.isNotBlank() } ?: account.avatar,
            useLoginForBrowse = true,
        )
    }

    /** El nombre visible de la cuenta/canal activos. */
    fun activeYoutubeName(): String? {
        val account = activeYoutubeAccount() ?: return null
        return activeYoutubeProfile()?.name?.takeIf { it.isNotBlank() }
            ?: account.name.takeIf { it.isNotBlank() }
            ?: account.email.takeIf { it.isNotBlank() }
    }

    /** La foto de la cuenta/canal activos. */
    fun activeYoutubeAvatar(): String? {
        val account = activeYoutubeAccount() ?: return null
        return activeYoutubeProfile()?.avatar?.takeIf { it.isNotBlank() }
            ?: account.avatar?.takeIf { it.isNotBlank() }
    }

    /**
     * Añade o actualiza una cuenta y, opcionalmente, la deja activa.
     *
     * El [GoogleAccountSession.activeProfileId] decide qué canal queda
     * seleccionado; si no viene, se conserva el de la cuenta o se usa el
     * primero.
     */
    fun upsertYoutubeAccount(session: GoogleAccountSession, activate: Boolean = true) {
        if (session.cookie.isBlank()) return
        synchronized(STORE_LOCK) {
            val accounts = youtubeAccounts().toMutableList()
            val index = accounts.indexOfFirst { it.accountId == session.accountId }
            if (index >= 0) accounts[index] = session else accounts += session
            writeAccounts(accounts)
            if (activate) {
                val profileId = session.activeProfileId
                    ?: session.profiles.firstOrNull()?.profileId
                prefs.edit()
                    .putString(KEY_ACTIVE_ACCOUNT, session.accountId)
                    .putString(KEY_ACTIVE_PROFILE, profileId)
                    .apply()
            }
        }
    }

    /** Activa un canal guardado. Devuelve false si la pareja ya no existe. */
    fun selectYoutubeProfile(accountId: String, profileId: String): Boolean {
        synchronized(STORE_LOCK) {
            val account = youtubeAccounts().firstOrNull { it.accountId == accountId } ?: return false
            val profile = account.profiles.firstOrNull { it.profileId == profileId } ?: return false
            if (account.activeProfileId != profile.profileId) {
                val accounts = youtubeAccounts().map {
                    if (it.accountId == accountId) it.copy(activeProfileId = profile.profileId) else it
                }
                writeAccounts(accounts)
            }
            prefs.edit()
                .putString(KEY_ACTIVE_ACCOUNT, accountId)
                .putString(KEY_ACTIVE_PROFILE, profileId)
                .apply()
            return true
        }
    }

    /** Quita una cuenta y devuelve la que queda activa, si alguna. */
    fun removeYoutubeAccount(accountId: String): GoogleAccountSession? {
        synchronized(STORE_LOCK) {
            val activeId = prefs.getString(KEY_ACTIVE_ACCOUNT, null)
            val remaining = youtubeAccounts().filterNot { it.accountId == accountId }
            writeAccounts(remaining)
            // Si se elimina una cuenta secundaria, no se debe cambiar la
            // identidad que está usando el reproductor en ese momento.
            val next = remaining.firstOrNull { it.accountId == activeId }
                ?: remaining.firstOrNull()
            if (next != null) {
                val profileId = next.activeProfileId
                    ?: next.profiles.firstOrNull()?.profileId
                prefs.edit()
                    .putString(KEY_ACTIVE_ACCOUNT, next.accountId)
                    .putString(KEY_ACTIVE_PROFILE, profileId)
                    .apply()
            } else {
                prefs.edit()
                    .remove(KEY_ACTIVE_ACCOUNT)
                    .remove(KEY_ACTIVE_PROFILE)
                    .apply()
            }
            return next
        }
    }

    /** Cierra la sesión de YouTube Music sin tocar otros servicios. */
    fun signOutYoutube() {
        synchronized(STORE_LOCK) {
            prefs.edit()
                .remove(KEY_ACCOUNTS)
                .remove(KEY_ACTIVE_ACCOUNT)
                .remove(KEY_ACTIVE_PROFILE)
                .remove(key(YOUTUBE))
                .remove(keySapisid(YOUTUBE))
                .remove(keyAvatar(YOUTUBE))
                .apply()
        }
    }

    // ---------------------------------------------------------- migración/JSON

    /** El registro guardado, o null si nunca se ha escrito (toca migrar). */
    private fun readAccounts(): List<GoogleAccountSession>? {
        val raw = prefs.getString(KEY_ACCOUNTS, null) ?: return null
        val json = if (isPlain(raw)) {
            raw.removePrefix(PLAIN_PREFIX)
        } else {
            runCatching { decrypt(raw) }.getOrElse {
                // Una copia restaurada sin la clave del Android Keystore no
                // puede recuperarse. Descarta el registro roto y evita tratar
                // el texto cifrado como si fuera una sesión válida.
                prefs.edit()
                    .remove(KEY_ACCOUNTS)
                    .remove(KEY_ACTIVE_ACCOUNT)
                    .remove(KEY_ACTIVE_PROFILE)
                    .apply()
                return emptyList()
            }
        }
        return runCatching { accountsFromJson(json) }.getOrDefault(emptyList())
    }

    private fun writeAccounts(accounts: List<GoogleAccountSession>) {
        prefs.edit()
            .putString(KEY_ACCOUNTS, encrypt(accountsToJson(accounts)))
            .apply()
    }

    /**
     * Convierte la sesión única de las versiones anteriores en una cuenta.
     *
     * No se pierde nada: la cookie pasa a ser la cuenta, su foto se conserva y
     * se crea un perfil personal que luego el menú de cuentas puede completar
     * con el nombre y los canales de marca reales.
     */
    private fun migrateLegacyYoutube(): List<GoogleAccountSession> {
        val cookie = readStored(key(YOUTUBE))?.trim().orEmpty()
        if (cookie.isBlank()) return emptyList()
        val legacySapisid = prefs.getString(keySapisid(YOUTUBE), null)?.takeIf { it.isNotBlank() }
        if (sapisidOf(cookie) == null && legacySapisid == null) return emptyList()
        val avatar = prefs.getString(keyAvatar(YOUTUBE), null)?.takeIf { it.isNotBlank() }
        val accountId = accountIdFor(cookie)
        val profileId = profileIdFor(null, null, "Personal")
        val profile = YouTubeProfile(
            profileId = profileId,
            name = "Personal",
            avatar = avatar,
        )
        val account = GoogleAccountSession(
            accountId = accountId,
            cookie = cookie,
            name = "YouTube",
            avatar = avatar,
            sapisid = legacySapisid ?: sapisidOf(cookie),
            profiles = listOf(profile),
            activeProfileId = profileId,
        )
        writeAccounts(listOf(account))
        prefs.edit()
            .putString(KEY_ACTIVE_ACCOUNT, accountId)
            .putString(KEY_ACTIVE_PROFILE, profileId)
            .remove(key(YOUTUBE))
            .remove(keySapisid(YOUTUBE))
            .remove(keyAvatar(YOUTUBE))
            .apply()
        return listOf(account)
    }

    /**
     * La ruta antigua de guardado de una sesión de YouTube.
     *
     * Ya no la usa la pantalla de cuentas (que valida antes de guardar), pero
     * se conserva para no romper una llamada antigua: actualiza la cuenta si
     * la cookie o el SAPISID ya se conocían y, si no, crea una cuenta nueva.
     */
    private fun saveYoutubeSession(cookieHeader: String, sapisid: String?, avatarUrl: String?) {
        val cookie = cookieHeader.trim()
        if (cookie.isEmpty()) {
            signOutYoutube()
            return
        }
        val apiSid = sapisid?.takeIf { it.isNotBlank() } ?: sapisidOf(cookie)
        if (apiSid == null) return
        synchronized(STORE_LOCK) {
            val existing = youtubeAccounts().firstOrNull { account ->
                account.cookie == cookie ||
                    (account.sapisid != null && account.sapisid == apiSid)
            }
            if (existing != null) {
                val profileId = existing.activeProfileId
                    ?: existing.profiles.firstOrNull()?.profileId
                    ?: profileIdFor(null, null, "Personal")
                val profiles = if (existing.profiles.any { it.profileId == profileId }) {
                    existing.profiles
                } else {
                    existing.profiles + YouTubeProfile(profileId, "Personal", avatar = avatarUrl)
                }
                upsertYoutubeAccount(
                    existing.copy(
                        cookie = cookie,
                        sapisid = apiSid,
                        avatar = avatarUrl ?: existing.avatar,
                        profiles = profiles,
                        activeProfileId = profileId,
                    ),
                )
                return
            }
            val accountId = accountIdFor(cookie)
            val profileId = profileIdFor(null, null, "Personal")
            val profile = YouTubeProfile(profileId, "Personal", avatar = avatarUrl)
            upsertYoutubeAccount(
                GoogleAccountSession(
                    accountId = accountId,
                    cookie = cookie,
                    name = "YouTube",
                    avatar = avatarUrl,
                    sapisid = apiSid,
                    profiles = listOf(profile),
                    activeProfileId = profileId,
                ),
            )
        }
    }

    private fun accountsToJson(accounts: List<GoogleAccountSession>): String =
        JSONArray().apply {
            accounts.forEach { account ->
                put(JSONObject().apply {
                    put("id", account.accountId)
                    put("cookie", account.cookie)
                    put("name", account.name)
                    put("email", account.email)
                    account.avatar?.let { put("avatar", it) }
                    account.sapisid?.let { put("sapisid", it) }
                    account.activeProfileId?.let { put("activeProfileId", it) }
                    account.visitorData?.let { put("visitorData", it) }
                    account.clientVersion?.let { put("clientVersion", it) }
                    put("profiles", JSONArray().apply {
                        account.profiles.forEach { profile ->
                            put(JSONObject().apply {
                                put("id", profile.profileId)
                                put("name", profile.name)
                                put("handle", profile.handle)
                                profile.avatar?.let { put("avatar", it) }
                                profile.pageId?.let { put("pageId", it) }
                                profile.dataSyncId?.let { put("dataSyncId", it) }
                                profile.authUser?.let { put("authUser", it) }
                                put("brand", profile.isBrandAccount)
                            })
                        }
                    })
                })
            }
        }.toString()

    private fun accountsFromJson(raw: String): List<GoogleAccountSession> = runCatching {
        val root = JSONArray(raw)
        buildList {
            for (index in 0 until root.length()) {
                val item = root.optJSONObject(index) ?: continue
                val cookie = jsonString(item, "cookie")?.trim().orEmpty()
                if (cookie.isBlank()) continue
                val profilesJson = item.optJSONArray("profiles") ?: JSONArray()
                val profiles = buildList {
                    for (p in 0 until profilesJson.length()) {
                        val value = profilesJson.optJSONObject(p) ?: continue
                        val name = jsonString(value, "name").orEmpty()
                        add(
                            YouTubeProfile(
                                profileId = jsonString(value, "id")
                                    ?: profileIdFor(null, null, name),
                                name = name,
                                handle = jsonString(value, "handle").orEmpty(),
                                avatar = jsonString(value, "avatar"),
                                pageId = jsonString(value, "pageId"),
                                dataSyncId = jsonString(value, "dataSyncId"),
                                authUser = jsonString(value, "authUser"),
                                isBrandAccount = value.optBoolean("brand", false),
                            ),
                        )
                    }
                }
                add(
                    GoogleAccountSession(
                        accountId = jsonString(item, "id") ?: accountIdFor(cookie),
                        cookie = cookie,
                        name = jsonString(item, "name").orEmpty(),
                        email = jsonString(item, "email").orEmpty(),
                        avatar = jsonString(item, "avatar"),
                        sapisid = jsonString(item, "sapisid"),
                        profiles = profiles,
                        activeProfileId = jsonString(item, "activeProfileId"),
                        visitorData = jsonString(item, "visitorData"),
                        clientVersion = jsonString(item, "clientVersion"),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    /** Lee un valor guardado, sea cifrado o el `plain:` de respaldo. */
    private fun readStored(key: String): String? {
        val raw = prefs.getString(key, null) ?: return null
        if (isPlain(raw)) return raw.removePrefix(PLAIN_PREFIX)
        return runCatching { decrypt(raw) }.getOrNull()
    }

    private fun jsonString(value: JSONObject, key: String): String? =
        when (val raw = value.opt(key)) {
            is String -> raw.takeIf { it.isNotBlank() }
            is Number -> raw.toString()
            else -> null
        }

    private fun key(service: String) = "sesion_$service"

    private fun keySapisid(service: String) = "sapisid_$service"

    private fun keyAvatar(service: String) = "avatar_$service"

    // ------------------------------------------------------------- cifrado

    private fun encrypt(text: String): String {
        val key = secretKey() ?: return plainStore(text)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val data = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + data, Base64.NO_WRAP)
    }

    private fun decrypt(raw: String): String {
        val key = secretKey() ?: throw IllegalStateException("Android Keystore no disponible")
        val bytes = Base64.decode(raw, Base64.NO_WRAP)
        require(bytes.size > IV_LENGTH) { "Sesión cifrada incompleta" }
        val iv = bytes.copyOfRange(0, IV_LENGTH)
        val data = bytes.copyOfRange(IV_LENGTH, bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    /**
     * La clave con la que se cifra la sesión.
     *
     * Vive en el almacén de claves de Android: no sale del dispositivo y no se
     * puede copiar con los datos de la app. La clave del almacén **no** se
     * puede exportar, así que no se copia: se usa directamente para cifrar y
     * descifrar con el propio almacén.
     *
     * Si el dispositivo no lo soporta, la sesión se guarda sin cifrar: es
     * peor, pero funciona.
     */
    private fun secretKey(): SecretKey? {
        val store = runCatching {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        }.getOrNull() ?: return null
        val entry = store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (entry != null) return entry.secretKey
        return runCatching {
            KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
                init(
                    android.security.keystore.KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                            android.security.keystore.KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(
                            android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE,
                        )
                        .build(),
                )
            }.generateKey()
        }.getOrNull()
    }

    /** Marca una sesión que se guardó sin cifrar. */
    private fun plainStore(text: String): String = PLAIN_PREFIX + text

    private fun isPlain(value: String): Boolean = value.startsWith(PLAIN_PREFIX)

    private fun sha1(text: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    companion object {
        /** El nombre del servicio de YouTube. */
        const val YOUTUBE = "youtube"

        private const val KEY_ALIAS = "liora_sesion"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LENGTH = 12
        private const val TAG_LENGTH = 128

        /** Marca las sesiones que no se pudieron cifrar. */
        private const val PLAIN_PREFIX = "plain:"

        private const val KEY_ACCOUNTS = "cuentas_youtube_v2"
        private const val KEY_ACTIVE_ACCOUNT = "cuenta_youtube_activa_v2"
        private const val KEY_ACTIVE_PROFILE = "perfil_youtube_activo_v2"
        private const val KEY_APPLE_DEVELOPER_TOKEN = "apple_music_developer_token"
        private const val KEY_APPLE_USER_TOKEN = "apple_music_user_token"

        /** Serializa las mutaciones de todas las instancias del almacén. */
        private val STORE_LOCK = Any()
    }
}
