package com.myair.manager.ui.signal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myair.manager.domain.model.PingLogEntry
import com.myair.manager.domain.model.RadioCellMetrics
import com.myair.manager.domain.model.SignalMetricRating
import com.myair.manager.domain.model.SignalQuality
import com.myair.manager.domain.model.SignalSnapshot
import com.myair.manager.ui.common.Formatters
import com.myair.manager.ui.theme.StatusConnected
import com.myair.manager.ui.theme.StatusFair
import com.myair.manager.ui.theme.StatusFiveG
import com.myair.manager.ui.theme.StatusPoor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignalScreen(
    viewModel: SignalViewModel,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.startPolling()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopPolling()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) onSessionExpired()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            title = {
                Column {
                    Text(
                        text = "Signal Monitoring",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    val sub = state.snapshot?.let {
                        "${it.networkTypeLabel ?: Formatters.UNAVAILABLE} • Band ${it.activeBand ?: Formatters.UNAVAILABLE}"
                    } ?: "Metrik RF & Histori"
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = viewModel::refreshNow,
                    enabled = !state.isRefreshing
                ) {
                    if (state.isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(imageVector = Icons.Rounded.Refresh, contentDescription = "Muat ulang")
                    }
                }
            }
        )

        if (state.isInitialLoading && state.snapshot == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }

        val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = navBottomInset + 108.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                AnimatedVisibility(visible = state.errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::refreshNow) {
                                Text("Coba Lagi")
                            }
                        }
                    }
                }
            }

            state.snapshot?.let { snap ->
                item { SignalQualityHeroCard(snap) }

                snap.nr5g?.let { nr ->
                    item { RadioMetricsCard(title = "Detail Sel 5G NR", metrics = nr) }
                }

                snap.lte?.let { lte ->
                    item { RadioMetricsCard(title = "Detail Sel 4G LTE", metrics = lte) }
                }

                if (snap.nr5g == null && snap.lte == null) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Data seluler LTE/NR belum tersedia.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                }
            }

            item {
                LivePingLogCard(
                    logs = state.pingLogs,
                    isPaused = state.isPingPaused,
                    onTogglePause = viewModel::togglePingPause,
                    onClear = viewModel::clearPingLog
                )
            }

            item {
                SignalHistoryChartCard(
                    selectedRange = state.selectedRange,
                    selectedMetric = state.selectedMetric,
                    points = state.chartPoints,
                    totalSamples = state.totalSamplesInWindow,
                    connectedRatioPercent = state.connectedRatioPercent,
                    onSelectRange = viewModel::selectRange,
                    onSelectMetric = viewModel::selectMetric,
                    onClearHistory = viewModel::clearHistory
                )
            }
        }
    }
}

@Composable
private fun SignalQualityHeroCard(snapshot: SignalSnapshot) {
    val qualityColor = when (snapshot.signalQuality) {
        SignalQuality.EXCELLENT, SignalQuality.GOOD -> StatusConnected
        SignalQuality.FAIR -> StatusFair
        SignalQuality.POOR -> StatusPoor
        SignalQuality.UNAVAILABLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val strengthProgress = when (snapshot.signalQuality) {
        SignalQuality.EXCELLENT -> 1.0f
        SignalQuality.GOOD -> 0.75f
        SignalQuality.FAIR -> 0.50f
        SignalQuality.POOR -> 0.25f
        SignalQuality.UNAVAILABLE -> 0.0f
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CellTower,
                        contentDescription = null,
                        tint = qualityColor
                    )
                    Column {
                        Text(
                            text = snapshot.networkTypeLabel ?: Formatters.UNAVAILABLE,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Mode: ${snapshot.netSelect ?: Formatters.UNAVAILABLE}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    color = qualityColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = Formatters.signalQualityLabel(snapshot.signalQuality),
                        color = qualityColor,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { strengthProgress },
                color = qualityColor,
                trackColor = qualityColor.copy(alpha = 0.15f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
            )

            // 2x2 grid showing RSRP, RSRQ, SINR, RSSI each with its own Bagus / Cukup / Buruk badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RfMetricTile(
                    label = "RSRP",
                    value = snapshot.primaryRsrpDbm?.let { "$it dBm" } ?: Formatters.UNAVAILABLE,
                    rating = SignalMetricRating.fromRsrp(snapshot.primaryRsrpDbm),
                    modifier = Modifier.weight(1f)
                )
                RfMetricTile(
                    label = "RSRQ",
                    value = snapshot.primaryRsrqDb?.let { "$it dB" } ?: Formatters.UNAVAILABLE,
                    rating = SignalMetricRating.fromRsrq(snapshot.primaryRsrqDb),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RfMetricTile(
                    label = "SINR",
                    value = snapshot.primarySinrDb?.let { "$it dB" } ?: Formatters.UNAVAILABLE,
                    rating = SignalMetricRating.fromSinr(snapshot.primarySinrDb),
                    modifier = Modifier.weight(1f)
                )
                RfMetricTile(
                    label = "RSSI",
                    value = snapshot.primaryRssiDbm?.let { "$it dBm" } ?: Formatters.UNAVAILABLE,
                    rating = SignalMetricRating.fromRssi(snapshot.primaryRssiDbm),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun RfMetricTile(
    label: String,
    value: String,
    rating: SignalMetricRating,
    modifier: Modifier = Modifier
) {
    val badgeColor = ratingColor(rating)
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
                RatingChip(rating = rating)
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = if (rating == SignalMetricRating.UNAVAILABLE) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    badgeColor
                }
            )
        }
    }
}

@Composable
private fun RadioMetricsCard(
    title: String,
    metrics: RadioCellMetrics
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    color = StatusFiveG.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = buildString {
                            append(metrics.band ?: Formatters.UNAVAILABLE)
                            metrics.bandwidthMhz?.let { append(" • $it MHz") }
                        },
                        color = StatusFiveG,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Keep 5G NR card focused strictly on cell parameters (RSRP/RSRQ/SINR/RSSI are shown in the summary card above)
            if (metrics.technologyLabel != "5G NR") {
                RatedMetricLine(
                    label = "RSRP",
                    value = metrics.rsrpDbm?.let { "$it dBm" } ?: Formatters.UNAVAILABLE,
                    rating = SignalMetricRating.fromRsrp(metrics.rsrpDbm)
                )
                RatedMetricLine(
                    label = "RSRQ",
                    value = metrics.rsrqDb?.let { "$it dB" } ?: Formatters.UNAVAILABLE,
                    rating = SignalMetricRating.fromRsrq(metrics.rsrqDb)
                )
                RatedMetricLine(
                    label = "SINR",
                    value = metrics.sinrDb?.let { "$it dB" } ?: Formatters.UNAVAILABLE,
                    rating = SignalMetricRating.fromSinr(metrics.sinrDb)
                )
                RatedMetricLine(
                    label = "RSSI",
                    value = metrics.rssiDbm?.let { "$it dBm" } ?: Formatters.UNAVAILABLE,
                    rating = SignalMetricRating.fromRssi(metrics.rssiDbm)
                )
            }
            MetricLine("Band", metrics.band ?: Formatters.UNAVAILABLE)
            MetricLine("Bandwidth", metrics.bandwidthMhz?.let { "$it MHz" } ?: Formatters.UNAVAILABLE)
            MetricLine("PCI", metrics.pci?.toString() ?: Formatters.UNAVAILABLE)
            MetricLine("Cell ID", metrics.cellId ?: Formatters.UNAVAILABLE)
            MetricLine(
                if (metrics.technologyLabel.contains("5G")) "NR-ARFCN" else "EARFCN",
                metrics.arfcn?.toString() ?: Formatters.UNAVAILABLE
            )
        }
    }
}

