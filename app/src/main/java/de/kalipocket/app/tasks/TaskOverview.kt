package de.kalipocket.app.tasks

/** Wem ein Prozess gehört: einem Terminal-Tab, dem Desktop oder niemandem mehr. */
sealed interface Owner {
    data class Tab(val number: Int) : Owner
    data object Desktop : Owner
    data object Background : Owner
}

/**
 * Ordnet die Prozesse aus /proc den offenen Terminals und dem Desktop zu.
 * Was übrig bleibt, läuft im Hintergrund weiter, obwohl kein Fenster mehr
 * dazu offen ist: z. B. Dienste, die sich mit nohup oder als Daemon gelöst haben.
 */
class TaskOverview(
    val processes: List<KaliProcess>,
    /** PID der proot-Hülle jedes offenen Tabs → Tab-Nummer. */
    tabRoots: Map<Int, Int>,
) {
    private val byPid = processes.associateBy { it.pid }
    val owners: Map<Int, Owner> = processes.associate { it.pid to ownerOf(it, tabRoots) }

    fun of(owner: Owner): List<KaliProcess> = processes.filter { owners[it.pid] == owner }

    /** Was im Tab gerade läuft, oder null, wenn die Shell am Prompt wartet. */
    fun activityOf(tab: Int): KaliProcess? =
        of(Owner.Tab(tab)).filter { !it.isProot && it.name !in SHELLS }.maxByOrNull { it.pid }

    /** Programme auf dem Desktop, ohne Server, Fensterverwaltung und Hilfsprozesse. */
    val desktopPrograms: List<KaliProcess>
        get() = of(Owner.Desktop).filter { !it.isProot && it.name !in SHELLS && it.name !in DESKTOP_PARTS }

    /**
     * Hintergrund-Prozesse, nur die obersten: Hängt ein Prozess an einem anderen
     * Hintergrund-Prozess, zählt er zu dessen Gruppe und wird mit ihm beendet.
     */
    val background: List<KaliProcess>
        get() = of(Owner.Background).filter { owners[it.ppid] != Owner.Background }

    /** Prozess [pid] mit allen Nachkommen, Kinder zuerst. */
    fun tree(pid: Int): List<Int> {
        val children = processes.groupBy({ it.ppid }, { it.pid })
        val result = mutableListOf<Int>()
        fun visit(p: Int, depth: Int) {
            if (depth > MAX_DEPTH) return
            children[p].orEmpty().forEach { visit(it, depth + 1) }
            result += p
        }
        visit(pid, 0)
        return result.filter { it in byPid }
    }

    private fun ownerOf(start: KaliProcess, tabRoots: Map<Int, Int>): Owner {
        var current: KaliProcess? = start
        var steps = 0
        while (current != null && steps++ < MAX_DEPTH) {
            tabRoots[current.pid]?.let { return Owner.Tab(it) }
            if (current.isDesktopRoot) return Owner.Desktop
            current = byPid[current.ppid]
        }
        return Owner.Background
    }

    companion object {
        private const val MAX_DEPTH = 64
        val SHELLS = setOf("bash", "sh", "dash", "zsh", "login", "env", "script", "setsid", "su", "sudo")
        private val DESKTOP_PARTS = setOf("Xvnc", "Xtigervnc", "openbox", "dbus-launch", "dbus-daemon", "sleep", "seq")
    }
}
