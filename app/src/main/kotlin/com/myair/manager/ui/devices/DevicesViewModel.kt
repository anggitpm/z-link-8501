package com.myair.manager.ui.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.myair.manager.core.network.ModemException
import com.myair.manager.data.repository.DeviceRepository
import com.myair.manager.domain.model.ConnectedDevicesSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DevicesUiState(
    val summary: ConnectedDevicesSummary? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val sessionExpired: Boolean = false
)

class DevicesViewModel(
    private val repository: DeviceRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DevicesUiState())
    val uiState: StateFlow<DevicesUiState> = _uiState.asStateFlow()

    init {
        refresh(isInitial = true)
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun refresh(isInitial: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = isInitial && it.summary == null,
                    isRefreshing = !isInitial
                )
            }
            repository.fetchConnectedDevices()
                .onSuccess { summary ->
                    _uiState.update {
                        it.copy(
                            summary = summary,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                            sessionExpired = false
                        )
                    }
                }
                .onFailure { err ->
                    val expired = err is ModemException.SessionExpired
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = (err as? ModemException)?.userMessage
                                ?: "Gagal memuat daftar perangkat.",
                            sessionExpired = expired
                        )
                    }
                }
        }
    }

    class Factory(
        private val repository: DeviceRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DevicesViewModel(repository) as T
    }
}
