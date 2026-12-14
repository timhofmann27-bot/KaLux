package de.kalipocket.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/*
 * Farbwelt „Dunkel und schlicht“: fast schwarzer Grund, eine kühle
 * Akzentfarbe (Eisblau) und feine Linien statt bunter Flächen.
 * Signalfarben nur dort, wo sie etwas bedeuten (bereit, Warnung, Gefahr).
 */

/** Grund der App, fast schwarz mit einem Hauch Blau. */
val Ink = Color(0xFF07090D)
/** Karten und Kacheln. */
val Surface1 = Color(0xFF0E1218)
/** Hervorgehobene Karten, gedrückte Kacheln, Eingabefelder. */
val Surface2 = Color(0xFF151A22)
/** Haarlinien um Kacheln und Karten. */
val Hairline = Color(0xFF232B36)

val TextPrimary = Color(0xFFE9EDF3)
val TextSecondary = Color(0xFF8C96A8)
val TextTertiary = Color(0xFF5A6476)

/** Einzige Akzentfarbe: Icons, aktive Knöpfe, Fokus. */
val Accent = Color(0xFF7CC4FF)
val AccentDeep = Color(0xFF2F7FD8)

val Success = Color(0xFF4ADE9A)
val Warning = Color(0xFFF4BE5C)
val Danger = Color(0xFFFF6166)

// Alte Namen, damit bestehende Bildschirme weiter bauen.
val KaliBlue = AccentDeep
val KaliCyan = Success
val Night = Ink
val NightSurface = Surface1
val NightSurfaceHigh = Surface2
val TerminalGreen = Color(0xFF4AF626)

private val colors = darkColorScheme(
    primary = Accent,
    onPrimary = Ink,
    primaryContainer = Color(0xFF12304D),
    onPrimaryContainer = Accent,
    secondary = Success,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF12304D),
    onSecondaryContainer = Accent,
    tertiaryContainer = Color(0xFF3A2C12),
    onTertiaryContainer = Warning,
    tertiary = Warning,
    background = Ink,
    onBackground = TextPrimary,
    surface = Surface1,
    onSurface = TextPrimary,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface1,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = Color(0xFF1B212B),
    // Kräftig genug für ausgeschaltete Schalter und Feldränder; feine Linien nutzen outlineVariant.
    outline = Color(0xFF4A5668),
    outlineVariant = Hairline,
    error = Danger,
    onError = Ink,
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun KaliPocketTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = KpTypography, shapes = shapes) {
        // Ohne Surface wäre Text ohne eigene Farbe schwarz auf dunklem Grund.
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}
