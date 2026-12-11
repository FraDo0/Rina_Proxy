package io.github.frado0.rinaproxy.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.frado0.rinaproxy.R
import io.github.frado0.rinaproxy.data.model.AppRoutingMode
import io.github.frado0.rinaproxy.data.model.ThemeMode
import io.github.frado0.rinaproxy.ui.MainViewModel
import io.github.frado0.rinaproxy.ui.components.RinaCard
import io.github.frado0.rinaproxy.ui.components.RinaSectionLabel
import io.github.frado0.rinaproxy.ui.components.SettingRow
import io.github.frado0.rinaproxy.ui.components.SwitchRow
import io.github.frado0.rinaproxy.ui.components.ResponsiveContainer
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.ui.theme.SfProFontFamily

/** Upstream DNS presets: the four public resolvers from the prototype. */
private data class DnsPreset(val ip: String, val labelRes: Int)

private val dnsPresets = listOf(
    DnsPreset("1.1.1.1", R.string.dns_preset_cloudflare),
    DnsPreset("1.0.0.1", R.string.dns_preset_cloudflare_secondary),
    DnsPreset("8.8.8.8", R.string.dns_preset_google),
    DnsPreset("9.9.9.9", R.string.dns_preset_quad9),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    onOpenPerAppProxy: () -> Unit,
) {
    val rina = LocalRinaColors.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showDnsSheet by remember { mutableStateOf(false) }
    var showMtuDialog by remember { mutableStateOf(false) }

    val versionInfo = remember {
        runCatching {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION") pInfo.versionCode
            }
            "${pInfo.versionName} ($code)"
        }.getOrDefault("1.0.3")
    }

    ResponsiveContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = contentPadding.calculateTopPadding() + 12.dp)
                .padding(bottom = contentPadding.calculateBottomPadding() + 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = rina.textPrimary,
                modifier = Modifier.padding(start = 4.dp),
            )

            // ── Appearance ─────────────────────────────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RinaSectionLabel(text = stringResource(R.string.settings_appearance))
                RinaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_theme),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = rina.textPrimary,
                        )
                        Text(
                            text = when (settings.themeMode) {
                                ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
                                ThemeMode.PAPER_MONO -> stringResource(R.string.settings_theme_paper_mono)
                                ThemeMode.ONYX_GOLD -> stringResource(R.string.settings_theme_onyx_gold)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = rina.textSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeOptionButton(
                                icon = Icons.Rounded.LightMode,
                                label = stringResource(R.string.theme_name_emerald),
                                selected = rina.isLight,
                                selectedColors = rina.accent to Color.White,
                                onClick = { viewModel.setThemeMode(ThemeMode.PAPER_MONO) },
                                modifier = Modifier.weight(1f),
                            )
                            ThemeOptionButton(
                                icon = Icons.Rounded.DarkMode,
                                label = stringResource(R.string.theme_name_obsidian),
                                selected = !rina.isLight,
                                selectedColors = rina.pillActiveBg to rina.pillActiveFg,
                                onClick = { viewModel.setThemeMode(ThemeMode.ONYX_GOLD) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // ── Network ─────────────────────────────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RinaSectionLabel(text = stringResource(R.string.settings_network))
                RinaCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SettingRow(
                            title = stringResource(R.string.settings_per_app),
                            subtitle = stringResource(settings.routingMode.summaryRes),
                            onClick = onOpenPerAppProxy,
                            trailing = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = rina.sectionLabel,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                        )
                        GroupDivider()
                        SettingRow(
                            title = stringResource(R.string.settings_dns),
                            subtitle = settings.dnsServer,
                            onClick = { showDnsSheet = true },
                            trailing = {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = rina.well,
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_edit),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = SfProFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = rina.sectionLabel,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            },
                        )
                        GroupDivider()
                        SettingRow(
                            title = stringResource(R.string.settings_mtu),
                            subtitle = settings.mtu.toString(),
                            onClick = { showMtuDialog = true },
                            trailing = {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = rina.well,
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_bytes),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = SfProFontFamily,
                                        ),
                                        color = rina.textSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            },
                        )
                        GroupDivider()
                        SwitchRow(
                            title = stringResource(R.string.game_mode),
                            subtitle = stringResource(R.string.game_mode_desc),
                            checked = settings.gameModeEnabled,
                            onCheckedChange = viewModel::setGameModeEnabled,
                        )
                        GroupDivider()
                        SwitchRow(
                            title = stringResource(R.string.auto_recovery),
                            subtitle = stringResource(R.string.auto_recovery_desc),
                            checked = settings.autoRecoveryEnabled,
                            onCheckedChange = viewModel::setAutoRecoveryEnabled,
                        )
                        GroupDivider()
                        SwitchRow(
                            title = stringResource(R.string.settings_bypass_lan),
                            subtitle = stringResource(R.string.settings_bypass_lan_desc),
                            checked = settings.bypassLan,
                            onCheckedChange = viewModel::setBypassLan,
                        )
                        GroupDivider()
                        // The Block IPv6 switch is the inverse of the internal enableIpv6: on = captured into the tunnel and dropped
                        SwitchRow(
                            title = stringResource(R.string.settings_ipv6),
                            subtitle = stringResource(R.string.settings_ipv6_desc),
                            checked = !settings.enableIpv6,
                            onCheckedChange = { viewModel.setEnableIpv6(!it) },
                        )
                        GroupDivider()
                        SwitchRow(
                            title = stringResource(R.string.settings_stop_on_loss),
                            subtitle = stringResource(R.string.settings_stop_on_loss_desc),
                            checked = settings.stopOnNetworkLoss,
                            onCheckedChange = viewModel::setStopOnNetworkLoss,
                        )
                        GroupDivider()
                        SwitchRow(
                            title = stringResource(R.string.settings_auto_start),
                            subtitle = stringResource(R.string.settings_auto_start_desc),
                            checked = settings.autoStart,
                            onCheckedChange = viewModel::setAutoStart,
                        )
                    }
                }
            }

            // ── About ─────────────────────────────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RinaSectionLabel(text = stringResource(R.string.settings_about))
                RinaCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SettingRow(
                            title = stringResource(R.string.settings_about_app_name),
                            subtitle = stringResource(R.string.app_name),
                        )
                        GroupDivider()
                        SettingRow(
                            title = stringResource(R.string.settings_version),
                            subtitle = versionInfo,
                        )
                        GroupDivider()
                        SettingRow(
                            title = stringResource(R.string.settings_author),
                            subtitle = stringResource(R.string.author_name),
                        )
                        GroupDivider()
                        SettingRow(
                            title = stringResource(R.string.settings_reset),
                            titleColor = rina.danger,
                            onClick = viewModel::resetSettings,
                        )
                    }
                }
            }
        }
    }

    // ── Upstream DNS picker bottom sheet ────────────────────────────────────────────────
    if (showDnsSheet) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = { showDnsSheet = false },
            sheetState = sheetState,
            containerColor = rina.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.dns_sheet_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = rina.textPrimary,
                )
                dnsPresets.forEach { preset ->
                    val selected = settings.dnsServer == preset.ip
                    Surface(
                        onClick = {
                            viewModel.setDnsServer(preset.ip)
                            showDnsSheet = false
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) rina.accentSoft else rina.well,
                        border = BorderStroke(
                            1.dp,
                            if (selected) rina.accent.copy(alpha = 0.6f) else rina.wellBorder,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preset.ip,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = SfProFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = rina.textPrimary,
                                )
                                Text(
                                    text = stringResource(preset.labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = rina.textSecondary,
                                )
                            }
                            if (selected) {
                                Text(
                                    text = stringResource(R.string.dns_active),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = rina.accent,
                                )
                            }
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.dns_custom_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = rina.textTertiary,
                )
                CustomDnsField(
                    current = settings.dnsServer,
                    onSave = {
                        viewModel.setDnsServer(it)
                        showDnsSheet = false
                    },
                )
            }
        }
    }

    if (showMtuDialog) {
        TextInputDialog(
            title = stringResource(R.string.settings_mtu),
            initial = settings.mtu.toString(),
            keyboardType = KeyboardType.Number,
            onConfirm = { value ->
                value.trim().toIntOrNull()?.let(viewModel::setMtu)
                showMtuDialog = false
            },
            onDismiss = { showMtuDialog = false },
        )
    }
}

