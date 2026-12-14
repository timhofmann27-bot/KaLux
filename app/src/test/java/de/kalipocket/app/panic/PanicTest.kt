package de.kalipocket.app.panic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PanicTest {
    private fun tempDir(): File = Files.createTempDirectory("panic").toFile()

    private fun fakeProcess(proc: File, pid: Int, uid: Int, state: String = "S (sleeping)") {
        File(proc, "$pid").mkdirs()
        File(proc, "$pid/status").writeText("Name:\tbash\nState:\t$state\nUid:\t$uid\t$uid\t$uid\t$uid\n")
    }

    @Test fun `nur Prozesse der App ohne die App selbst`() {
        val proc = tempDir()
        fakeProcess(proc, 100, 10234) // App selbst
        fakeProcess(proc, 200, 10234) // proot
        fakeProcess(proc, 201, 10234) // Dienst in Kali
        fakeProcess(proc, 300, 1000) // System
        fakeProcess(proc, 202, 10234, state = "Z (zombie)")
        File(proc, "self").mkdirs()
        File(proc, "meminfo").writeText("x")
        assertEquals(listOf(200, 201), ProcessScanner.kaliPids(proc, uid = 10234, ownPid = 100))
    }

    @Test fun `Verlauf wird gelöscht, Links nur als Link`() {
        val rootfs = tempDir()
        val outside = File(tempDir(), "wichtig.txt").apply { writeText("bleibt") }
        File(rootfs, "root").mkdirs()
        File(rootfs, "root/.bash_history").writeText("nmap 10.0.0.1")
        File(rootfs, "root/.msf4").mkdirs()
        File(rootfs, "root/.msf4/history").writeText("use exploit")
        File(rootfs, "home/kali").mkdirs()
        Files.createSymbolicLink(File(rootfs, "home/kali/.zsh_history").toPath(), outside.toPath())
        File(rootfs, "root/notizen.txt").writeText("bleibt")

        val deleted = HistoryWiper.wipe(rootfs)

        assertEquals(setOf("/root/.bash_history", "/root/.msf4/history", "/home/kali/.zsh_history"), deleted.toSet())
        assertFalse(File(rootfs, "root/.bash_history").exists())
        assertTrue(outside.exists())
        assertTrue(File(rootfs, "root/notizen.txt").exists())
        assertEquals(emptyList<String>(), HistoryWiper.wipe(rootfs))
    }

    @Test fun `Zusammenfassung ist lesbar`() {
        val report = PanicReport(3, 0, vaultClosed = true, vaultError = null, deletedHistory = listOf("/root/.bash_history"))
        assertEquals(
            "3 Prozesse in Kali beendet. Tresor ist verschlossen. 1 Verlaufsdatei gelöscht.",
            report.summary(),
        )
    }
}
