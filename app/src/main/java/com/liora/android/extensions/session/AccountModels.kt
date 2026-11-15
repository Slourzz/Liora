package com.liora.android.extensions.session

import java.security.MessageDigest
import java.util.Locale

/**
 * Una cuenta de Google con la que Liora ha iniciado sesión.
 *
 * Cada cuenta guarda su propia copia de las cookies: dos cuentas de Google
 * pueden convivir en la app sin compartir sesión. La cookie es el secreto que
 * abre YouTube Music; por eso el [SessionStore] la cifra antes de tocarla.
 *
 * [profiles] son los canales que esa cuenta puede usar: el canal propio y los
 * canales de marca. YouTube decide cuáles existen; Liora solo guarda lo que
 * responde su menú de cuentas.
 */
data class GoogleAccountSession(
    val accountId: String,
    val cookie: String,
    val name: String = "",
    val email: String = "",
    /** Foto de la cuenta que devuelve el menú de YouTube. */
    val avatar: String? = null,
    /**
     * El `SAPISID` con el que se firman las peticiones.
     *
     * Normalmente se puede leer de la propia cookie, pero la sesión antigua de
     * Liora lo guardaba aparte. Se conserva para que una actualización no deje
     * fuera a quien ya tenía sesión.
     */
    val sapisid: String? = null,
    val profiles: List<YouTubeProfile> = emptyList(),
    val activeProfileId: String? = null,
    /** Datos del visitante que expuso la página al capturar esta cuenta. */
    val visitorData: String? = null,
    val clientVersion: String? = null,
)

/**
 * Un canal de YouTube dentro de una cuenta de Google.
 *
 * Un canal de marca se distingue porque tiene [pageId]. El canal propio de la
 * cuenta puede no tenerlo y se identifica por [dataSyncId].
 */
data class YouTubeProfile(
    val profileId: String,
    val name: String,
    val handle: String = "",
    val avatar: String? = null,
    val pageId: String? = null,
    val dataSyncId: String? = null,
    val authUser: String? = null,
    val isBrandAccount: Boolean = false,
) {

    /** El valor que InnerTube espera en `context.user.onBehalfOfUser`. */
    val effectiveDataSyncId: String?
        get() = pageId ?: dataSyncId
}

/**
 * La sesión que la app usa ahora mismo, ya resuelta cuenta + canal.
 *
 * Es una foto inmutable: quien la recibe puede usarla sin que un cambio de
 * cuenta a mitad de una petición le cambie la identidad por debajo.
 */
data class YoutubeSession(
    val accountId: String,
    val profileId: String,
    val cookie: String,
    val sapisid: String?,
    val visitorData: String?,
    val dataSyncId: String?,
    val pageId: String?,
    val authUser: String,
    val name: String,
    val email: String,
    val avatar: String?,
    val useLoginForBrowse: Boolean,
) {

    val isSignedIn: Boolean
        get() = cookie.isNotBlank() && !sapisid.isNullOrBlank()

    /**
     * Identifica la sesión completa para invalidar cachés.
     *
     * No basta la cookie: dos canales de la misma cuenta comparten cookie y
     * responden cosas distintas. Tampoco basta el id del canal: la misma
     * cuenta puede rotar la cookie y seguir siendo la misma identidad.
     */
    val cacheKey: String
        get() = buildString {
            append(accountId)
            append(':')
            append(profileId)
            append(':')
            append(cookie.hashCode())
            append(':')
            append(dataSyncId.orEmpty())
            append(':')
            append(authUser)
        }
}

/**
 * Lo que devuelve la página de YouTube Music al pulsar "usar esta cuenta".
 *
 * [pageId] solo viene cuando el canal elegido es de marca. [dataSyncId] ya
 * está normalizado: si la página expone `cuenta||canal`, se queda con el canal.
 */
data class CapturedSession(
    val cookie: String,
    val pageId: String?,
    val dataSyncId: String?,
    val authUser: String?,
    val visitorData: String?,
    val clientVersion: String?,
    val loggedIn: Boolean,
)

