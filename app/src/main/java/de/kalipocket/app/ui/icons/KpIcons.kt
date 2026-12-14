package de.kalipocket.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Eigene Icons von KaliPocket: feine Linien auf einem 24er-Raster,
 * runde Enden, einheitliche Strichstärke. Bewusst ohne Kali-Drachen
 * oder andere fremde Marken.
 *
 * Die Farbe kommt beim Zeichnen über `tint`, hier ist alles weiß.
 */
object KpIcons {
    private const val STROKE = 1.6f

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private fun ImageVector.Builder.line(width: Float = STROKE, block: PathBuilder.() -> Unit) =
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )

    private fun ImageVector.Builder.dot(x: Float, y: Float, r: Float = 1f) =
        path(fill = SolidColor(Color.White)) {
            moveTo(x - r, y); arcTo(r, r, 0f, true, true, x + r, y); arcTo(r, r, 0f, true, true, x - r, y); close()
        }

    /** Rechteck mit runden Ecken als Linie. */
    private fun PathBuilder.roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
        moveTo(l + rad, t); lineTo(r - rad, t); arcTo(rad, rad, 0f, false, true, r, t + rad)
        lineTo(r, b - rad); arcTo(rad, rad, 0f, false, true, r - rad, b)
        lineTo(l + rad, b); arcTo(rad, rad, 0f, false, true, l, b - rad)
        lineTo(l, t + rad); arcTo(rad, rad, 0f, false, true, l + rad, t); close()
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy); arcTo(r, r, 0f, true, true, cx + r, cy); arcTo(r, r, 0f, true, true, cx - r, cy); close()
    }

    /** Fenster mit Eingabezeichen. */
    val Terminal = icon("Terminal") {
        line { roundRect(2.75f, 4.75f, 21.25f, 19.25f, 3f) }
        line { moveTo(7f, 9.5f); lineTo(10f, 12f); lineTo(7f, 14.5f) }
        line { moveTo(12.5f, 15f); lineTo(17f, 15f) }
    }

    /** Kompass im Kreis: Surfen und Navigieren. */
    val Browser = icon("Browser") {
        line { circle(12f, 12f, 9.25f) }
        line { moveTo(15.5f, 8.5f); lineTo(13.4f, 13.4f); lineTo(8.5f, 15.5f); lineTo(10.6f, 10.6f); close() }
    }

    /** Ordner mit Lasche. */
    val Files = icon("Files") {
        line {
            moveTo(2.75f, 7.5f); lineTo(2.75f, 6.75f)
            arcTo(2f, 2f, 0f, false, true, 4.75f, 4.75f); lineTo(9f, 4.75f)
            lineTo(11f, 6.75f); lineTo(19.25f, 6.75f)
            arcTo(2f, 2f, 0f, false, true, 21.25f, 8.75f); lineTo(21.25f, 17.25f)
            arcTo(2f, 2f, 0f, false, true, 19.25f, 19.25f); lineTo(4.75f, 19.25f)
            arcTo(2f, 2f, 0f, false, true, 2.75f, 17.25f); close()
        }
        line { moveTo(2.75f, 10.25f); lineTo(21.25f, 10.25f) }
    }

    /** Spitze Klammern mit Funke: Programmieren mit KI. */
    val Code = icon("Code") {
        line { moveTo(8f, 7f); lineTo(3f, 12f); lineTo(8f, 17f) }
        line { moveTo(16f, 7f); lineTo(21f, 12f); lineTo(16f, 17f) }
        line {
            moveTo(12f, 8f); curveTo(12.3f, 10.6f, 13.4f, 11.7f, 16f, 12f)
            curveTo(13.4f, 12.3f, 12.3f, 13.4f, 12f, 16f)
            curveTo(11.7f, 13.4f, 10.6f, 12.3f, 8f, 12f)
            curveTo(10.6f, 11.7f, 11.7f, 10.6f, 12f, 8f); close()
        }
    }

    /** Zwei Server-Einschübe mit Statuslicht. */
    val Server = icon("Server") {
        line { roundRect(3.25f, 3.75f, 20.75f, 10.75f, 2.5f) }
        line { roundRect(3.25f, 13.25f, 20.75f, 20.25f, 2.5f) }
        dot(7.25f, 7.25f, 1.05f)
        dot(7.25f, 16.75f, 1.05f)
        line { moveTo(11f, 7.25f); lineTo(17f, 7.25f) }
        line { moveTo(11f, 16.75f); lineTo(17f, 16.75f) }
    }

    /** Bildschirm auf Fuß. */
    val Desktop = icon("Desktop") {
        line { roundRect(2.75f, 3.75f, 21.25f, 16.25f, 2.5f) }
        line { moveTo(9f, 20.25f); lineTo(15f, 20.25f) }
        line { moveTo(12f, 16.25f); lineTo(12f, 20.25f) }
    }

    /** Aufgeschlagenes Buch: Tool-Hilfe. */
    val Guide = icon("Guide") {
        line {
            moveTo(12f, 6.5f); curveTo(10f, 5f, 7f, 4.6f, 3.25f, 5f); lineTo(3.25f, 18.5f)
            curveTo(7f, 18.1f, 10f, 18.6f, 12f, 20f); curveTo(14f, 18.6f, 17f, 18.1f, 20.75f, 18.5f)
            lineTo(20.75f, 5f); curveTo(17f, 4.6f, 14f, 5f, 12f, 6.5f); close()
        }
        line { moveTo(12f, 6.5f); lineTo(12f, 20f) }
    }

    /** Paket mit Deckelkante. */
    val Package = icon("Package") {
        line {
            moveTo(12f, 2.75f); lineTo(20.25f, 7.25f); lineTo(20.25f, 16.75f); lineTo(12f, 21.25f)
            lineTo(3.75f, 16.75f); lineTo(3.75f, 7.25f); close()
        }
        line { moveTo(3.75f, 7.25f); lineTo(12f, 11.75f); lineTo(20.25f, 7.25f) }
        line { moveTo(12f, 11.75f); lineTo(12f, 21.25f) }
        line { moveTo(7.9f, 5f); lineTo(16.1f, 9.5f) }
    }

    /** Zwei Schieberegler: Einstellungen. */
    val Settings = icon("Settings") {
        line { moveTo(3.25f, 8f); lineTo(11f, 8f) }
        line { moveTo(17f, 8f); lineTo(20.75f, 8f) }
        line { circle(14f, 8f, 2.75f) }
        line { moveTo(3.25f, 16f); lineTo(7f, 16f) }
        line { moveTo(13f, 16f); lineTo(20.75f, 16f) }
        line { circle(10f, 16f, 2.75f) }
    }

    /** Schild mit Haken: Sicherheit. */
    val Shield = icon("Shield") {
        line {
            moveTo(12f, 2.75f); lineTo(19.75f, 5.75f); lineTo(19.75f, 11f)
            curveTo(19.75f, 15.9f, 16.6f, 19.6f, 12f, 21.25f)
            curveTo(7.4f, 19.6f, 4.25f, 15.9f, 4.25f, 11f); lineTo(4.25f, 5.75f); close()
        }
        line { moveTo(8.75f, 12f); lineTo(11f, 14.25f); lineTo(15.5f, 9.75f) }
    }

    /** Wellen: Netzwerk. */
    val Network = icon("Network") {
        line { moveTo(2.75f, 9f); curveTo(8f, 4f, 16f, 4f, 21.25f, 9f) }
        line { moveTo(5.75f, 12.25f); curveTo(9.5f, 8.9f, 14.5f, 8.9f, 18.25f, 12.25f) }
        line { moveTo(8.75f, 15.5f); curveTo(10.7f, 13.9f, 13.3f, 13.9f, 15.25f, 15.5f) }
        dot(12f, 19f, 1.25f)
    }

    /** Neun Punkte: alle Apps. */
    val Apps = icon("Apps") {
        for (x in listOf(5.5f, 12f, 18.5f)) for (y in listOf(5.5f, 12f, 18.5f)) dot(x, y, 1.6f)
    }

    /** Pfeil nach rechts oben. */
    val ArrowUpRight = icon("ArrowUpRight") {
        line { moveTo(7f, 17f); lineTo(17f, 7f) }
        line { moveTo(8.5f, 7f); lineTo(17f, 7f); lineTo(17f, 15.5f) }
    }

    /** Pfeil zurück. */
    val Back = icon("Back") {
        line { moveTo(19.25f, 12f); lineTo(4.75f, 12f) }
        line { moveTo(10.5f, 6.25f); lineTo(4.75f, 12f); lineTo(10.5f, 17.75f) }
    }

    /** Fenster mit Pulslinie: Task-Manager, was gerade läuft. */
    val Tasks = icon("Tasks") {
        line { roundRect(2.75f, 4.75f, 21.25f, 19.25f, 3f) }
        line { moveTo(5.5f, 12.5f); lineTo(8.75f, 12.5f); lineTo(10.5f, 8.5f); lineTo(13.25f, 16f); lineTo(15f, 12.5f); lineTo(18.5f, 12.5f) }
    }

    /** Kreis mit Quadrat: Stopp, beenden. */
    val Stop = icon("Stop") {
        line { circle(12f, 12f, 9.25f) }
        line { roundRect(9f, 9f, 15f, 15f, 1.25f) }
    }

    /** Eigenes Zeichen von KaliPocket: Tasche mit Eingabezeichen. */
    val Mark = icon("Mark") {
        line(1.8f) {
            moveTo(4.25f, 5.25f); lineTo(19.75f, 5.25f); lineTo(19.75f, 12f)
            curveTo(19.75f, 16.6f, 16.3f, 20.25f, 12f, 20.25f)
            curveTo(7.7f, 20.25f, 4.25f, 16.6f, 4.25f, 12f); close()
        }
        line(1.8f) { moveTo(8.5f, 9.75f); lineTo(11f, 12f); lineTo(8.5f, 14.25f) }
        line(1.8f) { moveTo(12.75f, 14.5f); lineTo(15.5f, 14.5f) }
    }
}
