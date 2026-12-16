package io.github.frado0.rinaproxy.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.ui.theme.RinaDisplayFontFamily
import io.github.frado0.rinaproxy.ui.theme.RinaMonoFontFamily

/**
 * Theme-adaptive switch from the prototype: 46x26 pill track + 20dp round thumb.
 * On in dark theme: track is a white-to-silver gradient, thumb turns ink; on in light
 * theme: track is an emerald gradient.
 */
@Composable
fun RinaSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    val thumbPosition by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(240),
        label = "rinaSwitchThumb",
    )
    val trackBrush = if (checked) {
        Brush.linearGradient(listOf(rina.switchOnTrackTop, rina.switchOnTrackBottom))
    } else {
        Brush.linearGradient(listOf(rina.switchOffTrack, rina.switchOffTrack))
    }
    val thumbColor by animateColorAsState(
        targetValue = if (checked) rina.switchOnThumb else rina.switchOffThumb,
        animationSpec = tween(240),
        label = "rinaSwitchThumbColor",
    )

    Box(
        modifier = modifier
            .width(46.dp)
            .height(26.dp)
            .border(
                width = 1.dp,
                color = if (checked) Color.Transparent else rina.switchOffTrackBorder,
                shape = CircleShape,
            )
            .background(brush = trackBrush, shape = CircleShape)
            .then(
                if (onCheckedChange != null) {
                    Modifier.clickable { onCheckedChange(!checked) }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .padding(start = 2.dp)
                .offset { IntOffset((thumbPosition * 20.dp.toPx()).roundToInt(), 0) }
                .size(20.dp)
                .background(color = thumbColor, shape = CircleShape),
        )
    }
}

/** Card surface from the prototype: 24dp corners, thin border, and a very faint diffuse shadow in light theme. */
@Composable
fun RinaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color? = null,
    borderColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val rina = LocalRinaColors.current
    val shape = RoundedCornerShape(24.dp)
    val color = containerColor ?: rina.card
    val border = BorderStroke(1.dp, borderColor ?: rina.cardBorder)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = color,
            border = border,
            shadowElevation = if (rina.isLight) 2.dp else 0.dp,
            modifier = modifier,
        ) {
            content()
        }
    } else {
        Surface(
            shape = shape,
            color = color,
            border = border,
            shadowElevation = if (rina.isLight) 2.dp else 0.dp,
            modifier = modifier,
        ) {
            content()
        }
    }
}

/** Small section label (Appearance / Network / …), emerald in both themes, darker in light. */
@Composable
fun RinaSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = LocalRinaColors.current.sectionLabel,
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

/** Segmented-choice pill button: selected state uses the high-contrast pill palette, unselected uses the well background. */
@Composable
fun RinaPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: Dp = 12.dp,
    textStyle: TextStyle? = null,
) {
    val rina = LocalRinaColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) rina.pillActiveBg else rina.pillInactiveBg,
        contentColor = if (selected) rina.pillActiveFg else rina.pillInactiveFg,
        border = BorderStroke(
            1.dp,
            if (selected) Color.Transparent else rina.pillInactiveBorder,
        ),
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = textStyle
                ?: MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = contentPadding, vertical = 9.dp),
        )
    }
}

