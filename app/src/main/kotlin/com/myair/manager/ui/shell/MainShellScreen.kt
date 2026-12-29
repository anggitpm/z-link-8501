package com.myair.manager.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myair.manager.BuildConfig
import com.myair.manager.ui.common.ZLinkLogoMark
import com.myair.manager.ui.dashboard.DashboardScreen
import com.myair.manager.ui.dashboard.DashboardViewModel
import com.myair.manager.ui.devices.DevicesScreen
import com.myair.manager.ui.devices.DevicesViewModel
import com.myair.manager.ui.signal.SignalScreen
import com.myair.manager.ui.signal.SignalViewModel
import com.myair.manager.ui.theme.ThemeMode
import com.myair.manager.ui.tools.ToolsScreen
import com.myair.manager.ui.tools.ToolsViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

enum class MainTab(
    val label: String,
    val icon: ImageVector
) {
    HOME("Home", Icons.Rounded.Home),
    SIGNAL("Signal", Icons.Rounded.CellTower),
    DEVICES("Devices", Icons.Rounded.Devices),
    TOOLS("Tools", Icons.Rounded.Build),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun MainShellScreen(
    dashboardViewModel: DashboardViewModel,
    signalViewModel: SignalViewModel,
    devicesViewModel: DevicesViewModel,
    toolsViewModel: ToolsViewModel,
    currentThemeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOpenWifiManagement: () -> Unit,
    onSessionExpiredOrLogout: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    val dashState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val hazeState = remember { HazeState() }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
        ) {
            val contentModifier = Modifier.fillMaxSize()
            when (selectedTab) {
                MainTab.HOME -> DashboardScreen(
                    viewModel = dashboardViewModel,
                    onSessionExpired = onSessionExpiredOrLogout,
                    onOpenDevicesTab = { selectedTab = MainTab.DEVICES },
                    onOpenSignalTab = { selectedTab = MainTab.SIGNAL },
                    modifier = contentModifier
                )

                MainTab.SIGNAL -> SignalScreen(
                    viewModel = signalViewModel,
                    onSessionExpired = onSessionExpiredOrLogout,
                    modifier = contentModifier
                )

                MainTab.DEVICES -> DevicesScreen(
                    viewModel = devicesViewModel,
                    onSessionExpired = onSessionExpiredOrLogout,
                    modifier = contentModifier
                )

                MainTab.TOOLS -> ToolsScreen(
                    viewModel = toolsViewModel,
                    dashboardSnapshot = dashState.snapshot,
                    onOpenWifiManagement = onOpenWifiManagement,
                    onSessionExpired = onSessionExpiredOrLogout,
                    modifier = contentModifier
                )

                MainTab.SETTINGS -> Phase2SettingsScreen(
                    pollingSeconds = dashState.pollingIntervalSeconds,
                    onPollingChange = dashboardViewModel::setPollingIntervalSeconds,
                    themeMode = currentThemeMode,
                    onThemeModeChange = onThemeModeChange,
                    modemIp = dashState.snapshot?.modemIp ?: "192.168.0.1",
                    firmwareVersion = dashState.snapshot?.firmwareVersion,
                    onLogout = { dashboardViewModel.logout(onSessionExpiredOrLogout) },
                    modifier = contentModifier
                )
            }
        }

        LiquidGlassBottomBar(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            hazeState = hazeState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhasePlaceholderScreen(
    title: String,
    subtitle: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(title = { Text(title, fontWeight = FontWeight.Bold) })
        Column(modifier = Modifier.padding(16.dp)) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Phase2SettingsScreen(
    pollingSeconds: Int,
    onPollingChange: (Int) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    modemIp: String,
    firmwareVersion: String?,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            title = { Text("Settings", fontWeight = FontWeight.Bold) }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    Text(
                        text = "Interval Polling Dashboard",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 5, 10, 30).forEach { sec ->
                            FilterChip(
                                selected = pollingSeconds == sec,
                                onClick = { onPollingChange(sec) },
                                label = { Text("${sec}s") }
                            )
                        }
                    }
                }
            }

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
                    Text(
                        text = "Tema Tampilan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemeMode.SYSTEM to "Sistem",
                            ThemeMode.LIGHT to "Terang",
                            ThemeMode.DARK to "Gelap"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Informasi Koneksi Modem",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Gateway aktif: $modemIp",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (!firmwareVersion.isNullOrBlank()) {
                        Text(
                            text = "Firmware: $firmwareVersion",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onLogout,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Keluar & Hapus Sesi Tersimpan")
                    }
                }
            }

            // About Card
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
                    Text(
                        text = "About",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ZLinkLogoMark(size = 44.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Z-Link 8501",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Versi ${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Text(
                        text = "Aplikasi manajemen & monitoring modem ZTE MC8501 5G melalui jaringan Wi-Fi lokal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Developed by apndev",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
