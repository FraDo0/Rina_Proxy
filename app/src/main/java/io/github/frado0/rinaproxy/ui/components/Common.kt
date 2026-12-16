package io.github.frado0.rinaproxy.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.ui.theme.RinaMonoFontFamily

/** Group section title. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    RinaSectionLabel(text = text, modifier = modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp))
}

/** Generic settings row: title + optional subtitle + trailing control. */
@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    titleColor: androidx.compose.ui.graphics.Color? = null,
    subtitleMono: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    val rina = LocalRinaColors.current
    val rowModifier = if (onClick != null && enabled) {
        modifier.fillMaxWidth().clickable(onClick = onClick)
    } else {
        modifier.fillMaxWidth()
    }
    Row(
        modifier = rowModifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = titleColor
                    ?: if (enabled) rina.textPrimary else rina.textPrimary.copy(alpha = 0.38f),
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (subtitleMono) RinaMonoFontFamily else null,
                    ),
                    color = rina.textSecondary,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/** Settings row with a switch. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        onClick = { onCheckedChange(!checked) },
        modifier = modifier,
        trailing = {
            RinaSwitch(checked = checked, onCheckedChange = if (enabled) onCheckedChange else null)
        },
    )
}

/** Home screen stat tile: a label paired with a large value. */
@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    valueColor: androidx.compose.ui.graphics.Color? = null,
) {
    val rina = LocalRinaColors.current
    val colModifier = if (onClick != null) {
        modifier.clickable(onClick = onClick).padding(vertical = 12.dp)
    } else {
        modifier.padding(vertical = 12.dp)
    }
    Column(
        modifier = colModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = RinaMonoFontFamily,
                fontWeight = FontWeight.Bold,
            ),
            color = valueColor ?: rina.textPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = rina.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}
