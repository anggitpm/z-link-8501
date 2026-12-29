package com.myair.manager.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.ModemException
import com.myair.manager.core.security.CredentialStore
import com.myair.manager.data.repository.NetworkInformationRepository
import com.myair.manager.domain.model.DashboardSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class SpeedSample(
    val timestampMillis: Long,
    val downloadBps: Long,
    val uploadBps: Long
)

data class DashboardUiState(
    val snapshot: DashboardSnapshot? = null,
    val speedSamples: List<SpeedSample> = emptyList(),
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val pollingIntervalSeconds: Int = 2,
    val errorMessage: String? = null,
    val sessionExpired: Boolean = false
)

class DashboardViewModel(
    private val repository: NetworkInformationRepository,
    private val authManager: ModemAuthenticationManager,
    private val credentialStore: CredentialStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DashboardUiState(pollingIntervalSeconds = credentialStore.getPollingIntervalSeconds())
    )
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null

    init {
        startPolling()
    }

    fun startPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob = viewModelScope.launch {
            while (isActive) {
                fetchOnce(isManual = false)
                val intervalMs = _uiState.value.pollingIntervalSeconds * 1000L
                delay(intervalMs)
            }
        }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun refreshNow() {
        viewModelScope.launch {
            fetchOnce(isManual = true)
        }
    }

    fun setPollingIntervalSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(2, 60)
        credentialStore.setPollingIntervalSeconds(clamped)
        _uiState.update { it.copy(pollingIntervalSeconds = clamped) }
        stopPolling()
        startPolling()
    }

    fun logout(onComplete: () -> Unit) {
        stopPolling()
        viewModelScope.launch {
            authManager.logout()
            onComplete()
        }
    }

    private suspend fun fetchOnce(isManual: Boolean) {
        if (isManual) {
            _uiState.update { it.copy(isRefreshing = true) }
        }
        repository.fetchDashboardSnapshot()
            .onSuccess { snapshot ->
                _uiState.update { current ->
                    val newSample = if (snapshot.downloadSpeedBps != null || snapshot.uploadSpeedBps != null) {
                        SpeedSample(
                            timestampMillis = snapshot.updatedAtMillis,
                            downloadBps = snapshot.downloadSpeedBps ?: 0L,
                            uploadBps = snapshot.uploadSpeedBps ?: 0L
                        )
                    } else {
                        null
                    }
                    val nextSamples = if (newSample != null) {
                        (current.speedSamples + newSample).takeLast(MAX_SPEED_SAMPLES)
                    } else {
                        current.speedSamples
                    }
                    current.copy(
                        snapshot = snapshot,
                        speedSamples = nextSamples,
                        isInitialLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        sessionExpired = false
                    )
                }
            }
            .onFailure { err ->
                val isExpired = err is ModemException.SessionExpired
                val message = (err as? ModemException)?.userMessage
                    ?: "Gagal mengambil data modem."
                _uiState.update {
                    it.copy(
                        isInitialLoading = false,
                        isRefreshing = false,
                        errorMessage = message,
                        sessionExpired = isExpired
                    )
                }
                if (isExpired) {
                    stopPolling()
                }
            }
    }

    override fun onCleared() {
        stopPolling()
        super.onCleared()
    }

    class Factory(
        private val repository: NetworkInformationRepository,
        private val authManager: ModemAuthenticationManager,
        private val credentialStore: CredentialStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DashboardViewModel(repository, authManager, credentialStore) as T
    }

    companion object {
        private const val MAX_SPEED_SAMPLES = 30
    }
}
