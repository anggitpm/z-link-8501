package com.myair.manager.ui.tools

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myair.manager.domain.model.DashboardSnapshot
import com.myair.manager.domain.model.DiagnosticCheckItem
import com.myair.manager.domain.model.DiagnosticReport
import com.myair.manager.domain.model.DiagnosticStatus
import com.myair.manager.domain.model.ModemControlInfo
import com.myair.manager.domain.model.SpeedTestProgress
import com.myair.manager.domain.model.SpeedTestStage
import com.myair.manager.ui.common.Formatters
import com.myair.manager.ui.theme.StatusConnected
import com.myair.manager.ui.theme.StatusFair
import com.myair.manager.ui.theme.StatusPoor
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    viewModel: ToolsViewModel,
    dashboardSnapshot: DashboardSnapshot?,
    onOpenWifiManagement: () -> Unit,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) {
            onSessionExpired()
        }
    }

    state.pendingAction?.let { action ->
        ModemActionConfirmDialog(
            action = action,
            onConfirm = viewModel::confirmModemAction,
            onDismiss = viewModel::dismissModemAction
        )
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
                        text = "Tools & Modem Control",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Speed Test, Diagnostik & Kontrol Modem",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )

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
                Card(
                    onClick = onOpenWifiManagement,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Wifi,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Wi-Fi Management",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Atur SSID, password, channel, bandwidth & daya 2.4/5 GHz",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = onOpenWifiManagement) {
                            Text("Kelola")
                        }
                    }
                }
            }

            item {
                SpeedTestCard(
                    progress = state.speedTest,
                    onStart = viewModel::startSpeedTest,
                    onCancel = viewModel::cancelSpeedTest
                )
            }

            item {
                DiagnosticCenterCard(
                    report = state.diagnosticReport,
                    isRunning = state.isRunningDiagnostics,
                    onRunDiagnostics = viewModel::runDiagnostics
                )
            }

            item {
                ModemControlCard(
                    info = state.modemControlInfo,
                    isLoadingInfo = state.isLoadingControlInfo,
                    isExecutingAction = state.isExecutingAction,
                    statusMessage = state.actionStatusMessage,
                    errorMessage = state.actionErrorMessage,
                    onRefreshInfo = viewModel::refreshModemControlInfo,
                    onRequestAction = viewModel::requestModemAction
                )
            }

            if (dashboardSnapshot != null) {
                item {
                    NetworkInformationSummaryCard(snapshot = dashboardSnapshot)
                }
            }
        }
    }
}

