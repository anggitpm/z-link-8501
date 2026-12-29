package com.myair.manager.ui.signal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.myair.manager.core.network.ModemException
import com.myair.manager.core.security.CredentialStore
import com.myair.manager.data.local.SignalHistoryEntity
import com.myair.manager.data.repository.SignalMonitoringRepository
import com.myair.manager.domain.model.HistoryRange
import com.myair.manager.domain.model.PingLogEntry
import com.myair.manager.domain.model.SignalChartMetric
import com.myair.manager.domain.model.SignalSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class ChartPoint(
    val timestampMillis: Long,
    val value: Double
)

data class SignalUiState(
    val snapshot: SignalSnapshot? = null,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val selectedRange: HistoryRange = HistoryRange.LIVE,
    val selectedMetric: SignalChartMetric = SignalChartMetric.RSRP,
    val chartPoints: List<ChartPoint> = emptyList(),
    val totalSamplesInWindow: Int = 0,
    val connectedRatioPercent: Int? = null,
    val pingLogs: List<PingLogEntry> = emptyList(),
    val isPingPaused: Boolean = false,
    val errorMessage: String? = null,
    val sessionExpired: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class SignalViewModel(
    private val repository: SignalMonitoringRepository,
    private val credentialStore: CredentialStore
) : ViewModel() {

    private val _selectedRange = MutableStateFlow(HistoryRange.LIVE)
    private val _selectedMetric = MutableStateFlow(SignalChartMetric.RSRP)
    private val _liveSamples = MutableStateFlow<List<SignalHistoryEntity>>(emptyList())
    private val _snapshot = MutableStateFlow<SignalSnapshot?>(null)
    private val _isInitialLoading = MutableStateFlow(true)
    private val _isRefreshing = MutableStateFlow(false)
    private val _pingLogs = MutableStateFlow<List<PingLogEntry>>(emptyList())
    private val _isPingPaused = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _sessionExpired = MutableStateFlow(false)

    private val pingIdSeq = AtomicLong(1L)

    private val activeHistoryFlow = _selectedRange.flatMapLatest { range ->
        if (range == HistoryRange.LIVE) {
            _liveSamples
        } else {
            repository.observeHistory(range) ?: flowOf(emptyList())
        }
    }

    val uiState: StateFlow<SignalUiState> = combine(
        _snapshot,
        _isInitialLoading,
        _isRefreshing,
        _selectedRange,
        _selectedMetric,
        activeHistoryFlow,
        _pingLogs,
        _isPingPaused,
        _errorMessage,
        _sessionExpired
    ) { values ->
        val snapshot = values[0] as SignalSnapshot?
        val initialLoading = values[1] as Boolean
        val refreshing = values[2] as Boolean
        val range = values[3] as HistoryRange
        val metric = values[4] as SignalChartMetric
        @Suppress("UNCHECKED_CAST")
        val rows = values[5] as List<SignalHistoryEntity>
        @Suppress("UNCHECKED_CAST")
        val pingLogs = values[6] as List<PingLogEntry>
        val isPingPaused = values[7] as Boolean
        val error = values[8] as String?
        val expired = values[9] as Boolean

        val points = rows.mapNotNull { row ->
            val v: Double? = when (metric) {
                SignalChartMetric.RSRP -> row.rsrpDbm?.toDouble()
                SignalChartMetric.RSRQ -> row.rsrqDb?.toDouble()
                SignalChartMetric.SINR -> row.sinrDb
                SignalChartMetric.PING -> row.pingMs?.toDouble()
            }
            v?.let { ChartPoint(row.timestampMillis, it) }
        }

        val connectedPercent = if (rows.isNotEmpty()) {
            val onlineCount = rows.count { it.isConnected }
            ((onlineCount * 100.0) / rows.size).toInt()
        } else {
            null
        }

        SignalUiState(
            snapshot = snapshot,
            isInitialLoading = initialLoading,
            isRefreshing = refreshing,
            selectedRange = range,
            selectedMetric = metric,
            chartPoints = points,
            totalSamplesInWindow = rows.size,
            connectedRatioPercent = connectedPercent,
            pingLogs = pingLogs,
            isPingPaused = isPingPaused,
            errorMessage = error,
            sessionExpired = expired
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SignalUiState()
    )

    private var pollingJob: Job? = null
    private var pingJob: Job? = null

    init {
        startPolling()
    }

    fun startPolling() {
        if (pollingJob?.isActive != true) {
            pollingJob = viewModelScope.launch {
                while (isActive) {
                    fetchOnce(isManual = false)
                    val intervalMs = credentialStore.getPollingIntervalSeconds() * 1000L
                    delay(intervalMs)
                }
            }
        }
        startPingLoopIfNeeded()
    }

    private fun startPingLoopIfNeeded() {
        if (_isPingPaused.value || pingJob?.isActive == true) return
        pingJob = viewModelScope.launch {
            while (isActive) {
                val rtt = repository.measureCloudflarePingMs()
                val entry = PingLogEntry(
                    id = pingIdSeq.getAndIncrement(),
                    timestampMillis = System.currentTimeMillis(),
                    targetHost = "1.1.1.1",
                    latencyMs = rtt
                )
                _pingLogs.update { current ->
                    (listOf(entry) + current).take(MAX_PING_LOGS)
                }
                delay(PING_INTERVAL_MS)
            }
        }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        pingJob?.cancel()
        pingJob = null
    }

    fun togglePingPause() {
        val nextPaused = !_isPingPaused.value
        _isPingPaused.value = nextPaused
        if (nextPaused) {
            pingJob?.cancel()
            pingJob = null
        } else {
            startPingLoopIfNeeded()
        }
    }

    fun clearPingLog() {
        _pingLogs.value = emptyList()
    }

    fun refreshNow() {
        viewModelScope.launch { fetchOnce(isManual = true) }
    }

    fun selectRange(range: HistoryRange) {
        _selectedRange.value = range
    }

    fun selectMetric(metric: SignalChartMetric) {
        _selectedMetric.value = metric
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _liveSamples.value = emptyList()
        }
    }

    private suspend fun fetchOnce(isManual: Boolean) {
        if (isManual) _isRefreshing.value = true
        repository.fetchAndRecordSignal()
            .onSuccess { snap ->
                _snapshot.value = snap
                _isInitialLoading.value = false
                _isRefreshing.value = false
                _errorMessage.value = null
                _sessionExpired.value = false

                val newRow = SignalHistoryEntity(
                    timestampMillis = snap.timestampMillis,
                    rsrpDbm = snap.primaryRsrpDbm,
                    rsrqDb = snap.primaryRsrqDb,
                    sinrDb = snap.primarySinrDb,
                    rssiDbm = snap.primaryRssiDbm,
                    pingMs = snap.pingMs,
                    isConnected = snap.isConnected,
                    networkType = snap.networkTypeLabel,
                    band = snap.activeBand
                )
                _liveSamples.update { existing ->
                    (existing + newRow).takeLast(MAX_LIVE_POINTS)
                }
            }
            .onFailure { err ->
                val isExpired = err is ModemException.SessionExpired
                _isInitialLoading.value = false
                _isRefreshing.value = false
                _errorMessage.value = (err as? ModemException)?.userMessage
                    ?: "Gagal mengambil data sinyal."
                _sessionExpired.value = isExpired
                if (isExpired) stopPolling()
            }
    }

    override fun onCleared() {
        stopPolling()
        super.onCleared()
    }

    class Factory(
        private val repository: SignalMonitoringRepository,
        private val credentialStore: CredentialStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SignalViewModel(repository, credentialStore) as T
    }

    companion object {
        private const val MAX_LIVE_POINTS = 40
        private const val MAX_PING_LOGS = 30
        private const val PING_INTERVAL_MS = 1_000L
    }
}
