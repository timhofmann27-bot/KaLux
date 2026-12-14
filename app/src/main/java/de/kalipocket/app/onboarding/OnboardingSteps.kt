package de.kalipocket.app.onboarding

/** Eine Seite der Einführung beim ersten Start. */
data class OnboardingStep(val title: String, val text: String, val button: String = "Weiter")

/** Die Einführung: wenige Seiten, nur das Nötigste. */
object OnboardingSteps {
    val ALL = listOf(
        OnboardingStep(
            "Willkommen bei KaliPocket",
            "Kali Linux läuft hier ohne Root in einer eigenen Umgebung. " +
                "Terminal, Desktop und Tool-Hilfe findest du auf dem Startbildschirm.",
        ),
        OnboardingStep(
            "Nur mit Erlaubnis testen",
            "Scanne und teste nur Geräte und Netze, die dir gehören oder für die du eine Erlaubnis hast. " +
                "Fremde Systeme anzugreifen ist strafbar.",
        ),
        OnboardingStep(
            "Sicher unterwegs",
            "Der Schild-Knopf beendet auf einen Tipp alles in Kali und löscht den Verlauf. " +
                "Zugangsdaten und Berichte gehören in den Tresor, der sich nur mit deiner PIN öffnet.",
        ),
        OnboardingStep(
            "Kali installieren",
            "Als Nächstes lädt KaliPocket Kali herunter, etwa 150 MB. Am besten im WLAN.",
            button = "Los geht’s",
        ),
    )
}
