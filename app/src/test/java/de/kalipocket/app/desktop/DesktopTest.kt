package de.kalipocket.app.desktop

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.nio.file.Files

class DesktopTest {
    @Test fun `Menüeintrag wird gelesen und Platzhalter entfernt`() {
        val app = parseDesktopEntry(
            """
            # Kommentar
            [Desktop Entry]
            Type=Application
            Name=Files
            Name[de]=Dateien
            Exec=sh -c "echo 5%%" %U
            [Desktop Action neu]
            Name=Neues Fenster
            Exec=falsch
            """.trimIndent().lineSequence()
        )
        assertEquals(DesktopApp("Dateien", "sh -c \"echo 5%\""), app)
    }

    @Test fun `Terminal-Programme und versteckte Einträge fehlen`() {
        val base = "[Desktop Entry]\nType=Application\nName=x\nExec=x\n"
        assertNull(parseDesktopEntry((base + "Terminal=true").lineSequence()))
        assertNull(parseDesktopEntry((base + "NoDisplay=true").lineSequence()))
    }

    @Test fun `OpenCode steht im Menü, sobald es installiert ist`() {
        val rootfs = Files.createTempDirectory("kali").toFile()
        try {
            val bin = File(rootfs, "usr/local/bin").apply { mkdirs() }
            assertEquals(emptyList<DesktopApp>(), installedDesktopApps(rootfs))
            File(bin, "opencode").createNewFile()
            val app = installedDesktopApps(rootfs).single()
            assertEquals("OpenCode", app.name)
            assertEquals("xterm -e bash -lc 'opencode; exec bash -l'", app.command)
        } finally {
            rootfs.deleteRecursively()
        }
    }

    @Test fun `Installiert wird nur, was ausgewählt ist`() {
        assertTrue(TerminalApp.installCommand(emptyList(), listOf("openbox")).endsWith("--no-install-recommends openbox"))
        assertTrue(
            TerminalApp.installCommand(TerminalApp.entries, listOf("openbox")).contains(
                " openbox nodejs npm && npm install -g --allow-scripts=@opencode/cli,openclaw,esbuild,protobufjs,@google/genai " +
                    "@opencode/cli openclaw"
            )
        )
    }

    @Test fun `OpenClaw wird nach der Installation und vor jedem Start angepasst`() {
        val rootfs = Files.createTempDirectory("kali").toFile()
        try {
            File(rootfs, "usr/local/bin").apply { mkdirs() }.resolve("openclaw").createNewFile()
            val start = TerminalApp.OpenClaw.desktopApp(rootfs).command
            assertTrue(start.contains("kalipocket-pidns"))
            assertTrue(start.contains("openclaw gateway run"))
            assertTrue(start.endsWith("; openclaw; exec bash -l'"))
            // Ein weiteres einfaches Anführungszeichen würde den Befehl für bash -lc zerreißen.
            assertEquals(2, start.count { it == '\'' })
            assertTrue(TerminalApp.installCommand(listOf(TerminalApp.OpenClaw)).contains("kalipocket-pidns"))
            assertTrue(!TerminalApp.installCommand(listOf(TerminalApp.OpenClaw)).contains("gateway run"))
            assertTrue(!TerminalApp.installCommand(listOf(TerminalApp.OpenCode)).contains("kalipocket-pidns"))
        } finally {
            rootfs.deleteRecursively()
        }
    }

    @Test fun `Zeichen werden zu X11-Tasten`() {
        assertEquals('a'.code, Keysyms.ofCodePoint('a'.code))
        assertEquals(0xFC, Keysyms.ofCodePoint('ü'.code))
        assertEquals(0x010020AC, Keysyms.ofCodePoint('€'.code))
        assertEquals(Keysyms.RETURN, Keysyms.ofCodePoint('\n'.code))
        assertNull(Keysyms.ofCodePoint(0))
    }

    @Test fun `Client versteht Handshake, Bild und Verschieben`() {
        val server = ByteArrayOutputStream()
        DataOutputStream(server).apply {
            writeBytes("RFB 003.008\n")
            writeByte(1); writeByte(1); writeInt(0)
            writeShort(2); writeShort(2); write(ByteArray(16)); writeInt(1); writeBytes("x")
            writeByte(0); writeByte(0); writeShort(2)
            writeShort(0); writeShort(0); writeShort(2); writeShort(1); writeInt(0)
            write(byteArrayOf(3, 2, 1, 0, 6, 5, 4, 0)) // B, G, R, leer
            writeShort(0); writeShort(1); writeShort(2); writeShort(1); writeInt(1); writeShort(0); writeShort(0)
        }
        val events = mutableListOf<String>()
        var row = IntArray(0)
        val client = RfbClient(server.toByteArray().inputStream(), ByteArrayOutputStream(), object : RfbListener {
            override fun onConnected() { events += "connected" }
            override fun onResize(width: Int, height: Int) { events += "size $width $height" }
            override fun onPixels(x: Int, y: Int, w: Int, h: Int, pixels: IntArray) { row = pixels.copyOf(w * h) }
            override fun onCopy(srcX: Int, srcY: Int, x: Int, y: Int, w: Int, h: Int) { events += "copy $srcY $y" }
            override fun onFrame() { events += "frame" }
            override fun onClipboard(text: String) = Unit
        })
        runCatching { client.run() }.exceptionOrNull().let { assertEquals(EOFException::class.java, it?.javaClass) }
        assertEquals(listOf("size 2 2", "connected", "copy 0 1", "frame"), events)
        assertArrayEquals(intArrayOf(0xFF010203.toInt(), 0xFF040506.toInt()), row)
    }

    @Test fun `Zusatzprogramme kommen mit Grundpaketen und Anpassung in einen Befehl`() {
        val cmd = DesktopExtra.installCommand(listOf(DesktopExtra.Code), base = listOf("xfce4"))
        assertTrue(cmd.contains("--no-install-recommends xfce4 code-oss && {"))
        assertTrue(cmd.contains("--no-sandbox --user-data-dir="))
        assertTrue(!DesktopExtra.installCommand(listOf(DesktopExtra.Burp)).contains("{"))
    }

    @Test fun `Mit xfce4-terminal startet OpenCode darin`() {
        val rootfs = Files.createTempDirectory("kali").toFile()
        try {
            File(rootfs, "usr/bin").mkdirs()
            File(rootfs, "usr/bin/xfce4-terminal").createNewFile()
            assertTrue(TerminalApp.OpenCode.desktopApp(rootfs).command.startsWith("xfce4-terminal -x bash -lc '"))
        } finally {
            rootfs.deleteRecursively()
        }
    }
}
