package de.kalipocket.app.tasks

import android.os.Process
import android.system.Os
import android.system.OsConstants
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.kalipocket.app.desktop.DesktopManager
import de.kalipocket.app.terminal.TerminalManager
import de.kalipocket.app.terminal.TerminalTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Der Task-Manager: zeigt, was in Kali offen ist und läuft, und beendet es.
 * Beenden heißt immer erst freundlich (SIGTERM), nach [GRACE_MS] dann hart.
 * Öffentliche Methoden im Haupt-Thread aufrufen.
 */
class TaskManager(
    private val terminals: TerminalManager,
    private val desktop: DesktopManager,
) {
    var overview by mutableStateOf(TaskOverview(emptyList(), emptyMap()))
        private set

    /** PIDs, die gerade beendet werden. Die Oberfläche zeigt dafür „wird beendet“. */
    var stopping by mutableStateOf(emptySet<Int>())
        private set

    /** Tabs, die gerade geschlossen werden. */
    var closingTabs by mutableStateOf(emptySet<Int>())
        private set

    /** Was der Knopf in der Seitenleiste zählt: offene Tabs, Desktop, Hintergrund-Gruppen. */
    val count: Int
        get() = terminals.tabs.size + (if (desktop.isActive) 1 else 0) + overview.background.size

    /** Liest /proc neu ein. */
    suspend fun refresh() {
        val roots = tabRoots()
        val processes = withContext(Dispatchers.IO) { scan() }
        overview = TaskOverview(processes, roots)
    }

    /** Hält die Übersicht aktuell, solange der Aufrufer lebt. */
    suspend fun watch(intervalMs: Long = 2_000) {
        while (currentCoroutineContext().isActive) {
            refresh()
            delay(intervalMs)
        }
    }

    /** Schließt einen Terminal-Tab: erst die Programme darin freundlich, dann die Shell. */
    suspend fun closeTab(tab: TerminalTab) {
        closingTabs = closingTabs + tab.number
        try {
            refresh()
            val programs = programsOf(Owner.Tab(tab.number))
            terminate(programs)
            terminals.close(tab)
            // proot nimmt mit --kill-on-exit alles mit. Falls nicht: hart nachräumen.
            delay(200)
            refresh()
            kill(overview.of(Owner.Tab(tab.number)).map { it.pid })
        } finally {
            closingTabs = closingTabs - tab.number
            refresh()
        }
    }

    /** Beendet den Desktop mit allen Programmen darauf. */
    suspend fun stopDesktop() {
        terminate(programsOf(Owner.Desktop))
        desktop.stop()
        refresh()
    }

    /** Beendet einen Prozess mit allem, was er gestartet hat. */
    suspend fun stopProcess(pid: Int) {
        terminate(overview.tree(pid))
        refresh()
    }

    /** Beendet alle Hintergrund-Prozesse. */
    suspend fun stopBackground() {
        terminate(overview.of(Owner.Background).map { it.pid })
        refresh()
    }

    /** Alles in Kali beenden: Programme, Terminals, Desktop, Hintergrund. Ohne Tresor und Verlauf. */
    suspend fun stopAll() {
        refresh()
        terminate(overview.processes.filter { !it.isProot && it.name !in TaskOverview.SHELLS }.map { it.pid })
        desktop.stop()
        terminals.closeAll()
        delay(300)
        refresh()
        terminate(overview.processes.map { it.pid })
        refresh()
    }

    /** Für „Erweitert“: ein einzelnes Signal an einen Prozess. */
    fun signal(pid: Int, signal: Signal) {
        runCatching { Os.kill(pid, signal.number) }
    }

    enum class Signal(val label: String, val number: Int) {
        Term("Beenden (SIGTERM)", OsConstants.SIGTERM),
        Kill("Sofort beenden (SIGKILL)", OsConstants.SIGKILL),
        Stop("Anhalten (SIGSTOP)", OsConstants.SIGSTOP),
        Cont("Fortsetzen (SIGCONT)", OsConstants.SIGCONT),
        Interrupt("Unterbrechen (SIGINT)", OsConstants.SIGINT),
        Hup("Neu laden (SIGHUP)", OsConstants.SIGHUP),
    }

    // --- intern ---

    private fun tabRoots(): Map<Int, Int> =
        terminals.tabs.mapNotNull { tab -> tab.session.pid.takeIf { it > 0 }?.let { it to tab.number } }.toMap()

    private fun programsOf(owner: Owner): List<Int> =
        overview.of(owner).filter { !it.isProot && it.name !in TaskOverview.SHELLS }.map { it.pid }

    /** SIGTERM an alle, bis zu [GRACE_MS] warten, dann SIGKILL an die übrigen. */
    private suspend fun terminate(pids: List<Int>) {
        if (pids.isEmpty()) return
        stopping = stopping + pids
        try {
            // Angehaltene Prozesse reagieren erst nach SIGCONT auf SIGTERM.
            pids.forEach { signal(it, Signal.Term); signal(it, Signal.Cont) }
            val deadline = System.currentTimeMillis() + GRACE_MS
            var remaining = pids
            while (System.currentTimeMillis() < deadline) {
                remaining = withContext(Dispatchers.IO) { remaining.filter(::alive) }
                if (remaining.isEmpty()) return
                delay(100)
            }
            kill(remaining)
        } finally {
            stopping = stopping - pids.toSet()
        }
    }

    private suspend fun kill(pids: List<Int>) {
        pids.forEach { signal(it, Signal.Kill) }
        withContext(Dispatchers.IO) { Thread.sleep(50) }
    }

    private fun scan() = ProcessTable.read(File("/proc"), Process.myUid(), Process.myPid())

    private fun alive(pid: Int): Boolean = runCatching {
        File("/proc/$pid/status").useLines { lines ->
            lines.firstOrNull { it.startsWith("State:") }?.let { !it.contains('Z') } ?: false
        }
    }.getOrDefault(false)

    companion object {
        const val GRACE_MS = 3_000L
    }
}
