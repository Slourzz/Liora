package com.liora.android.data.video

import android.content.Context
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector

/**
 * Política de calidad de los vídeos musicales.
 *
 * El reproductor vive en el servicio y comparte instancia para audio y vídeo;
 * esta política solo ajusta qué representación de vídeo puede elegir
 * `DefaultTrackSelector`:
 *
 * - En Wi-Fi se permite hasta 1080p y 8 Mbps; con datos móviles se baja a 720p
 *   y 3 Mbps para no gastar la tarifa del usuario.
 * - Los códecs se ordenan por preferencia (AV1, VP9, HEVC y H.264) pero solo
 *   se ponen primero los que el dispositivo decodifica por hardware. Así un
 *   móvil sin decoder AV1 no acaba forzando decodificación por software.
 *
 * Nunca se desactiva el vídeo: si el flujo no trae la representación elegida,
 * ExoPlayer sigue con la siguiente disponible.
 */
object VideoTrackPolicy {

    private const val MIME_AV1 = "video/av01"
    private const val MIME_VP9 = "video/x-vnd.on2.vp9"
    private const val MIME_HEVC = "video/hevc"
    private const val MIME_AVC = "video/avc"

    /** Orden de preferencia antes de mirar el hardware del dispositivo. */
    private val CANDIDATES = listOf(MIME_AV1, MIME_VP9, MIME_HEVC, MIME_AVC)

    data class Limits(
        val maxWidth: Int,
        val maxHeight: Int,
        val maxBitrate: Int,
    )

    /** Límites según la red activa. Sin red conocida se asume red medida. */
    fun limitsFor(context: Context): Limits = if (isUnmetered(context)) {
        Limits(maxWidth = 1920, maxHeight = 1080, maxBitrate = 8_000_000)
    } else {
        Limits(maxWidth = 1280, maxHeight = 720, maxBitrate = 3_000_000)
    }

    /** Aplica tamaño, bitrate y orden de códecs al selector del reproductor. */
    fun applyTo(context: Context, selector: DefaultTrackSelector) {
        val limits = limitsFor(context)
        selector.setParameters(
            selector.buildUponParameters()
                .setMaxVideoSize(limits.maxWidth, limits.maxHeight)
                .setMaxVideoBitrate(limits.maxBitrate)
                .setPreferredVideoMimeTypes(*preferredMimeTypes().toTypedArray())
                .build(),
        )
    }

    /**
     * Reaplica la política cuando cambia la red (Wi-Fi ↔ datos).
     *
     * Devuelve la función para dejar de escuchar; el servicio la llama en
     * `onDestroy` para no dejar el callback registrado.
     */
    fun watchNetwork(context: Context, selector: DefaultTrackSelector): () -> Unit {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager ?: return {}
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                applyTo(context, selector)
            }
        }
        val registered = runCatching {
            manager.registerDefaultNetworkCallback(callback)
        }.isSuccess
        if (!registered) return {}
        val unsubscribe: () -> Unit = {
            runCatching { manager.unregisterNetworkCallback(callback) }
        }
        return unsubscribe
    }

    /** Códecs de vídeo ordenados: primero los que tengan decoder por hardware. */
    internal fun preferredMimeTypes(): List<String> {
        val supported = videoMimes(hardwareOnly = false)
        if (supported.isEmpty()) return listOf(MIME_AVC)

        val hardware = videoMimes(hardwareOnly = true)
        val candidates = CANDIDATES.filter { it in supported }
        val byHardware = candidates.filter { it in hardware }
        val bySoftware = candidates.filterNot { it in hardware }
        return (byHardware + bySoftware).ifEmpty { listOf(MIME_AVC) }
    }

    private fun videoMimes(hardwareOnly: Boolean): Set<String> {
        val codecs = runCatching {
            MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
        }.getOrNull() ?: return emptySet()

        return codecs.asSequence()
            .filter { !it.isEncoder }
            .filter { info ->
                if (!hardwareOnly) return@filter true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    // Antes de Android 10 no hay forma fiable de saberlo.
                    true
                }
            }
            .flatMap { it.supportedTypes.asSequence() }
            .filter { it.startsWith("video/") }
            .toSet()
    }

    private fun isUnmetered(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager ?: return false
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
            ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}
