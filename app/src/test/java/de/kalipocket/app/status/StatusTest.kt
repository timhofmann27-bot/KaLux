package de.kalipocket.app.status

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

class StatusTest {
    private fun ip(text: String) = InetAddress.getByName(text)

    @Test fun `Tailscale-Adressen werden erkannt`() {
        assertTrue(NetAddresses.isTailscale(ip("100.101.102.103")))
        assertTrue(NetAddresses.isTailscale(ip("100.64.0.1")))
        assertFalse(NetAddresses.isTailscale(ip("100.128.0.1")))
        assertFalse(NetAddresses.isTailscale(ip("192.168.1.5")))
        assertTrue(NetAddresses.isTailscale(ip("fd7a:115c:a1e0::1234")))
        assertFalse(NetAddresses.isTailscale(ip("fd00::1")))
    }

    @Test fun `VPN-Art`() {
        assertEquals(VpnKind.None, NetAddresses.vpnKind(false, emptyList()))
        assertEquals(VpnKind.Tailscale, NetAddresses.vpnKind(true, listOf(ip("100.90.1.2"))))
        assertEquals(VpnKind.Other, NetAddresses.vpnKind(true, listOf(ip("10.8.0.2"))))
    }

    @Test fun `Loopback zählt nicht als von außen erreichbar`() {
        assertFalse(NetAddresses.isReachableKind(ip("127.0.0.1")))
        assertFalse(NetAddresses.isReachableKind(ip("fe80::1")))
        assertTrue(NetAddresses.isReachableKind(ip("192.168.1.5")))
    }

    @Test fun `lauschender Port wird gefunden, Dienst nur lokal`() = runBlocking {
        ServerSocket(0, 50, ip("127.0.0.1")).use { server ->
            val port = server.localPort
            assertEquals(setOf(port), PortScan.openPorts(ip("127.0.0.1"), listOf(port, 1)))
        }
    }

    @Test fun `häufige Ports enthalten die bekannten Dienste`() {
        assertTrue(PortScan.COMMON_PORTS.containsAll(PortScan.SERVICE_NAMES.keys))
        assertEquals("Metasploit", OpenPort(4444, emptyList()).service)
    }
}

class ScanScheduleTest {
    @Test fun `Automatik pausiert bei laufendem Terminal-Programm und wenn aus`() {
        assertTrue(ScanSchedule.mayAutoScan(30, terminalProgramRunning = false))
        assertFalse(ScanSchedule.mayAutoScan(30, terminalProgramRunning = true))
        assertFalse(ScanSchedule.mayAutoScan(0, terminalProgramRunning = false))
        assertEquals(30, ScanSchedule.DEFAULT)
        assertEquals(listOf("Nur auf Tipp", "30 s", "1 min", "5 min"), ScanSchedule.OPTIONS.map(ScanSchedule::label))
    }
}