@Composable
private fun SpeedTestCard(
    progress: SpeedTestProgress,
    onStart: () -> Unit,
    onCancel: () -> Unit
) {
    val isRunning = progress.stage == SpeedTestStage.PING ||
        progress.stage == SpeedTestStage.DOWNLOAD ||
        progress.stage == SpeedTestStage.UPLOAD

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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Speed Test",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = progress.serverLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isRunning) {
                LinearProgressIndicator(
                    progress = { progress.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                )
                Text(
                    text = when (progress.stage) {
                        SpeedTestStage.PING -> "Mengukur ping & jitter..."
                        SpeedTestStage.DOWNLOAD -> "Mengukur kecepatan download..."
                        SpeedTestStage.UPLOAD -> "Mengukur kecepatan upload..."
                        SpeedTestStage.IDLE,
                        SpeedTestStage.COMPLETED,
                        SpeedTestStage.FAILED -> ""
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SpeedMetricBox(
                    label = "Download",
                    value = progress.downloadMbps?.let { String.format(Locale.US, "%.2f Mbps", it) } ?: "-",
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                SpeedMetricBox(
                    label = "Upload",
                    value = progress.uploadMbps?.let { String.format(Locale.US, "%.2f Mbps", it) } ?: "-",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SpeedMetricBox(
                    label = "Ping",
                    value = progress.pingMs?.let { "$it ms" } ?: "-",
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                SpeedMetricBox(
                    label = "Jitter",
                    value = progress.jitterMs?.let { String.format(Locale.US, "%.1f ms", it) } ?: "-",
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = progress.measurementScopeNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = progress.errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = progress.errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (isRunning) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Batalkan Pengujian")
                }
            } else {
                Button(
                    onClick = onStart,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (progress.stage == SpeedTestStage.COMPLETED) "Uji Ulang Speed Test" else "Mulai Speed Test")
                }
            }
        }
    }
}

@Composable
private fun SpeedMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun DiagnosticCenterCard(
    report: DiagnosticReport?,
    isRunning: Boolean,
    onRunDiagnostics: () -> Unit
) {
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
                        imageVector = Icons.Rounded.HealthAndSafety,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Diagnostic Center",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (report != null) {
                    val (badgeColor, badgeText) = when (report.overallStatus) {
                        DiagnosticStatus.PASS -> StatusConnected to "Sehat"
                        DiagnosticStatus.WARN -> StatusFair to "Perlu Perhatian"
                        DiagnosticStatus.FAIL -> StatusPoor to "Bermasalah"
                    }
                    Surface(
                        color = badgeColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (report != null) {
                Text(
                    text = report.summaryMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                report.checks.forEach { check ->
                    DiagnosticRow(check)
                }
            } else {
                Text(
                    text = "Jalankan pemeriksaan untuk mengecek Gateway, konektivitas API modem, kualitas sinyal, internet, resolusi DNS, dan latensi jaringan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = onRunDiagnostics,
                enabled = !isRunning,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isRunning) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Memeriksa Jaringan...")
                } else {
                    Text(if (report == null) "Jalankan Diagnosis" else "Diagnosis Ulang")
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(item: DiagnosticCheckItem) {
    val (icon, color) = when (item.status) {
        DiagnosticStatus.PASS -> Icons.Rounded.CheckCircle to StatusConnected
        DiagnosticStatus.WARN -> Icons.Rounded.Warning to StatusFair
        DiagnosticStatus.FAIL -> Icons.Rounded.Error to StatusPoor
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = item.measuredValue,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.Medium
            )
        }
        Text(
            text = item.explanation,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 26.dp)
        )
    }
}

@Composable
private fun ModemControlCard(
    info: ModemControlInfo?,
    isLoadingInfo: Boolean,
    isExecutingAction: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    onRefreshInfo: () -> Unit,
    onRequestAction: (PendingModemAction) -> Unit
) {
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
                        imageVector = Icons.Rounded.Router,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Modem Control & Info",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(
                    onClick = onRefreshInfo,
                    enabled = !isLoadingInfo && !isExecutingAction
                ) {
                    if (isLoadingInfo) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(imageVector = Icons.Rounded.Refresh, contentDescription = "Refresh info modem")
                    }
                }
            }

            if (info != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                NetInfoLine("Model", info.marketName ?: info.modelName ?: Formatters.UNAVAILABLE)
                NetInfoLine("Hardware", info.hardwareVersion ?: Formatters.UNAVAILABLE)
                NetInfoLine("Firmware", info.firmwareVersion ?: info.webVersion ?: Formatters.UNAVAILABLE)
                NetInfoLine("LAN IP / Netmask", "${info.lanIp ?: Formatters.UNAVAILABLE} / ${info.lanNetmask ?: "-"}")
                NetInfoLine("WLAN MAC", info.wlanMacAddress ?: Formatters.UNAVAILABLE)
                NetInfoLine(
                    "Mode Jaringan",
                    listOfNotNull(info.netSelect, info.netSelectMode)
                        .joinToString(" • ")
                        .ifBlank { Formatters.UNAVAILABLE }
                )
                NetInfoLine("5G SA Band Lock", info.saBandLock?.ifBlank { "Auto" } ?: Formatters.UNAVAILABLE)
                NetInfoLine(
                    "Wi-Fi Modem",
                    when (info.wifiEnabled) {
                        true -> "Aktif (${listOfNotNull(info.wifi24Ssid, info.wifi5Ssid).joinToString(" / ")})"
                        false -> "Nonaktif"
                        null -> Formatters.UNAVAILABLE
                    }
                )
            }

            AnimatedVisibility(visible = statusMessage != null) {
                Surface(
                    color = StatusConnected.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage.orEmpty(),
                        color = StatusConnected,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            AnimatedVisibility(visible = errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            OutlinedButton(
                onClick = { onRequestAction(PendingModemAction.RECONNECT_NETWORK) },
                enabled = !isExecutingAction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reconnect Jaringan Seluler")
            }

            if (info?.wifiEnabled != null) {
                val targetAction = if (info.wifiEnabled) {
                    PendingModemAction.TOGGLE_WIFI_OFF
                } else {
                    PendingModemAction.TOGGLE_WIFI_ON
                }
                OutlinedButton(
                    onClick = { onRequestAction(targetAction) },
                    enabled = !isExecutingAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (info.wifiEnabled) "Nonaktifkan Wi-Fi Modem" else "Aktifkan Wi-Fi Modem")
                }
            }

            Button(
                onClick = { onRequestAction(PendingModemAction.RESTART_MODEM) },
                enabled = !isExecutingAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isExecutingAction) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Menjalankan Perintah...")
                } else {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Restart Modem")
                }
            }
        }
    }
}

