package com.liora.android.extensions.youtube.potoken

import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient

/**
 * Un [WebChromeClient] que mantiene la salida de `console` de una página fuera
 * de logcat.
 *
 * Si el cliente no declara el mensaje como gestionado, WebView lo escribe él
 * mismo en logcat y eso no se puede silenciar. Las páginas que abrimos usan
 * este cliente: lo que registran va a nuestro registro o a ningún sitio.
 */
internal open class QuietWebChromeClient : WebChromeClient() {
    override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean = true
}
