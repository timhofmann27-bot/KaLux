package de.kalipocket.app.servers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ServerTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun `gültige Server ergeben einen SSH-Befehl`() {
        assertEquals(
            "ssh -o ServerAliveInterval=30 -p 2222 tim@100.64.0.5",
            Server("PC", "tim", "100.64.0.5", 2222).sshCommand(),
        )
        assertTrue(Server("v6", "root", "fd7a:115c::1").isValid)
        assertTrue(Server("dns", "root", "pc.tail-net.ts.net").isValid)
    }

    @Test fun `Schlüssel und fehlender Client landen im Befehl`() {
        val server = Server("PC", "root", "pc", keyFile = "/root/.ssh/work")
        assertEquals("ssh -o ServerAliveInterval=30 -i /root/.ssh/work -p 22 root@pc", server.sshCommand())
        assertTrue(server.sshCommand(sshInstalled = false).startsWith("apt update && apt install -y openssh-client && ssh "))
        assertEquals("ssh-copy-id -i /root/.ssh/id_ed25519.pub -p 22 root@pc", server.copyIdCommand(SshKeys.DEFAULT))
    }

    @Test fun `Shell-Zeichen und Optionen werden abgelehnt`() {
        assertFalse(Server("x", "root", "a;reboot").isValid)
        assertFalse(Server("x", "root", "a b").isValid)
        assertFalse(Server("x", "root", "-oProxyCommand=x").isValid)
        assertFalse(Server("x", "-l", "host").isValid)
        assertFalse(Server("x", "root", "host\nls").isValid)
        assertFalse(Server("x", "root", "host", 0).isValid)
        assertFalse(Server("", "root", "host").isValid)
        assertFalse(Server("x", "root", "host", keyFile = "/root/.ssh/a;rm").isValid)
        assertFalse(Server("x", "root", "host", keyFile = "/root/../etc/shadow").isValid)
        assertFalse(Server("x", "root", "host", keyFile = "-oProxyCommand=x").isValid)
        assertTrue(Server("x", "root", "host", keyFile = "~/.ssh/id_rsa").isValid)
    }

    @Test fun `Schlüssel werden im Rootfs gefunden`() {
        val rootfs = tmp.root
        val ssh = java.io.File(rootfs, "root/.ssh").apply { mkdirs() }
        assertFalse(SshKeys.hasDefaultKey(rootfs))
        java.io.File(ssh, "id_ed25519").writeText("privat")
        java.io.File(ssh, "id_ed25519.pub").writeText("ssh-ed25519 AAAA kalipocket\n")
        java.io.File(ssh, "known_hosts").writeText("x")
        java.io.File(ssh, "lose.pub").writeText("ohne privaten Teil")
        assertTrue(SshKeys.hasDefaultKey(rootfs))
        assertEquals("ssh-ed25519 AAAA kalipocket", SshKeys.publicKey(rootfs))
        assertEquals(listOf("/root/.ssh/id_ed25519"), SshKeys.privateKeys(rootfs))
    }
}
