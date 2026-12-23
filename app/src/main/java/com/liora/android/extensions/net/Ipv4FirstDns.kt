package com.liora.android.extensions.net

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import okhttp3.Dns

/**
 * Resolución DNS que intenta primero las direcciones IPv4.
 *
 * Algunas redes móviles anuncian IPv6 pero no lo enrutan: la conexión se queda
 * esperando hasta agotar el tiempo de espera antes de probar IPv4. Eso hacía
 * que la generación de PO tokens y algunas búsquedas parecieran colgarse.
 *
 * Ordenar las direcciones deja IPv4 delante sin descartar IPv6: si la red
 * funciona bien con IPv6, OkHttp puede seguir usándolo cuando IPv4 falle.
 */
val Ipv4FirstDns: Dns = object : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = Dns.SYSTEM.lookup(hostname)
        if (addresses.size < 2) return addresses
        val ipv4 = addresses.filterIsInstance<Inet4Address>()
        if (ipv4.isEmpty()) return addresses
        return ipv4 + addresses.filterIsInstance<Inet6Address>()
    }
}
