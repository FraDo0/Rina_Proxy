package io.github.frado0.rinaproxy.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.frado0.rinaproxy.data.model.ThemeMode

/**
 * Emerald & Obsidian theme.
 *
 * The ThemeMode enum values are kept identical to older versions (DataStore serializes by
 * name; renaming would leave old installs unable to read their settings):
 * ONYX_GOLD now renders the Obsidian dark theme, PAPER_MONO renders the Emerald light theme.
 */
@Composable
fun RinaTheme(
    themeMode: ThemeMode = ThemeMode.ONYX_GOLD,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.ONYX_GOLD -> true
        ThemeMode.PAPER_MONO -> false
    }

    val colorScheme = if (darkTheme) ObsidianColorScheme else EmeraldColorScheme
    val rinaColors = if (darkTheme) ObsidianTokens else EmeraldTokens

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalRinaColors provides rinaColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RinaTypography,
            content = content,
        )
    }
}
