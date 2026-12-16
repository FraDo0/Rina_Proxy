package io.github.frado0.rinaproxy.ui.screens

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import io.github.frado0.rinaproxy.R
import io.github.frado0.rinaproxy.data.model.AppSettings
import io.github.frado0.rinaproxy.data.model.AutoRefreshMode
import io.github.frado0.rinaproxy.data.model.LimitMode
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import io.github.frado0.rinaproxy.data.model.ThemeMode
import io.github.frado0.rinaproxy.ui.MainViewModel
import io.github.frado0.rinaproxy.ui.components.MultiLineSparkline
import io.github.frado0.rinaproxy.ui.components.PowerCore
import io.github.frado0.rinaproxy.ui.components.ResponsiveContainer
import io.github.frado0.rinaproxy.ui.components.RinaCard
import io.github.frado0.rinaproxy.ui.components.RinaIconCircleButton
import io.github.frado0.rinaproxy.ui.components.RinaPill
import io.github.frado0.rinaproxy.ui.components.RinaSwitch
import io.github.frado0.rinaproxy.ui.components.RinaToggleChip
import io.github.frado0.rinaproxy.ui.components.RinaWellTile
import io.github.frado0.rinaproxy.ui.components.StatusDot
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.ui.theme.RinaDisplayFontFamily
import io.github.frado0.rinaproxy.ui.theme.RinaMonoFontFamily
import io.github.frado0.rinaproxy.util.formatDuration
import io.github.frado0.rinaproxy.util.formatSpeed
import io.github.frado0.rinaproxy.vpn.VpnStatus

/** How long a connect attempt may stay unresolved before the UI gives up on it. */
private const val CONNECT_TIMEOUT_MS = 5_000L

