package de.kalipocket.app.panic

import java.io.File

/**
 * Findet die Prozesse, die Kali gestartet hat: alle Prozesse mit der
 * Benutzer-ID der App außer der App selbst. Das sind proot, die Shells und alle
 * Dienste darin, auch wenn sie sich vom Terminal gelöst haben (nohup, Daemons).
 */
object ProcessScanner {
    fun kaliPids(proc: File, uid: Int, ownPid: Int): List<Int> =
        proc.listFiles().orEmpty()
            .mapNotNull { it.name.toIntOrNull()?.let { pid -> pid to it } }
            .filter { (pid, dir) -> pid != ownPid && uidOf(dir) == uid && !isZombie(dir) }
            .map { it.first }
            .sorted()

    /** Echte Benutzer-ID aus /proc/<pid>/status, Zeile „Uid:  real  effektiv ...“. */
    private fun uidOf(dir: File): Int? = runCatching {
        File(dir, "status").useLines { lines ->
            lines.firstOrNull { it.startsWith("Uid:") }?.substringAfter(':')?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.toIntOrNull()
        }
    }.getOrNull()

    private fun isZombie(dir: File): Boolean = runCatching {
        File(dir, "status").useLines { lines -> lines.firstOrNull { it.startsWith("State:") }?.contains("Z") == true }
    }.getOrDefault(false)
}
