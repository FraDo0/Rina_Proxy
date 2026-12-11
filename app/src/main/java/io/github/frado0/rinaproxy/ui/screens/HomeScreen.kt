package io.github.frado0.rinaproxy.ui.screens

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import io.github.frado0.rinaproxy.data.model.ConnectionPreset
import io.github.frado0.rinaproxy.data.model.LimitMode
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import io.github.frado0.rinaproxy.data.model.ThemeMode
import io.github.frado0.rinaproxy.ui.MainViewModel
import io.github.frado0.rinaproxy.ui.components.BrandTile
import io.github.frado0.rinaproxy.ui.components.PowerDial
import io.github.frado0.rinaproxy.ui.components.RinaCard
import io.github.frado0.rinaproxy.ui.components.RinaIconBadge
import io.github.frado0.rinaproxy.ui.components.RinaPill
import io.github.frado0.rinaproxy.ui.components.RinaSwitch
import io.github.frado0.rinaproxy.ui.components.ResponsiveContainer
import io.github.frado0.rinaproxy.ui.components.Sparkline
import io.github.frado0.rinaproxy.ui.components.StatusDot
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.ui.theme.SfProFontFamily
import io.github.frado0.rinaproxy.util.formatDuration
import io.github.frado0.rinaproxy.util.formatSpeed
import io.github.frado0.rinaproxy.vpn.VpnStatus

