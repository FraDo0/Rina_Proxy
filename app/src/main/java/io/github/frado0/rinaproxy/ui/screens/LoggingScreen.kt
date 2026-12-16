package io.github.frado0.rinaproxy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.South
import androidx.compose.material.icons.rounded.North
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import io.github.frado0.rinaproxy.ui.components.ResponsiveContainer
import io.github.frado0.rinaproxy.ui.components.RinaPill
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.ui.theme.RinaDisplayFontFamily
import io.github.frado0.rinaproxy.ui.theme.RinaMonoFontFamily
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

    val filtered = remember(entries, filter) {
        if (filter.kind == null) entries else entries.filter { it.kind == filter.kind }
    }
    val latestFiltered = rememberUpdatedState(filtered)

    /**
     * Whether the view follows the live tail.
     *
     * Only a user gesture can switch the follow off — never the position of the viewport.
     * A burst of log lines momentarily pushes the newest line out of view, and a position
     * based check would read that as "the user scrolled away" and kill the follow for good.
     */
    val followLive = remember { mutableStateOf(true) }

    /** True while the user drags the list, so the follow does not fight their finger. */
    val userDragging = remember { mutableStateOf(false) }

    // The tail is back in view: resume following
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index
            if (lastVisible == null) null else info.totalItemsCount - 1 - lastVisible
        }.collect { distance ->
            if (distance != null && distance <= 0) followLive.value = true
        }
    }

    // The gesture is over: allow the follow again
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { inProgress ->
            if (!inProgress) userDragging.value = false
        }
    }

    // A user drag that leaves content below the viewport means "let me read the history"
    val nestedScrollConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    userDragging.value = true
                    if (listState.canScrollForward) followLive.value = false
                }
                return Offset.Zero
            }
        }
    }

    // Follow the live tail. collect (not collectLatest) so a flood of lines never cancels a
    // scroll half-way — every jump to the newest line completes before the next one starts.
    LaunchedEffect(listState) {
        snapshotFlow { latestFiltered.value.lastOrNull()?.id }
            .collect { id ->
                if (id != null && followLive.value && !userDragging.value) {
                    listState.scrollToItem(latestFiltered.value.lastIndex)
                }
            }
    }

    // A filter change rebuilds the list, so start again at the live tail
    LaunchedEffect(filter) {
        val list = latestFiltered.value
        if (list.isNotEmpty()) listState.scrollToItem(list.lastIndex)
    }

    ResponsiveContainer {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = contentPadding.calculateTopPadding() + 12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.log_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = RinaDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = rina.textPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.log_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = rina.textSecondary,
                    )
                }
                IconButton(onClick = TunnelLog::clear) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.log_clear),
                        tint = rina.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Live throughput bar with the filter pills tucked between the two counters
            ThroughputBar(
                downloadBytesPerSecond = vpnState.downloadBytesPerSecond,
                uploadBytesPerSecond = vpnState.uploadBytesPerSecond,
                filter = filter,
                onFilterChange = { filter = it },
            )

            Spacer(Modifier.height(10.dp))

            Box(modifier = Modifier.fillMaxSize()) {
                if (filtered.isEmpty()) {
                    EmptyLog(bottomPadding = contentPadding.calculateBottomPadding())
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(nestedScrollConnection),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 2.dp,
                            bottom = contentPadding.calculateBottomPadding() + 8.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filtered, key = { it.id }) { entry -> LogRow(entry) }
                    }
                }

                // Appears only when the view is parked in history, so it never covers the newest logs
                if (!followLive.value && filtered.isNotEmpty()) {
                    FloatingActionButton(
                        onClick = {
                            scope.launch { listState.scrollToItem(filtered.lastIndex) }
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
    filter: LogFilter,
    onFilterChange: (LogFilter) -> Unit,
) {
    val rina = LocalRinaColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = rina.card,
        border = BorderStroke(1.dp, rina.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            // Live rates: download on the left, upload on the right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "↓ ${formatBitrate(downloadBytesPerSecond)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = RinaMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                    ),
                    color = rina.downColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "↑ ${formatBitrate(uploadBytesPerSecond)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = RinaMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                    ),
                    color = rina.upColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                )
            }

            // Filter pills on their own row so each stays wide enough to tap comfortably
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LogFilter.entries.forEach { candidate ->
                    RinaPill(
                        text = stringResource(candidate.labelRes),
                        selected = filter == candidate,
                        onClick = { onFilterChange(candidate) },
                        contentPadding = 6.dp,
                        textStyle = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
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
        else -> rina.textTertiary
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = rina.card,
        border = BorderStroke(1.dp, rina.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = RinaMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = rina.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.packageName ?: kindLabel(entry.kind),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = rina.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = " · ",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = rina.textTertiary,
                    )
                    Text(
                        text = rememberTimestamp(entry.timestampMillis),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = RinaMonoFontFamily,
                            fontSize = 11.sp,
                        ),
                        color = rina.textTertiary,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg,
                    contentColor = badgeFg,
                ) {
                    Text(
                        text = kindLabel(entry.kind),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = RinaMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (entry.status != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = entry.status,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = RinaMonoFontFamily,
                            fontSize = 10.sp,
                        ),
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
            shape = CircleShape,
            color = rina.card,
            border = BorderStroke(1.dp, rina.cardBorder),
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

private fun kindLabel(kind: LogKind): String = when (kind) {
    LogKind.DNS -> "DNS"
    LogKind.CONNECT -> "TCP"
    LogKind.SERVICE -> "VPN"
}

private val LogFilter.labelRes: Int
    get() = when (this) {
        LogFilter.ALL -> R.string.log_filter_all
        LogFilter.DNS -> R.string.log_filter_dns
        LogFilter.CONNECT -> R.string.log_filter_connect
        LogFilter.SERVICE -> R.string.log_filter_service
    }