/** Number of samples kept for the traffic graph. */
private const val SPARK_SAMPLES = 24

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    onToggleConnection: (Boolean) -> Unit,
    onNavigateToProfiles: () -> Unit,
    onNavigateToPerApp: () -> Unit,
) {
    val rina = LocalRinaColors.current
    val androidContext = LocalContext.current
    val state by viewModel.vpnState.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var showUploadCapDialog by remember { mutableStateOf(false) }
    var showDownloadCapDialog by remember { mutableStateOf(false) }
    var showQuickSwitcher by remember { mutableStateOf(false) }
    var activeHintText by remember { mutableStateOf<String?>(null) }
    // True from the moment connect is requested until it succeeds, errors out, or times out
    var pendingConnect by remember { mutableStateOf(false) }
    var connectRequestedAt by remember { mutableLongStateOf(0L) }

    val connected = state.status == VpnStatus.CONNECTED
    // Show "connecting" optimistically from the tap, not only once the service reports it
    val connecting = !connected && (state.status == VpnStatus.CONNECTING || pendingConnect)

    LaunchedEffect(activeHintText) {
        if (activeHintText != null) {
            delay(1600L)
            activeHintText = null
        }
    }

    // Deem a connect attempt unable to connect after the timeout: revert the button and stop the service
    LaunchedEffect(pendingConnect, state.status) {
        if (!pendingConnect) return@LaunchedEffect
        if (state.status == VpnStatus.CONNECTED || state.status == VpnStatus.ERROR) {
            pendingConnect = false
            return@LaunchedEffect
        }
        val remaining = CONNECT_TIMEOUT_MS - (SystemClock.elapsedRealtime() - connectRequestedAt)
        if (remaining <= 0L) {
            pendingConnect = false
            onToggleConnection(true)
            return@LaunchedEffect
        }
        delay(remaining)
        if (state.status != VpnStatus.CONNECTED) {
            pendingConnect = false
            onToggleConnection(true)
        }
    }

    // Session timer
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state.connectedSince) {
        if (state.connectedSince == 0L) {
            elapsed = 0L
        } else {
            while (true) {
                elapsed = SystemClock.elapsedRealtime() - state.connectedSince
                delay(1000)
            }
        }
    }

    // Sample the StateFlow faster than the service publishes rates (1s) so the graph can
    // never beat against the publisher — two equal-period timers lock phase and stall.
    val sparkDown = remember { mutableStateListOf<Float>() }
    val sparkUp = remember { mutableStateListOf<Float>() }
    val sparkPing = remember { mutableStateListOf<Float>() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            val snapshot = viewModel.vpnState.value
            if (snapshot.status == VpnStatus.CONNECTED) {
                sparkDown.add(snapshot.downloadBytesPerSecond / 1024f)
                sparkUp.add(snapshot.uploadBytesPerSecond / 1024f)
                val ping = if (snapshot.baselinePingMs > 0) {
                    snapshot.baselinePingMs.toFloat()
                } else {
                    snapshot.pingMs.toFloat().coerceAtLeast(0f)
                }
                sparkPing.add(ping)
                while (sparkDown.size > SPARK_SAMPLES) {
                    sparkDown.removeAt(0)
                    sparkUp.removeAt(0)
                    sparkPing.removeAt(0)
                }
            } else {
                sparkDown.clear()
                sparkUp.clear()
                sparkPing.clear()
            }
        }
    }

    ResponsiveContainer {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = contentPadding.calculateTopPadding() + 12.dp)
                    .padding(bottom = contentPadding.calculateBottomPadding() + 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // ── 1. Icon-first header: node switcher (left) + theme toggle (right) ────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    RinaIconCircleButton(
                        icon = Icons.Rounded.Dns,
                        contentDescription = stringResource(R.string.home_switch_node),
                        onClick = { showQuickSwitcher = true },
                        badgeColor = when {
                            connected -> rina.coreActiveBg
                            rina.isLight -> Color(0x8094A3B8)
                            else -> Color(0xFF64748B)
                        },
                        badgePulsing = connected,
                    )
                    RinaIconCircleButton(
                        icon = if (rina.isLight) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = stringResource(R.string.home_toggle_theme),
                        onClick = {
                            val next = if (rina.isLight) ThemeMode.ONYX_GOLD else ThemeMode.PAPER_MONO
                            viewModel.setThemeMode(next)
                        },
                        tint = rina.sectionLabel,
                    )
                }

                // ── 2. Centered hero power core ────────────────────────────────────────────────────────
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PowerCore(
                        connected = connected,
                        connecting = connecting,
                        label = when {
                            connecting -> stringResource(R.string.home_core_linking)
                            connected -> stringResource(R.string.home_core_active)
                            else -> stringResource(R.string.home_core_connect)
                        },
                        onClick = {
                            if (activeProfile == null) {
                                onNavigateToProfiles()
                            } else if (state.isActive) {
                                pendingConnect = false
                                onToggleConnection(true)
                            } else {
                                pendingConnect = true
                                connectRequestedAt = SystemClock.elapsedRealtime()
                                onToggleConnection(false)
                            }
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = when {
                            connecting -> stringResource(R.string.home_established)
                            connected -> stringResource(R.string.status_connected)
                            else -> stringResource(R.string.home_core_connect)
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = RinaDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = rina.textPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (connected) {
                            "${formatDuration(elapsed)} · ${activeProfile?.host}:${activeProfile?.port}"
                        } else {
                            "${activeProfile?.host}:${activeProfile?.port}"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = RinaMonoFontFamily,
                            fontSize = 12.sp,
                        ),
                        color = rina.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (state.status == VpnStatus.ERROR && state.errorMessage != null) {
                    RinaCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        borderColor = Color.Transparent,
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }

                // ── 3. Unified live telemetry strip ────────────────────────────────────────────────────
                RinaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            TelemetryMetric(
                                label = stringResource(R.string.home_download_short),
                                value = if (connected) formatSpeed(state.downloadBytesPerSecond) else "0 B/s",
                                accent = rina.downColor,
                                modifier = Modifier.weight(1f),
                            )
                            MetricDivider()
                            TelemetryMetric(
                                label = stringResource(R.string.home_upload_short),
                                value = if (connected) formatSpeed(state.uploadBytesPerSecond) else "0 B/s",
                                accent = rina.upColor,
                                modifier = Modifier.weight(1f),
                            )
                            MetricDivider()
                            TelemetryMetric(
                                label = stringResource(R.string.home_ping_short),
                                value = when {
                                    state.baselinePingMs > 0 ->
                                        stringResource(R.string.ms_format, state.baselinePingMs.toInt())

                                    state.pingMs > 0 ->
                                        stringResource(R.string.ms_format, state.pingMs.toInt())

                                    else -> "--"
                                },
                                accent = if (connected) rina.pingColor else rina.textTertiary,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        MultiLineSparkline(
                            down = sparkDown.toList(),
                            up = sparkUp.toList(),
                            ping = sparkPing.toList(),
                            active = connected,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // ── 4. Featherweight toggle chips ──────────────────────────────────────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RinaToggleChip(
                        label = stringResource(R.string.home_chip_game),
                        checked = settings.gameModeEnabled,
                        onClick = { viewModel.setGameModeEnabled(!settings.gameModeEnabled) },
                        modifier = Modifier.weight(1f),
                    )
                    RinaToggleChip(
                        label = stringResource(R.string.home_chip_recovery),
                        checked = settings.autoRecoveryEnabled,
                        onClick = { viewModel.setAutoRecoveryEnabled(!settings.autoRecoveryEnabled) },
                        modifier = Modifier.weight(1f),
                    )
                    RinaToggleChip(
                        label = stringResource(R.string.home_chip_qos),
                        checked = settings.uploadProtectionEnabled,
                        onClick = { viewModel.setUploadProtectionEnabled(!settings.uploadProtectionEnabled) },
                        modifier = Modifier.weight(1f),
                    )
                }

                // ── 5. Tuning & shaping ────────────────────────────────────────────────────────────────
                RinaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Traffic control mode
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LimitMode.entries.forEach { mode ->
                                RinaPill(
                                    text = limitModeLabel(mode),
                                    selected = settings.limitMode == mode,
                                    onClick = { viewModel.setLimitMode(mode) },
                                    contentPadding = 6.dp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        // Upload ceiling / download limit wells
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RinaWellTile(
                                label = stringResource(R.string.upload_ceiling),
                                value = uploadLimitText(settings),
                                onClick = if (settings.limitMode == LimitMode.MANUAL) {
                                    { showUploadCapDialog = true }
                                } else {
                                    null
                                },
                                modifier = Modifier.weight(1f),
                            )
                            RinaWellTile(
                                label = stringResource(R.string.download_limit),
                                value = downloadLimitText(settings),
                                onClick = if (settings.limitMode == LimitMode.MANUAL) {
                                    { showDownloadCapDialog = true }
                                } else {
                                    null
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Fair queuing
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.fair_queuing),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = rina.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            RinaSwitch(
                                checked = settings.fairQueuingEnabled,
                                onCheckedChange = { viewModel.setFairQueuingEnabled(it) },
                            )
                        }

                        // Auto refresh + per-app routing shortcuts
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.home_refresh_prefix,
                                    stringResource(settings.autoRefreshMode.labelRes),
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = rina.sectionLabel,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp)
                                    .clickable {
                                        val next = when (settings.autoRefreshMode) {
                                            AutoRefreshMode.OFF -> AutoRefreshMode.AGGRESSIVE
                                            AutoRefreshMode.AGGRESSIVE -> AutoRefreshMode.MILD
                                            AutoRefreshMode.MILD -> AutoRefreshMode.SOFT
                                            AutoRefreshMode.SOFT -> AutoRefreshMode.OFF
                                        }
                                        viewModel.setAutoRefreshMode(next)
                                        activeHintText = androidContext.getString(next.hintRes)
                                    },
                            )
                            Text(
                                text = stringResource(R.string.home_per_app_routing),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = rina.textSecondary,
                                modifier = Modifier
                                    .padding(vertical = 4.dp)
                                    .clickable { onNavigateToPerApp() },
                            )
                        }
                    }
                }

            }

            // ── Bottom hint pill (auto-dismisses after 1.6s, not clickable) ──────────────────────────
            val hintMessage = activeHintText
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedVisibility(
                    visible = hintMessage != null,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = rina.dockBg,
                        border = BorderStroke(1.dp, rina.dockBorder),
                        shadowElevation = 8.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusDot(color = rina.accent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = hintMessage.orEmpty(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = rina.textPrimary,
                            )
                        }
                    }
                }
            }
        }
    }

    // ── Quick node-switcher bottom sheet ─────────────────────────────────────────────────
    if (showQuickSwitcher) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = { showQuickSwitcher = false },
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
                    text = stringResource(R.string.home_switch_node),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = RinaDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = rina.textPrimary,
                )
                profiles.forEach { profile ->
                    QuickProfileRow(
                        profile = profile,
                        active = profile.id == activeProfile?.id,
                        onClick = {
                            viewModel.selectProfile(profile.id)
                            showQuickSwitcher = false
                        },
                    )
                }
                Surface(
                    onClick = {
                        showQuickSwitcher = false
                        onNavigateToProfiles()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, rina.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.home_manage_profiles),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = rina.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                    )
                }
            }
        }
    }

    // ── Manual rate limit dialogs (preserving precise input) ────────────────────────────────────────
    if (showUploadCapDialog) {
        val currentKbps = if (settings.uploadLimitBytes > 0) settings.uploadLimitBytes / 1024L else 700L
        var text by remember { mutableStateOf(currentKbps.toString()) }
        AlertDialog(
            onDismissRequest = { showUploadCapDialog = false },
            title = { Text(stringResource(R.string.upload_limit)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.limit_input_hint_upload),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.filter { char -> char.isDigit() } },
                        label = { Text(stringResource(R.string.limit_input_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val limitKbps = text.toLongOrNull()?.coerceIn(0L, 102400L) ?: 700L
                        viewModel.setUploadLimitBytes(limitKbps * 1024L)
                        showUploadCapDialog = false
                    },
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUploadCapDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showDownloadCapDialog) {
        val currentKbps = if (settings.downloadLimitBytes > 0) settings.downloadLimitBytes / 1024L else 0L
        var text by remember { mutableStateOf(currentKbps.toString()) }
        AlertDialog(
            onDismissRequest = { showDownloadCapDialog = false },
            title = { Text(stringResource(R.string.download_limit)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.limit_input_hint_download),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.filter { char -> char.isDigit() } },
                        label = { Text(stringResource(R.string.limit_input_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val limitKbps = text.toLongOrNull()?.coerceIn(0L, 102400L) ?: 0L
                        viewModel.setDownloadLimitBytes(limitKbps * 1024L)
                        showDownloadCapDialog = false
                    },
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadCapDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

/** One column of the live telemetry strip: an uppercase caption with a colour dot, then the value. */
@Composable
private fun TelemetryMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color = accent, shape = CircleShape),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                ),
                color = rina.textTertiary,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = RinaMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Hairline separator between two telemetry columns. */
@Composable
private fun MetricDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(28.dp)
            .background(color = LocalRinaColors.current.divider),
    )
}

@Composable
private fun QuickProfileRow(
    profile: ProxyProfile,
    active: Boolean,
    onClick: () -> Unit,
) {
    val rina = LocalRinaColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (active) rina.activeCardBg else rina.well,
        border = BorderStroke(1.dp, if (active) rina.activeCardBorder else rina.wellBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.name.ifBlank { profile.host },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = rina.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = profile.summary,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = RinaMonoFontFamily,
                        fontSize = 11.sp,
                    ),
                    color = rina.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (active) {
                Text(
                    text = stringResource(R.string.profile_in_use),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = rina.accent,
                )
            }
        }
    }
}

// ── Pure helper functions ────────────────────────────────────────────────────────────────

@Composable
private fun uploadLimitText(settings: AppSettings): String = when (settings.limitMode) {
    LimitMode.ADAPTIVE -> "100 KB/s"
    LimitMode.UNLIMITED -> stringResource(R.string.unlimited_label)
    LimitMode.MANUAL -> if (settings.uploadLimitBytes > 0) {
        "${settings.uploadLimitBytes / 1024} KB/s"
    } else {
        stringResource(R.string.unlimited_label)
    }
}

@Composable
private fun downloadLimitText(settings: AppSettings): String = when (settings.limitMode) {
    LimitMode.ADAPTIVE, LimitMode.UNLIMITED -> stringResource(R.string.unlimited_label)
    LimitMode.MANUAL -> if (settings.downloadLimitBytes > 0) {
        "${settings.downloadLimitBytes / 1024} KB/s"
    } else {
        stringResource(R.string.unlimited_label)
    }
}

@Composable
private fun limitModeLabel(mode: LimitMode): String = when (mode) {
    LimitMode.ADAPTIVE -> stringResource(R.string.mode_adaptive)
    LimitMode.UNLIMITED -> stringResource(R.string.mode_unlimited)
    LimitMode.MANUAL -> stringResource(R.string.mode_manual)
}

private val AutoRefreshMode.labelRes: Int
    get() = when (this) {
        AutoRefreshMode.OFF -> R.string.refresh_mode_off
        AutoRefreshMode.AGGRESSIVE -> R.string.refresh_mode_aggressive
        AutoRefreshMode.MILD -> R.string.refresh_mode_mild
        AutoRefreshMode.SOFT -> R.string.refresh_mode_soft
    }

private val AutoRefreshMode.hintRes: Int
    get() = when (this) {
        AutoRefreshMode.OFF -> R.string.refresh_hint_off
        AutoRefreshMode.AGGRESSIVE -> R.string.refresh_hint_aggressive
        AutoRefreshMode.MILD -> R.string.refresh_hint_mild
        AutoRefreshMode.SOFT -> R.string.refresh_hint_soft
    }

