package de.kalipocket.app.status

/**
 * Wie oft die Statusleiste von selbst nach offenen Ports sucht.
 *
 * Die Probe baut kurz eine Verbindung auf. Ein Listener, der nur eine
 * Verbindung annimmt (z. B. `nc -lvnp 4444`), hält sie für die erwartete und
 * beendet sich danach. Deshalb pausiert die Automatik, solange in einem
 * Terminal ein Programm im Vordergrund läuft. Genau so laufen solche Listener.
 */
object ScanSchedule {
    /** Abstände in Sekunden. 0 = aus, nur auf Tipp. */
    val OPTIONS = listOf(0, 30, 60, 300)
    const val DEFAULT = 30

    fun label(seconds: Int): String = when {
        seconds == 0 -> "Nur auf Tipp"
        seconds < 60 -> "$seconds s"
        else -> "${seconds / 60} min"
    }

    /** Darf die Automatik jetzt prüfen? */
    fun mayAutoScan(intervalSeconds: Int, terminalProgramRunning: Boolean): Boolean =
        intervalSeconds > 0 && !terminalProgramRunning
}
