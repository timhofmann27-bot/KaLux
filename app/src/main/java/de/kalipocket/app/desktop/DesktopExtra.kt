package de.kalipocket.app.desktop

import java.io.File

/**
 * Größere grafische Programme aus Kali, die der Desktop auf Wunsch per Klick nachinstalliert.
 * Danach stehen sie im XFCE-Startmenü.
 */
enum class DesktopExtra(
    val label: String,
    val info: String,
    private val program: String,
    val packages: List<String>,
    /** Anpassung an proot nach der Installation. Ohne einfache Anführungszeichen. */
    val fix: String? = null,
) {
    Burp("Burp Suite", "Webseiten auf Lücken testen, etwa 600 MB", "burpsuite", listOf("burpsuite")),
    Wireshark(
        "Wireshark", "Netzwerkverkehr ansehen, etwa 200 MB. Mitschneiden braucht Root, Dateien öffnen geht immer",
        "wireshark", listOf("wireshark"),
    ),
    Code(
        "Code-OSS", "Quelloffene Fassung von VS Code, etwa 400 MB", "code-oss", listOf("code-oss"),
        // Electron startet in proot nur ohne Sandbox und als root nur mit eigenem Datenordner.
        fix = chromiumLauncher("code-oss", "--no-sandbox --user-data-dir=/root/.config/Code-OSS-KaLux"),
    ),
    Chromium(
        "Chromium", "Zweiter Browser, etwa 300 MB", "chromium", listOf("chromium"),
        fix = "mkdir -p /etc/chromium.d && echo \"export CHROMIUM_FLAGS=\\\"\\\$CHROMIUM_FLAGS --no-sandbox\\\"\" > /etc/chromium.d/kalux",
    ),
    Office(
        "LibreOffice", "Texte und Tabellen, etwa 350 MB", "libreoffice",
        listOf("libreoffice-writer", "libreoffice-calc", "libreoffice-gtk3"),
    );

    fun isInstalled(rootfs: File) = TerminalApp.hasProgram(rootfs, program)

    companion object {
        /** Installiert Grundpakete, Programme und Terminal-Programme in einem Rutsch. */
        fun installCommand(
            extras: Collection<DesktopExtra>,
            apps: Collection<TerminalApp> = emptyList(),
            base: List<String> = emptyList(),
        ): String = buildString {
            append(TerminalApp.installCommand(apps, base + extras.flatMap { it.packages }))
            extras.mapNotNull { it.fix }.forEach { append(" && { $it; }") }
        }
    }
}

/** Legt einen eigenen Menüeintrag an, der [program] mit [flags] startet. Er verdeckt den aus dem Paket. */
private fun chromiumLauncher(program: String, flags: String) =
    // Den Namen der Paketdatei nicht raten: Fehlt sie, entstünde sonst ein leerer, kaputter Eintrag.
    "src=\$(grep -l \"^Exec=[^ ]*$program\" /usr/share/applications/*.desktop | head -n 1); " +
        "[ -n \"\$src\" ] && mkdir -p /root/.local/share/applications && " +
        "sed -E \"s|^(Exec=[^ ]*$program)|\\1 $flags|\" \"\$src\" " +
        "> /root/.local/share/applications/\$(basename \"\$src\")"
