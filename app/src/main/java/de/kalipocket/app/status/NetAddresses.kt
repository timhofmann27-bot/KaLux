package de.kalipocket.app.status

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

enum class VpnKind { None, Tailscale, Other }

/** Eine Adresse des Handys, über die andere Geräte es erreichen können. */
data class LocalAddress(val label: String, val address: InetAddress)

object NetAddresses {
    /** Tailscale vergibt 100.64.0.0/10 (IPv4) und fd7a:115c:a1e0::/48 (IPv6). */
    fun isTailscale(address: InetAddress): Boolean {
        val b = address.address
        return when (address) {
            is Inet4Address -> (b[0].toInt() and 0xFF) == 100 && (b[1].toInt() and 0xC0) == 64
            is Inet6Address -> b.size == 16 && b[0] == 0xfd.toByte() && b[1] == 0x7a.toByte() &&
                b[2] == 0x11.toByte() && b[3] == 0x5c.toByte() && b[4] == 0xa1.toByte() && b[5] == 0xe0.toByte()
            else -> false
        }
    }

    /** Welches VPN läuft, nach den Adressen des VPN-Netzes. */
    fun vpnKind(vpnActive: Boolean, vpnAddresses: List<InetAddress>): VpnKind = when {
        !vpnActive -> VpnKind.None
        vpnAddresses.any(::isTailscale) -> VpnKind.Tailscale
        else -> VpnKind.Other
    }

    /** Adressen, unter denen das Handy für andere sichtbar sein kann (ohne Loopback und Link-Local). */
    fun isReachableKind(address: InetAddress): Boolean =
        !address.isLoopbackAddress && !address.isLinkLocalAddress && !address.isAnyLocalAddress && !address.isMulticastAddress
}