@Composable
private fun GroupDivider() {
    Surface(
        color = LocalRinaColors.current.divider,
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp),
    ) {}
}

@Composable
private fun ThemeOptionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    selectedColors: Pair<Color, Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) selectedColors.first else rina.pillInactiveBg,
        contentColor = if (selected) selectedColors.second else rina.pillInactiveFg,
        border = if (!selected) BorderStroke(1.dp, rina.cardBorder) else null,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun CustomDnsField(
    current: String,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val rina = LocalRinaColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(stringResource(R.string.dns_custom_placeholder)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            onClick = { if (text.isNotBlank()) onSave(text.trim()) },
            shape = RoundedCornerShape(12.dp),
            color = rina.primaryBtnBg,
            contentColor = rina.primaryBtnFg,
        ) {
            Text(
                text = stringResource(R.string.save),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
    // Shows the current value under the input
    Text(
        text = stringResource(R.string.dns_current_value, current),
        style = MaterialTheme.typography.labelSmall,
        color = rina.textTertiary,
    )
}

@Composable
private fun TextInputDialog(
    title: String,
    initial: String,
    keyboardType: KeyboardType,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

private val AppRoutingMode.summaryRes: Int
    get() = when (this) {
        AppRoutingMode.ALL -> R.string.apps_mode_all
        AppRoutingMode.ALLOW -> R.string.apps_mode_allow
        AppRoutingMode.DISALLOW -> R.string.apps_mode_disallow
        AppRoutingMode.PROFILES -> R.string.apps_mode_profiles
    }