/** Para qué se abre el navegador de sesión. */
enum class WebSessionMode {
    /** No hay sesión utilizable: hay que entrar en Google. */
    SIGN_IN,

    /** Ya hay sesión, pero el canal activo no es el que se quiere. */
    SWITCH_CHANNEL,
}

/**
 * Lo que la interfaz necesita para abrir el navegador de sesión.
 *
 * En [WebSessionMode.SWITCH_CHANNEL] se guarda la cuenta cuyo selector de
 * canales se va a abrir; sus cookies ya están instaladas en el navegador.
 */
data class WebLoginRequest(
    val mode: WebSessionMode,
    val accountId: String? = null,
)

/**
 * La respuesta del menú de cuentas de YouTube Music.
 *
 * [name] es el nombre visible, [email] el correo (o el @handle cuando Google
 * no devuelve correo) y [avatar] la foto de la cuenta.
 */
data class AuthAccount(
    val name: String,
    val email: String,
    val avatar: String?,
)

/**
 * Un canal tal como lo enumera el selector de cuentas.
 *
 * [isSelected] dice cuál está activo en la web. No se usa para decidir por el
 * usuario: solo sirve para completar la lista.
 */
data class AuthChannel(
    val name: String,
    val handle: String,
    val avatar: String?,
    val pageId: String?,
    val dataSyncId: String?,
    val isSelected: Boolean,
)

/** La shell de `music.youtube.com` leída sin ejecutar la página. */
data class AuthShell(
    val loggedIn: Boolean,
    val pageId: String?,
    val dataSyncId: String?,
    val authUser: String?,
    val visitorData: String?,
    val clientVersion: String?,
)

/**
 * La parte que identifica a la cuenta dentro de una cookie de Google.
 *
 * YouTube expone `DATASYNC_ID` como `cuenta||canal`; la segunda mitad es la
 * identidad activa. Cuando la segunda está vacía se conserva la primera.
 */
fun normalizeDataSyncId(raw: String?): String? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (!value.contains("||")) return value
    return value.substringAfter("||").trim().takeIf { it.isNotEmpty() }
        ?: value.substringBefore("||").trim().takeIf { it.isNotEmpty() }
}

/** Un identificador estable para una cookie de Google. */
fun accountIdFor(cookie: String): String = sha256(cookie).take(24)

/**
 * Un identificador estable para un canal.
 *
 * `pageId` manda: es el id de un canal de marca y no cambia. Si no lo hay, se
 * usa el `dataSyncId`; y si la página todavía no expone ninguno de los dos, el
 * nombre sirve de provisional hasta que Google enumere los canales de verdad.
 */
fun profileIdFor(pageId: String?, dataSyncId: String?, name: String): String =
    pageId?.takeIf { it.isNotBlank() }
        ?: dataSyncId?.takeIf { it.isNotBlank() }
        ?: "profile:${sha256(name).take(16)}"

/** El `SAPISID` que firma las peticiones, en el orden que documenta Google. */
fun sapisidOf(cookieHeader: String?): String? {
    val jar = cookieJar(cookieHeader)
    return API_SID_NAMES.firstNotNullOfOrNull { jar[it] }
}

/**
 * ¿La cookie trae un secreto con el que firmar peticiones?
 *
 * Se mira el **nombre** de la cookie, no la cadena: `__Secure-3PAPISID`
 * contiene "SAPISID" y una comprobación por subcadena daría por buena una
 * sesión que no puede firmar nada.
 */
fun hasApiSid(cookieHeader: String?): Boolean = sapisidOf(cookieHeader) != null

/** El valor de una cookie concreta dentro de una cabecera `Cookie`. */
fun cookieValue(cookieHeader: String?, name: String): String? = cookieJar(cookieHeader)[name]

private fun cookieJar(cookieHeader: String?): Map<String, String> =
    cookieHeader.orEmpty()
        .split(';')
        .mapNotNull { entry ->
            val key = entry.substringBefore('=', "").trim()
            val value = entry.substringAfter('=', "").trim()
            if (key.isEmpty() || value.isEmpty()) null else key to value
        }
        .toMap()

private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(Locale.ROOT, it) }

private val API_SID_NAMES = listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")
