package com.spectraq.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spectraq.app.auth.AuthManager
import com.spectraq.app.auth.AuthResult
import com.spectraq.app.auth.AuthState
import com.spectraq.app.auth.MechanicProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

import com.spectraq.app.auth.UserSession
import com.spectraq.app.network.ApiClient
import com.spectraq.app.network.ApiResult

data class LoginUiState(
    val enteredPin: String = "",
    val availableProfiles: List<MechanicProfile> = emptyList(),
    val selectedProfileId: String = "mech_demo",
    val selectedProfileName: String = "Demo mechanic",
    val shopName: String = AuthManager.DEFAULT_SHOP_NAME,
    val errorMessage: String? = null,
    val attemptsRemaining: Int? = null,
    val isLocked: Boolean = false,
    val lockoutRemainingSeconds: Long = 0L,
    val isAuthenticated: Boolean = false
) {
    val isPinComplete: Boolean
        get() = enteredPin.length == 6
}

class LoginViewModel(
    private val authManager: AuthManager = AuthManager()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LoginUiState(
            availableProfiles = authManager.getAvailableProfiles(),
            selectedProfileId = authManager.getAvailableProfiles().firstOrNull()?.id ?: "mech_demo",
            selectedProfileName = authManager.getAvailableProfiles().firstOrNull()?.name ?: "Demo mechanic"
        )
    )
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null

    init {
        checkLockoutStatus()
    }

    fun onDigitClick(digit: String) {
        if (_uiState.value.isLocked) return
        val current = _uiState.value.enteredPin
        if (current.length < 6) {
            val nextPin = current + digit
            _uiState.update { it.copy(enteredPin = nextPin, errorMessage = null) }
            if (nextPin.length == 6) {
                submitPin(nextPin)
            }
        }
    }

    fun onBackspaceClick() {
        if (_uiState.value.isLocked) return
        val current = _uiState.value.enteredPin
        if (current.isNotEmpty()) {
            _uiState.update { it.copy(enteredPin = current.dropLast(1), errorMessage = null) }
        }
    }

    fun onClearClick() {
        if (_uiState.value.isLocked) return
        _uiState.update { it.copy(enteredPin = "", errorMessage = null) }
    }

    fun onSelectProfile(profileId: String) {
        val profile = _uiState.value.availableProfiles.find { it.id == profileId } ?: return
        _uiState.update {
            it.copy(
                selectedProfileId = profile.id,
                selectedProfileName = profile.name,
                enteredPin = "",
                errorMessage = null
            )
        }
    }

    fun submitPin(pinToSubmit: String = _uiState.value.enteredPin) {
        if (_uiState.value.isLocked || pinToSubmit.length != 6) return

        ApiClient.activePin = pinToSubmit

        val result = authManager.authenticate(
            mechanicId = _uiState.value.selectedProfileId,
            pin = pinToSubmit
        )

        handleAuthResult(result)
    }

    fun onQuickBenchLogin() {
        if (_uiState.value.isLocked) return
        ApiClient.activePin = "222222"
        val result = authManager.quickBenchLogin()
        handleAuthResult(result)
    }

    private fun handleAuthResult(result: AuthResult) {
        when (result) {
            is AuthResult.Success -> {
                _uiState.update {
                    it.copy(
                        isAuthenticated = true,
                        enteredPin = "",
                        errorMessage = null,
                        attemptsRemaining = null
                    )
                }
            }
            is AuthResult.Failure -> {
                _uiState.update {
                    it.copy(
                        enteredPin = "",
                        errorMessage = result.message,
                        attemptsRemaining = result.attemptsRemaining
                    )
                }
            }
            is AuthResult.LockedOut -> {
                _uiState.update {
                    it.copy(
                        enteredPin = "",
                        isLocked = true,
                        lockoutRemainingSeconds = result.lockoutSeconds,
                        errorMessage = result.message
                    )
                }
                startLockoutCountdown()
            }
        }
    }

    private fun checkLockoutStatus() {
        if (authManager.isLockedOut()) {
            val remaining = authManager.getRemainingLockoutSeconds()
            _uiState.update {
                it.copy(
                    isLocked = true,
                    lockoutRemainingSeconds = remaining,
                    errorMessage = "Account locked due to 5 failed attempts. Please try again in ${remaining}s."
                )
            }
            startLockoutCountdown()
        }
    }

    private fun startLockoutCountdown() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val remaining = authManager.getRemainingLockoutSeconds()
                if (remaining <= 0L) {
                    _uiState.update {
                        it.copy(
                            isLocked = false,
                            lockoutRemainingSeconds = 0L,
                            errorMessage = null,
                            attemptsRemaining = null
                        )
                    }
                    break
                } else {
                    _uiState.update {
                        it.copy(lockoutRemainingSeconds = remaining)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        countdownJob?.cancel()
    }
}
