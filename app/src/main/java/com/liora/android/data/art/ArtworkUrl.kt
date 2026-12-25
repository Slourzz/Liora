package com.liora.android.data.art

/**
 * Las direcciones de las portadas de los proveedores suelen venir con el
 * tamaño que pidió la búsqueda, no con el tamaño que necesita el reproductor.
 *
 * YouTube Music entrega, por ejemplo, `...=w60-h60-l90-rj` para una miniatura de
 * una fila. Si esa misma dirección se pinta a pantalla completa, el teléfono
 * estira 60 píxeles y la portada se ve borrosa. Aquí se cambia solo la parte
 * del tamaño, conservando el resto de parámetros de la imagen.
 */
object ArtworkUrl {

    /** Límite de descarga para portadas de tarjetas y del reproductor. */
    private const val MAX_SIZE = 768

    /**
     * Pide solo un margen de resolución sobre el tamaño que se va a pintar.
     * Evita descargar 1024/1200 px para una tarjeta de apenas 160–200 px.
     */
    fun downloadSize(requestedPx: Int): Int = when {
        requestedPx <= 0 -> 512
        else -> (requestedPx * 1.25f).toInt().coerceIn(160, MAX_SIZE)
    }

    /**
     * La misma portada en alta resolución.
     *
     * En imágenes de Google se ajustan `w`, `h` o `s`; en YouTube se elige una
     * miniatura adecuada al tamaño pedido. Otras URLs se conservan.
     */
    fun highResolution(url: String, requestedPx: Int): String =
        candidates(url, requestedPx).first()

    /**
     * Variantes posibles de un proveedor, según la resolución que se va a usar.
     */
    fun candidates(url: String, requestedPx: Int): List<String> {
        val clean = url.trim()
        if (clean.isEmpty()) return emptyList()
        val target = downloadSize(requestedPx)

        return when {
            isGoogleImage(clean) -> listOf(scaleGoogleImage(clean, target))
            isYouTubeThumbnail(clean) -> youtubeCandidates(clean, requestedPx)
            else -> listOf(clean)
        }
    }

    private fun isGoogleImage(url: String): Boolean =
        "googleusercontent.com" in url || "ggpht.com" in url

    private fun isYouTubeThumbnail(url: String): Boolean =
        "i.ytimg.com" in url || "img.youtube.com" in url

    /**
     * Cambia los tokens de tamaño (`w60-h60`, `s120`) sin tocar los demás
     * (`l90-rj`, `c-k-c0x00ffffff-no-rj`).
     */
    private fun scaleGoogleImage(url: String, target: Int): String {
        val marker = url.lastIndexOf('=')
        if (marker < 0) return "$url=w$target-h$target-l90-rj"

        val base = url.substring(0, marker)
        val tokens = url.substring(marker + 1).split('-').toMutableList()
        if (tokens.isEmpty()) return url

        var scaled = false
        for (index in tokens.indices) {
            val token = tokens[index]
            when {
                token.length > 1 && token[0] == 'w' && token.drop(1).all(Char::isDigit) -> {
                    tokens[index] = "w$target"
                    scaled = true
                }

                token.length > 1 && token[0] == 'h' && token.drop(1).all(Char::isDigit) -> {
                    tokens[index] = "h$target"
                    scaled = true
                }

                index == 0 && token.length > 1 && token[0] == 's' &&
                    token.drop(1).all(Char::isDigit) -> {
                    tokens[index] = "s$target"
                    scaled = true
                }
            }
        }
        if (!scaled) return url
        return base + "=" + tokens.joinToString("-")
    }

    /**
     * Para tarjetas normales prefiere 480/640 px; solo recurre a maxres si
     * hace falta. Así no se descarga una miniatura enorme para una fila chica.
     */
    private fun youtubeCandidates(url: String, requestedPx: Int): List<String> {
        val maxres = replaceYouTubeSize(url, "maxresdefault")
        val sd = replaceYouTubeSize(url, "sddefault")
        val hq = replaceYouTubeSize(url, "hqdefault")
        return if (requestedPx >= 320) {
            listOf(sd, hq, maxres).distinct()
        } else {
            listOf(hq, sd, maxres).distinct()
        }
    }

    private val youtubeSize = Regex(
        "/(default|mqdefault|hqdefault|sddefault|maxresdefault|hq720|" +
            "sd1|sd2|sd3|mq1|mq2|mq3|hq1|hq2|hq3)\\.(jpg|jpeg|webp)$",
        RegexOption.IGNORE_CASE,
    )

    private fun replaceYouTubeSize(url: String, size: String): String =
        youtubeSize.replace(url) { match -> "/$size.${match.groupValues[2]}" }
}
