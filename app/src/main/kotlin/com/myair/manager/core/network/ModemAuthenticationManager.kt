package com.myair.manager.core.network

import com.myair.manager.core.security.CredentialStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface AuthState {
    data object LoggedOut : AuthState
    data object Authenticating : AuthState
    data class Authenticated(val stok: String) : AuthState
}

/**
 * Handles ZTE MC8501 ubus session lifecycle:
 * 1. Fetch zte_web_sault via web_login_info
 * 2. Compute uppercase SHA256(SHA256(password) + salt)
 * 3. Authenticate via web_login to obtain ubus_rpc_session (stok)
 * 4. Perform RSA + AES-256-GCM key exchange (web_crt_get + web_http_enstr_set)
 * 5. Transparently re-authenticate on -32002 session expiration when credentials are saved.
 */
class ModemAuthenticationManager(
    private val apiService: ModemApiService,
    private val connectionManager: ModemConnectionManager,
    private val credentialStore: CredentialStore
) {

    private val authMutex = Mutex()

    private val _authState = MutableStateFlow<AuthState>(AuthState.LoggedOut)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    @Volatile
    private var currentStok: String? = null

    @Volatile
    private var currentAesKeyHex: String? = null

    fun hasSavedCredentials(): Boolean = !credentialStore.getPassword().isNullOrEmpty()

    fun getCurrentAesKeyHex(): String? = currentAesKeyHex

    /**
     * Ensures the RSA + AES-256-GCM key exchange has succeeded for reading/writing encrypted fields
     * such as Wi-Fi passwords (key_encode / key).
     */
    suspend fun ensureAesKeyHex(stok: String): String? {
        currentAesKeyHex?.let { return it }
        return authMutex.withLock {
            currentAesKeyHex ?: run {
                setupAesKeyExchange(stok)
                currentAesKeyHex
            }
        }
    }

    suspend fun login(
        rawPassword: String,
        rememberCredentials: Boolean
    ): Result<String> = authMutex.withLock {
        performLoginInternal(rawPassword, rememberCredentials)
    }

    suspend fun tryAutoLogin(): Result<String> = authMutex.withLock {
        val savedPassword = credentialStore.getPassword()
            ?: return@withLock Result.failure(ModemException.SessionExpired())
        performLoginInternal(savedPassword, rememberCredentials = true)
    }

    suspend fun logout() = authMutex.withLock {
        val stok = currentStok
        if (!stok.isNullOrBlank()) {
            runCatching { apiService.logout(stok) }
        }
        clearSessionState(clearSavedPassword = true)
    }

    fun invalidateSession() {
        currentStok = null
        currentAesKeyHex = null
        connectionManager.clearCookies()
        _authState.value = AuthState.LoggedOut
    }

    /**
     * Executes an authenticated API block and automatically recovers once if the modem
     * responds with -32002 (SessionExpired) and encrypted credentials are saved.
     */
    suspend fun <T> executeAuthenticated(block: suspend (stok: String) -> T): T {
        val stok = currentStok ?: authMutex.withLock {
            currentStok ?: run {
                val saved = credentialStore.getPassword()
                    ?: throw ModemException.SessionExpired()
                performLoginInternal(saved, rememberCredentials = true).getOrThrow()
            }
        }

        return try {
            block(stok)
        } catch (expired: ModemException.SessionExpired) {
            val newStok = authMutex.withLock {
                val saved = credentialStore.getPassword()
                    ?: run {
                        invalidateSession()
                        throw expired
                    }
                performLoginInternal(saved, rememberCredentials = true)
                    .getOrElse { err ->
                        invalidateSession()
                        throw err
                    }
            }
            block(newStok)
        }
    }

    private suspend fun performLoginInternal(
        rawPassword: String,
        rememberCredentials: Boolean
    ): Result<String> {
        _authState.value = AuthState.Authenticating
        return try {
            val loginInfo = apiService.getLoginInfo()
            val lockLeft = loginInfo.optInt("login_fail_lock_lefttime") ?: 0
            val failRemaining = loginInfo.optInt("login_fail_num")
            if (lockLeft > 0 && (failRemaining == null || failRemaining <= 0)) {
                _authState.value = AuthState.LoggedOut
                return Result.failure(ModemException.AccountLocked(lockLeft))
            }

            val salt = loginInfo.optString("zte_web_sault")
            if (salt == null) {
                _authState.value = AuthState.LoggedOut
                return Result.failure(ModemException.InvalidResponse("zte_web_sault tidak ditemukan"))
            }

            val hashedPassword = ModemCrypto.computeLoginPasswordHash(rawPassword, salt)
            val loginResponse = apiService.login(hashedPassword)
            val resultCode = loginResponse.optString("result")

            when (resultCode) {
                "0" -> {
                    val stok = loginResponse.optString("ubus_rpc_session")
                    if (stok == null) {
                        _authState.value = AuthState.LoggedOut
                        return Result.failure(
                            ModemException.InvalidResponse("ubus_rpc_session kosong")
                        )
                    }

                    currentStok = stok
                    setupAesKeyExchange(stok)

                    credentialStore.saveModemIp(connectionManager.currentHostDisplay())
                    if (rememberCredentials) {
                        credentialStore.savePassword(rawPassword)
                    } else {
                        credentialStore.clearPassword()
                    }
                    _authState.value = AuthState.Authenticated(stok)
                    Result.success(stok)
                }

                "3" -> {
                    _authState.value = AuthState.LoggedOut
                    Result.failure(ModemException.LcdLoginConflict())
                }

                else -> {
                    _authState.value = AuthState.LoggedOut
                    val updatedInfo = runCatching { apiService.getLoginInfo() }.getOrNull()
                    val updatedLock = updatedInfo?.optInt("login_fail_lock_lefttime") ?: 0
                    val updatedLeft = updatedInfo?.optInt("login_fail_num")
                    if (updatedLock > 0 && (updatedLeft == null || updatedLeft <= 0)) {
                        Result.failure(ModemException.AccountLocked(updatedLock))
                    } else {
                        Result.failure(ModemException.LoginFailed(updatedLeft))
                    }
                }
            }
        } catch (e: ModemException) {
            _authState.value = AuthState.LoggedOut
            Result.failure(e)
        } catch (e: Exception) {
            _authState.value = AuthState.LoggedOut
            Result.failure(ModemException.InvalidResponse(e.message ?: "Error tidak diketahui", e))
        }
    }

    private suspend fun setupAesKeyExchange(stok: String) {
        runCatching {
            val crtResponse = apiService.getPublicKey(stok)
            val pem = crtResponse.optString("result") ?: return
            val aesKeyHex = ModemCrypto.generateAesKeyHex()
            val rsaEncrypted = ModemCrypto.encryptAesKeyWithRsaPem(aesKeyHex, pem)
            apiService.setEncryptedAesKey(stok, rsaEncrypted)
            currentAesKeyHex = aesKeyHex
        }
    }

    private fun clearSessionState(clearSavedPassword: Boolean) {
        currentStok = null
        currentAesKeyHex = null
        connectionManager.clearCookies()
        if (clearSavedPassword) {
            credentialStore.clearPassword()
        }
        _authState.value = AuthState.LoggedOut
    }
}
