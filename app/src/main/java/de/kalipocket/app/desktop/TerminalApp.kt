package de.kalipocket.app.desktop

import java.io.File

/**
 * Terminal-Programme, die der Desktop auf Wunsch installiert und danach im Menü zeigt.
 * Sie kommen über npm, weil Kali dafür keine Pakete hat.
 */
enum class TerminalApp(
    val label: String,
    val program: String,
    private val npmPackage: String,
    val info: String,
    /** Mitinstallierte Pakete, deren Installationsskripte npm sonst bei jedem Mal als blockiert meldet. */
    private val npmScripts: List<String> = emptyList(),
) {
    OpenCode("OpenCode", "opencode", "@opencode/cli", "KI-Assistent zum Programmieren, etwa 500 MB"),
    OpenClaw(
        "OpenClaw", "openclaw", "openclaw", "KI-Agent mit vollem Zugriff auf dieses Kali, etwa 750 MB",
        listOf("esbuild", "protobufjs", "@google/genai"),
    );

    fun isInstalled(rootfs: File) = hasProgram(rootfs, program)

    /** Danach bleibt eine Shell offen, sonst verschwänden Fehlermeldungen mit dem Fenster. */
    fun desktopApp(rootfs: File): DesktopApp {
        val terminal = if (hasProgram(rootfs, "alacritty")) "alacritty" else "xterm"
        return DesktopApp(label, "$terminal -e bash -lc '$program; exec bash -l'", terminal = true)
    }

    companion object {
        private val BIN_DIRS = listOf("usr/local/bin", "usr/bin")

        private fun hasProgram(rootfs: File, name: String) = BIN_DIRS.any { File(rootfs, "$it/$name").exists() }

        /** Installiert [apps] und vorher [packages] aus Kali. */
        fun installCommand(apps: Collection<TerminalApp>, packages: List<String> = emptyList()): String {
            val apt = packages + if (apps.isEmpty()) emptyList() else listOf("nodejs", "npm")
            return buildString {
                append("apt update && DEBIAN_FRONTEND=noninteractive apt install -y --no-install-recommends ")
                append(apt.joinToString(" "))
                // npm führt Installationsskripte nur nach Freigabe aus, OpenCode startet ohne sie nicht.
                if (apps.isNotEmpty()) {
                    val names = apps.map { it.npmPackage }
                    val scripts = names + apps.flatMap { it.npmScripts }
                    append(" && npm install -g --allow-scripts=${scripts.joinToString(",")} ${names.joinToString(" ")}")
                }
            }
        }
    }
}
