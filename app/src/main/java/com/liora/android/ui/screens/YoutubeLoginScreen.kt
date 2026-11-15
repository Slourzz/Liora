package com.liora.android.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import com.liora.android.extensions.session.CapturedSession
import com.liora.android.extensions.session.WebLoginRequest
import com.liora.android.extensions.session.WebSessionMode
import com.liora.android.extensions.session.hasApiSid
import com.liora.android.extensions.session.normalizeDataSyncId
import org.json.JSONObject
import org.json.JSONTokener

private const val MUSIC_ORIGIN = "https://music.youtube.com"
private const val MUSIC_URL = "$MUSIC_ORIGIN/"
private const val LOGIN_URL =
    "https://accounts.google.com/ServiceLogin" +
        "?ltmpl=music&service=youtube&prompt=select_account" +
        "&continue=https%3A%2F%2Fmusic.youtube.com%2F"

/**
 * Login de YouTube Music mediante la sesión web real de Google.
 *
 * No solicita ni recibe contraseñas. La sesión solo se captura cuando el
 * usuario pulsa confirmar y la identidad se lee de `window.ytcfg` en la página
 * viva de YouTube Music.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YoutubeLoginScreen(
    request: WebLoginRequest,
    errorMessage: String?,
    validating: Boolean,
    onCaptured: (CapturedSession) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val switchChannel = request.mode == WebSessionMode.SWITCH_CHANNEL
    val targetUrl = if (switchChannel) MUSIC_URL else LOGIN_URL

    var webView by remember(request) { mutableStateOf<WebView?>(null) }
    var loading by remember(request) { mutableStateOf(true) }
    var pageReady by remember(request) { mutableStateOf(false) }
    var capturing by remember(request) { mutableStateOf(false) }
    var message by remember(request) { mutableStateOf<String?>(null) }

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) message = errorMessage
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Volver",
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (switchChannel) "Cambiar canal" else "Añadir cuenta",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "YouTube Music",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (loading || capturing || validating) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(22.dp),
                    strokeWidth = 2.dp,
                )
            }
        }

        Text(
            text = if (switchChannel) {
                "Abre el selector de canales de YouTube Music y elige el canal que " +
                    "quieres usar. Después confirma aquí para guardar esa identidad."
            } else {
                "Inicia sesión en Google y espera a que YouTube Music termine de cargar. " +
                    "Liora guardará la sesión de forma local; nunca recibe tu contraseña."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = {
                    val activity = context.findActivity() ?: context
                    val cookies = CookieManager.getInstance()
                    cookies.setAcceptCookie(true)
                    WebView(activity).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        // Google abre algunos pasos con target=_blank/window.open.
                        // En WebView es más fiable mantenerlos en la misma ventana:
                        // una WebView secundaria no adjunta pierde POSTs de login y
                        // puede dejar el estado de cookies a medias.
                        settings.setSupportMultipleWindows(false)
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        // Google rechaza el marcador `; wv` del agente de WebView y
                        // llega a mostrar un falso aviso de configuración de cookies.
                        // Partimos del agente del WebView instalado (versión real de
                        // Chromium del dispositivo) y retiramos solo los marcadores
                        // que lo identifican como WebView.
                        settings.userAgentString = WebSettings.getDefaultUserAgent(context)
                            .replace("; wv", "")
                            .replace("Version/4.0 ", "")
                        settings.databaseEnabled = true
                        runCatching { cookies.setAcceptThirdPartyCookies(this, true) }
                        if (!switchChannel) {
                            // El alta de una cuenta empieza con un jar limpio. Quitar
                            // también el caché evita reutilizar páginas intermedias del
                            // login anterior, sin tocar los datos de otras aplicaciones.
                            clearCache(true)
                            clearHistory()
                            clearFormData()
                        }
                        // No crear una WebView popup independiente para Google.
                        // Con multiple-windows desactivado, los pasos emergentes
                        // continúan en este mismo contexto de cookies y formulario.
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: android.graphics.Bitmap?,
                            ) {
                                // Algunos builds restablecen el control de cookies al crear
                                // un WebView nuevo: se reafirma para cada navegación.
                                CookieManager.getInstance().apply {
                                    setAcceptCookie(true)
                                    if (view != null) setAcceptThirdPartyCookies(view, true)
                                }
                                loading = true
                                if (!isMusicUrl(url)) pageReady = false
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                // Persistir las cookies establecidas durante la
                                // redirección Google -> YouTube Music antes de permitir
                                // que el usuario confirme la sesión.
                                CookieManager.getInstance().flush()
                                loading = false
                                if (isMusicUrl(url)) pageReady = true
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val destination = request?.url?.toString() ?: return false
                                if (isGoogleOrYoutubeUrl(destination)) return false
                                openExternal(context, destination)
                                return true
                            }
                        }
                        webView = this
                        loadUrl(targetUrl)
                    }
                },
                update = { view ->
                    if (webView !== view) webView = view
                },
            )
        }

        if (!message.isNullOrBlank()) {
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                textAlign = TextAlign.Center,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f),
                enabled = !validating,
            ) {
                Text("Cancelar")
            }
            Button(
                onClick = {
                    val current = webView
                    if (current == null) {
                        message = "La página todavía no está lista."
                    } else {
                        capturing = true
                        message = null
                        current.evaluateJavascript(CAPTURE_CONFIG_SCRIPT) { rawResult ->
                            capturing = false
                            val config = parseJavascriptObject(rawResult)
                            if (config == null) {
                                message = "No se pudo leer la identidad de YouTube Music. " +
                                    "Espera a que termine de cargar y vuelve a intentarlo."
                                return@evaluateJavascript
                            }

                            // La captura se hace después de la confirmación del
                            // usuario; flush evita leer un jar anterior.
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.flush()
                            val cookie = runCatching {
                                cookieManager.getCookie(MUSIC_ORIGIN).orEmpty()
                            }.getOrDefault("")
                            val loggedIn = config.optBoolean("loggedIn", false)
                            if (!loggedIn) {
                                message = "YouTube Music todavía no confirma una sesión iniciada."
                                return@evaluateJavascript
                            }
                            if (!hasApiSid(cookie)) {
                                message = "Google terminó el acceso, pero no guardó la cookie de sesión. " +
                                    "Comprueba que Android System WebView esté actualizado y vuelve a intentarlo."
                                return@evaluateJavascript
                            }

                            onCaptured(
                                CapturedSession(
                                    cookie = cookie,
                                    pageId = config.optText("pageId"),
                                    dataSyncId = normalizeDataSyncId(config.optText("dataSyncId")),
                                    authUser = config.optText("authUser"),
                                    visitorData = config.optText("visitorData"),
                                    clientVersion = config.optText("clientVersion"),
                                    loggedIn = loggedIn,
                                ),
                            )
                        }
                    }
                },
                modifier = Modifier.weight(1.2f),
                enabled = pageReady && !loading && !capturing && !validating,
            ) {
                Icon(
                    imageVector = if (switchChannel) Icons.Rounded.CheckCircle else Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(if (switchChannel) "Confirmar canal" else "Usar esta cuenta")
            }
        }
    }
}

private const val CAPTURE_CONFIG_SCRIPT = """
(function () {
  try {
    if (!window.ytcfg || !window.ytcfg.get) return null;
    var read = function (key) {
      var value = window.ytcfg.get(key);
      return value === undefined || value === null || value === '' ? null : String(value);
    };
    return JSON.stringify({
      loggedIn: !!window.ytcfg.get('LOGGED_IN'),
      pageId: read('DELEGATED_SESSION_ID'),
      dataSyncId: read('DATASYNC_ID'),
      authUser: read('SESSION_INDEX'),
      visitorData: read('VISITOR_DATA'),
      clientVersion: read('INNERTUBE_CLIENT_VERSION')
    });
  } catch (error) {
    return null;
  }
})()
"""

private fun parseJavascriptObject(result: String?): JSONObject? {
    val raw = result?.takeIf { it.isNotBlank() && it != "null" } ?: return null
    val decoded = runCatching { JSONTokener(raw).nextValue() }.getOrNull()
    return when (decoded) {
        is JSONObject -> decoded
        is String -> runCatching { JSONObject(decoded) }.getOrNull()
        else -> runCatching { JSONObject(raw) }.getOrNull()
    }
}

private fun JSONObject.optText(key: String): String? =
    optString(key).takeIf { it.isNotBlank() && it != "null" }

private fun isMusicUrl(url: String?): Boolean = runCatching {
    Uri.parse(url.orEmpty()).host == "music.youtube.com"
}.getOrDefault(false)

private fun isGoogleOrYoutubeUrl(url: String): Boolean {
    val host = runCatching { Uri.parse(url).host.orEmpty().lowercase() }.getOrDefault("")
    return host == "accounts.google.com" || host == "google.com" ||
        host.endsWith(".google.com") || host == "youtube.com" ||
        host.endsWith(".youtube.com")
}

private fun openExternal(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun Context.findActivity(): android.app.Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    return null
}

