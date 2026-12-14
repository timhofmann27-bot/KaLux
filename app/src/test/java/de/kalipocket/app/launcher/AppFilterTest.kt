package de.kalipocket.app.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class AppFilterTest {
    private fun app(label: String) = AndroidApp(label, "pkg.$label", "Main")
    private val apps = listOf(app("Chrome"), app("Google Maps"), app("Termux"), app("Ärzte-App"), app("Kamera"))

    @Test fun leereSucheZeigtAlles() = assertEquals(apps, filterApps(apps, "  "))

    @Test fun wortanfangKommtVorTrefferImWort() =
        assertEquals(listOf("Kamera", "Chrome"), filterApps(listOf(app("Chrome"), app("Kamera")), "ka").map { it.label } +
            filterApps(listOf(app("Chrome")), "hr").map { it.label })

    @Test fun trefferAmAnfangVorTrefferInDerMitte() =
        assertEquals(listOf("Maps", "Google Maps", "Kamera"), filterApps(listOf(app("Kamera"), app("Maps"), app("Google Maps")), "ma").map { it.label })

    @Test fun zweitesWortZaehltAlsWortanfang() =
        assertEquals(listOf("Google Maps"), filterApps(apps, "maps").map { it.label })

    @Test fun akzenteUndGrossschreibungEgal() =
        assertEquals(listOf("Ärzte-App"), filterApps(apps, "ARZ").map { it.label })
}
