package de.kalipocket.app.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream

/** Ersatz für den Android-Schlüsselspeicher: kehrt die Bytes nur um. */
private object TestProtector : KeyProtector {
    override fun wrap(plain: ByteArray) = plain.reversedArray()
    override fun unwrap(wrapped: ByteArray) = wrapped.reversedArray()
}

class VaultTest {
    private val crypto = VaultCrypto(TestProtector, iterations = 1_000)

    private fun tempDir(): File = Files.createTempDirectory("tresor").toFile()

    private fun store(base: File) = VaultStore(File(base, "vault"), File(base, "kali/root/Tresor"), crypto)

    @Test fun `Dateien überstehen Schließen und Öffnen`() {
        val base = tempDir()
        val vault = store(base)
        vault.setUp("123456".toCharArray())
        assertTrue(vault.isOpen)
        File(vault.plainDir, "berichte").mkdirs()
        File(vault.plainDir, "berichte/scan.txt").writeText("Port 22 offen")
        File(vault.plainDir, "zugang.txt").writeText("admin:geheim")

        assertEquals(2, vault.close())
        assertFalse(vault.plainDir.exists())
        // Der Klartext steht nirgends mehr auf der Platte.
        base.walk().filter { it.isFile }.forEach { assertFalse(it.readText(Charsets.ISO_8859_1).contains("geheim")) }

        vault.open("123456".toCharArray())
        assertEquals("Port 22 offen", File(vault.plainDir, "berichte/scan.txt").readText())
        assertEquals("admin:geheim", File(vault.plainDir, "zugang.txt").readText())
    }

    @Test fun `falsche PIN öffnet nichts`() {
        val vault = store(tempDir())
        vault.setUp("123456".toCharArray())
        File(vault.plainDir, "a.txt").writeText("x")
        vault.close()
        try {
            vault.open("654321".toCharArray())
            fail()
        } catch (_: WrongPinException) {
        }
        assertFalse(vault.plainDir.exists())
    }

    @Test fun `PIN lässt sich ändern`() {
        val vault = store(tempDir())
        vault.setUp("111111".toCharArray())
        File(vault.plainDir, "a.txt").writeText("x")
        vault.close()
        vault.changePin("111111".toCharArray(), "222222".toCharArray())
        try { vault.open("111111".toCharArray()); fail() } catch (_: WrongPinException) {}
        vault.open("222222".toCharArray())
        assertEquals("x", File(vault.plainDir, "a.txt").readText())
    }

    @Test fun `Symlinks im Tresor zeigen nach dem Öffnen nicht nach draußen`() {
        val base = tempDir()
        val outside = File(base, "draussen.txt").apply { writeText("fremd") }
        val vault = store(base)
        vault.setUp("123456".toCharArray())
        Files.createSymbolicLink(File(vault.plainDir, "link").toPath(), outside.toPath())
        vault.close()
        assertTrue(outside.exists()) // Löschen folgt dem Link nicht.
        vault.open("123456".toCharArray())
        assertFalse(File(vault.plainDir, "link").exists())
    }

    @Test fun `Pfade mit Punkt-Punkt werden abgelehnt`() {
        val bytes = ByteArrayOutputStream()
        TarArchiveOutputStream(bytes).use { tar ->
            val data = "böse".toByteArray()
            tar.putArchiveEntry(TarArchiveEntry("../../boese.txt").apply { size = data.size.toLong() })
            tar.write(data)
            tar.closeArchiveEntry()
        }
        val target = File(tempDir(), "ziel")
        try {
            VaultArchive.unpack(ByteArrayInputStream(bytes.toByteArray()), target)
            fail()
        } catch (_: IOException) {
        }
    }

    @Test fun `manipulierter Inhalt fällt auf`() {
        val base = tempDir()
        val vault = store(base)
        vault.setUp("123456".toCharArray())
        File(vault.plainDir, "a.txt").writeText("x".repeat(5000))
        vault.close()
        val data = File(base, "vault/data.bin")
        val bytes = data.readBytes()
        bytes[bytes.size - 20] = (bytes[bytes.size - 20].toInt() xor 1).toByte()
        data.writeBytes(bytes)
        try { vault.open("123456".toCharArray()); fail() } catch (_: IOException) {}
        assertFalse(vault.plainDir.exists())
    }

    @Test fun `Schlüsseldatei lässt sich lesen und schreiben`() {
        val keys = VaultKeys(7, byteArrayOf(1, 2), byteArrayOf(3), byteArrayOf(4, 5, 6))
        val back = VaultKeys.decode(keys.encode())
        assertEquals(7, back.iterations)
        assertArrayEquals(keys.salt, back.salt)
        assertArrayEquals(keys.publicKeyset, back.publicKeyset)
        assertArrayEquals(keys.sealedPrivate, back.sealedPrivate)
    }

    @Test fun `Wartezeit wächst nach zu vielen Fehlversuchen`() {
        var now = 1_000L
        val store = object : ThrottleStore { override var failures = 0; override var lockedUntil = 0L }
        val throttle = PinThrottle(store) { now }
        repeat(PinThrottle.FREE_ATTEMPTS - 1) { throttle.onFailure() }
        assertEquals(0, throttle.waitMillis())
        throttle.onFailure()
        assertEquals(30_000, throttle.waitMillis())
        now += 30_000
        throttle.onFailure()
        assertEquals(60_000, throttle.waitMillis())
        assertEquals(60 * 60_000L, PinThrottle.delayFor(40))
        throttle.onSuccess()
        assertEquals(0, throttle.waitMillis())
    }
}
