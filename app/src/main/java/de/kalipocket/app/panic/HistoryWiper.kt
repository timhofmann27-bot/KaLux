package de.kalipocket.app.panic

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/** Löscht in Kali den Verlauf von Shells und gängigen Werkzeugen. */
object HistoryWiper {
    /** Pfade relativ zum Home-Ordner. */
    val FILES = listOf(
        ".bash_history",
        ".zsh_history",
        ".zhistory",
        ".histfile",
        ".local/share/fish/fish_history",
        ".python_history",
        ".node_repl_history",
        ".irb_history",
        ".lesshst",
        ".viminfo",
        ".local/state/nvim/shada/main.shada",
        ".local/share/nano/search_history",
        ".mysql_history",
        ".psql_history",
        ".sqlite_history",
        ".rediscli_history",
        ".wget-hsts",
        ".msf4/history",
        ".msf4/meterpreter_history",
        ".sqlmap/history",
    )

    /** Logdateien der App selbst, relativ zum Kali-Wurzelverzeichnis. */
    val ROOT_FILES = listOf("tmp/kalipocket-desktop.log")

    /** Gibt die gelöschten Dateien zurück (Pfade in Kali). */
    fun wipe(rootfs: File): List<String> {
        val homes = listOf(File(rootfs, "root")) +
            File(rootfs, "home").listFiles().orEmpty().filter { Files.isDirectory(it.toPath(), LinkOption.NOFOLLOW_LINKS) }
        val targets = homes.flatMap { home -> FILES.map { File(home, it) } } + ROOT_FILES.map { File(rootfs, it) }
        return targets.filter { deleteNoFollow(it) }.map { "/" + it.relativeTo(rootfs).path }
    }

    /** Löscht die Datei selbst. Ist sie ein Symlink, nur den Link, nie das Ziel. */
    private fun deleteNoFollow(file: File): Boolean {
        val path = file.toPath()
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return false
        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) return false
        return runCatching { Files.delete(path) }.isSuccess
    }
}