/** How long a connect attempt may stay unresolved before the UI gives up on it. */
private const val CONNECT_TIMEOUT_MS = 5_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    onToggleConnection: (Boolean) -> Unit,
    onNavigateToProfiles: () -> Unit,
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

    // Read the StateFlow directly every 2 seconds (in step with the service's rate publishing) to sample the download rate
    val sparkHistory = remember { mutableStateListOf<Float>() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            val snapshot = viewModel.vpnState.value
            if (snapshot.status == VpnStatus.CONNECTED) {
                sparkHistory.add(snapshot.downloadBytesPerSecond / 1024f)
                while (sparkHistory.size > 14) sparkHistory.removeAt(0)
            } else {
                sparkHistory.clear()
            }
        }
    }

    val statusLabel = when {
        connected -> stringResource(R.string.home_status_protected)
        connecting -> stringResource(R.string.home_status_handshaking)
        state.status == VpnStatus.ERROR -> stringResource(R.string.status_error)
        else -> stringResource(R.string.home_status_standby)
    }

    ResponsiveContainer {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = contentPadding.calculateTopPadding() + 8.dp)
                    .padding(bottom = contentPadding.calculateBottomPadding() + 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // ── 1. Compact pill header: brand + active node pill + theme toggle ──────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BrandTile()
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        onClick = { showQuickSwitcher = true },
                        shape = CircleShape,
                        color = rina.card,
                        border = BorderStroke(1.dp, rina.cardBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusDot(
                                color = when {
                                    connected -> rina.live
                                    rina.isLight -> Color(0x80059669)
                                    else -> Color(0xFF94A3B8)
                                },
                                pulsing = connected,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = activeProfile?.name ?: stringResource(R.string.home_no_profile),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = rina.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 125.dp),
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = rina.textSecondary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(
                        onClick = {
                            val next = if (rina.isLight) ThemeMode.ONYX_GOLD else ThemeMode.PAPER_MONO
                            viewModel.setThemeMode(next)
                        },
                        shape = CircleShape,
                        color = rina.card,
                        border = BorderStroke(1.dp, rina.cardBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (rina.isLight) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = null,
                                tint = if (rina.isLight) Color(0xFF059669) else Color(0xFF38BDF8),
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(
                                    if (rina.isLight) R.string.theme_name_emerald else R.string.theme_name_obsidian,
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = rina.textPrimary,
                            )
                        }
                    }
                }

                // ── 2. Asymmetric connection hero card: power dial + live telemetry ────────────────────
                RinaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PowerDial(
                                connected = connected,
                                connecting = connecting,
                                hasProfile = activeProfile != null,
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
                            Spacer(Modifier.height(8.dp))
                            StatusBadge(label = statusLabel, connected = connected)
                        }
                        Spacer(Modifier.width(18.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Text(
                                    text = formatDuration(elapsed),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = SfProFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (connected) rina.live else rina.textTertiary,
                                )
                            }

                            Sparkline(
                                history = sparkHistory.toList(),
                                active = connected,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Row(modifier = Modifier.fillMaxWidth()) {
                                HeroMetric(
                                    label = stringResource(R.string.home_download_short),
                                    value = if (connected) formatSpeed(state.downloadBytesPerSecond) else "0 B/s",
                                    modifier = Modifier.weight(1f),
                                )
                                HeroMetric(
                                    label = stringResource(R.string.home_upload_short),
                                    value = if (connected) formatSpeed(state.uploadBytesPerSecond) else "0 B/s",
                                    modifier = Modifier.weight(1f),
                                )
                                HeroMetric(
                                    label = "Ping",
                                    value = when {
                                        state.baselinePingMs > 0 ->
                                            stringResource(R.string.ms_format, state.baselinePingMs.toInt())

                                        state.pingMs > 0 ->
                                            stringResource(R.string.ms_format, state.pingMs.toInt())

                                        else -> "--"
                                    },
                                    accent = connected,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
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
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }

                // ── 3. 2x2 quick-control Bento tiles ────────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BentoToggleTile(
                        icon = Icons.Rounded.SportsEsports,
                        title = stringResource(R.string.game_mode),
                        checked = settings.gameModeEnabled,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { viewModel.setGameModeEnabled(!settings.gameModeEnabled) },
                    )
                    BentoToggleTile(
                        icon = Icons.Rounded.RestartAlt,
                        title = stringResource(R.string.auto_recovery),
                        checked = settings.autoRecoveryEnabled,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { viewModel.setAutoRecoveryEnabled(!settings.autoRecoveryEnabled) },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BentoTile(
                        icon = Icons.Rounded.Shield,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            RinaIconBadge(icon = Icons.Rounded.Shield)
                            RinaSwitch(
                                checked = settings.uploadProtectionEnabled,
                                onCheckedChange = { viewModel.setUploadProtectionEnabled(it) },
                            )
                        }
                        Text(
                            text = stringResource(R.string.traffic_control_title),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = rina.textPrimary,
                            maxLines = 1,
                        )
                    }
                    BentoTile(
                        icon = Icons.Rounded.Bolt,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = {
                            val next = when (settings.autoRefreshMode) {
                                AutoRefreshMode.OFF -> AutoRefreshMode.AGGRESSIVE
                                AutoRefreshMode.AGGRESSIVE -> AutoRefreshMode.MILD
                                AutoRefreshMode.MILD -> AutoRefreshMode.SOFT
                                AutoRefreshMode.SOFT -> AutoRefreshMode.OFF
                            }
                            viewModel.setAutoRefreshMode(next)
                            activeHintText = androidContext.getString(next.hintRes)
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            RinaIconBadge(icon = Icons.Rounded.Bolt)
                            AutoRefreshBadge(mode = settings.autoRefreshMode)
                        }
                        Text(
                            text = stringResource(R.string.refresh_mode_title),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = rina.textPrimary,
                            maxLines = 1,
                        )
                    }
                }

                // ── 4. Optimization Profile: label above, preset pills below ──────────────────────
                RinaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.preset_title),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = rina.sectionLabel,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ConnectionPreset.entries.forEach { preset ->
                                RinaPill(
                                    text = stringResource(preset.labelRes),
                                    selected = settings.connectionPreset == preset,
                                    onClick = { viewModel.setConnectionPreset(preset) },
                                    contentPadding = 8.dp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // ── 5. Traffic Control configuration: visible by default when traffic control is on ─────────
                if (settings.uploadProtectionEnabled) {
                    RinaCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.qos_drawer_title),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = rina.textPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = rina.well,
                                ) {
                                    Text(
                                        text = limitModeLabel(settings.limitMode),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = SfProFontFamily),
                                        color = rina.sectionLabel,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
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

                                val manualEditable = settings.limitMode == LimitMode.MANUAL
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    LimitWellTile(
                                        label = stringResource(
                                            if (settings.limitMode == LimitMode.ADAPTIVE) {
                                                R.string.upload_ceiling
                                            } else {
                                                R.string.upload_limit
                                            },
                                        ),
                                        value = uploadLimitText(settings),
                                        modifier = Modifier.weight(1f),
                                        onClick = if (manualEditable) {
                                            { showUploadCapDialog = true }
                                        } else {
                                            null
                                        },
                                    )
                                    LimitWellTile(
                                        label = stringResource(R.string.download_limit),
                                        value = downloadLimitText(settings),
                                        modifier = Modifier.weight(1f),
                                        onClick = if (manualEditable) {
                                            { showDownloadCapDialog = true }
                                        } else {
                                            null
                                        },
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.fair_queuing),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = rina.textPrimary,
                                        )
                                        Text(
                                            text = stringResource(R.string.fair_queuing_desc),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = rina.textSecondary,
                                        )
                                    }
                                    RinaSwitch(
                                        checked = settings.fairQueuingEnabled,
                                        onCheckedChange = { viewModel.setFairQueuingEnabled(it) },
                                    )
                                }
                            }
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
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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

