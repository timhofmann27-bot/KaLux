package de.kalipocket.app.desktop

import java.io.File

/** Ein Programm für den Desktop. [terminal] heißt: Es läuft in einem Terminalfenster. */
data class DesktopApp(val name: String, val command: String, val terminal: Boolean = false)

/** Alle installierten grafischen Programme und die [TerminalApp]s, alphabetisch. */
fun installedDesktopApps(rootfs: File): List<DesktopApp> =
    File(rootfs, "usr/share/applications").listFiles { f -> f.name.endsWith(".desktop") }.orEmpty()
        .mapNotNull { file -> runCatching { file.useLines(block = ::parseDesktopEntry) }.getOrNull() }
        .plus(TerminalApp.entries.filter { it.isInstalled(rootfs) }.map { it.desktopApp(rootfs) })
        .distinctBy { it.name }
        .sortedBy { it.name.lowercase() }

/** Liest eine .desktop-Datei. null, wenn der Eintrag nicht ins Menü gehört. */
fun parseDesktopEntry(lines: Sequence<String>): DesktopApp? {
    val values = lines.map { it.trim() }
        .dropWhile { it != "[Desktop Entry]" }.drop(1)
        .takeWhile { !it.startsWith("[") }
        .filter { '=' in it && !it.startsWith("#") }
        .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }

    fun isTrue(key: String) = values[key].equals("true", ignoreCase = true)
    if (values["Type"] != "Application" || isTrue("NoDisplay") || isTrue("Hidden") || isTrue("Terminal")) return null
    if ("OnlyShowIn" in values) return null // gehört zu einer anderen Oberfläche

    val name = values["Name[de]"] ?: values["Name"] ?: return null
    // Platzhalter wie %U stehen für Dateien, die hier niemand übergibt.
    val command = values["Exec"]?.replace(Regex("%(.)")) { if (it.groupValues[1] == "%") "%" else "" }?.trim()
    return if (command.isNullOrEmpty()) null else DesktopApp(name, command)
}