/** Icon badge: a small icon inside a rounded square, placed at the top-left of Bento tiles. */
@Composable
fun RinaIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
) {
    val rina = LocalRinaColors.current
    Box(
        modifier = modifier
            .size(size)
            .background(color = rina.iconBadgeBg, shape = RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = rina.iconBadgeFg,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

/**
 * Icon-only circular header button from the prototype (node switcher, theme toggle):
 * a 36dp circle on the card surface with a thin border and an optional status badge.
 */
@Composable
fun RinaIconCircleButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    badgeColor: Color? = null,
    badgePulsing: Boolean = false,
) {
    val rina = LocalRinaColors.current
    Box(modifier = modifier.size(36.dp)) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = rina.card,
            border = BorderStroke(1.dp, rina.cardBorder),
            modifier = Modifier.size(36.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint ?: rina.textPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (badgeColor != null) {
            StatusDot(
                color = badgeColor,
                pulsing = badgePulsing,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(10.dp)
                    .background(color = rina.bg, shape = CircleShape)
                    .padding(1.5.dp),
            )
        }
    }
}

/**
 * Featherweight toggle chip from the prototype: a status dot plus a short label on a
 * bordered surface. Used for the Game / Recovery / QoS quick controls.
 */
@Composable
fun RinaToggleChip(
    label: String,
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    val container = if (checked) rina.chipOnBg else rina.chipOffBg
    val content = if (checked) rina.chipOnFg else rina.chipOffFg
    val border = if (checked) rina.chipOnBorder else rina.chipOffBorder
    val dot = if (checked) rina.chipOnDot else rina.chipOffDot

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = container,
        contentColor = content,
        border = BorderStroke(1.dp, border),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(color = dot, shape = CircleShape),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Inset well from the prototype: a small caption above a monospaced value.
 * Used for the upload ceiling and download limit readouts inside the tuning drawer.
 */
@Composable
fun RinaWellTile(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        shape = RoundedCornerShape(12.dp),
        color = rina.well,
        border = BorderStroke(1.dp, rina.wellBorder),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = rina.textTertiary,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = RinaMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = rina.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Multi-line traffic graph from the prototype: Down (sky) on top with a soft gradient
 * fill, Up (violet) and Ping (emerald, dashed) underneath it.
 *
 * Each series is normalised against its own peak so all three stay readable regardless
 * of their very different units.
 */
@Composable
fun MultiLineSparkline(
    down: List<Float>,
    up: List<Float>,
    ping: List<Float>,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    val idleStroke = if (rina.isLight) Color(0xFFCBD5E1) else Color(0xFF334155)

    Canvas(modifier = modifier.height(26.dp)) {
        if (!active || down.size < 2) {
            // Idle: a dashed baseline instead of a flat solid line
            drawLine(
                color = idleStroke,
                start = Offset(0f, size.height * 0.86f),
                end = Offset(size.width, size.height * 0.86f),
                strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f)),
                cap = StrokeCap.Round,
            )
            return@Canvas
        }

        fun points(values: List<Float>): List<Offset> {
            val peak = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
            val step = size.width / (values.size - 1)
            return values.mapIndexed { index, value ->
                val norm = (value / peak).coerceIn(0f, 1f)
                Offset(index * step, size.height * (0.94f - 0.88f * norm))
            }
        }

        fun polyline(values: List<Float>): Path = Path().apply {
            points(values).forEachIndexed { index, offset ->
                if (index == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
            }
        }

        val downPoints = points(down)
        val downPath = polyline(down)

        // Gradient fill under the download line
        val areaPath = Path().apply {
            moveTo(downPoints.first().x, size.height)
            downPoints.forEach { lineTo(it.x, it.y) }
            lineTo(downPoints.last().x, size.height)
            close()
        }
        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(rina.downColor.copy(alpha = 0.22f), rina.downColor.copy(alpha = 0f)),
            ),
        )

        if (up.size > 1) {
            drawPath(
                path = polyline(up),
                color = rina.upColor,
                style = Stroke(width = 3.4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        if (ping.size > 1) {
            drawPath(
                path = polyline(ping),
                color = rina.pingColor,
                style = Stroke(
                    width = 3f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)),
                ),
            )
        }
        drawPath(
            path = downPath,
            color = rina.downColor,
            style = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * The central power core from the prototype: a large circular button carrying the power
 * glyph and a short state label. While connected it sits inside a breathing halo and emits
 * three staggered ripple rings (ease-out expansion, fading and thinning as they travel);
 * while linking, a single soft ring breathes around it. Ring and glow intensities are
 * tuned per theme: luminous on Obsidian, softer on Emerald so light backgrounds stay clean.
 */
@Composable
fun PowerCore(
    connected: Boolean,
    connecting: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    val coreSize = 128.dp

    val transition = rememberInfiniteTransition(label = "corePulse")

    // Ripple phase 0..1 driving all three rings; each ring is the same phase shifted by 1/3
    val ripple by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "coreRipple",
    )
    // 0..1 breathing phase (reversing) for the halo glow, the core scale and the linking ring
    val breath by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "coreBreath",
    )

    val container = if (connected) rina.coreActiveBg else rina.coreIdleBg
    val foreground = if (connected) rina.coreActiveFg else rina.coreIdleFg
    val borderColor = if (connected) rina.coreActiveBorder else rina.coreIdleBorder

    Box(
        modifier = modifier.size(coreSize),
        contentAlignment = Alignment.Center,
    ) {
        if (connected || connecting) {
            val ringPeak = if (rina.isLight) 0.30f else 0.42f
            Canvas(modifier = Modifier.size(coreSize)) {
                val base = size.minDimension / 2f

                if (connected) {
                    // Breathing halo: a soft radial glow that swells behind the core
                    val glowRadius = base * (1.04f + 0.14f * breath)
                    val glowAlpha = (if (rina.isLight) 0.14f else 0.22f) * (0.55f + 0.45f * breath)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                rina.coreActiveBorder.copy(alpha = glowAlpha),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = glowRadius,
                        ),
                        radius = glowRadius,
                    )

                    // Three staggered ripples: ease-out travel, linear fade, tapering width
                    listOf(0f, 1f / 3f, 2f / 3f).forEach { phase ->
                        val p = ((ripple - phase) % 1f + 1f) % 1f
                        val eased = EaseOutCubic.transform(p)
                        drawCircle(
                            color = rina.coreActiveBorder.copy(alpha = ringPeak * (1f - p)),
                            radius = base * (0.96f + 0.38f * eased),
                            style = Stroke(width = (2.4f + (0.8f - 2.4f) * p).dp.toPx()),
                        )
                    }
                } else {
                    // Linking: one soft ring pulsing in place
                    drawCircle(
                        color = rina.coreActiveBorder.copy(alpha = 0.18f + 0.22f * breath),
                        radius = base * 1.06f,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
            }
        }

        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = container,
            contentColor = foreground,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .size(coreSize)
                .graphicsLayer {
                    // A whisper of scale while connected; static otherwise
                    val s = if (connected) 1f + 0.012f * breath else 1f
                    scaleX = s
                    scaleY = s
                },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (connecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(30.dp),
                        strokeWidth = 2.5.dp,
                        color = foreground,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Power,
                        contentDescription = null,
                        tint = foreground,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = RinaDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                    ),
                    color = foreground,
                )
            }
        }
    }
}

/** Small status dot (the dot that appears everywhere in the prototype). */
@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier, pulsing: Boolean = false) {
    val alpha = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "dot")
        val t by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "dotAlpha",
        )
        t
    } else {
        1f
    }
    Box(
        modifier = modifier
            .size(6.dp)
            .background(color = color.copy(alpha = alpha), shape = CircleShape),
    )
}

/** Primary action pill button (e.g. new profile): high-contrast capsule + icon + text. */
@Composable
fun ExtendedPillButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    Box(
        modifier = modifier
            .background(
                color = rina.primaryBtnBg,
                shape = RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = rina.primaryBtnFg,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = rina.primaryBtnFg,
            )
        }
    }
}
