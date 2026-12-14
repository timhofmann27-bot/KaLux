package de.kalipocket.app.desktop

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.EOFException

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
}
