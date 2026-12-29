package com.myair.manager.ui.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.myair.manager.core.network.ModemException
import com.myair.manager.data.repository.DiagnosticRepository
import com.myair.manager.data.repository.ModemControlRepository
import com.myair.manager.data.repository.SpeedTestRepository
import com.myair.manager.domain.model.DiagnosticReport
import com.myair.manager.domain.model.ModemControlInfo
import com.myair.manager.domain.model.SpeedTestProgress
import com.myair.manager.domain.model.SpeedTestStage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PendingModemAction {
    RESTART_MODEM,
    RECONNECT_NETWORK,
    TOGGLE_WIFI_ON,
    TOGGLE_WIFI_OFF
}

data class ToolsUiState(
    val speedTest: SpeedTestProgress = SpeedTestProgress(),
    val diagnosticReport: DiagnosticReport? = null,
    val isRunningDiagnostics: Boolean = false,
    val modemControlInfo: ModemControlInfo? = null,
    val isLoadingControlInfo: Boolean = false,
    val isExecutingAction: Boolean = false,
    val pendingAction: PendingModemAction? = null,
    val actionStatusMessage: String? = null,
    val actionErrorMessage: String? = null,
    val sessionExpired: Boolean = false
)

class ToolsViewModel(
    private val speedTestRepository: SpeedTestRepository,
    private val diagnosticRepository: DiagnosticRepository,
    private val modemControlRepository: ModemControlRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    private var speedTestJob: Job? = null

    init {
        refreshModemControlInfo()
    }

    fun startSpeedTest() {
        if (speedTestJob?.isActive == true) return
        speedTestJob = viewModelScope.launch {
            speedTestRepository.runSpeedTest().collect { progress ->
                _uiState.update { it.copy(speedTest = progress) }
            }
        }
    }

    fun cancelSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = null
        _uiState.update {
            it.copy(speedTest = SpeedTestProgress(stage = SpeedTestStage.IDLE))
        }
    }

    fun runDiagnostics() {
        if (_uiState.value.isRunningDiagnostics) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningDiagnostics = true) }
            val report = diagnosticRepository.runDiagnostics()
            _uiState.update {
                it.copy(
                    diagnosticReport = report,
                    isRunningDiagnostics = false
                )
            }
        }
    }

    fun refreshModemControlInfo() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingControlInfo = true) }
            modemControlRepository.fetchModemControlInfo()
                .onSuccess { info ->
                    _uiState.update {
                        it.copy(
                            modemControlInfo = info,
                            isLoadingControlInfo = false,
                            sessionExpired = false
                        )
                    }
                }
                .onFailure { err ->
                    val expired = err is ModemException.SessionExpired
                    _uiState.update {
                        it.copy(
                            isLoadingControlInfo = false,
                            sessionExpired = expired
                        )
                    }
                }
        }
    }

    fun requestModemAction(action: PendingModemAction) {
        _uiState.update {
            it.copy(
                pendingAction = action,
                actionStatusMessage = null,
                actionErrorMessage = null
            )
        }
    }

    fun dismissModemAction() {
        _uiState.update { it.copy(pendingAction = null) }
    }

    fun confirmModemAction() {
        val action = _uiState.value.pendingAction ?: return
        _uiState.update {
            it.copy(
                pendingAction = null,
                isExecutingAction = true,
                actionStatusMessage = null,
                actionErrorMessage = null
            )
        }

        viewModelScope.launch {
            val result = when (action) {
                PendingModemAction.RESTART_MODEM -> modemControlRepository.restartModem()
                PendingModemAction.RECONNECT_NETWORK -> modemControlRepository.reconnectCellularNetwork()
                PendingModemAction.TOGGLE_WIFI_ON -> modemControlRepository.setWifiEnabled(true)
                PendingModemAction.TOGGLE_WIFI_OFF -> modemControlRepository.setWifiEnabled(false)
            }

            result.onSuccess {
                val successMsg = when (action) {
                    PendingModemAction.RESTART_MODEM ->
                        "Perintah restart dikirim ke modem. Tunggu 1–2 menit hingga modem kembali aktif."
                    PendingModemAction.RECONNECT_NETWORK ->
                        "Jaringan seluler modem berhasil disambungkan ulang."
                    PendingModemAction.TOGGLE_WIFI_ON ->
                        "Wi-Fi modem diaktifkan."
                    PendingModemAction.TOGGLE_WIFI_OFF ->
                        "Wi-Fi modem dinonaktifkan."
                }
                _uiState.update {
                    it.copy(
                        isExecutingAction = false,
                        actionStatusMessage = successMsg,
                        sessionExpired = action == PendingModemAction.RESTART_MODEM
                    )
                }
                if (action != PendingModemAction.RESTART_MODEM) {
                    refreshModemControlInfo()
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isExecutingAction = false,
                        actionErrorMessage = (err as? ModemException)?.userMessage
                            ?: "Gagal menjalankan perintah modem.",
                        sessionExpired = err is ModemException.SessionExpired
                    )
                }
            }
        }
    }

    override fun onCleared() {
        speedTestJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val speedTestRepository: SpeedTestRepository,
        private val diagnosticRepository: DiagnosticRepository,
        private val modemControlRepository: ModemControlRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ToolsViewModel(speedTestRepository, diagnosticRepository, modemControlRepository) as T
    }
}
