package de.kalipocket.app.status

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class VpnStatus(val kind: VpnKind, val address: String?, val tailscaleInstalled: Boolean)

data class PortStatus(val ports: List<OpenPort>, val checkedAt: Long, val thorough: Boolean) {
    /** Ports, die andere Geräte erreichen können. */
    val exposed: List<OpenPort> get() = ports.filter { it.reachableVia.isNotEmpty() }
}

/**
 * Daten für die Statusleiste: Ist ein VPN (Tailscale) an, und welche Ports
 * auf dem Handy nehmen Verbindungen an? Lebt in der Application.
 */
class StatusMonitor(private val context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val scanLock = Mutex()

    var vpn by mutableStateOf(readVpn())
        private set
    /** null = noch nicht geprüft. */
    var ports by mutableStateOf<PortStatus?>(null)
        private set
    var scanning by mutableStateOf(false)
        private set

    private val prefs = context.getSharedPreferences("status", Context.MODE_PRIVATE)

    /** Abstand der automatischen Port-Prüfung in Sekunden, 0 = nur auf Tipp. */
    var autoScanSeconds by mutableStateOf(prefs.getInt("autoScanSeconds", ScanSchedule.DEFAULT))
        private set

    fun setAutoScan(seconds: Int) {
        autoScanSeconds = seconds
        prefs.edit().putInt("autoScanSeconds", seconds).apply()
    }

    init {
        // VPN-Wechsel sofort anzeigen. Rückruf kommt in einem Hintergrund-Thread.
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refreshVpn()
            override fun onLost(network: Network) = refreshVpn()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refreshVpn()
        })
    }

    private fun refreshVpn() {
        val fresh = readVpn()
        android.os.Handler(android.os.Looper.getMainLooper()).post { vpn = fresh }
    }

    /** Prüft die Ports. Läuft schon eine Prüfung, passiert nichts. */
    suspend fun scanPorts(thorough: Boolean = false) {
        if (scanLock.isLocked) return
        scanLock.withLock {
            withContext(Dispatchers.Main) { scanning = true }
            try {
                val found = PortScan.scan(localAddresses(), thorough)
                withContext(Dispatchers.Main) { ports = PortStatus(found, System.currentTimeMillis(), thorough) }
            } finally {
                withContext(Dispatchers.Main) { scanning = false }
            }
        }
    }

    @Suppress("DEPRECATION") // allNetworks: einfachster Weg ab API 26, alle Netze zu sehen.
    private fun networks() = connectivity.allNetworks.mapNotNull { network ->
        val caps = connectivity.getNetworkCapabilities(network) ?: return@mapNotNull null
        val link = connectivity.getLinkProperties(network) ?: return@mapNotNull null
        caps to link
    }

    private fun readVpn(): VpnStatus {
        val vpnAddresses = networks()
            .filter { (caps, _) -> caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
            .flatMap { (_, link) -> link.linkAddresses.map { it.address } }
        val active = networks().any { (caps, _) -> caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
        val kind = NetAddresses.vpnKind(active, vpnAddresses)
        val shown = vpnAddresses.firstOrNull { kind != VpnKind.Tailscale || NetAddresses.isTailscale(it) }
        return VpnStatus(kind, shown?.hostAddress, isInstalled(TAILSCALE_PACKAGE))
    }

    /** Eigene Adressen in WLAN, Mobilfunk, Ethernet und VPN, jeweils mit Namen. */
    private fun localAddresses(): List<LocalAddress> = networks().flatMap { (caps, link) ->
        val label = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ->
                if (link.linkAddresses.any { NetAddresses.isTailscale(it.address) }) "Tailscale" else "VPN"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WLAN"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobilfunk"
            else -> "Netz"
        }
        link.linkAddresses.map { it.address }.filter(NetAddresses::isReachableKind).map { LocalAddress(label, it) }
    }.distinctBy { it.address }

    private fun isInstalled(packageName: String) = try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        const val TAILSCALE_PACKAGE = "com.tailscale.ipn"
    }
}
