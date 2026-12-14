package de.kalipocket.app.status

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** Ein Port, auf dem etwas lauscht. [reachableVia] leer = nur auf dem Handy selbst. */
data class OpenPort(val port: Int, val reachableVia: List<String>) {
    val service: String? get() = PortScan.SERVICE_NAMES[port]
}

/**
 * Seit Android 10 dürfen Apps /proc/net nicht mehr lesen, `ss` und `netstat`
 * zeigen in Kali darum nichts. Stattdessen klopft die App an ihre eigenen
 * Adressen an: Nimmt ein Port die Verbindung an, lauscht dort ein Dienst.
 */
object PortScan {
    val SERVICE_NAMES = mapOf(
        21 to "FTP", 22 to "SSH", 23 to "Telnet", 25 to "SMTP", 53 to "DNS", 80 to "HTTP",
        110 to "POP3", 111 to "RPC", 139 to "NetBIOS", 143 to "IMAP", 389 to "LDAP", 443 to "HTTPS",
        445 to "SMB", 1080 to "SOCKS", 1433 to "MSSQL", 1883 to "MQTT", 2049 to "NFS", 2222 to "SSH",
        3000 to "Web-App", 3128 to "Proxy", 3306 to "MySQL", 3389 to "RDP", 4444 to "Metasploit",
        5000 to "Web-App", 5432 to "PostgreSQL", 5555 to "ADB", 5900 to "VNC", 5901 to "VNC",
        6379 to "Redis", 8000 to "HTTP", 8080 to "HTTP", 8081 to "HTTP", 8443 to "HTTPS",
        8834 to "Nessus", 8888 to "HTTP", 9050 to "Tor", 9090 to "Web-App", 9200 to "Elasticsearch",
        11211 to "Memcached", 27017 to "MongoDB",
    )

    /** Häufige Ports für die regelmäßige, schnelle Prüfung. */
    val COMMON_PORTS: List<Int> = (SERVICE_NAMES.keys + listOf(
        81, 135, 587, 993, 995, 1521, 1723, 2121, 3001, 4000, 4200, 4443, 4445, 5001, 5601, 5800,
        5985, 6000, 6443, 7000, 7001, 8001, 8008, 8082, 8088, 8880, 9000, 9001, 9443, 9999, 10000,
        31337, 50050,
    )).distinct().sorted()

    val ALL_PORTS = 1..65535

    /** Ports von [ports], die auf [host] eine Verbindung annehmen. */
    suspend fun openPorts(
        host: InetAddress,
        ports: Iterable<Int>,
        timeoutMs: Int = 300,
        parallel: Int = 64,
    ): Set<Int> = coroutineScope {
        val limit = Semaphore(parallel)
        ports.map { port ->
            async(Dispatchers.IO) { limit.withPermit { port.takeIf { accepts(host, it, timeoutMs) } } }
        }.awaitAll().filterNotNull().toSet()
    }

    /**
     * Prüft erst die Loopback-Adressen, dann für jeden Fund die Netz-Adressen.
     * Mit [thorough] werden auf Loopback alle 65535 Ports geprüft.
     */
    suspend fun scan(addresses: List<LocalAddress>, thorough: Boolean): List<OpenPort> {
        val loopback = listOf(InetAddress.getByName("127.0.0.1"), InetAddress.getByName("::1"))
        val found = sortedSetOf<Int>()
        for (host in loopback) found += openPorts(host, if (thorough) ALL_PORTS else COMMON_PORTS)
        // Dienste, die nur an eine Netz-Adresse gebunden sind, sieht Loopback nicht.
        val reach = mutableMapOf<Int, MutableList<String>>()
        for (address in addresses) {
            val candidates = if (thorough) found else (found + COMMON_PORTS)
            for (port in openPorts(address.address, candidates)) {
                found += port
                reach.getOrPut(port) { mutableListOf() } += address.label
            }
        }
        return found.map { OpenPort(it, reach[it].orEmpty().distinct()) }
    }

    private fun accepts(host: InetAddress, port: Int, timeoutMs: Int): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs) }
    }.isSuccess
}
