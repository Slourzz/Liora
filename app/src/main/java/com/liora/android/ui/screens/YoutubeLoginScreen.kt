package com.liora.android.ui.screens

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.liora.android.extensions.session.CapturedSession
import com.liora.android.extensions.session.WebLoginRequest
import com.liora.android.extensions.session.WebSessionMode
import com.liora.android.extensions.session.hasApiSid
import com.liora.android.extensions.session.normalizeDataSyncId
import com.liora.android.ui.components.ProviderBrowserBar
import com.liora.android.ui.onboarding.OnboardingPillButton
import com.liora.android.ui.onboarding.OnboardingProvider
import com.liora.android.ui.onboarding.OnboardingProviderSquircle
import com.liora.android.ui.theme.Inter
import org.json.JSONObject
import org.json.JSONTokener

private const val MUSIC_ORIGIN = "https://music.youtube.com"
private const val MUSIC_URL = "$MUSIC_ORIGIN/"
private const val YT_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin" +
            "?service=youtube&uilel=3&passive=true" +
            "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue" +
            "%26app%3Ddesktop%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"

private const val YT_INSTRUCTIONS =
    "Toca \"Acceder\" en YouTube Music, inicia sesión en Google y espera a que " +
        "cargue tu cuenta. Liora guardará la sesión de forma local; nunca recibe tu contraseña."

/**
 * Login de YouTube Music mediante la sesión web real de Google, con el diseño
 * de barra de navegador al estilo de Mochy.
 *
 * No solicita ni recibe contraseñas. La sesión solo se captura cuando el
 * usuario pulsa confirmar y la identidad se lee de `window.ytcfg` en la página
 * viva de YouTube Music.
 */
@Composable
fun YoutubeLoginScreen(
    request: WebLoginRequest,
    errorMessage: String?,
    validating: Boolean,
    onCaptured: (CapturedSession) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val switchChannel = request.mode == WebSessionMode.SWITCH_CHANNEL
    var url by remember(request) { mutableStateOf(MUSIC_URL) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF1C1C1C)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xFF4A4A4A),
                        1f to Color(0xFF3A3A3A),
                    ),
                )
                .statusBarsPadding()
                .padding(vertical = 6.dp),
        ) {
            ProviderBrowserBar(
                icon = {
                    OnboardingProviderSquircle(
                        provider = OnboardingProvider.YouTubeMusic,
                        size = 38.dp,
                    )
                },
                title = if (switchChannel) {
                    "Cambiar canal en YouTube Music"
                } else {
                    "Inicio de sesión en YouTube Music"
                },
                url = url,
                onClose = onCancel,
            )
        }
        YouTubeLoginWebContent(
            request = request,
            errorMessage = errorMessage,
            validating = validating,
            onCaptured = onCaptured,
            onCancel = onCancel,
            onUrlChange = { url = it },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )
    }
}

/**
 * Contenido web reutilizable del login de YouTube Music: WebView, mensaje de
 * estado y botones de cancelar / usar esta cuenta. Se usa tanto a pantalla
 * completa como dentro de la hoja de navegador del onboarding.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeLoginWebContent(
    request: WebLoginRequest,
    errorMessage: String?,
    validating: Boolean,
    onCaptured: (CapturedSession) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onUrlChange: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val switchChannel = request.mode == WebSessionMode.SWITCH_CHANNEL
    val targetUrl = MUSIC_URL
    val currentOnUrlChange by rememberUpdatedState(onUrlChange)

    var webView by remember(request) { mutableStateOf<WebView?>(null) }
    var loading by remember(request) { mutableStateOf(true) }
    var pageReady by remember(request) { mutableStateOf(false) }
    var capturing by remember(request) { mutableStateOf(false) }
    var message by remember(request) { mutableStateOf<String?>(null) }

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) message = errorMessage
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (switchChannel) {
                    "Abre el selector de canales de YouTube Music y elige el canal que " +
                        "quieres usar. Después confirma aquí para guardar esa identidad."
                } else {
                    YT_INSTRUCTIONS
                },
                color = Color(0xFFBDBDBD),
                fontFamily = Inter,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            if (loading || capturing || validating) {
                Spacer(Modifier.width(10.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = Color.White,
                    trackColor = Color(0xFF3A3A3A),
                    strokeWidth = 2.dp,
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = {
                    val activity = context.findActivity() ?: context
                    val cookies = CookieManager.getInstance()
                    cookies.setAcceptCookie(true)
                    if (!switchChannel) {
                        cookies.removeAllCookies(null)
                        cookies.flush()
                    }
                    WebView(activity).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.setSupportMultipleWindows(false)
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        runCatching { cookies.setAcceptThirdPartyCookies(this, true) }
                        if (!switchChannel) {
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
                                url?.let { currentOnUrlChange(it) }
                                if (!isMusicUrl(url)) pageReady = false
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                CookieManager.getInstance().flush()
                                loading = false
                                url?.let { currentOnUrlChange(it) }
                                if (isMusicUrl(url) && view != null) {
                                    view.evaluateJavascript(
                                        "Boolean(window.ytcfg && window.ytcfg.get && window.ytcfg.get('LOGGED_IN'))",
                                    ) { result ->
                                        pageReady = result == "true"
                                    }
                                } else {
                                    pageReady = false
                                }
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
                color = Color(0xFFFF8A80),
                fontFamily = Inter,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                textAlign = TextAlign.Center,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OnboardingPillButton(
                text = "Cancelar",
                onClick = onCancel,
                modifier = Modifier.weight(1f),
                enabled = !validating,
                primary = false,
            )
            OnboardingPillButton(
                text = if (switchChannel) "Confirmar canal" else "Usar esta cuenta",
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
                modifier = Modifier.weight(1.4f),
                enabled = pageReady && !loading && !capturing && !validating,
                primary = true,
            )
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
    val isGoogle = host == "google.com" ||
            host.startsWith("google.") ||
            host.contains(".google.")
    val isYoutube = host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtu.be"
    return isGoogle || isYoutube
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
