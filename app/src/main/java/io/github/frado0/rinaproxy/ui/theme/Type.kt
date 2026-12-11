package io.github.frado0.rinaproxy.ui.theme

import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * SF Pro — the iOS/macOS system font, resolved by family name. Where SF Pro is installed
 * it is used directly; elsewhere [Typeface.create] falls back to the platform sans
 * (Roboto on Android).
 */
val SfProFontFamily: FontFamily =
    FontFamily(Typeface.create("SF Pro Display", Typeface.NORMAL))

private val defaults = Typography()

private fun TextStyle.sfPro(): TextStyle = copy(fontFamily = SfProFontFamily)

val RinaTypography = Typography(
    displayLarge = defaults.displayLarge.sfPro(),
    displayMedium = defaults.displayMedium.sfPro(),
    displaySmall = defaults.displaySmall.sfPro(),
    headlineLarge = defaults.headlineLarge.sfPro(),
    headlineMedium = defaults.headlineMedium.sfPro().copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = defaults.headlineSmall.sfPro(),
    titleLarge = defaults.titleLarge.sfPro().copy(fontWeight = FontWeight.SemiBold),
    titleMedium = defaults.titleMedium.sfPro(),
    titleSmall = defaults.titleSmall.sfPro(),
    bodyLarge = defaults.bodyLarge.sfPro(),
    bodyMedium = defaults.bodyMedium.sfPro(),
    bodySmall = defaults.bodySmall.sfPro(),
    labelLarge = defaults.labelLarge.sfPro().copy(fontWeight = FontWeight.Medium),
    labelMedium = defaults.labelMedium.sfPro(),
    labelSmall = defaults.labelSmall.sfPro(),
)

/** Traffic, duration and other readouts that need stable width. */
val MonospaceNumber = TextStyle(
    fontFamily = SfProFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 22.sp,
)
