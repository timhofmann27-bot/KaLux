package de.kalipocket.app.browser

import de.kalipocket.app.status.OpenPort

/** Ein vermutlich per Browser erreichbarer Dienst auf dem Handy. */
data class LocalService(val port: Int, val label: String, val url: String)

/**
 * Macht aus den offenen Ports der Statusleiste Links für die Startseite.
 * Ports, hinter denen sicher kein Web-Dienst steckt (SSH, Datenbanken, VNC …),
 * fallen weg. Unbekannte Ports werden gezeigt, ein Versuch kostet nichts.
 */
object LocalServices {
    private val notWeb = setOf(
        21, 22, 23, 25, 53, 110, 111, 135, 139, 143, 389, 445, 587, 993, 995, 1080, 1433, 1521, 1723,
        1883, 2049, 2222, 3306, 3389, 4444, 5432, 5555, 5900, 5901, 5985, 6000, 6379, 9050, 11211, 27017,
    )
    private val tls = setOf(443, 4443, 6443, 8443, 8834, 9443)

    fun from(ports: List<OpenPort>): List<LocalService> = ports
        .filter { it.port !in notWeb }
        .map { p ->
            val scheme = if (p.port in tls) "https" else "http"
            LocalService(p.port, p.service ?: "Dienst", "$scheme://127.0.0.1:${p.port}")
        }
}
