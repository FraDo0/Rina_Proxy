package io.github.frado0.rinaproxy.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.frado0.rinaproxy.R

/**
 * Prototype type system.
 *
 * Inter carries body copy, Plus Jakarta Sans the display headings and JetBrains Mono the
 * telemetry readouts. Each family ships as a single variable font, so one file per family
 * covers the whole weight range; the weight axis is selected per Font entry.
 */
@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resId: Int): FontFamily = FontFamily(
    Font(
        resId = resId,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = resId,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = resId,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = resId,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
    Font(
        resId = resId,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800)),
    ),
)

/** Body copy: Inter. */
val RinaSansFontFamily: FontFamily = variableFamily(R.font.inter)

/** Headings and titles: Plus Jakarta Sans. */
val RinaDisplayFontFamily: FontFamily = variableFamily(R.font.plus_jakarta_sans)

/** Telemetry, hosts, ports and counters: JetBrains Mono. */
val RinaMonoFontFamily: FontFamily = variableFamily(R.font.jetbrains_mono)

private val defaults = Typography()

private fun TextStyle.display(): TextStyle = copy(fontFamily = RinaDisplayFontFamily)

private fun TextStyle.sans(): TextStyle = copy(fontFamily = RinaSansFontFamily)

val RinaTypography = Typography(
    displayLarge = defaults.displayLarge.display(),
    displayMedium = defaults.displayMedium.display(),
    displaySmall = defaults.displaySmall.display(),
    headlineLarge = defaults.headlineLarge.display(),
    headlineMedium = defaults.headlineMedium.display().copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = defaults.headlineSmall.display(),
    titleLarge = defaults.titleLarge.display().copy(fontWeight = FontWeight.Bold),
    titleMedium = defaults.titleMedium.display(),
    titleSmall = defaults.titleSmall.display(),
    bodyLarge = defaults.bodyLarge.sans(),
    bodyMedium = defaults.bodyMedium.sans(),
    bodySmall = defaults.bodySmall.sans(),
    labelLarge = defaults.labelLarge.sans().copy(fontWeight = FontWeight.Medium),
    labelMedium = defaults.labelMedium.sans(),
    labelSmall = defaults.labelSmall.sans(),
)

/** Traffic, duration and other readouts that need stable width. */
val MonospaceNumber = TextStyle(
    fontFamily = RinaMonoFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 22.sp,
)
