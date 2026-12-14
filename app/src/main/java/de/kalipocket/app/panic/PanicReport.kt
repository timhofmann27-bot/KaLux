package de.kalipocket.app.panic

/** Ergebnis des Sicherheitsknopfs. */
data class PanicReport(
    val killedProcesses: Int,
    val stillRunning: Int,
    val vaultClosed: Boolean,
    val vaultError: String?,
    val deletedHistory: List<String>,
)

/** Kurze Zusammenfassung für den Nutzer. */
fun PanicReport.summary(): String = buildString {
    append(
        when (killedProcesses) {
            0 -> "In Kali lief nichts mehr."
            1 -> "1 Prozess in Kali beendet."
            else -> "$killedProcesses Prozesse in Kali beendet."
        }
    )
    if (stillRunning > 0) append(" $stillRunning ließen sich nicht beenden.")
    append(
        when {
            vaultError != null -> " Tresor: $vaultError"
            vaultClosed -> " Tresor ist verschlossen."
            else -> ""
        }
    )
    append(
        when (deletedHistory.size) {
            0 -> " Es gab keinen Verlauf zu löschen."
            1 -> " 1 Verlaufsdatei gelöscht."
            else -> " ${deletedHistory.size} Verlaufsdateien gelöscht."
        }
    )
}
