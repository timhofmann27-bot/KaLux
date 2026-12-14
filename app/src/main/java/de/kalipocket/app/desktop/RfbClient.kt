package de.kalipocket.app.desktop

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Empfängt das Bild des Desktops. Alle Aufrufe kommen aus dem Lese-Thread. */
interface RfbListener {
    /** Anmeldung fertig. Erst ab jetzt darf der Client etwas senden. */
    fun onConnected()
    fun onResize(width: Int, height: Int)
    /** [pixels] enthält [w] * [h] ARGB-Werte und wird danach wiederverwendet. */
    fun onPixels(x: Int, y: Int, w: Int, h: Int, pixels: IntArray)
    fun onCopy(srcX: Int, srcY: Int, x: Int, y: Int, w: Int, h: Int)
    fun onFrame()
    fun onClipboard(text: String)
}

/**
 * Kleiner VNC-Client (RFB 3.8) für den Xvnc-Server in Kali.
 *
 * Er spricht nur mit dem eigenen Server über einen Unix-Socket im App-Speicher,
 * deshalb reichen unkomprimierte Bilddaten und es gibt kein Passwort.
 * Die Sende-Methoden dürfen aus einem anderen Thread kommen als [run].
 */
class RfbClient(input: InputStream, output: OutputStream, private val listener: RfbListener) {
    private val inp = DataInputStream(input.buffered(1 shl 16))
    private val out = DataOutputStream(output.buffered())

    @Volatile private var width = 0
    @Volatile private var height = 0
    private var screenId = 0
    private var screenFlags = 0
    @Volatile private var canResize = false
    private var wantedSize: Pair<Int, Int>? = null

    private var bytes = ByteArray(0)
    private var pixels = IntArray(0)

    /** Verbindet sich und liest, bis die Verbindung endet (dann [IOException]). */
    fun run() {
        handshake()
        while (true) {
            when (val type = inp.readUnsignedByte()) {
                0 -> readUpdate()
                1 -> { inp.skipFully(1); inp.skipFully(inp.readUnsignedShort() * 6 + 2) }
                2 -> Unit // Glocke
                3 -> {
                    inp.skipFully(3)
                    val length = inp.readInt()
                    if (length !in 0..MAX_CLIPBOARD) throw IOException("Ungültige Zwischenablage ($length)")
                    val text = ByteArray(length).also(inp::readFully)
                    listener.onClipboard(String(text, Charsets.ISO_8859_1))
                }
                else -> throw IOException("Unbekannte Nachricht $type")
            }
        }
    }

    private fun handshake() {
        val version = ByteArray(12).also(inp::readFully)
        if (!String(version, Charsets.US_ASCII).startsWith("RFB ")) throw IOException("Kein VNC-Server")
        send { write("RFB 003.008\n".toByteArray(Charsets.US_ASCII)) }
        val types = ByteArray(inp.readUnsignedByte()).also(inp::readFully)
        if (SECURITY_NONE !in types) throw IOException("Server lehnt die Verbindung ab")
        send { writeByte(SECURITY_NONE.toInt()) }
        if (inp.readInt() != 0) throw IOException("Anmeldung fehlgeschlagen")
        send { writeByte(1) } // andere Verbindungen nicht trennen

        val w = inp.readUnsignedShort()
        val h = inp.readUnsignedShort()
        inp.skipFully(16)
        inp.skipFully(inp.readInt())
        resized(w, h)
        send {
            // Pixelformat: 32 Bit, little endian, 0x00RRGGBB
            writeByte(0); repeat(3) { writeByte(0) }
            writeByte(32); writeByte(24); writeByte(0); writeByte(1)
            repeat(3) { writeShort(255) }
            writeByte(16); writeByte(8); writeByte(0)
            repeat(3) { writeByte(0) }

            val encodings = intArrayOf(COPY_RECT, RAW, EXTENDED_DESKTOP_SIZE, DESKTOP_SIZE)
            writeByte(2); writeByte(0)
            writeShort(encodings.size)
            encodings.forEach(::writeInt)
        }
        requestUpdate(incremental = false)
        listener.onConnected()
    }

