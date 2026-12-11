package io.github.frado0.rinaproxy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.South
import androidx.compose.material.icons.rounded.North
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import io.github.frado0.rinaproxy.R
import io.github.frado0.rinaproxy.ui.components.AppIcon
import io.github.frado0.rinaproxy.ui.components.ResponsiveContainer
import io.github.frado0.rinaproxy.ui.components.RinaPill
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.ui.theme.SfProFontFamily
import io.github.frado0.rinaproxy.util.formatBitrate
import io.github.frado0.rinaproxy.vpn.VpnStateHolder
import io.github.frado0.rinaproxy.vpn.log.LogEntry
import io.github.frado0.rinaproxy.vpn.log.LogKind
import io.github.frado0.rinaproxy.vpn.log.LogLevel
import io.github.frado0.rinaproxy.vpn.log.TunnelLog

/** Log filter tabs. */
private enum class LogFilter(val kind: LogKind?) {
    ALL(null),
    DNS(LogKind.DNS),
    CONNECT(LogKind.CONNECT),
    SERVICE(LogKind.SERVICE),
}

@Composable
fun LoggingScreen(contentPadding: PaddingValues) {
    val rina = LocalRinaColors.current
    val entries by TunnelLog.entries.collectAsStateWithLifecycle()
    val vpnState by VpnStateHolder.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(LogFilter.ALL) }

    // Only auto-follow when the user is already pinned to the bottom; otherwise it would yank away anyone scrolling back
    val isPinnedToBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf true
            last.index >= info.totalItemsCount - 2
        }
    }

    val filtered = remember(entries, filter) {
        if (filter.kind == null) entries else entries.filter { it.kind == filter.kind }
    }

    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty() && isPinnedToBottom) {
            listState.animateScrollToItem(filtered.lastIndex)
        }
    }

    ResponsiveContainer {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(top = contentPadding.calculateTopPadding()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.log_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = rina.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = TunnelLog::clear,
                    shape = RoundedCornerShape(12.dp),
                    color = rina.card,
                    border = androidx.compose.foundation.BorderStroke(1.dp, rina.cardBorder),
                ) {
                    Text(
                        text = stringResource(R.string.log_clear),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = rina.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            ThroughputBar(
                downloadBytesPerSecond = vpnState.downloadBytesPerSecond,
                uploadBytesPerSecond = vpnState.uploadBytesPerSecond,
            )

            // Filter tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LogFilter.entries.forEach { candidate ->
                    RinaPill(
                        text = stringResource(candidate.labelRes),
                        selected = filter == candidate,
                        onClick = { filter = candidate },
                        contentPadding = 10.dp,
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                if (filtered.isEmpty()) {
                    EmptyLog(bottomPadding = contentPadding.calculateBottomPadding())
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = contentPadding.calculateBottomPadding() + 8.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it.id }) { entry -> LogRow(entry) }
                    }
                }

                // Appears only when scrolled back into history, so it never covers the newest logs
                if (!isPinnedToBottom && filtered.isNotEmpty()) {
                    FloatingActionButton(
                        onClick = {
                            scope.launch { listState.animateScrollToItem(filtered.lastIndex) }
                        },
                        containerColor = rina.primaryBtnBg,
                        contentColor = rina.primaryBtnFg,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = contentPadding.calculateBottomPadding() + 12.dp)
                            .size(48.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ArrowDownward,
                            contentDescription = stringResource(R.string.log_scroll_to_bottom),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThroughputBar(
    downloadBytesPerSecond: Long,
    uploadBytesPerSecond: Long,
) {
    val rina = LocalRinaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(color = rina.well, shape = RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.South,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (rina.isLight) Color(0xFF0F766E) else Color(0xFF34D399),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = formatBitrate(downloadBytesPerSecond),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = SfProFontFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (rina.isLight) Color(0xFF0F766E) else Color(0xFF34D399),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatBitrate(uploadBytesPerSecond),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = SfProFontFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (rina.isLight) Color(0xFF0F766E) else Color(0xFF38BDF8),
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Rounded.North,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (rina.isLight) Color(0xFF0F766E) else Color(0xFF38BDF8),
            )
        }
    }
}

@Composable
private fun LogRow(entry: LogEntry) {
    val rina = LocalRinaColors.current
    val (badgeBg, badgeFg) = when (entry.kind) {
        LogKind.DNS ->
            if (rina.isLight) Color(0x1A0F766E) to Color(0xFF0F766E)
            else Color(0x2638BDF8) to Color(0xFF7DD3FC)

        LogKind.CONNECT ->
            if (rina.isLight) Color(0x1A059669) to Color(0xFF047857)
            else Color(0x2634D399) to Color(0xFF6EE7B7)

        LogKind.SERVICE -> rina.well to rina.textSecondary
    }
    val statusColor = when (entry.level) {
        LogLevel.FAILURE -> rina.danger
        LogLevel.SUCCESS -> rina.accent
        else -> rina.textSecondary
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = rina.card,
        border = androidx.compose.foundation.BorderStroke(1.dp, rina.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg,
                    contentColor = badgeFg,
                ) {
                    Text(
                        text = when (entry.kind) {
                            LogKind.DNS -> "DNS"
                            LogKind.CONNECT -> "TCP"
                            LogKind.SERVICE -> "VPN"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = SfProFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = rina.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = rememberTimestamp(entry.timestampMillis),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = SfProFontFamily),
                    color = rina.textTertiary,
                )
            }
            if (entry.status != null || entry.packageName != null) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    entry.packageName?.let { pkg ->
                        AppIcon(packageName = pkg, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = pkg,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = SfProFontFamily),
                            color = rina.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } ?: Spacer(Modifier.weight(1f))
                    entry.status?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = statusColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLog(bottomPadding: Dp) {
    val rina = LocalRinaColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 48.dp)
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = rina.card,
            border = androidx.compose.foundation.BorderStroke(1.dp, rina.cardBorder),
        ) {
            Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.North,
                    contentDescription = null,
                    tint = rina.textTertiary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.log_empty),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = rina.textPrimary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.log_empty_hint),
            style = MaterialTheme.typography.bodySmall,
            color = rina.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun rememberTimestamp(millis: Long): String {
    // SimpleDateFormat is not thread-safe, but this only runs during composition (main thread)
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    return remember(millis) { formatter.format(Date(millis)) }
}

private val LogFilter.labelRes: Int
    get() = when (this) {
        LogFilter.ALL -> R.string.log_filter_all
        LogFilter.DNS -> R.string.log_filter_dns
        LogFilter.CONNECT -> R.string.log_filter_connect
        LogFilter.SERVICE -> R.string.log_filter_service
    }
