package de.kalipocket.app.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class TasksTest {
    private fun p(pid: Int, ppid: Int, name: String, desktop: Boolean = false, state: Char = 'S') =
        KaliProcess(pid, ppid, name, name, state, 1024, isDesktopRoot = desktop)

    // Tab 1: proot 100 > bash 101 > nmap 102. Tab 2: proot 200 > bash 201 (Prompt).
    // Desktop: proot 300 > bash 301 > Xvnc 302, firefox 303.
    // Hintergrund: Daemon 400 (Eltern weg) > Kind 401.
    private val processes = listOf(
        p(100, 50, "proot"), p(101, 100, "bash"), p(102, 101, "nmap"),
        p(200, 50, "proot"), p(201, 200, "bash"),
        p(300, 50, "proot", desktop = true), p(301, 300, "bash", desktop = true),
        p(302, 301, "Xvnc", desktop = true), p(303, 301, "firefox-esr"),
        p(400, 1, "python3"), p(401, 400, "sleep"),
    )
    private val overview = TaskOverview(processes, mapOf(100 to 1, 200 to 2))

    @Test fun `Prozesse gehören zu Tab, Desktop oder Hintergrund`() {
        assertEquals(Owner.Tab(1), overview.owners[102])
        assertEquals(Owner.Tab(2), overview.owners[201])
        assertEquals(Owner.Desktop, overview.owners[303])
        assertEquals(Owner.Background, overview.owners[401])
    }

    @Test fun `Tab zeigt laufendes Programm, am Prompt nichts`() {
        assertEquals("nmap", overview.activityOf(1)?.name)
        assertNull(overview.activityOf(2))
    }

    @Test fun `Desktop-Programme ohne Server und Hilfsprozesse`() {
        assertEquals(listOf("firefox-esr"), overview.desktopPrograms.map { it.name })
    }

    @Test fun `Hintergrund nur oberste Prozesse, Baum mit Kindern zuerst`() {
        assertEquals(listOf(400), overview.background.map { it.pid })
        assertEquals(listOf(401, 400), overview.tree(400))
        assertEquals(listOf(102, 101, 100), overview.tree(100))
    }

    @Test fun `Kreis in den Eltern hängt nicht`() {
        val loop = TaskOverview(listOf(p(1, 2, "a"), p(2, 1, "b")), emptyMap())
        assertEquals(Owner.Background, loop.owners[1])
    }

    @Test fun `Namen aus dem Aufruf`() {
        assertEquals("proot", ProcessTable.describe(listOf("/data/app/x/lib/arm64/libproot.so", "-r", "/kali"), "x").first)
        assertEquals("bash" to "bash", ProcessTable.describe(listOf("-bash"), "bash"))
        assertEquals("nmap" to "nmap -sV 10.0.0.1", ProcessTable.describe(listOf("/usr/bin/nmap", "-sV", "10.0.0.1"), "nmap"))
        assertEquals("kworker" to "kworker", ProcessTable.describe(emptyList(), "kworker"))
    }

    @Test fun `liest proc mit eigener Benutzer-ID`() {
        val proc = Files.createTempDirectory("proc").toFile()
        fun fake(pid: Int, ppid: Int, uid: Int, cmd: String, state: String = "S (sleeping)") {
            File(proc, "$pid").mkdirs()
            File(proc, "$pid/status").writeText(
                "Name:\tx\nState:\t$state\nPPid:\t$ppid\nUid:\t$uid\t$uid\t$uid\t$uid\nVmRSS:\t   2048 kB\n",
            )
            File(proc, "$pid/cmdline").writeText(cmd.replace(' ', '\u0000') + "\u0000")
        }
        fake(10, 1, 10234, "app") // App selbst
        fake(11, 1, 10234, "/x/libproot.so -r /kali /bin/bash -lc /tmp/.kalipocket-desktop.sock")
        fake(12, 11, 10234, "/usr/bin/nmap -sV host")
        fake(13, 1, 1000, "system")
        fake(14, 11, 10234, "zombie", state = "Z (zombie)")
        val list = ProcessTable.read(proc, uid = 10234, ownPid = 10)
        assertEquals(listOf(11, 12), list.map { it.pid })
        assertTrue(list[0].isProot && list[0].isDesktopRoot)
        assertEquals(11, list[1].ppid)
        assertEquals(2048L, list[1].memoryKb)
        assertEquals("nmap -sV host", list[1].command)
    }
}