@Composable
private fun StatusBadge(label: String, connected: Boolean) {
    val rina = LocalRinaColors.current
    Surface(
        shape = CircleShape,
        color = if (connected) rina.liveSoft else rina.well,
        border = BorderStroke(1.dp, if (connected) rina.live.copy(alpha = 0.4f) else rina.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(
                color = if (connected) rina.live else rina.textSecondary,
                pulsing = connected,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (connected) rina.live else rina.textSecondary,
            )
        }
    }
}

@Composable
private fun HeroMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val rina = LocalRinaColors.current
    Column(modifier = modifier) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                letterSpacing = 0.8.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = rina.textTertiary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = SfProFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            ),
            color = if (accent) rina.live else rina.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Generic Bento tile container. */
@Composable
private fun BentoTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val rina = LocalRinaColors.current
    val borderColor = if (highlighted) rina.accent.copy(alpha = 0.5f) else rina.cardBorder
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        shape = RoundedCornerShape(16.dp),
        color = rina.card,
        border = BorderStroke(if (highlighted) 2.dp else 1.dp, borderColor),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            content = content,
        )
    }
}

/** Bento tile with a switch: tapping the whole card also toggles it. */
@Composable
private fun BentoToggleTile(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = rina.card,
        border = BorderStroke(1.dp, rina.cardBorder),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RinaIconBadge(icon = icon)
                RinaSwitch(checked = checked, onCheckedChange = { onClick() })
            }
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = rina.textPrimary,
                    maxLines = 1,
                )
        }
    }
}

@Composable
private fun AutoRefreshBadge(mode: AutoRefreshMode) {
    val rina = LocalRinaColors.current
    val active = mode != AutoRefreshMode.OFF
    Surface(
        shape = CircleShape,
        color = if (active) rina.pillActiveBg else rina.pillInactiveBg,
        border = if (!active) BorderStroke(1.dp, rina.pillInactiveBorder) else null,
    ) {
        Text(
            text = stringResource(mode.labelRes),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (active) rina.pillActiveFg else rina.pillInactiveFg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun LimitWellTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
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
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = rina.sectionLabel,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = SfProFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = rina.textPrimary,
            )
        }
    }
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
        color = if (active) rina.accentSoft else rina.well,
        border = BorderStroke(1.dp, if (active) rina.accent.copy(alpha = 0.6f) else rina.wellBorder),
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
                )
                Text(
                    text = profile.summary,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = SfProFontFamily),
                    color = rina.textSecondary,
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

private val ConnectionPreset.labelRes: Int
    get() = when (this) {
        ConnectionPreset.LOW_LATENCY -> R.string.preset_low_latency
        ConnectionPreset.BALANCED -> R.string.preset_balanced
        ConnectionPreset.STABLE -> R.string.preset_stable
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
