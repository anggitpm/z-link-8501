package com.myair.manager.ui.wifi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.myair.manager.core.network.ModemException
import com.myair.manager.data.repository.WifiManagementRepository
import com.myair.manager.domain.model.WifiBandConfig
import com.myair.manager.domain.model.WifiBandType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WifiManagementUiState(
    val selectedBand: WifiBandType = WifiBandType.BAND_24G,
    val original24: WifiBandConfig = WifiBandConfig(WifiBandType.BAND_24G),
    val draft24: WifiBandConfig = WifiBandConfig(WifiBandType.BAND_24G),
    val original5: WifiBandConfig = WifiBandConfig(WifiBandType.BAND_5G),
    val draft5: WifiBandConfig = WifiBandConfig(WifiBandType.BAND_5G),
    val globalWifiEnabled: Boolean? = null,
    val bandSteeringEnabled: Boolean? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val pendingConfirmBand: WifiBandType? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val disconnectedWarning: Boolean = false,
    val sessionExpired: Boolean = false
) {
    val activeOriginal: WifiBandConfig
        get() = if (selectedBand == WifiBandType.BAND_24G) original24 else original5

    val activeDraft: WifiBandConfig
        get() = if (selectedBand == WifiBandType.BAND_24G) draft24 else draft5

    val hasChangesOnActiveBand: Boolean
        get() = activeOriginal != activeDraft
}

class WifiManagementViewModel(
    private val repository: WifiManagementRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(WifiManagementUiState())
    val uiState: StateFlow<WifiManagementUiState> = _uiState.asStateFlow()

    init {
        loadConfig()
    }

    fun loadConfig() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            repository.fetchWifiConfig()
                .onSuccess { cfg ->
                    _uiState.update {
                        it.copy(
                            original24 = cfg.band24,
                            draft24 = cfg.band24,
                            original5 = cfg.band5,
                            draft5 = cfg.band5,
                            globalWifiEnabled = cfg.globalWifiEnabled,
                            bandSteeringEnabled = cfg.bandSteeringEnabled,
                            isLoading = false,
                            disconnectedWarning = false,
                            sessionExpired = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = (err as? ModemException)?.userMessage
                                ?: "Gagal membaca konfigurasi Wi-Fi dari modem.",
                            sessionExpired = err is ModemException.SessionExpired
                        )
                    }
                }
        }
    }

    fun selectBand(band: WifiBandType) {
        _uiState.update { it.copy(selectedBand = band, errorMessage = null, statusMessage = null) }
    }

    fun updateActiveDraft(transform: (WifiBandConfig) -> WifiBandConfig) {
        _uiState.update { state ->
            when (state.selectedBand) {
                WifiBandType.BAND_24G -> state.copy(
                    draft24 = transform(state.draft24),
                    errorMessage = null,
                    statusMessage = null
                )
                WifiBandType.BAND_5G -> state.copy(
                    draft5 = transform(state.draft5),
                    errorMessage = null,
                    statusMessage = null
                )
            }
        }
    }

    fun resetActiveDraft() {
        _uiState.update { state ->
            when (state.selectedBand) {
                WifiBandType.BAND_24G -> state.copy(draft24 = state.original24, errorMessage = null)
                WifiBandType.BAND_5G -> state.copy(draft5 = state.original5, errorMessage = null)
            }
        }
    }

    fun requestSaveConfirmation() {
        val state = _uiState.value
        val draft = state.activeDraft
        val validationError = validate(draft)
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }
        if (!state.hasChangesOnActiveBand) {
            _uiState.update { it.copy(statusMessage = "Belum ada perubahan pada Wi-Fi ${draft.bandType.label}.") }
            return
        }
        _uiState.update {
            it.copy(pendingConfirmBand = draft.bandType, errorMessage = null, statusMessage = null)
        }
    }

    fun dismissSaveConfirmation() {
        _uiState.update { it.copy(pendingConfirmBand = null) }
    }

    fun confirmAndSave() {
        val state = _uiState.value
        val band = state.pendingConfirmBand ?: return
        val original = if (band == WifiBandType.BAND_24G) state.original24 else state.original5
        val updated = if (band == WifiBandType.BAND_24G) state.draft24 else state.draft5

        _uiState.update { it.copy(pendingConfirmBand = null, isSaving = true, errorMessage = null, statusMessage = null) }

        viewModelScope.launch {
            repository.applyBandChanges(original, updated)
                .onSuccess { outcome ->
                    _uiState.update { cur ->
                        val nextState = cur.copy(
                            isSaving = false,
                            statusMessage = outcome.message,
                            disconnectedWarning = outcome.disconnectedAfterApply,
                            sessionExpired = false
                        )
                        if (band == WifiBandType.BAND_24G) {
                            nextState.copy(original24 = updated, draft24 = updated)
                        } else {
                            nextState.copy(original5 = updated, draft5 = updated)
                        }
                    }
                    if (!outcome.disconnectedAfterApply) {
                        // Re-sync actual persisted state from modem
                        repository.fetchWifiConfig().onSuccess { refreshed ->
                            _uiState.update { cur ->
                                cur.copy(
                                    original24 = refreshed.band24,
                                    draft24 = if (band == WifiBandType.BAND_24G) refreshed.band24 else cur.draft24,
                                    original5 = refreshed.band5,
                                    draft5 = if (band == WifiBandType.BAND_5G) refreshed.band5 else cur.draft5
                                )
                            }
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = (err as? ModemException)?.userMessage
                                ?: "Gagal menerapkan pengaturan Wi-Fi.",
                            sessionExpired = err is ModemException.SessionExpired
                        )
                    }
                }
        }
    }

    private fun validate(draft: WifiBandConfig): String? {
        if (draft.ssid.isBlank()) {
            return "Nama Wi-Fi (SSID) tidak boleh kosong."
        }
        if (draft.ssid.toByteArray(Charsets.UTF_8).size > 32) {
            return "Nama Wi-Fi (SSID) maksimal 32 karakter."
        }
        val needsPassword = !draft.encryption.equals("none", ignoreCase = true)
        if (needsPassword && draft.password.length !in 8..63) {
            return "Password Wi-Fi harus 8 hingga 63 karakter."
        }
        return null
    }

    class Factory(
        private val repository: WifiManagementRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            WifiManagementViewModel(repository) as T
    }
}
