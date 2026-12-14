package de.kalipocket.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.kalipocket.app.R

/** Inter (SIL Open Font License), mitgeliefert, damit die App auf jedem Handy gleich aussieht. */
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_semibold, FontWeight.Bold),
)

/** Dünne Großschrift für die Uhr. */
val InterDisplay = FontFamily(Font(R.font.inter_display_light, FontWeight.Light))

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
)

val KpTypography = Typography(
    displayLarge = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Light, fontSize = 72.sp, lineHeight = 76.sp, letterSpacing = (-0.03).em),
    displayMedium = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Light, fontSize = 56.sp, lineHeight = 60.sp, letterSpacing = (-0.02).em),
    displaySmall = style(36, 42, FontWeight.Normal, -0.01),
    headlineLarge = style(30, 36, FontWeight.SemiBold, -0.015),
    headlineMedium = style(26, 32, FontWeight.SemiBold, -0.01),
    headlineSmall = style(22, 28, FontWeight.SemiBold, -0.01),
    titleLarge = style(20, 26, FontWeight.SemiBold, -0.005),
    titleMedium = style(16, 22, FontWeight.SemiBold),
    titleSmall = style(14, 20, FontWeight.Medium),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 16, FontWeight.Normal, 0.005),
    labelLarge = style(14, 20, FontWeight.Medium, 0.005),
    labelMedium = style(12, 16, FontWeight.Medium, 0.02),
    labelSmall = style(11, 14, FontWeight.Medium, 0.06),
)
