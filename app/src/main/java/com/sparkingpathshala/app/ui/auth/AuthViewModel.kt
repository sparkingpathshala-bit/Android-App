package com.sparkingpathshala.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkingpathshala.app.data.local.UserEntity
import com.sparkingpathshala.app.data.repository.AppRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

sealed interface AuthUiState {
    object Idle : AuthUiState
    object Loading : AuthUiState
    data class Success(val user: UserEntity) : AuthUiState
    data class Error(val message: String) : AuthUiState
    object PendingApproval : AuthUiState
}

sealed interface GuardianOtpUiState {
    object Idle : GuardianOtpUiState
    object Sending : GuardianOtpUiState
    data class OtpSent(val parentsMobile: String, val infoMessage: String) : GuardianOtpUiState
    object Verifying : GuardianOtpUiState
    data class Verified(val parentsMobile: String, val consentToken: String, val consentTimestamp: Long) : GuardianOtpUiState
    data class Error(val message: String) : GuardianOtpUiState
}

class AuthViewModel(private val repository: AppRepository) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val _guardianOtpState = MutableStateFlow<GuardianOtpUiState>(GuardianOtpUiState.Idle)
    val guardianOtpState: StateFlow<GuardianOtpUiState> = _guardianOtpState.asStateFlow()

    val currentUser: StateFlow<UserEntity?> = repository.getUser()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun login(email: String, password: String) {
        val cleanEmail = email.trim()
        val cleanPassword = password.trim()
        if (cleanEmail.isBlank() || cleanPassword.isBlank()) {
            _uiState.value = AuthUiState.Error("Email and password cannot be empty")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            repository.login(cleanEmail, cleanPassword)
                .onSuccess { user ->
                    _uiState.value = AuthUiState.Success(user)
                }
                .onFailure { error ->
                    _uiState.value = AuthUiState.Error(error.localizedMessage ?: "Login failed. Check your connection.")
                }
        }
    }

    fun sendGuardianOtp(parentsMobile: String, studentEmail: String) {
        val mobileDigits = parentsMobile.filter { it.isDigit() }.takeLast(10)
        if (mobileDigits.length != 10) {
            _guardianOtpState.value = GuardianOtpUiState.Error("Guardian mobile must be 10 digits")
            return
        }
        viewModelScope.launch {
            _guardianOtpState.value = GuardianOtpUiState.Sending
            repository.sendGuardianOtp(mobileDigits, studentEmail.trim())
                .onSuccess { msg ->
                    _guardianOtpState.value = GuardianOtpUiState.OtpSent(mobileDigits, msg)
                }
                .onFailure { err ->
                    _guardianOtpState.value = GuardianOtpUiState.Error(err.localizedMessage ?: "Failed to send guardian OTP.")
                }
        }
    }

    fun verifyGuardianOtp(parentsMobile: String, otp: String) {
        val mobileDigits = parentsMobile.filter { it.isDigit() }.takeLast(10)
        val cleanOtp = otp.filter { it.isDigit() }
        if (mobileDigits.length != 10 || cleanOtp.length !in 4..8) {
            _guardianOtpState.value = GuardianOtpUiState.Error("Enter a valid 6-digit guardian OTP")
            return
        }
        viewModelScope.launch {
            _guardianOtpState.value = GuardianOtpUiState.Verifying
            repository.verifyGuardianOtp(mobileDigits, cleanOtp)
                .onSuccess { consentToken ->
                    _guardianOtpState.value = GuardianOtpUiState.Verified(
                        parentsMobile = mobileDigits,
                        consentToken = consentToken,
                        consentTimestamp = System.currentTimeMillis()
                    )
                }
                .onFailure { err ->
                    _guardianOtpState.value = GuardianOtpUiState.Error(err.localizedMessage ?: "Guardian OTP verification failed.")
                }
        }
    }

    fun resetGuardianOtp() {
        _guardianOtpState.value = GuardianOtpUiState.Idle
    }

    fun signup(
        name: String,
        email: String,
        classSelection: String,
        mobile: String,
        password: String,
        parentsMobile: String? = null,
        isMinor: Boolean = true
    ) {
        if (name.isBlank() || email.isBlank() || classSelection.isBlank() || mobile.isBlank() || password.isBlank()) {
            _uiState.value = AuthUiState.Error("All fields are required")
            return
        }
        val emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$".toRegex()
        if (!emailRegex.matches(email.trim())) {
            _uiState.value = AuthUiState.Error("Please enter a valid email address")
            return
        }
        val mobileRegex = "^[0-9]{10}$".toRegex()
        if (!mobileRegex.matches(mobile.trim())) {
            _uiState.value = AuthUiState.Error("Mobile number must be exactly 10 digits")
            return
        }
        if (password.length < 8) {
            _uiState.value = AuthUiState.Error("Password must be at least 8 characters long")
            return
        }
        val verifiedGuardian = _guardianOtpState.value as? GuardianOtpUiState.Verified
        if (isMinor && verifiedGuardian == null) {
            _uiState.value = AuthUiState.Error("Parent/guardian mobile OTP verification is required under DPDP Act §9.")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            repository.signup(
                name = name,
                email = email.trim(),
                classSelection = classSelection,
                mobile = mobile.trim(),
                password = password,
                parentsMobile = verifiedGuardian?.parentsMobile ?: parentsMobile?.trim(),
                isMinor = isMinor,
                guardianConsentVerified = verifiedGuardian != null,
                guardianOtpToken = verifiedGuardian?.consentToken,
                consentTimestamp = verifiedGuardian?.consentTimestamp
            )
                .onSuccess { _ ->
                    _uiState.value = AuthUiState.PendingApproval
                }
                .onFailure { error ->
                    _uiState.value = AuthUiState.Error(error.localizedMessage ?: "Registration failed.")
                }
        }
    }

    fun loginAsGuest() {
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            // DPDP Act §9 & Play Families compliance: ephemeral local guest with zero IP/location/device profiling
            repository.loginAsGuest().onSuccess { guestUser ->
                _uiState.value = AuthUiState.Success(guestUser)
            }.onFailure { err ->
                _uiState.value = AuthUiState.Error(err.localizedMessage ?: "Guest login failed.")
            }
        }
    }

    fun resetAuthState() {
        _uiState.value = AuthUiState.Idle
    }

    fun clearError() {
        if (_uiState.value is AuthUiState.Error || _uiState.value is AuthUiState.PendingApproval) {
            _uiState.value = AuthUiState.Idle
        }
    }

    fun logout(onComplete: (() -> Unit)? = null) {
        _uiState.value = AuthUiState.Idle
        viewModelScope.launch {
            repository.logout()
            _uiState.value = AuthUiState.Idle
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onComplete?.invoke()
            }
        }
    }

    fun deleteAccount(onResult: (Result<Unit>) -> Unit = {}) {
        _uiState.value = AuthUiState.Idle
        viewModelScope.launch {
            val result = repository.deleteAccount()
            _uiState.value = AuthUiState.Idle
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun forgotPassword(email: String, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val result = repository.forgotPassword(email)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    companion object {
        fun validateSignupPassword(password: String, confirmPassword: String): String? {
            if (password.length < 8) return "Password must be at least 8 characters"
            if (!password.any { it.isLetter() } || !password.any { it.isDigit() }) {
                return "Password must include at least one letter and one number"
            }
            if (password != confirmPassword) return "Passwords do not match"
            return null
        }
    }
}
