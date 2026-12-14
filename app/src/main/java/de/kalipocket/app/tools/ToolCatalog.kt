package de.kalipocket.app.tools

import java.io.File

enum class ToolCategory(val label: String) {
    Network("Netzwerk"),
    Web("Web"),
    Passwords("Passwörter"),
    Exploits("Exploits"),
    Packages("Pakete"),
}

/** Ein Beispielbefehl. [TARGET] im Befehl wird durch das eingegebene Ziel ersetzt. */
data class ToolExample(val title: String, val command: String) {
    fun commandFor(target: String): String =
        command.replace(TARGET, target.filterNot { it.isISOControl() }.trim().ifEmpty { TARGET })

    companion object {
        const val TARGET = "ZIEL"
    }
}

/** [packages] sind die Kali-Pakete, die installiert sein müssen. Leer = immer vorhanden. */
data class Tool(
    val name: String,
    val category: ToolCategory,
    val summary: String,
    val packages: List<String>,
    val examples: List<ToolExample>,
    val note: String? = null,
) {
    val installCommand: String get() = aptInstall(packages)
}

/** Fertige Kali-Sammlungen. Größen für arm64, Stand Dezember 2026, auf einem leeren Kali. */
enum class ToolBundle(
    val label: String,
    val summary: String,
    val metaPackage: String,
    val downloadGb: String,
    val diskGb: Int,
) {
    Top(
        "Gängigste Tools", "Die bekanntesten Werkzeuge, z. B. nmap, Metasploit, sqlmap, Hydra, John und Wireshark.",
        "kali-tools-top10", "1", 4,
    ),
    Standard(
        "Standardpaket", "Was ein normales Kali von Haus aus mitbringt.",
        "kali-linux-default", "2,5", 10,
    ),
    Everything(
        "Alles", "Sämtliche Werkzeuge von Kali. Dauert auf dem Handy mehrere Stunden.",
        "kali-linux-everything", "13", 38,
    );

    val installCommand: String get() = aptInstall(listOf(metaPackage))
}

private fun aptInstall(packages: List<String>) =
    "apt update && DEBIAN_FRONTEND=noninteractive apt install -y ${packages.joinToString(" ")}"