    private fun readUpdate() {
        inp.skipFully(1)
        repeat(inp.readUnsignedShort()) {
            val x = inp.readUnsignedShort()
            val y = inp.readUnsignedShort()
            val w = inp.readUnsignedShort()
            val h = inp.readUnsignedShort()
            when (val encoding = inp.readInt()) {
                RAW -> readRaw(x, y, w, h)
                COPY_RECT -> {
                    val srcX = inp.readUnsignedShort()
                    val srcY = inp.readUnsignedShort()
                    checkBounds(srcX, srcY, w, h)
                    checkBounds(x, y, w, h)
                    listener.onCopy(srcX, srcY, x, y, w, h)
                }
                DESKTOP_SIZE -> resized(w, h)
                EXTENDED_DESKTOP_SIZE -> {
                    val screens = inp.readUnsignedByte()
                    inp.skipFully(3)
                    repeat(screens) { index ->
                        val id = inp.readInt()
                        inp.skipFully(8)
                        val flags = inp.readInt()
                        if (index == 0) { screenId = id; screenFlags = flags }
                    }
                    // y != 0: Der Server hat unsere Größe abgelehnt, w und h gelten dann nicht.
                    if (y == 0) resized(w, h)
                    val first = !canResize
                    canResize = true
                    if (first) synchronized(out) { wantedSize }?.let { (ww, wh) -> resizeDesktop(ww, wh) }
                }
                else -> throw IOException("Unbekannte Kodierung $encoding")
            }
        }
        listener.onFrame()
    }

    private fun readRaw(x: Int, y: Int, w: Int, h: Int) {
        checkBounds(x, y, w, h)
        if (w == 0 || h == 0) return
        // In Streifen lesen, damit die Puffer klein bleiben.
        val rows = (MAX_PIXELS / w).coerceIn(1, h)
        if (pixels.size < w * rows) {
            pixels = IntArray(w * rows)
            bytes = ByteArray(w * rows * 4)
        }
        var done = 0
        while (done < h) {
            val n = minOf(rows, h - done)
            val count = w * n
            inp.readFully(bytes, 0, count * 4)
            ByteBuffer.wrap(bytes, 0, count * 4).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(pixels, 0, count)
            for (i in 0 until count) pixels[i] = pixels[i] or OPAQUE
            listener.onPixels(x, y + done, w, n, pixels)
            done += n
        }
    }

    private fun checkBounds(x: Int, y: Int, w: Int, h: Int) {
        if (x + w > width || y + h > height) throw IOException("Bildbereich außerhalb des Desktops")
    }

    private fun resized(w: Int, h: Int) {
        if (w == 0 || h == 0) throw IOException("Ungültige Desktop-Größe")
        if (w == width && h == height) return
        width = w
        height = h
        listener.onResize(w, h)
    }

    // --- Senden ---

    fun requestUpdate(incremental: Boolean) = send {
        writeByte(3); writeByte(if (incremental) 1 else 0)
        writeShort(0); writeShort(0); writeShort(width); writeShort(height)
    }

    fun key(keysym: Int, down: Boolean) = send {
        writeByte(4); writeByte(if (down) 1 else 0); writeShort(0); writeInt(keysym)
    }

    /** [buttons]: Bit 0 links, 1 Mitte, 2 rechts, 3 und 4 Mausrad hoch und runter. */
    fun pointer(x: Int, y: Int, buttons: Int) = send {
        writeByte(5); writeByte(buttons)
        writeShort(x.coerceIn(0, maxOf(0, width - 1))); writeShort(y.coerceIn(0, maxOf(0, height - 1)))
    }

    /** Ändert die Auflösung des Desktops, sobald der Server das anbietet. */
    fun resizeDesktop(w: Int, h: Int) {
        synchronized(out) { wantedSize = w to h }
        if (!canResize || (w == width && h == height)) return
        send {
            writeByte(251); writeByte(0); writeShort(w); writeShort(h)
            writeByte(1); writeByte(0)
            writeInt(screenId); writeShort(0); writeShort(0); writeShort(w); writeShort(h); writeInt(screenFlags)
        }
    }

    private inline fun send(block: DataOutputStream.() -> Unit) = synchronized(out) { out.block(); out.flush() }

    private fun DataInputStream.skipFully(count: Int) {
        if (count < 0) throw IOException("Ungültige Länge")
        repeat(count) { readByte() }
    }

    private companion object {
        const val SECURITY_NONE: Byte = 1
        const val RAW = 0
        const val COPY_RECT = 1
        const val DESKTOP_SIZE = -223
        const val EXTENDED_DESKTOP_SIZE = -308
        const val MAX_PIXELS = 1 shl 18
        const val MAX_CLIPBOARD = 8 shl 20
        const val OPAQUE = 0xFF shl 24
    }
}
