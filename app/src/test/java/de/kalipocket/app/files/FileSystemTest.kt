package de.kalipocket.app.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files

class FileSystemTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var kali: File
    private lateinit var phone: File
    private lateinit var fs: FileSystem

    private fun k(path: String) = Place(Volume.Kali, path)
    private fun p(path: String) = Place(Volume.Phone, path)
    private fun link(at: File, target: String) = Files.createSymbolicLink(at.toPath(), File(target).toPath())

    @Before fun setUp() {
        kali = tmp.newFolder("kali")
        phone = tmp.newFolder("phone")
        fs = FileSystem(kali, phone)
        File(kali, "root/Berichte").mkdirs()
        File(kali, "root/notiz.txt").writeText("hallo")
        File(kali, "usr/bin").mkdirs()
        File(kali, "usr/bin/python3.12").writeText("#!py")
    }

    @Test fun `absolute Verknuepfung bleibt in Kali`() {
        // Wie /etc/alternatives: absolutes Ziel meint einen Kali-Pfad, nicht das Handy.
        File(kali, "etc").mkdirs()
        link(File(kali, "etc/py"), "/usr/bin/python3.12")
        link(File(kali, "bin"), "usr/bin")
        assertEquals(File(kali, "usr/bin/python3.12"), fs.hostOf(k("/etc/py")))
        assertEquals(File(kali, "usr/bin/python3.12"), fs.hostOf(k("/bin/python3.12")))
        assertEquals(File(kali, "etc/py"), fs.linkOf(k("/etc/py")))
    }

    @Test fun `Punkt-Punkt fuehrt nicht aus Kali hinaus`() {
        link(File(kali, "root/raus"), "../../../../..")
        assertEquals(kali, fs.hostOf(k("/root/raus")))
        assertEquals(kali, fs.hostOf(k("/../../..")))
    }

    @Test fun `Verknuepfungsschleife haengt nicht`() {
        link(File(kali, "a"), "/b")
        link(File(kali, "b"), "/a")
        fs.hostOf(k("/a/x"))
    }

    @Test fun `Liste zeigt Ordner zuerst und versteckt Punktdateien`() {
        File(kali, "root/.bashrc").writeText("")
        File(kali, "root/.l2s.notiz0001").writeText("")
        File(kali, "root/Archiv").mkdir()
        assertEquals(listOf("Archiv", "Berichte", "notiz.txt"), fs.list(k("/root"), showHidden = false).map { it.name })
        assertEquals(
            listOf(".bashrc", "Archiv", "Berichte", "notiz.txt").sorted().toSet(),
            fs.list(k("/root"), showHidden = true).map { it.name }.toSet(),
        )
    }

    @Test fun `Verknuepfung auf Ordner gilt als Ordner, kaputte wird erkannt`() {
        link(File(kali, "root/bin"), "/usr/bin")
        link(File(kali, "root/weg"), "/gibtsnicht")
        val entries = fs.list(k("/root"), showHidden = false).associateBy { it.name }
        assertTrue(entries.getValue("bin").isDir)
        assertTrue(entries.getValue("bin").isLink)
        assertTrue(entries.getValue("weg").broken)
    }

    @Test fun `Kopieren von Kali aufs Handy loest Verknuepfungen auf`() {
        link(File(kali, "root/Berichte/py"), "/usr/bin/python3.12")
        link(File(kali, "root/Berichte/binordner"), "/usr/bin")
        File(kali, "root/Berichte/scan.txt").writeText("offen: 22")
        val r = fs.copy(listOf(k("/root/Berichte")), p("/"))
        assertEquals(1, r.done)
        assertEquals(1, r.skipped)
        assertEquals("offen: 22", File(phone, "Berichte/scan.txt").readText())
        assertEquals("#!py", File(phone, "Berichte/py").readText())
        assertFalse(Files.isSymbolicLink(File(phone, "Berichte/py").toPath()))
        assertTrue(File(kali, "root/Berichte/scan.txt").exists())
    }

    @Test fun `Kopieren in Kali behaelt Verknuepfungen`() {
        link(File(kali, "root/py"), "/usr/bin/python3.12")
        fs.copy(listOf(k("/root/py")), k("/root/Berichte"))
        val copy = File(kali, "root/Berichte/py").toPath()
        assertTrue(Files.isSymbolicLink(copy))
        assertEquals("/usr/bin/python3.12", Files.readSymbolicLink(copy).toString())
    }

    @Test fun `gleicher Name bekommt Nummer`() {
        fs.copy(listOf(k("/root/notiz.txt")), k("/root"))
        fs.copy(listOf(k("/root/notiz.txt")), k("/root"))
        assertTrue(File(kali, "root/notiz (2).txt").exists())
        assertTrue(File(kali, "root/notiz (3).txt").exists())
    }

    @Test fun `Verschieben aufs Handy und zurueck`() {
        fs.move(listOf(k("/root/notiz.txt")), p("/"))
        assertFalse(File(kali, "root/notiz.txt").exists())
        assertEquals("hallo", File(phone, "notiz.txt").readText())
        fs.move(listOf(p("/notiz.txt")), k("/root/Berichte"))
        assertEquals("hallo", File(kali, "root/Berichte/notiz.txt").readText())
        assertFalse(File(phone, "notiz.txt").exists())
    }

    @Test(expected = IOException::class)
    fun `Ordner nicht in sich selbst verschieben`() {
        fs.move(listOf(k("/root")), k("/root/Berichte"))
    }

    @Test fun `Loeschen entfernt Verknuepfung, nie das Ziel`() {
        link(File(kali, "root/Berichte/usr"), "/usr")
        File(kali, "root/Berichte/gesperrt").mkdir()
        File(kali, "root/Berichte/gesperrt/x").writeText("x")
        File(kali, "root/Berichte/gesperrt").setWritable(false)
        val r = fs.delete(listOf(k("/root/Berichte")))
        assertEquals(OpResult(1, 0), r)
        assertFalse(File(kali, "root/Berichte").exists())
        assertTrue(File(kali, "usr/bin/python3.12").exists())
    }

    @Test fun `Umbenennen und ungueltige Namen`() {
        val renamed = fs.rename(k("/root/notiz.txt"), "alt.txt")
        assertEquals(k("/root/alt.txt"), renamed)
        assertTrue(File(kali, "root/alt.txt").exists())
        for (bad in listOf("", "..", "a/b")) {
            assertTrue(runCatching { fs.rename(renamed, bad) }.isFailure)
        }
        assertTrue(runCatching { fs.rename(renamed, "Berichte") }.isFailure)
    }

    @Test fun `Text erkennen`() {
        File(kali, "root/bin.dat").writeBytes(byteArrayOf(0x7f, 0x45, 0x00, 0x01))
        File(kali, "root/umlaut.txt").writeText("Größe: äöü")
        assertTrue(fs.looksLikeText(k("/root/notiz.txt")))
        assertTrue(fs.looksLikeText(k("/root/umlaut.txt")))
        assertFalse(fs.looksLikeText(k("/root/bin.dat")))
    }

    @Test fun `Pfade fuer das Terminal`() {
        assertEquals("/root/Berichte", k("/root/Berichte").kaliPath)
        assertEquals("/sdcard", p("/").kaliPath)
        assertEquals("/sdcard/Download", p("/Download").kaliPath)
        assertEquals("'it'\\''s'", FileSystem.shellQuote("it's"))
        assertTrue(k("/root/a").isInside(k("/root")))
        assertFalse(k("/rootx").isInside(k("/root")))
        assertEquals(k("/"), k("/root").parent)
    }
}
