package de.kalipocket.app.tasks

import java.io.File

/** Ein Prozess, den Kali gestartet hat, so wie ihn /proc zeigt. */
data class KaliProcess(
    val pid: Int,
    val ppid: Int,
    /** Aufruf mit Argumenten, z. B. „nmap -sV 10.0.0.1“. */
    val command: String,
    /** Kurzer Name ohne Pfad, z. B. „nmap“. */
    val name: String,
    /** R läuft, S schläft, T angehalten. */
    val state: Char,
    /** Belegter Arbeitsspeicher in KiB. */
    val memoryKb: Long,
    /** Startet den Desktop der App (Xvnc, Openbox und alles darin). */
    val isDesktopRoot: Boolean = false,
) {
    /** proot selbst: die Hülle, in der Kali läuft, kein Programm aus Kali. */
    val isProot: Boolean get() = name == "proot"
    val isStopped: Boolean get() = state == 'T' || state == 't'
}

/**
 * Liest alle Prozesse mit der Benutzer-ID der App aus /proc, außer der App
 * selbst und Zombies. Android lässt Apps nur ihre eigenen Prozesse sehen,
 * genau das sind proot, die Shells und alles, was darin läuft.
 */
object ProcessTable {
    fun read(proc: File, uid: Int, ownPid: Int): List<KaliProcess> =
        proc.listFiles().orEmpty()
            .mapNotNull { dir -> dir.name.toIntOrNull()?.takeIf { it != ownPid }?.let { parse(dir, it, uid) } }
            .sortedBy { it.pid }

    private fun parse(dir: File, pid: Int, uid: Int): KaliProcess? = runCatching {
        val status = File(dir, "status").readLines().associate { line ->
            line.substringBefore(':') to line.substringAfter(':').trim()
        }
        if (status["Uid"]?.split(Regex("\\s+"))?.firstOrNull()?.toIntOrNull() != uid) return null
        val state = status["State"]?.firstOrNull() ?: '?'
        if (state == 'Z' || state == 'X') return null
        val ppid = status["PPid"]?.toIntOrNull() ?: 0
        val memory = status["VmRSS"]?.substringBefore(' ')?.toLongOrNull() ?: 0L
        val argv = runCatching { File(dir, "cmdline").readText() }.getOrDefault("")
            .split('\u0000').filter { it.isNotEmpty() }
        val (name, command) = describe(argv, status["Name"].orEmpty())
        KaliProcess(pid, ppid, command, name, state, memory, isDesktopRoot = argv.any { DESKTOP_MARKER in it })
    }.getOrNull()

    /**
     * Macht aus dem Aufruf einen lesbaren Namen. proot taucht als libproot.so
     * aus dem App-Ordner auf; Programme in Kali haben ihren normalen Aufruf.
     */
    internal fun describe(argv: List<String>, fallback: String): Pair<String, String> {
        if (argv.isEmpty()) return fallback to fallback
        val first = argv.first().substringAfterLast('/')
        if (first.startsWith("libproot")) return "proot" to "proot (Hülle für Kali)"
        // Login-Shell und „bash -lc befehl“: der Befehl ist das Interessante.
        val name = first.removePrefix("-")
        val command = (listOf(name) + argv.drop(1)).joinToString(" ")
        return name to command.take(MAX_COMMAND)
    }

    private const val MAX_COMMAND = 300

    /** Steht im Startskript des Desktops (Name seines Sockets), siehe DesktopManager. */
    const val DESKTOP_MARKER = ".kalipocket-desktop.sock"
}
