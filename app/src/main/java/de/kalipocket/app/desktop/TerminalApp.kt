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
    /** Anpassung an Android, läuft nach der Installation und vor jedem Start. Ohne einfache Anführungszeichen. */
    private val fix: String? = null,
    /** Läuft nur vor dem Start vom Desktop. Ohne einfache Anführungszeichen. */
    private val beforeStart: String? = null,
) {
    OpenCode("OpenCode", "opencode", "@opencode/cli", "KI-Assistent zum Programmieren, etwa 500 MB"),
    OpenClaw(
        "OpenClaw", "openclaw", "openclaw", "KI-Agent mit vollem Zugriff auf dieses Kali, etwa 750 MB",
        listOf("esbuild", "protobufjs", "@google/genai"),
        OPENCLAW_FIX,
        OPENCLAW_GATEWAY,
    );

    fun isInstalled(rootfs: File) = hasProgram(rootfs, program)

    /** Danach bleibt eine Shell offen, sonst verschwänden Fehlermeldungen mit dem Fenster. */
    fun desktopApp(rootfs: File): DesktopApp {
        val terminal = when {
            hasProgram(rootfs, "alacritty") -> "alacritty -e"
            hasProgram(rootfs, "xfce4-terminal") -> "xfce4-terminal -x"
            else -> "xterm -e"
        }
        val steps = listOfNotNull(fix, beforeStart, program, "exec bash -l").joinToString("; ")
        return DesktopApp(label, "$terminal bash -lc '$steps'", terminal = true)
    }

    companion object {
        private val BIN_DIRS = listOf("usr/local/bin", "usr/bin")

        fun hasProgram(rootfs: File, name: String) = BIN_DIRS.any { File(rootfs, "$it/$name").exists() }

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
                    apps.mapNotNull { it.fix }.forEach { append(" && { $it; }") }
                }
            }
        }
    }
}

/**
 * Vielen Android-Kerneln fehlt /proc/self/ns/pid. OpenClaw erkennt damit seine eigenen
 * Sperren und bricht ohne die Datei mit "schema lock held ... at unknown host" ab.
 * Deshalb liest es die Kennung hier aus einem Link mit festem Wert.
 * Ein Update ersetzt den Programmordner samt Merker, dann läuft die Anpassung erneut.
 * PROOT_PIDNS_FALLBACK kennzeichnet eine schon von Hand reparierte Installation.
 */
private const val OPENCLAW_FIX =
    "d=/usr/local/lib/node_modules/openclaw; l=/usr/local/share/kalipocket-pidns; " +
        "[ -e \$d/.kalipocket ] || [ -e /proc/self/ns/pid ] || { " +
        "echo \"OpenClaw wird an Android angepasst ...\"; " +
        "ln -sfn \"pid:[4026531836]\" \$l; " +
        "grep -rqs PROOT_PIDNS_FALLBACK \$d/dist/infra || " +
        "grep -rl /proc/self/ns/pid \$d/dist | xargs -r sed -i s,/proc/self/ns/pid,\$l,g; " +
        "touch \$d/.kalipocket; }"

/**
 * OpenClaw spricht nach der Einrichtung mit seinem Hintergrunddienst (Gateway). Den startet sonst
 * systemd, das es unter proot nicht gibt. Darum startet ihn hier das Desktop-Symbol, falls auf dem
 * Standardport niemand antwortet, und wartet, bis er bereit ist oder sich beendet hat.
 * Der Dienst läuft weiter, wenn das Fenster zugeht, und endet mit dem Desktop.
 */
private const val OPENCLAW_GATEWAY =
    "up() { (exec 3<>/dev/tcp/127.0.0.1/18789) 2>/dev/null; }; " +
        "if grep -qs \"\\\"mode\\\": *\\\"local\\\"\" ~/.openclaw/openclaw.json && ! up; then " +
        "echo \"OpenClaw-Dienst startet, das dauert bis zu zwei Minuten ...\"; " +
        "mkdir -p ~/.openclaw/logs; " +
        "setsid nohup openclaw gateway run >>~/.openclaw/logs/gateway.out.log 2>&1 </dev/null & " +
        "for i in {1..240}; do up && break; kill -0 $! 2>/dev/null || break; sleep 1; done; fi"
