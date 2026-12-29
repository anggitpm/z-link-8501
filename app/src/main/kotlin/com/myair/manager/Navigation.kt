package com.myair.manager

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.myair.manager.ui.dashboard.DashboardViewModel
import com.myair.manager.ui.devices.DevicesViewModel
import com.myair.manager.ui.login.LoginScreen
import com.myair.manager.ui.login.LoginViewModel
import com.myair.manager.ui.shell.MainShellScreen
import com.myair.manager.ui.signal.SignalViewModel
import com.myair.manager.ui.theme.ThemeMode
import com.myair.manager.ui.tools.ToolsViewModel
import com.myair.manager.ui.wifi.WifiManagementScreen
import com.myair.manager.ui.wifi.WifiManagementViewModel

@Composable
fun MainNavigation(
    currentThemeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    val app = LocalContext.current.applicationContext as MyAirApplication
    val container = app.container
    val backStack = rememberNavBackStack(LoginRoute)

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<LoginRoute> {
                val loginVm: LoginViewModel = viewModel(
                    factory = LoginViewModel.Factory(
                        connectionManager = container.connectionManager,
                        authManager = container.authManager,
                        repository = container.networkInformationRepository,
                        credentialStore = container.credentialStore
                    )
                )
                LoginScreen(
                    viewModel = loginVm,
                    onLoginSuccess = {
                        backStack.clear()
                        backStack.add(MainShellRoute)
                    }
                )
            }

            entry<MainShellRoute> {
                val dashboardVm: DashboardViewModel = viewModel(
                    factory = DashboardViewModel.Factory(
                        repository = container.networkInformationRepository,
                        authManager = container.authManager,
                        credentialStore = container.credentialStore
                    )
                )
                val signalVm: SignalViewModel = viewModel(
                    factory = SignalViewModel.Factory(
                        repository = container.signalMonitoringRepository,
                        credentialStore = container.credentialStore
                    )
                )
                val devicesVm: DevicesViewModel = viewModel(
                    factory = DevicesViewModel.Factory(
                        repository = container.deviceRepository
                    )
                )
                val toolsVm: ToolsViewModel = viewModel(
                    factory = ToolsViewModel.Factory(
                        speedTestRepository = container.speedTestRepository,
                        diagnosticRepository = container.diagnosticRepository,
                        modemControlRepository = container.modemControlRepository
                    )
                )
                MainShellScreen(
                    dashboardViewModel = dashboardVm,
                    signalViewModel = signalVm,
                    devicesViewModel = devicesVm,
                    toolsViewModel = toolsVm,
                    currentThemeMode = currentThemeMode,
                    onThemeModeChange = onThemeModeChange,
                    onOpenWifiManagement = {
                        backStack.add(WifiManagementRoute)
                    },
                    onSessionExpiredOrLogout = {
                        backStack.clear()
                        backStack.add(LoginRoute)
                    }
                )
            }

            entry<WifiManagementRoute> {
                val wifiVm: WifiManagementViewModel = viewModel(
                    factory = WifiManagementViewModel.Factory(
                        repository = container.wifiManagementRepository
                    )
                )
                WifiManagementScreen(
                    viewModel = wifiVm,
                    onBack = { backStack.removeLastOrNull() },
                    onSessionExpired = {
                        backStack.clear()
                        backStack.add(LoginRoute)
                    }
                )
            }
        }
    )
}
