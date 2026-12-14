package de.kalipocket.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

val KaliBlue = Color(0xFF367BF0)
val KaliCyan = Color(0xFF23D18B)
val Night = Color(0xFF0B0F19)
val NightSurface = Color(0xFF151B2B)
val NightSurfaceHigh = Color(0xFF1E2638)
val TerminalGreen = Color(0xFF4AF626)

private val colors = darkColorScheme(
    primary = KaliBlue,
    onPrimary = Color.White,
    secondary = KaliCyan,
    background = Night,
    onBackground = Color(0xFFE6E9F0),
    surface = NightSurface,
    onSurface = Color(0xFFE6E9F0),
    surfaceVariant = NightSurfaceHigh,
    onSurfaceVariant = Color(0xFFAAB3C5),
    error = Color(0xFFFF5C5C),
)

@Composable
fun KaliPocketTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors) {
        // Ohne Surface wäre Text ohne eigene Farbe schwarz auf dunklem Grund.
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}
