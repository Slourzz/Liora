package com.liora.android.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Message
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.liora.android.ui.onboarding.OnboardingProvider
import com.liora.android.ui.onboarding.OnboardingProviderSquircle
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.json.JSONObject
import org.json.JSONTokener

private const val APPLE_MUSIC_LOGIN_URL = "https://music.apple.com/us/login"
private const val APPLE_MUSIC_TAG = "LioraApple"

private val APPLE_WEB_COOKIE_URLS = listOf(
    "https://music.apple.com",
    "https://idmsa.apple.com",
    "https://authorize.music.apple.com",
    "https://www.apple.com",
    "https://apple.com",
)

/** Borra las cookies que el WebView de Apple dejó tras conectar o cerrar sesión. */
fun clearAppleMusicWebSession() {
    val cookies = CookieManager.getInstance()
    for (url in APPLE_WEB_COOKIE_URLS) {
        val names = cookies.getCookie(url)
            ?.split(";")
            ?.map { it.substringBefore("=").trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        for (name in names) {
            val expired = "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"
            cookies.setCookie(url, expired)
            cookies.setCookie(url, "$expired; Domain=.apple.com")
            cookies.setCookie(url, "$expired; Domain=.music.apple.com")
        }
    }
    cookies.flush()
}

/** Pulsa una vez el botón de iniciar sesión de music.apple.com si la página lo muestra. */
private const val APPLE_AUTO_SIGN_IN_JS = """
(function() {
  try {
    var mk = window.MusicKit;
    if (mk && mk.getInstance) {
      var m = mk.getInstance();
      if (m && m.isAuthorized) return 'authorized';
    }
    if (window.__lioraAppleSignInClicked) return 'waiting';
    var button = document.querySelector('[data-testid="sign-in-button"]');
    if (!button) return 'waiting';
    window.__lioraAppleSignInClicked = true;
    button.click();
    return 'clicked';
  } catch (e) { return 'error'; }
})();
"""

/** Lee el token de desarrollador y el token de usuario que MusicKit guarda en la página. */
private const val APPLE_PAGE_PROBE_JS = """
(function() {
  try {
    var mk = window.MusicKit;
    if (!mk || !mk.getInstance) return JSON.stringify({ dev: null, user: null });
    var m = mk.getInstance();
    if (!m) return JSON.stringify({ dev: null, user: null });
    return JSON.stringify({
      dev: m.developerToken || null,
      user: m.musicUserToken || null
    });
  } catch (e) {
    return JSON.stringify({ dev: null, user: null });
  }
})();
"""

/**
 * Inicio de sesión de Apple Music dentro de la app.
 *
 * La página real de Apple hace el login y aquí solo se leen los dos tokens de
 * MusicKit (desarrollador y usuario) o, como respaldo, la cookie
 * `media-user-token`. La contraseña nunca pasa por Liora.
 */
@Composable
fun AppleMusicLoginDialog(
    onConnected: (developerToken: String, userToken: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var url by remember { mutableStateOf("music.apple.com") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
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
                            provider = OnboardingProvider.AppleMusic,
                            size = 38.dp,
                        )
                    },
                    title = "Inicio de sesión en Apple Music",
                    url = url,
                    onClose = onDismiss,
                )
            }
            AppleMusicLoginWebContent(
                onConnected = onConnected,
                onUrlChange = { url = it },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }
}