object ToolCatalog {
    val tools = listOf(
        Tool(
            "nmap", ToolCategory.Network,
            "Findet Geräte, offene Ports und laufende Dienste in einem Netzwerk.",
            listOf("nmap"),
            listOf(
                ToolExample("Häufigste Ports prüfen", "nmap --unprivileged -sT ZIEL"),
                ToolExample("Dienste und Versionen erkennen", "nmap --unprivileged -sT -sV ZIEL"),
                ToolExample("Alle Ports prüfen (dauert)", "nmap --unprivileged -sT -p- ZIEL"),
                ToolExample("Geräte im Heimnetz finden", "nmap --unprivileged -sn 192.168.1.0/24"),
            ),
            "Ohne Root geht nur der TCP-Scan (-sT), kein SYN-Scan und keine Betriebssystem-Erkennung.",
        ),
        Tool(
            "netcat", ToolCategory.Network,
            "Baut einfache TCP- und UDP-Verbindungen auf, zum Testen von Ports und Diensten.",
            listOf("netcat-openbsd"),
            listOf(
                ToolExample("Einen Port testen", "nc -vz ZIEL 80"),
                ToolExample("Auf Port 4444 lauschen", "nc -lvnp 4444"),
            ),
            "Ports unter 1024 kann die App ohne Root nicht öffnen.",
        ),
        Tool(
            "dig", ToolCategory.Network,
            "Fragt DNS-Einträge einer Domain ab.",
            listOf("bind9-dnsutils"),
            listOf(
                ToolExample("IP-Adresse abfragen", "dig +short ZIEL"),
                ToolExample("Mailserver abfragen", "dig +short MX ZIEL"),
            ),
        ),
        Tool(
            "whois", ToolCategory.Network,
            "Zeigt, auf wen eine Domain oder IP-Adresse registriert ist.",
            listOf("whois"),
            listOf(ToolExample("Registrierung abfragen", "whois ZIEL")),
        ),
        Tool(
            "smbclient", ToolCategory.Network,
            "Greift auf Windows- und Samba-Freigaben zu.",
            listOf("smbclient"),
            listOf(ToolExample("Freigaben ohne Anmeldung auflisten", "smbclient -N -L //ZIEL")),
        ),
        Tool(
            "whatweb", ToolCategory.Web,
            "Erkennt, mit welcher Technik eine Webseite läuft, z. B. Server, CMS und Version.",
            listOf("whatweb"),
            listOf(ToolExample("Webseite untersuchen", "whatweb http://ZIEL")),
        ),
        Tool(
            "sqlmap", ToolCategory.Web,
            "Findet SQL-Injection-Lücken in Webanwendungen und weist sie nach.",
            listOf("sqlmap"),
            listOf(
                ToolExample("Einen Parameter prüfen", "sqlmap -u 'http://ZIEL/seite.php?id=1' --batch"),
                ToolExample("Datenbanken auflisten", "sqlmap -u 'http://ZIEL/seite.php?id=1' --batch --dbs"),
            ),
        ),
        Tool(
            "nikto", ToolCategory.Web,
            "Prüft Webserver auf bekannte Schwachstellen und Fehlkonfigurationen.",
            listOf("nikto"),
            listOf(ToolExample("Webserver prüfen", "nikto -h http://ZIEL")),
            "Sehr auffällig: Nikto schickt tausende Anfragen.",
        ),
        Tool(
            "gobuster", ToolCategory.Web,
            "Sucht versteckte Ordner und Dateien auf einem Webserver anhand einer Wortliste.",
            listOf("gobuster", "dirb"),
            listOf(
                ToolExample("Ordner suchen", "gobuster dir -u http://ZIEL -w /usr/share/dirb/wordlists/common.txt"),
            ),
        ),
        Tool(
            "sslscan", ToolCategory.Web,
            "Zeigt, welche TLS-Versionen und Verschlüsselungen ein Server anbietet.",
            listOf("sslscan"),
            listOf(ToolExample("HTTPS-Server prüfen", "sslscan ZIEL")),
        ),
        Tool(
            "hydra", ToolCategory.Passwords,
            "Testet Anmeldungen an Netzwerkdiensten mit einer Passwortliste.",
            listOf("hydra"),
            listOf(
                ToolExample("SSH-Anmeldung testen", "hydra -l admin -P passwoerter.txt -t 4 ssh://ZIEL"),
                ToolExample("FTP-Anmeldung testen", "hydra -l admin -P passwoerter.txt ftp://ZIEL"),
            ),
            "Kann Konten sperren. Nur gegen eigene Dienste einsetzen.",
        ),
        Tool(
            "john", ToolCategory.Passwords,
            "John the Ripper prüft, wie leicht sich Passwort-Hashes knacken lassen.",
            listOf("john"),
            listOf(
                ToolExample("Hashes mit Wortliste testen", "john --wordlist=/usr/share/john/password.lst hashes.txt"),
                ToolExample("Gefundene Passwörter zeigen", "john --show hashes.txt"),
            ),
            "Rechnet auf dem Handy-Prozessor, das kostet Akku.",
        ),
        Tool(
            "Wortlisten", ToolCategory.Passwords,
            "Sammlung bekannter Passwörter, darunter rockyou.",
            listOf("wordlists"),
            listOf(
                ToolExample("rockyou entpacken", "gunzip -k /usr/share/wordlists/rockyou.txt.gz"),
                ToolExample("Listen anzeigen", "ls -lh /usr/share/wordlists"),
            ),
        ),
        Tool(
            "Metasploit", ToolCategory.Exploits,
            "Großes Framework, um bekannte Schwachstellen in Testumgebungen nachzuweisen.",
            listOf("metasploit-framework"),
            listOf(
                ToolExample("Konsole starten", "msfconsole -q"),
                ToolExample("Nach Modulen suchen", "msfconsole -q -x 'search vsftpd'"),
            ),
            "Sehr großer Download, am besten im WLAN. Der erste Start dauert.",
        ),
        Tool(
            "searchsploit", ToolCategory.Exploits,
            "Durchsucht die Exploit-Datenbank offline nach bekannten Schwachstellen.",
            listOf("exploitdb"),
            listOf(ToolExample("Nach Software suchen", "searchsploit apache 2.4")),
            "Großer Download, am besten im WLAN.",
        ),
        Tool(
            "apt", ToolCategory.Packages,
            "Die Paketverwaltung von Kali: Programme suchen, installieren, aktualisieren und entfernen.",
            emptyList(),
            listOf(
                ToolExample("Paketlisten aktualisieren", "apt update"),
                ToolExample("Alles aktualisieren", "apt full-upgrade"),
                ToolExample("Paket suchen", "apt search PAKET"),
                ToolExample("Paket installieren", "apt install PAKET"),
                ToolExample("Paket entfernen", "apt remove PAKET"),
                ToolExample("Download-Cache leeren", "apt clean"),
            ),
        ),
    )
}

/** Liest aus der dpkg-Datenbank des Rootfs, welche Pakete fertig installiert sind. */
fun installedPackages(rootfs: File): Set<String> {
    val status = File(rootfs, "var/lib/dpkg/status")
    if (!status.isFile) return emptySet()
    return status.useLines(block = ::parseInstalledPackages)
}

internal fun parseInstalledPackages(lines: Sequence<String>): Set<String> {
    val installed = mutableSetOf<String>()
    var name: String? = null
    for (line in lines) {
        when {
            line.isEmpty() -> name = null
            line.startsWith("Package: ") -> name = line.substring("Package: ".length).trim()
            line.startsWith("Status: ") && line.endsWith(" ok installed") -> name?.let { installed += it }
        }
    }
    return installed
}
