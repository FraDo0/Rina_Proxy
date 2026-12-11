package io.github.frado0.rinaproxy.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Layout breakpoints.
 *
 * 600dp is Material 3's compact/medium boundary: phone portrait below, tablets and
 * landscape above.
 */
object Breakpoints {
    val MEDIUM: Dp = 600.dp

    /** Comfortable upper bound for single-column content; wider lines get too long to read. */
    val ContentMaxWidth: Dp = 640.dp
}

/**
 * Whether the current layout is wide.
 *
 * Measures the window container rather than the physical screen — with split-screen,
 * free-form windows or unfolded foldables, the width the app receives is not the
 * screen width.
 */
@Composable
@ReadOnlyComposable
fun isWideLayout(): Boolean {
    val containerWidth = LocalWindowInfo.current.containerSize.width
    return with(LocalDensity.current) { containerWidth.toDp() } >= Breakpoints.MEDIUM
}

/**
 * Narrows content to a readable width and centers it.
 *
 * Centering is used instead of computing side margins — the side navigation rail takes
 * part of the screen, and margins derived from total screen width would bias the
 * content toward one side.
 */
@Composable
fun ResponsiveContainer(
    modifier: Modifier = Modifier,
    maxWidth: Dp = Breakpoints.ContentMaxWidth,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(modifier = Modifier.widthIn(max = maxWidth).fillMaxSize()) {
            content()
        }
    }
}

/** Width-only variant that does not fill the height; suited to spots outside scrollable lists. */
@Composable
fun ResponsiveRow(
    modifier: Modifier = Modifier,
    maxWidth: Dp = Breakpoints.ContentMaxWidth,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth()) {
            content()
        }
    }
}
