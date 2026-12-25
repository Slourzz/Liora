package com.liora.android.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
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
import androidx.compose.runtime.getValue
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
import com.liora.android.extensions.youtube.potoken.QuietWebChromeClient
import com.liora.android.ui.onboarding.OnboardingProvider
import com.liora.android.ui.onboarding.OnboardingProviderSquircle

private const val SPOTIFY_LOGIN_URL =
    "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"

private val SPOTIFY_COOKIE_URLS = listOf(
    "https://open.spotify.com",
    "https://accounts.spotify.com",
    "https://www.spotify.com",
    "https://spotify.com",
)

private val LOGIN_HOST_SUFFIXES = listOf(
    "spotify.com", "scdn.co", "google.com", "gstatic.com", "facebook.com", "apple.com",
)

private fun hostMatches(uri: Uri?, suffixes: List<String>): Boolean {
    if (uri?.scheme != "https") return false
    val host = uri.host?.lowercase() ?: return false
    return suffixes.any { host == it || host.endsWith(".$it") }
}

private fun isLoginHost(uri: Uri?) = hostMatches(uri, LOGIN_HOST_SUFFIXES)

/** Cierra la sesión de Spotify del WebView, no solo la cookie guardada. */
fun clearSpotifyWebSession() {
    val cookies = CookieManager.getInstance()
    for (url in SPOTIFY_COOKIE_URLS) {
        val names = cookies.getCookie(url)?.split(";")
            ?.map { it.substringBefore("=").trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        for (name in names) {
            val expired = "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"
            cookies.setCookie(url, expired)
            cookies.setCookie(url, "$expired; Domain=.spotify.com")
        }
    }
    cookies.flush()
}

/**
 * Inicio de sesión de Spotify dentro de la app.
 *
 * Deja que la página real de cuentas haga el login y, cuando aterriza en
 * open.spotify.com, entrega la cookie `sp_dc` que el reproductor usa para
 * acuñar su token. Esa cookie es lo único que se guarda; la contraseña nunca
 * pasa por Liora.
 */
@Composable
fun SpotifyLoginDialog(
    onConnected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var url by remember { mutableStateOf("open.spotify.com") }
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
                            provider = OnboardingProvider.Spotify,
                            size = 38.dp,
                        )
                    },
                    title = "Inicio de sesión en Spotify",
                    url = url,
                    onClose = onDismiss,
                )
            }
            SpotifyLoginWebContent(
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
 * Contenido web reutilizable del login de Spotify. Sirve igual en el diálogo
 * de pantalla completa que en la hoja de navegador del onboarding.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SpotifyLoginWebContent(
    onConnected: (String) -> Unit,
    modifier: Modifier = Modifier,
    onUrlChange: (String) -> Unit = {},
) {
    val currentOnUrlChange by rememberUpdatedState(onUrlChange)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = settings.userAgentString
                        ?.replace("; wv", "")
                        ?.replace(Regex("""Version/\d+(\.\d+)? """), "")
                    setBackgroundColor(0xFF121212.toInt())
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    webChromeClient = QuietWebChromeClient()
                    var sent = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean = !isLoginHost(request.url)

                        override fun onPageFinished(view: WebView, url: String?) {
                            canGoBack = view.canGoBack()
                            url?.let { currentOnUrlChange(it) }
                            Log.d("LioraSpotify", "Login onPageFinished: url=$url sent=$sent")
                            if (sent || url?.startsWith("https://open.spotify.com") != true) return
                            val manager = CookieManager.getInstance()
                            manager.flush()
                            val raw = listOf("https://open.spotify.com", "https://spotify.com", "https://accounts.spotify.com")
                                .mapNotNull { manager.getCookie(it) }
                                .joinToString("; ")
                            val cookieNames = raw.split(";").map { it.substringBefore("=").trim() }.filter { it.isNotEmpty() }
                            Log.d("LioraSpotify", "Cookies en open.spotify.com: $cookieNames")
                            val cookie = raw.split(";")
                                .map { it.trim() }
                                .firstOrNull { it.startsWith("sp_dc=") }
                                ?.substringAfter("=")
                                ?.takeIf { it.isNotBlank() }
                            if (cookie == null) {
                                Log.w("LioraSpotify", "sp_dc todavía no aparece en CookieManager")
                                return
                            }
                            Log.d("LioraSpotify", "sp_dc capturada OK (${cookie.length} chars)")
                            sent = true
                            view.visibility = View.GONE
                            onConnected(cookie)
                        }
                    }
                    webView = this
                    loadUrl(SPOTIFY_LOGIN_URL)
                }
            },
            onRelease = { it.destroy() },
        )

        BackHandler(enabled = canGoBack) {
            webView?.goBack()
        }
    }
}