@Composable
private fun LivePingLogCard(
    logs: List<PingLogEntry>,
    isPaused: Boolean,
    onTogglePause: () -> Unit,
    onClear: () -> Unit
) {
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val validRtts = logs.mapNotNull { it.latencyMs }
    val latestMs = logs.firstOrNull()?.latencyMs
    val avgMs = if (validRtts.isNotEmpty()) validRtts.average().toLong() else null
    val minMs = validRtts.minOrNull()
    val maxMs = validRtts.maxOrNull()
    val lossPct = if (logs.isNotEmpty()) {
        val lost = logs.count { it.latencyMs == null }
        (lost * 100) / logs.size
    } else {
        0
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Log Ping 1.1.1.1",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isPaused) StatusFair else StatusConnected)
                            )
                            Text(
                                text = if (isPaused) "Dijeda" else "LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPaused) StatusFair else StatusConnected,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Interval 1 detik • TCP RTT 1.1.1.1:53",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row {
                    IconButton(onClick = onTogglePause) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (isPaused) "Lanjutkan ping" else "Jeda ping"
                        )
                    }
                    IconButton(onClick = onClear, enabled = logs.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Bersihkan log ping"
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PingSummaryStat("Terakhir", latestMs?.let { "$it ms" } ?: if (logs.isNotEmpty()) "RTO" else "-")
                PingSummaryStat("Rata-rata", avgMs?.let { "$it ms" } ?: "-")
                PingSummaryStat("Min / Maks", if (minMs != null && maxMs != null) "$minMs / $maxMs" else "-")
                PingSummaryStat(
                    "Loss",
                    if (logs.isNotEmpty()) "$lossPct%" else "-",
                    valueColor = when {
                        logs.isEmpty() -> MaterialTheme.colorScheme.onSurface
                        lossPct == 0 -> StatusConnected
                        lossPct < 20 -> StatusFair
                        else -> StatusPoor
                    }
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 152.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (logs.isEmpty()) {
                        Text(
                            text = "Memulai ping real-time ke 1.1.1.1...",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        logs.take(6).forEach { entry ->
                            val ts = timeFormatter.format(Date(entry.timestampMillis))
                            val rating = SignalMetricRating.fromPingMs(entry.latencyMs)
                            val color = ratingColor(rating)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "[$ts] ${entry.targetHost}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = entry.latencyMs?.let { "${it} ms" } ?: "Timeout",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = color
                                    )
                                    RatingChip(
                                        rating = rating,
                                        overrideLabel = if (entry.latencyMs == null) "RTO" else null
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PingSummaryStat(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

@Composable
private fun RatedMetricLine(
    label: String,
    value: String,
    rating: SignalMetricRating
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            RatingChip(rating = rating)
        }
    }
}

@Composable
private fun RatingChip(
    rating: SignalMetricRating,
    overrideLabel: String? = null
) {
    val color = ratingColor(rating)
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = overrideLabel ?: rating.label,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ratingColor(rating: SignalMetricRating): Color = when (rating) {
    SignalMetricRating.BAGUS -> StatusConnected
    SignalMetricRating.CUKUP -> StatusFair
    SignalMetricRating.BURUK -> StatusPoor
    SignalMetricRating.UNAVAILABLE -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun MetricLine(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = valueColor
        )
    }
}