@Composable
private fun ModemActionConfirmDialog(
    action: PendingModemAction,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val (title, body, confirmLabel) = when (action) {
        PendingModemAction.RESTART_MODEM -> Triple(
            "Konfirmasi Restart Modem",
            "Modem ZTE MC8501 akan dimulai ulang. Koneksi Wi-Fi dan internet semua perangkat akan terputus selama 1–2 menit.",
            "Ya, Restart"
        )
        PendingModemAction.RECONNECT_NETWORK -> Triple(
            "Konfirmasi Reconnect Jaringan",
            "Koneksi data seluler modem akan diputus sebentar lalu disambungkan ulang untuk menyegarkan IP/sesi jaringan.",
            "Ya, Reconnect"
        )
        PendingModemAction.TOGGLE_WIFI_OFF -> Triple(
            "Nonaktifkan Wi-Fi Modem?",
            "Jika Anda terhubung lewat Wi-Fi, koneksi aplikasi ke modem akan terputus setelah Wi-Fi dimatikan.",
            "Nonaktifkan"
        )
        PendingModemAction.TOGGLE_WIFI_ON -> Triple(
            "Aktifkan Wi-Fi Modem?",
            "Radio Wi-Fi 2.4 GHz & 5 GHz pada modem akan diaktifkan.",
            "Aktifkan"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun NetworkInformationSummaryCard(snapshot: DashboardSnapshot) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Network Information",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            NetInfoLine("Operator", snapshot.operatorName ?: Formatters.UNAVAILABLE)
            NetInfoLine("Tipe Jaringan", snapshot.networkTypeLabel ?: Formatters.UNAVAILABLE)
            NetInfoLine("Band Aktif", snapshot.activeBand ?: Formatters.UNAVAILABLE)
            NetInfoLine("Status WAN", Formatters.formatConnectionStatus(snapshot.rawConnectionStatus))
            NetInfoLine("WAN IPv4", snapshot.wanIpV4 ?: Formatters.UNAVAILABLE)
            NetInfoLine("WAN IPv6", snapshot.wanIpV6 ?: Formatters.UNAVAILABLE)
            NetInfoLine("WAN Gateway", snapshot.wanGateway ?: Formatters.UNAVAILABLE)
            NetInfoLine(
                "DNS",
                listOfNotNull(snapshot.dnsPrimary, snapshot.dnsSecondary)
                    .joinToString(", ")
                    .ifBlank { Formatters.UNAVAILABLE }
            )
            NetInfoLine("Uptime Koneksi", Formatters.formatDurationSeconds(snapshot.connectionDurationSeconds))
        }
    }
}

@Composable
private fun NetInfoLine(label: String, value: String) {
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
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}
