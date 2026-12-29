package com.myair.manager.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.myair.manager.core.network.ModemAuthenticationManager
import com.myair.manager.core.network.ModemConnectionManager
import com.myair.manager.core.network.ModemException
import com.myair.manager.core.security.CredentialStore
import com.myair.manager.data.repository.NetworkInformationRepository
import com.myair.manager.domain.model.PreLoginModemPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val modemIpInput: String = ModemConnectionManager.DEFAULT_IP,
    val detectedGatewayIp: String? = null,
    val passwordInput: String = "",
    val rememberCredentials: Boolean = true,
    val isLoading: Boolean = false,
    val isProbingModem: Boolean = false,
    val preview: PreLoginModemPreview? = null,
    val errorMessage: String? = null,
    val isLoginSuccess: Boolean = false
)

class LoginViewModel(
    private val connectionManager: ModemConnectionManager,
    private val authManager: ModemAuthenticationManager,
    private val repository: NetworkInformationRepository,
    private val credentialStore: CredentialStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        initializeGatewayAndSession()
    }

    private fun initializeGatewayAndSession() {
        viewModelScope.launch {
            val detected = connectionManager.detectGatewayIp()
            val savedIp = credentialStore.getModemIp()
            val chosenIp = detected ?: savedIp ?: ModemConnectionManager.DEFAULT_IP
            runCatching { connectionManager.setModemIpOrUrl(chosenIp) }

            _uiState.update {
                it.copy(
                    modemIpInput = chosenIp,
                    detectedGatewayIp = detected,
                    rememberCredentials = authManager.hasSavedCredentials() || true
                )
            }

            probeModemPreview()

            if (authManager.hasSavedCredentials()) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
                authManager.tryAutoLogin()
                    .onSuccess {
                        _uiState.update { it.copy(isLoading = false, isLoginSuccess = true) }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = if (err is ModemException) err.userMessage else err.message
                            )
                        }
                    }
            }
        }
    }

    fun onModemIpChange(newIp: String) {
        _uiState.update { it.copy(modemIpInput = newIp, errorMessage = null) }
    }

    fun onPasswordChange(newPassword: String) {
        _uiState.update { it.copy(passwordInput = newPassword, errorMessage = null) }
    }

    fun onRememberChange(remember: Boolean) {
        _uiState.update { it.copy(rememberCredentials = remember) }
    }

    fun detectGatewayNow() {
        val detected = connectionManager.detectGatewayIp()
        if (detected != null) {
            runCatching { connectionManager.setModemIpOrUrl(detected) }
            _uiState.update {
                it.copy(
                    modemIpInput = detected,
                    detectedGatewayIp = detected,
                    errorMessage = null
                )
            }
            probeModemPreview()
        } else {
            _uiState.update {
                it.copy(
                    errorMessage = "Gateway Wi-Fi tidak terdeteksi otomatis. Pastikan Wi-Fi aktif atau masukkan IP manual."
                )
            }
        }
    }

    fun probeModemPreview() {
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingModem = true) }
            val valid = runCatching {
                connectionManager.setModemIpOrUrl(_uiState.value.modemIpInput)
            }
            if (valid.isFailure) {
                _uiState.update {
                    it.copy(
                        isProbingModem = false,
                        preview = null,
                        errorMessage = (valid.exceptionOrNull() as? ModemException)?.userMessage
                    )
                }
                return@launch
            }

            repository.fetchPreLoginPreview()
                .onSuccess { preview ->
                    _uiState.update {
                        it.copy(
                            isProbingModem = false,
                            preview = preview,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isProbingModem = false,
                            preview = null,
                            errorMessage = (err as? ModemException)?.userMessage
                        )
                    }
                }
        }
    }

    fun submitLogin() {
        val state = _uiState.value
        if (state.isLoading) return
        if (state.passwordInput.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Masukkan password administrator modem.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val ipResult = runCatching {
                connectionManager.setModemIpOrUrl(state.modemIpInput)
            }
            if (ipResult.isFailure) {
                val ex = ipResult.exceptionOrNull()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = (ex as? ModemException)?.userMessage ?: "Alamat IP tidak valid."
                    )
                }
                return@launch
            }

            authManager.login(
                rawPassword = state.passwordInput,
                rememberCredentials = state.rememberCredentials
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        passwordInput = "",
                        isLoginSuccess = true
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = (err as? ModemException)?.userMessage
                            ?: "Gagal login ke modem."
                    )
                }
            }
        }
    }

    class Factory(
        private val connectionManager: ModemConnectionManager,
        private val authManager: ModemAuthenticationManager,
        private val repository: NetworkInformationRepository,
        private val credentialStore: CredentialStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LoginViewModel(connectionManager, authManager, repository, credentialStore) as T
    }
}
