package com.myair.manager.di

import android.content.Context
import com.myair.manager.core.network.ModemApiService
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.ModemConnectionManager
import com.myair.manager.core.security.CredentialStore
import com.myair.manager.core.security.SecureCredentialStore
import com.myair.manager.data.local.MyAirDatabase
import com.myair.manager.data.repository.DeviceRepository
import com.myair.manager.data.repository.DiagnosticRepository
import com.myair.manager.data.repository.ModemControlRepository
import com.myair.manager.data.repository.NetworkInformationRepository
import com.myair.manager.data.repository.SignalMonitoringRepository
import com.myair.manager.data.repository.SpeedTestRepository
import com.myair.manager.data.repository.WifiManagementRepository

class AppContainer(context: Context) {

    val database: MyAirDatabase = MyAirDatabase.getInstance(context)

    val credentialStore: CredentialStore = SecureCredentialStore(context)

    val connectionManager: ModemConnectionManager = ModemConnectionManager(
        context = context,
        initialBaseUrl = credentialStore.getModemIp()
            ?.let { runCatching { ModemConnectionManager.normalizeAndValidateBaseUrl(it) }.getOrNull() }
            ?: ModemConnectionManager.DEFAULT_BASE_URL
    )

    val apiService: ModemApiService = ModemApiService(connectionManager)

    val authManager: ModemAuthenticationManager = ModemAuthenticationManager(
        apiService = apiService,
        connectionManager = connectionManager,
        credentialStore = credentialStore
    )

    val networkInformationRepository: NetworkInformationRepository = NetworkInformationRepository(
        apiService = apiService,
        authManager = authManager,
        connectionManager = connectionManager,
        historyDao = database.signalHistoryDao()
    )

    val signalMonitoringRepository: SignalMonitoringRepository = SignalMonitoringRepository(
        apiService = apiService,
        authManager = authManager,
        historyDao = database.signalHistoryDao()
    )

    val deviceRepository: DeviceRepository = DeviceRepository(
        apiService = apiService,
        authManager = authManager
    )

    val speedTestRepository: SpeedTestRepository = SpeedTestRepository()

    val diagnosticRepository: DiagnosticRepository = DiagnosticRepository(
        connectionManager = connectionManager,
        apiService = apiService
    )

    val modemControlRepository: ModemControlRepository = ModemControlRepository(
        apiService = apiService,
        authManager = authManager
    )

    val wifiManagementRepository: WifiManagementRepository = WifiManagementRepository(
        apiService = apiService,
        authManager = authManager
    )
}
