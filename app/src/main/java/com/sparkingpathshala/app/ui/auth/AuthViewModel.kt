package com.sparkingpathshala.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sparkingpathshala.app.data.local.UserEntity
import com.sparkingpathshala.app.data.remote.AiCourseRegistrationRequest
import com.sparkingpathshala.app.data.remote.FormMetaResponse
import com.sparkingpathshala.app.data.remote.SubmitEnquiryRequest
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

    private val _pendingSignupMessage = MutableStateFlow<String?>(null)
    val pendingSignupMessage: StateFlow<String?> = _pendingSignupMessage.asStateFlow()

    @Volatile
    private var lastAdmissionSubmitMs: Long = 0L
    @Volatile
    private var lastAiCourseSubmitMs: Long = 0L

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

    fun sendGuardianOtp(parentsContact: String, studentEmail: String) {
        val trimmed = parentsContact.trim()
        val isEmail = trimmed.contains("@")
        val normalizedTarget = if (isEmail) {
            if (!EMAIL_REGEX.matches(trimmed)) {
                _guardianOtpState.value = GuardianOtpUiState.Error("Enter a valid 10-digit parent/guardian mobile number")
                return
            }
            trimmed
        } else {
            val mobileDigits = trimmed.filter { it.isDigit() }.takeLast(10)
            if (mobileDigits.length != 10) {
                _guardianOtpState.value = GuardianOtpUiState.Error("Enter a valid 10-digit parent/guardian mobile number")
                return
            }
            mobileDigits
        }
        viewModelScope.launch {
            _guardianOtpState.value = GuardianOtpUiState.Sending
            repository.sendGuardianOtp(normalizedTarget, studentEmail.trim())
                .onSuccess { msg ->
                    _guardianOtpState.value = GuardianOtpUiState.OtpSent(normalizedTarget, msg)
                }
                .onFailure { err ->
                    _guardianOtpState.value = GuardianOtpUiState.Error(err.localizedMessage ?: "Failed to send guardian OTP.")
                }
        }
    }

    fun verifyGuardianOtp(parentsContact: String, otp: String) {
        val trimmed = parentsContact.trim()
        val isEmail = trimmed.contains("@")
        val normalizedTarget = if (isEmail) trimmed else trimmed.filter { it.isDigit() }.takeLast(10)
        val cleanOtp = otp.filter { it.isDigit() }
        val validTarget = if (isEmail) EMAIL_REGEX.matches(normalizedTarget) else normalizedTarget.length == 10
        if (!validTarget || cleanOtp.length !in 4..8) {
            _guardianOtpState.value = GuardianOtpUiState.Error("Enter a valid guardian OTP code")
            return
        }
        viewModelScope.launch {
            _guardianOtpState.value = GuardianOtpUiState.Verifying
            repository.verifyGuardianOtp(normalizedTarget, cleanOtp)
                .onSuccess { consentToken ->
                    _guardianOtpState.value = GuardianOtpUiState.Verified(
                        parentsMobile = normalizedTarget,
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
        isMinor: Boolean = true,
        guardianConsentAccepted: Boolean = true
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
        val passwordError = validateSignupPassword(password, password)
        if (passwordError != null) {
            _uiState.value = AuthUiState.Error(passwordError)
            return
        }
        val cleanParentsMobile = parentsMobile?.filter { it.isDigit() }?.takeLast(10).orEmpty()
        if (isMinor && !mobileRegex.matches(cleanParentsMobile)) {
            _uiState.value = AuthUiState.Error("Parent/guardian mobile number must be exactly 10 digits")
            return
        }
        if (!guardianConsentAccepted) {
            _uiState.value = AuthUiState.Error("Please confirm parent/guardian consent to continue.")
            return
        }
        val verifiedGuardian = _guardianOtpState.value as? GuardianOtpUiState.Verified
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            repository.signup(
                name = name,
                email = email.trim(),
                classSelection = classSelection,
                mobile = mobile.trim(),
                password = password,
                parentsMobile = if (cleanParentsMobile.length == 10) cleanParentsMobile else "N/A",
                isMinor = isMinor,
                guardianConsentVerified = guardianConsentAccepted,
                guardianOtpToken = verifiedGuardian?.consentToken,
                consentTimestamp = verifiedGuardian?.consentTimestamp ?: System.currentTimeMillis()
            )
                .onSuccess { msg ->
                    _pendingSignupMessage.value = msg.takeIf { it.isNotBlank() }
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
            _pendingSignupMessage.value = null
            _uiState.value = AuthUiState.Idle
        }
    }

    fun resendSignupVerification(email: String, onResult: (Result<String>) -> Unit) {
        val waitSeconds = resendRateLimiter.tryAcquireOrWaitSeconds()
        if (waitSeconds > 0) {
            onResult(
                Result.failure(
                    Exception("Too many resend attempts. Please wait ${waitSeconds}s before trying again (max 2 per minute).")
                )
            )
            return
        }
        viewModelScope.launch {
            val result = repository.resendSignupVerification(email)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(result)
            }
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

    fun getAdmissionFormMeta(onResult: (Result<FormMetaResponse>) -> Unit) {
        viewModelScope.launch {
            val result = repository.getAdmissionFormMeta()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun submitCoachingAdmissionFull(
        context: android.content.Context,
        studentName: String,
        dob: String,
        fatherName: String,
        motherName: String,
        classSelection: String,
        schoolName: String,
        permanentAddress: String,
        mobile: String,
        altMobile: String,
        email: String,
        marksheetType: String,
        marksheetValue: String,
        termsAccepted: Boolean,
        photoUri: android.net.Uri?,
        signatureUri: android.net.Uri?,
        formToken: String,
        onResult: (Result<String>) -> Unit
    ) {
        val cooldownMs = 60_000L
        val elapsed = System.currentTimeMillis() - lastAdmissionSubmitMs
        if (lastAdmissionSubmitMs > 0L && elapsed < cooldownMs) {
            val waitSec = ((cooldownMs - elapsed) / 1000L).coerceAtLeast(1L)
            onResult(Result.failure(Exception("Please wait ${waitSec}s before submitting again.")))
            return
        }
        val err = validateCoachingAdmissionFull(
            studentName = studentName,
            dob = dob,
            fatherName = fatherName,
            motherName = motherName,
            classSelection = classSelection,
            schoolName = schoolName,
            permanentAddress = permanentAddress,
            mobile = mobile,
            altMobile = altMobile,
            email = email,
            marksheetValue = marksheetValue,
            termsAccepted = termsAccepted
        )
        if (err != null) {
            onResult(Result.failure(Exception(err)))
            return
        }
        viewModelScope.launch {
            val res = repository.submitCoachingAdmission(
                context = context,
                studentName = studentName,
                dob = dob,
                fatherName = fatherName,
                motherName = motherName,
                classSelection = classSelection,
                schoolName = schoolName,
                permanentAddress = permanentAddress,
                mobile = mobile,
                altMobile = altMobile,
                email = email,
                marksheetType = marksheetType,
                marksheetValue = marksheetValue,
                termsAccepted = termsAccepted,
                photoUri = photoUri,
                signatureUri = signatureUri,
                formToken = formToken
            )
            if (res.isSuccess) lastAdmissionSubmitMs = System.currentTimeMillis()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    fun submitAiCourseFull(
        studentName: String,
        dob: String,
        classSelection: String,
        schoolName: String,
        parentName: String,
        mobile: String,
        email: String,
        experienceLevel: String,
        preferredSlot: String,
        termsAccepted: Boolean,
        formToken: String,
        onResult: (Result<String>) -> Unit
    ) {
        val cooldownMs = 60_000L
        val elapsed = System.currentTimeMillis() - lastAiCourseSubmitMs
        if (lastAiCourseSubmitMs > 0L && elapsed < cooldownMs) {
            val waitSec = ((cooldownMs - elapsed) / 1000L).coerceAtLeast(1L)
            onResult(Result.failure(Exception("Please wait ${waitSec}s before submitting again.")))
            return
        }
        val err = validateAiCourseRegistration(
            studentName = studentName,
            dateOfBirth = dob,
            parentName = parentName,
            mobile = mobile,
            email = email,
            classSelection = classSelection,
            privacyAccepted = termsAccepted,
            dataConsentAccepted = termsAccepted
        )
        if (err != null) {
            onResult(Result.failure(Exception(err)))
            return
        }
        if (schoolName.isBlank()) {
            onResult(Result.failure(Exception("School / College name is required")))
            return
        }
        viewModelScope.launch {
            val res = repository.submitAiCourseRegistration(
                AiCourseRegistrationRequest(
                    studentName = studentName.trim(),
                    dob = dob.trim(),
                    classSelection = classSelection.trim(),
                    schoolName = schoolName.trim(),
                    parentName = parentName.trim(),
                    mobile = mobile.filter { it.isDigit() }.takeLast(10),
                    email = email.trim(),
                    experienceLevel = experienceLevel,
                    preferredSlot = preferredSlot,
                    termsAccepted = termsAccepted,
                    formToken = formToken,
                    websiteUrl = ""
                )
            )
            if (res.isSuccess) lastAiCourseSubmitMs = System.currentTimeMillis()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    fun submitAdmissionRegistration(
        studentName: String,
        parentName: String,
        mobile: String,
        email: String,
        classSelection: String,
        preferredBatch: String,
        notes: String,
        consentAccepted: Boolean,
        onResult: (Result<String>) -> Unit
    ) {
        val validationError = validateAdmissionRegistration(
            studentName = studentName,
            mobile = mobile,
            email = email,
            classSelection = classSelection,
            consentAccepted = consentAccepted
        )
        if (validationError != null) {
            onResult(Result.failure(Exception(validationError)))
            return
        }
        val cleanName = studentName.trim()
        val cleanParent = parentName.trim().ifBlank { "Not specified" }
        val cleanMobile = mobile.filter { it.isDigit() }.takeLast(10)
        val cleanEmail = email.trim()
        val cleanNotes = notes.trim().ifBlank { "None" }
        val message = buildString {
            appendLine("[FORM: ADMISSION_REGISTRATION]")
            appendLine("Parent/Guardian: $cleanParent")
            appendLine("Preferred Batch: ${preferredBatch.ifBlank { "Flexible" }}")
            appendLine("Notes: $cleanNotes")
            append("Consent: DPDP Privacy Policy & Data Consent accepted.")
        }
        viewModelScope.launch {
            val result = repository.submitEnquiry(
                SubmitEnquiryRequest(
                    name = cleanName,
                    email = cleanEmail,
                    mobile = cleanMobile,
                    classSelection = classSelection.trim(),
                    subject = FORM_SUBJECT_ADMISSION,
                    message = message
                )
            )
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun submitAiCourseRegistration(
        studentName: String,
        dateOfBirth: String,
        parentName: String,
        mobile: String,
        email: String,
        classSelection: String,
        batchPreference: String,
        privacyAccepted: Boolean,
        dataConsentAccepted: Boolean,
        onResult: (Result<String>) -> Unit
    ) {
        val validationError = validateAiCourseRegistration(
            studentName = studentName,
            dateOfBirth = dateOfBirth,
            parentName = parentName,
            mobile = mobile,
            email = email,
            classSelection = classSelection,
            privacyAccepted = privacyAccepted,
            dataConsentAccepted = dataConsentAccepted
        )
        if (validationError != null) {
            onResult(Result.failure(Exception(validationError)))
            return
        }
        val cleanName = studentName.trim()
        val cleanDob = dateOfBirth.trim()
        val cleanParent = parentName.trim()
        val cleanMobile = mobile.filter { it.isDigit() }.takeLast(10)
        val cleanEmail = email.trim()
        val message = buildString {
            appendLine("[FORM: FREE_AI_COURSE]")
            appendLine("Date of Birth: $cleanDob")
            appendLine("Parent/Guardian: $cleanParent")
            appendLine("Batch Preference: ${batchPreference.ifBlank { "Weekend Morning" }}")
            append("Consent: Privacy Policy & DPDP Data Consent accepted (Free Weekly 1-hr AI Basic Learning Course).")
        }
        viewModelScope.launch {
            val result = repository.submitEnquiry(
                SubmitEnquiryRequest(
                    name = cleanName,
                    email = cleanEmail,
                    mobile = cleanMobile,
                    classSelection = classSelection.trim(),
                    subject = FORM_SUBJECT_AI_COURSE,
                    message = message
                )
            )
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    companion object {
        const val FORM_SUBJECT_ADMISSION = "Registration for Admission"
        const val FORM_SUBJECT_AI_COURSE = "Free Weekly AI Course"

        private val EMAIL_REGEX = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$".toRegex()
        private val MOBILE_REGEX = "^[0-9]{10}$".toRegex()

        fun validateSignupPassword(password: String, confirmPassword: String): String? {
            if (password.length < 8) return "Password must be at least 8 characters"
            if (!password.any { it.isLetter() } || !password.any { it.isDigit() }) {
                return "Password must include at least one letter and one number"
            }
            if (password != confirmPassword) return "Passwords do not match"
            return null
        }

        fun validateCoachingAdmissionFull(
            studentName: String,
            dob: String,
            fatherName: String,
            motherName: String,
            classSelection: String,
            schoolName: String,
            permanentAddress: String,
            mobile: String,
            altMobile: String,
            email: String,
            marksheetValue: String,
            termsAccepted: Boolean
        ): String? {
            if (studentName.isBlank()) return "Student name is required"
            if (dob.isBlank()) return "Date of birth is required"
            if (fatherName.isBlank()) return "Father's name is required"
            if (motherName.isBlank()) return "Mother's name is required"
            if (classSelection.isBlank()) return "Please select a class"
            if (schoolName.isBlank()) return "School / College name is required"
            if (permanentAddress.isBlank()) return "Permanent address is required"
            val indianMobileRegex = "^[6-9][0-9]{9}$".toRegex()
            val cleanMobile = mobile.filter { it.isDigit() }
            if (!indianMobileRegex.matches(cleanMobile)) return "Enter a valid 10-digit Indian mobile number (starting with 6-9)"
            val cleanAlt = altMobile.filter { it.isDigit() }
            if (cleanAlt.isNotEmpty() && !indianMobileRegex.matches(cleanAlt)) {
                return "Alternate contact number must be a valid 10-digit mobile number"
            }
            if (!EMAIL_REGEX.matches(email.trim())) return "Please enter a valid email address"
            val score = marksheetValue.toDoubleOrNull()
            if (score == null || score < 0.0 || score > 100.0) {
                return "Enter a valid previous year marksheet score (0–100)"
            }
            if (!termsAccepted) return "Please accept Terms & Conditions, Privacy Policy, and Data Consent"
            return null
        }

        fun validateAdmissionRegistration(
            studentName: String,
            mobile: String,
            email: String,
            classSelection: String,
            consentAccepted: Boolean
        ): String? {
            if (studentName.isBlank()) return "Student name is required"
            val digits = mobile.filter { it.isDigit() }
            if (!MOBILE_REGEX.matches(digits)) return "Please enter a valid 10-digit mobile number"
            if (!EMAIL_REGEX.matches(email.trim())) return "Please enter a valid email address"
            if (classSelection.isBlank()) return "Please select a class or stream"
            if (!consentAccepted) return "Please accept the Privacy Policy & Data Consent to continue"
            return null
        }

        const val RESEND_MAX_PER_MINUTE = 2
        const val RESEND_WINDOW_MS = 60_000L

        internal class ResendVerificationRateLimiter(
            private val maxPerWindow: Int = RESEND_MAX_PER_MINUTE,
            private val windowMs: Long = RESEND_WINDOW_MS,
            private val clockMs: () -> Long = System::currentTimeMillis
        ) {
            private val timestamps = ArrayDeque<Long>()

            @Synchronized
            fun tryAcquireOrWaitSeconds(): Int {
                val now = clockMs()
                while (timestamps.isNotEmpty() && now - timestamps.first() >= windowMs) {
                    timestamps.removeFirst()
                }
                if (timestamps.size < maxPerWindow) {
                    timestamps.addLast(now)
                    return 0
                }
                val remainingMs = (windowMs - (now - timestamps.first())).coerceAtLeast(1L)
                return ((remainingMs + 999L) / 1000L).toInt()
            }

            @Synchronized
            fun reset() {
                timestamps.clear()
            }
        }

        internal val resendRateLimiter = ResendVerificationRateLimiter()

        fun validateAiCourseRegistration(
            studentName: String,
            dateOfBirth: String,
            parentName: String,
            mobile: String,
            email: String,
            classSelection: String,
            privacyAccepted: Boolean,
            dataConsentAccepted: Boolean
        ): String? {
            if (studentName.isBlank()) return "Student name is required"
            if (dateOfBirth.isBlank()) return "Date of birth is required"
            if (parentName.isBlank()) return "Parent / Guardian name is required"
            val digits = mobile.filter { it.isDigit() }
            if (!MOBILE_REGEX.matches(digits)) return "Please enter a valid 10-digit WhatsApp / Mobile number"
            if (!EMAIL_REGEX.matches(email.trim())) return "Please enter a valid email address for the confirmation link"
            if (classSelection.isBlank()) return "Please select your class (Class 8 and above)"
            if (!privacyAccepted || !dataConsentAccepted) {
                return "Please accept both the Privacy Policy and Data Consent checkboxes"
            }
            return null
        }
    }
}
