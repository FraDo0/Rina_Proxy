package io.github.frado0.rinaproxy.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.ui.theme.SfProFontFamily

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

/** Small section label (Appearance / Network / …), sky blue in dark theme, deep emerald in light. */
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
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = contentPadding, vertical = 8.dp),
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
 * Mini line chart of the live download rate (area + stroke), matching the prototype's
 * hero sparkline.
 * [history] holds raw byte-rate samples; [active] decides between the emerald line and
 * the grey idle line.
 */
@Composable
fun Sparkline(
    history: List<Float>,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    val strokeColor = if (active) {
        rina.live
    } else {
        if (rina.isLight) Color(0xFF94A3B8) else Color(0xFF475569)
    }
    val fillColor = if (active) rina.live.copy(alpha = 0.16f) else Color.Transparent

    Canvas(modifier = modifier.height(44.dp)) {
        if (history.size < 2) {
            drawLine(
                color = strokeColor.copy(alpha = 0.5f),
                start = Offset(0f, size.height * 0.8f),
                end = Offset(size.width, size.height * 0.8f),
                strokeWidth = 4f,
                cap = StrokeCap.Round,
            )
            return@Canvas
        }
        val max = (history.maxOrNull() ?: 1f).coerceAtLeast(64f)
        val step = size.width / (history.size - 1)
        val points = history.mapIndexed { index, value ->
            val norm = (value / max).coerceIn(0.06f, 1f)
            Offset(index * step, size.height * (1f - 0.12f - 0.78f * norm))
        }

        val areaPath = Path().apply {
            moveTo(0f, size.height)
            points.forEach { lineTo(it.x, it.y) }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(areaPath, color = fillColor)

        val linePath = Path().apply {
            points.forEachIndexed { index, offset ->
                if (index == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
            }
        }
        drawPath(
            linePath,
            color = strokeColor,
            style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Home screen power dial button: outer progress arc + central power icon and status text.
 * When connected the arc sweeps a full circle with a breathing pulse ring; when
 * disconnected only a short arc is lit.
 */
@Composable
fun PowerDial(
    connected: Boolean,
    connecting: Boolean,
    hasProfile: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    val ringProgress by animateFloatAsState(
        targetValue = if (connected) 1f else 0.29f,
        animationSpec = tween(700),
        label = "dialRing",
    )

    val transition = rememberInfiniteTransition(label = "dialPulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "dialPulseProgress",
    )

    Box(
        modifier = modifier.size(106.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (connected) {
            Canvas(modifier = Modifier.size(106.dp)) {
                drawCircle(
                    color = rina.live.copy(alpha = 0.5f * (1f - pulse)),
                    radius = size.minDimension / 2f * (0.94f + 0.28f * pulse),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        // Emerald (light) connects with an emerald dial; Obsidian (dark) with a white one
        val dialBg = if (connected) {
            Brush.verticalGradient(
                if (rina.isLight) {
                    listOf(Color(0xFF10B981), Color(0xFF059669))
                } else {
                    listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1))
                },
            )
        } else {
            Brush.verticalGradient(listOf(rina.well, rina.well))
        }
        val dialBorder = when {
            connected -> rina.live
            else -> if (rina.isLight) rina.cardBorder else Color(0x1FFFFFFF)
        }
        val dialFg = if (connected) {
            if (rina.isLight) Color.White else Color(0xFF090A0D)
        } else {
            rina.textPrimary
        }

        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(2.dp, dialBorder),
            modifier = Modifier.size(106.dp),
        ) {
            Box(modifier = Modifier.background(brush = dialBg, shape = CircleShape)) {
                // Concentric progress arc
                Canvas(modifier = Modifier.size(106.dp)) {
                    val stroke = 2.5.dp.toPx()
                    val inset = 5.dp.toPx() + stroke
                    val radius = (size.minDimension - inset * 2) / 2f
                    val topLeft = Offset(inset, inset)
                    val arcSize = Size(radius * 2, radius * 2)
                    drawArc(
                        color = dialFg.copy(alpha = 0.14f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(stroke),
                    )
                    drawArc(
                        color = dialFg.copy(alpha = 0.75f),
                        startAngle = -90f,
                        sweepAngle = 360f * ringProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    if (connecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                            color = dialFg,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Power,
                            contentDescription = null,
                            tint = dialFg,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Text(
                        text = when {
                            connected -> "CONNECTED"
                            connecting -> "CONNECTING"
                            else -> "CONNECT"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = SfProFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                        ),
                        color = dialFg,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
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

/** Brand tile: Rina's R. */
@Composable
fun BrandTile(modifier: Modifier = Modifier) {
    val rina = LocalRinaColors.current
    Box(
        modifier = modifier
            .size(28.dp)
            .background(color = rina.pillActiveBg, shape = RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "R",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = rina.pillActiveFg,
        )
    }
}

/** Primary action pill button (e.g. new profile): high-contrast background + icon + text. */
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
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = rina.primaryBtnFg,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = rina.primaryBtnFg,
            )
        }
    }
}