/**
 * Contenido web reutilizable del login de Apple Music: WebView principal,
 * ventanas emergentes de Apple ID, sondeo de tokens MusicKit y navegación
 * atrás. Sirve igual en el diálogo de pantalla completa que en la hoja de
 * navegador del onboarding.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AppleMusicLoginWebContent(
    onConnected: (developerToken: String, userToken: String) -> Unit,
    modifier: Modifier = Modifier,
    onUrlChange: (String) -> Unit = {},
) {
    val currentOnConnected by rememberUpdatedState(onConnected)
    val currentOnUrlChange by rememberUpdatedState(onUrlChange)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    val sent = remember { AtomicBoolean(false) }

    fun finish(developerToken: String, userToken: String) {
        if (!sent.compareAndSet(false, true)) return
        Log.d(
            APPLE_MUSIC_TAG,
            "Tokens capturados: dev=${developerToken.length} chars, user=${userToken.length} chars",
        )
        currentOnConnected(developerToken, userToken)
    }

    fun probePage(view: WebView, pageUrl: String?) {
        if (sent.get() || !isAppleMusicPage(pageUrl)) return
        view.evaluateJavascript(APPLE_AUTO_SIGN_IN_JS, null)
        view.evaluateJavascript(APPLE_PAGE_PROBE_JS) { raw ->
            if (sent.get()) return@evaluateJavascript
            val parsed = parseProbeResult(raw)
            val developerToken = parsed?.first
            val userToken = parsed?.second ?: readMediaUserTokenCookie()
            if (!developerToken.isNullOrBlank() && !userToken.isNullOrBlank()) {
                finish(developerToken, userToken)
            }
        }
    }

    fun configureWebView(view: WebView, isPopup: Boolean) {
        view.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.allowFileAccess = false
        view.settings.allowContentAccess = false
        view.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        view.settings.javaScriptCanOpenWindowsAutomatically = true
        view.settings.setSupportMultipleWindows(true)
        view.settings.useWideViewPort = true
        view.settings.loadWithOverviewMode = false
        view.settings.userAgentString = view.settings.userAgentString
            ?.replace("; wv", "")
            ?.replace(Regex("""Version/\d+(\.\d+)? """), "")
        view.setBackgroundColor(android.graphics.Color.WHITE)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)

        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val scheme = request.url?.scheme?.lowercase()
                return scheme != "https" && request.url?.toString() != "about:blank"
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                if (!isPopup) url?.let { currentOnUrlChange(it) }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (!isPopup) {
                    canGoBack = view.canGoBack()
                    url?.let { currentOnUrlChange(it) }
                }
                if (!sent.get() && isAppleMusicPage(url)) {
                    probePage(view, url)
                }
            }
        }

        view.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message,
            ): Boolean {
                if (!isUserGesture) return false
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                val popup = WebView(view.context)
                configureWebView(popup, true)
                popupWebView = popup
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView) {
                if (window === popupWebView) {
                    popupWebView = null
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    configureWebView(this, false)
                    webView = this
                    loadUrl(APPLE_MUSIC_LOGIN_URL)
                }
            },
            onRelease = { it.destroy() },
        )

        popupWebView?.let { popup ->
            key(popup) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White),
                    factory = { popup },
                    onRelease = { it.destroy() },
                )
            }
        }
    }

    // MusicKit actualiza el estado sin recargar la página; se reintenta la
    // lectura cada poco tiempo hasta que aparezcan los dos tokens.
    LaunchedEffect(webView) {
        val main = webView ?: return@LaunchedEffect
        while (isActive && !sent.get()) {
            delay(1500)
            if (sent.get()) break
            val targets = listOfNotNull(main, popupWebView)
            for (target in targets) {
                val targetUrl = target.url
                if (isAppleMusicPage(targetUrl)) probePage(target, targetUrl)
            }
        }
    }

    BackHandler(enabled = popupWebView?.canGoBack() == true || canGoBack) {
        val popup = popupWebView
        when {
            popup != null && popup.canGoBack() -> popup.goBack()
            popup != null -> popupWebView = null
            webView?.canGoBack() == true -> webView?.goBack()
        }
    }
}

private fun isAppleMusicPage(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase() ?: return false
    return host == "music.apple.com" || host.endsWith(".music.apple.com")
}

private fun parseProbeResult(raw: String?): Pair<String?, String?>? {
    if (raw.isNullOrBlank() || raw.trim() == "null") return null
    val trimmed = raw.trim()
    val payload = if (trimmed.startsWith("\"")) {
        runCatching { JSONTokener(trimmed).nextValue() as? String }.getOrNull() ?: return null
    } else {
        trimmed
    }
    val obj = runCatching { JSONObject(payload) }.getOrNull() ?: return null
    val developerToken = (obj.opt("dev") as? String)
        ?.trim()
        ?.takeIf { it.length >= 20 }
    val userToken = (obj.opt("user") as? String)
        ?.trim()
        ?.takeIf { it.length >= 20 }
    return developerToken to userToken
}

private fun readMediaUserTokenCookie(): String? = runCatching {
    val cookies = CookieManager.getInstance().getCookie("https://music.apple.com").orEmpty()
    cookies.split(";")
        .map { it.trim() }
        .firstOrNull {
            it.substringBefore("=").trim().equals("media-user-token", ignoreCase = true)
        }
        ?.substringAfter("=", "")
        ?.trim()
        ?.removeSurrounding("\"")
        ?.takeIf { it.length >= 20 }
}.getOrNull()
