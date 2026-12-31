package com.sparkingpathshala.app.data.repository

import com.sparkingpathshala.app.core.AuthSessionManager
import com.sparkingpathshala.app.data.local.UserEntity
import com.sparkingpathshala.app.data.local.isGuest
import com.sparkingpathshala.app.data.remote.ForgotPasswordRequest
import com.sparkingpathshala.app.data.remote.GuardianOtpSendRequest
import com.sparkingpathshala.app.data.remote.GuardianOtpVerifyRequest
import com.sparkingpathshala.app.data.remote.LoginRequest
import com.sparkingpathshala.app.data.remote.RefreshTokenRequest
import com.sparkingpathshala.app.data.remote.ResendVerificationRequest
import com.sparkingpathshala.app.data.remote.SignupRequest
import com.sparkingpathshala.app.data.remote.UpdatePasswordRequest
import com.sparkingpathshala.app.security.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Handles user authentication, DPDP guardian OTP verification, session expiry, password reset,
 * guest sessions, and account deletion.
 */
internal class AuthRepositoryDelegate(
    private val support: RepositorySupport
) {
    private val api = support.api
    private val userDao = support.userDao
    private val logoutInFlight = AtomicBoolean(false)
    private val timestampBackfillInFlight = AtomicBoolean(false)

    fun getUser(): Flow<UserEntity?> = userDao.getUserFlow().map { user ->
        if (user != null) {
            val maxSessionAgeMs = 7L * 24 * 60 * 60 * 1000L
            val now = System.currentTimeMillis()

            val effectiveTimestamp = if (user.loginTimestamp <= 0L) {
                if (timestampBackfillInFlight.compareAndSet(false, true)) {
                    support.repositoryScope.launch {
                        try {
                            userDao.insertUser(user.copy(loginTimestamp = now))
                        } catch (_: Exception) {
                        } finally {
                            timestampBackfillInFlight.set(false)
                        }
                    }
                }
                now
            } else {
                user.loginTimestamp
            }

            if (user.role != "guest" && (now - effectiveTimestamp > maxSessionAgeMs)) {
                if (logoutInFlight.compareAndSet(false, true)) {
                    support.repositoryScope.launch {
                        try {
                            logout()
                        } finally {
                            logoutInFlight.set(false)
                        }
                    }
                }
                null
            } else if (user.role != "guest") {
                val decryptedToken = SecurityUtils.decrypt(user.token)
                if (decryptedToken.isBlank()) {
                    if (logoutInFlight.compareAndSet(false, true)) {
                        support.repositoryScope.launch {
                            try {
                                logout()
                            } finally {
                                logoutInFlight.set(false)
                            }
                        }
                    }
                    null
                } else {
                    user.copy(loginTimestamp = effectiveTimestamp, token = decryptedToken)
                }
            } else {
                user.copy(loginTimestamp = effectiveTimestamp, token = "")
            }
        } else {
            null
        }
    }

    suspend fun login(email: String, password: String): Result<UserEntity> = withContext(Dispatchers.IO) {
        try {
            val cleanIdentifier = email.trim()
            val cleanPassword = password.trim()
            val response = api.login(LoginRequest(cleanIdentifier, cleanPassword))
            val rawToken = response.token?.trim().orEmpty()
            val remoteUser = response.user
            val remoteId = remoteUser?.id?.trim().orEmpty()
            if (rawToken.isEmpty() || remoteUser == null || remoteId.isEmpty()) {
                return@withContext Result.failure(Exception("Invalid login response from server. Please try again."))
            }
            val status = remoteUser.status.orEmpty().trim().lowercase()
            if (status == "pending_approval" || status == "pending") {
                return@withContext Result.failure(Exception("Your registration request is pending admin approval. You will be able to log in once the admin approves your account."))
            } else if (status == "inactive") {
                return@withContext Result.failure(Exception("Your account is locked or inactive. Please contact the administrator."))
            } else if (status == "rejected") {
                return@withContext Result.failure(Exception("Your registration request has been rejected. Please contact support."))
            }
            val userEntity = UserEntity(
                id = remoteId,
                name = remoteUser.name?.takeIf { it.isNotBlank() } ?: cleanIdentifier,
                email = remoteUser.email?.takeIf { it.isNotBlank() } ?: cleanIdentifier,
                rollNo = "SP-$remoteId",
                classLevel = remoteUser.classSelection?.takeIf { it.isNotBlank() } ?: "All",
                token = SecurityUtils.encrypt(rawToken),
                role = remoteUser.role?.takeIf { it.isNotBlank() } ?: "student",
                loginTimestamp = System.currentTimeMillis()
            )
            try {
                support.okHttpClient.cache?.evictAll()
            } catch (_: Exception) {}
            userDao.clearUser()
            userDao.insertUser(userEntity)
            val requiresPasswordChange = remoteUser.mustChangePassword == true
            AuthSessionManager.setMustChangePassword(support.appContext, remoteId, requiresPasswordChange)
            support.insertWelcomeNotificationForUser(userEntity.id)
            Result.success(userEntity.copy(token = rawToken))
        } catch (e: HttpException) {
            val errorMsg = SecurityUtils.extractSafeHttpErrorMessage(
                e,
                "Invalid credentials. Please check your details and try again."
            )
            Result.failure(Exception(errorMsg))
        } catch (e: Exception) {
            support.safeFailure(e, "Login failed. Please check your connection.")
        }
    }

    suspend fun signup(
        name: String,
        email: String,
        classSelection: String,
        mobile: String,
        password: String,
        parentsMobile: String?,
        isMinor: Boolean,
        guardianConsentVerified: Boolean,
        guardianOtpToken: String?,
        consentTimestamp: Long?
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanName = SecurityUtils.sanitizeInput(name, 100)
            val cleanEmail = SecurityUtils.sanitizeEmail(email)
            val cleanClass = SecurityUtils.sanitizeInput(classSelection, 30)
            val cleanMobile = SecurityUtils.sanitizeMobile(mobile)
            val rawGuardianContact = parentsMobile?.trim().orEmpty()
            val isGuardianEmail = rawGuardianContact.contains("@")
            val cleanGuardianEmail = if (isGuardianEmail) SecurityUtils.sanitizeEmail(rawGuardianContact).ifBlank { null } else null
            val cleanParentsMobile = if (!isGuardianEmail && rawGuardianContact.isNotEmpty() && rawGuardianContact != "N/A") {
                SecurityUtils.sanitizeMobile(rawGuardianContact).ifBlank { null }
            } else null
            val cleanPassword = password.trim()

            if (isMinor && (!guardianConsentVerified || (cleanParentsMobile == null || cleanParentsMobile.length != 10))) {
                return@withContext Result.failure(
                    Exception("A valid 10-digit parent/guardian mobile number and consent are required for students under 18.")
                )
            }

            val response = api.signup(
                SignupRequest(
                    name = cleanName,
                    email = cleanEmail,
                    classSelection = cleanClass,
                    mobile = cleanMobile,
                    password = cleanPassword,
                    parentsMobile = cleanParentsMobile ?: "N/A",
                    isMinor = isMinor,
                    guardianConsentVerified = guardianConsentVerified,
                    guardianConsent = guardianConsentVerified,
                    guardianOtpToken = guardianOtpToken,
                    consentTimestamp = consentTimestamp ?: System.currentTimeMillis(),
                    guardianEmail = cleanGuardianEmail
                )
            )

            Result.success(response.message)
        } catch (e: HttpException) {
            val errorMsg = SecurityUtils.extractSafeHttpErrorMessage(
                e,
                "Registration failed. Please check your details."
            )
            Result.failure(Exception(errorMsg))
        } catch (e: Exception) {
            support.safeFailure(e, "Registration failed. Please check your connection.")
        }
    }

    suspend fun sendGuardianOtp(parentsMobile: String, studentEmail: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanStudentEmail = SecurityUtils.sanitizeEmail(studentEmail)
            val trimmedTarget = parentsMobile.trim()
            val isEmail = trimmedTarget.contains("@")
            if (isEmail) {
                val cleanGuardianEmail = SecurityUtils.sanitizeEmail(trimmedTarget)
                val emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$".toRegex()
                if (!emailRegex.matches(cleanGuardianEmail)) {
                    return@withContext Result.failure(Exception("Please enter a valid parent/guardian email address."))
                }
                val response = api.sendGuardianOtp(
                    GuardianOtpSendRequest(
                        parentsMobile = "",
                        studentEmail = cleanStudentEmail,
                        guardianEmail = cleanGuardianEmail
                    )
                )
                Result.success(response.message)
            } else {
                val cleanGuardianMobile = SecurityUtils.sanitizeMobile(trimmedTarget)
                if (cleanGuardianMobile.length != 10) {
                    return@withContext Result.failure(Exception("Parent/guardian mobile number must be 10 digits."))
                }
                val response = api.sendGuardianOtp(GuardianOtpSendRequest(cleanGuardianMobile, cleanStudentEmail))
                Result.success(response.message)
            }
        } catch (e: HttpException) {
            Result.failure(
                Exception(
                    SecurityUtils.extractSafeHttpErrorMessage(
                        e,
                        "Unable to send guardian email OTP right now. Please confirm email OTP is enabled on the server."
                    )
                )
            )
        } catch (e: Exception) {
            support.safeFailure(e, "Unable to send guardian verification OTP. Please check your connection.")
        }
    }

    suspend fun verifyGuardianOtp(parentsMobile: String, otp: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val trimmedTarget = parentsMobile.trim()
            val isEmail = trimmedTarget.contains("@")
            val cleanOtp = otp.filter { it.isDigit() }
            if (cleanOtp.length !in 4..8) {
                return@withContext Result.failure(Exception("Enter a valid guardian OTP code."))
            }
            val request = if (isEmail) {
                val cleanGuardianEmail = SecurityUtils.sanitizeEmail(trimmedTarget)
                val emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$".toRegex()
                if (!emailRegex.matches(cleanGuardianEmail)) {
                    return@withContext Result.failure(Exception("Enter a valid parent/guardian email address."))
                }
                GuardianOtpVerifyRequest(
                    parentsMobile = "",
                    otp = cleanOtp,
                    guardianEmail = cleanGuardianEmail
                )
            } else {
                val cleanGuardianMobile = SecurityUtils.sanitizeMobile(trimmedTarget)
                if (cleanGuardianMobile.length != 10) {
                    return@withContext Result.failure(Exception("Enter a valid guardian OTP code."))
                }
                GuardianOtpVerifyRequest(cleanGuardianMobile, cleanOtp)
            }
            val response = api.verifyGuardianOtp(request)
            val token = response.consentToken
            if (response.verified && !token.isNullOrBlank()) {
                Result.success(token)
            } else {
                Result.failure(Exception(response.message?.takeIf { SecurityUtils.isSafeUserErrorMessage(it) } ?: "Invalid or expired guardian OTP."))
            }
        } catch (e: HttpException) {
            Result.failure(Exception(SecurityUtils.extractSafeHttpErrorMessage(e, "Guardian OTP verification failed.")))
        } catch (e: Exception) {
            support.safeFailure(e, "Guardian OTP verification failed. Please check your connection.")
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        val token = support.getAuthToken()
        if (token.isNotBlank()) {
            try {
                api.logout(token)
            } catch (_: Exception) {
                // Best-effort remote token revocation; always clear local session cleanly
            }
        }
        support.resetSyncCursors()
        AuthSessionManager.clearLocalSession(support.db, support.okHttpClient, support.appContext)
    }

    suspend fun resendSignupVerification(email: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanEmail = SecurityUtils.sanitizeEmail(email)
            val emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$".toRegex()
            if (!emailRegex.matches(cleanEmail)) {
                return@withContext Result.failure(Exception("Please enter a valid email address."))
            }
            val response = api.resendSignupVerification(ResendVerificationRequest(cleanEmail))
            Result.success(
                response.message.takeIf { it.isNotBlank() && SecurityUtils.isSafeUserErrorMessage(it) }
                    ?: "Verification email sent! Please check your inbox and spam folder."
            )
        } catch (e: HttpException) {
            Result.failure(
                Exception(
                    SecurityUtils.extractSafeHttpErrorMessage(
                        e,
                        "Could not resend verification email right now. Please try again."
                    )
                )
            )
        } catch (e: Exception) {
            support.safeFailure(e, "Unable to resend verification email. Please check your connection.")
        }
    }

    suspend fun forgotPassword(email: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanEmail = SecurityUtils.sanitizeEmail(email)
            val emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$".toRegex()
            if (!emailRegex.matches(cleanEmail)) {
                return@withContext Result.failure(Exception("Please enter a valid email address."))
            }
            val response = api.forgotPassword(ForgotPasswordRequest(cleanEmail))
            Result.success(
                response.message.takeIf { it.isNotBlank() && SecurityUtils.isSafeUserErrorMessage(it) }
                    ?: "If an account exists for that email, a password reset link has been sent."
            )
        } catch (e: HttpException) {
            Result.failure(
                Exception(
                    SecurityUtils.extractSafeHttpErrorMessage(
                        e,
                        "Unable to process password reset right now. Please try again."
                    )
                )
            )
        } catch (e: Exception) {
            support.safeFailure(e, "Unable to request password reset. Please check your connection.")
        }
    }

    suspend fun refreshSessionToken(refreshToken: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanRefresh = refreshToken.trim()
            if (cleanRefresh.isEmpty()) {
                return@withContext Result.failure(Exception("Missing refresh token."))
            }
            val response = api.refreshToken(RefreshTokenRequest(cleanRefresh))
            val newToken = response.token?.trim().orEmpty()
            if (newToken.isEmpty()) {
                return@withContext Result.failure(Exception("Session expired. Please log in again."))
            }
            val currentUser = userDao.getUserDirect()
            if (currentUser != null && !currentUser.isGuest()) {
                userDao.insertUser(
                    currentUser.copy(
                        token = SecurityUtils.encrypt(newToken),
                        loginTimestamp = System.currentTimeMillis()
                    )
                )
            }
            Result.success(newToken)
        } catch (e: HttpException) {
            Result.failure(Exception(SecurityUtils.extractSafeHttpErrorMessage(e, "Session refresh failed.")))
        } catch (e: Exception) {
            support.safeFailure(e, "Session refresh failed. Please check your connection.")
        }
    }

    suspend fun deleteAccount(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = userDao.getUserDirect()
            val token = support.getAuthToken()
            if (token.isEmpty() || user == null) return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteAccount(token)
            support.resetSyncCursors()
            support.notificationStateStore.clearUser(user.id)
            AuthSessionManager.purgeAllDataForUser(
                db = support.db,
                okHttpClient = support.okHttpClient,
                context = support.appContext,
                userId = user.id
            )
            Result.success(Unit)
        } catch (e: HttpException) {
            Result.failure(Exception(SecurityUtils.extractSafeHttpErrorMessage(e, "Account deletion failed. Please try again.")))
        } catch (e: Exception) {
            support.safeFailure(e, "Account deletion failed. Please check your connection.")
        }
    }

    suspend fun updatePassword(current: String, new: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.updatePassword(token, UpdatePasswordRequest(current, new))
            val currentUser = userDao.getUserDirect()
            AuthSessionManager.setMustChangePassword(support.appContext, currentUser?.id, false)
            Result.success(Unit)
        } catch (e: HttpException) {
            Result.failure(Exception(SecurityUtils.extractSafeHttpErrorMessage(e, "Password update failed. Please try again.")))
        } catch (e: Exception) {
            support.safeFailure(e, "Password update failed. Please check your connection.")
        }
    }

    suspend fun loginAsGuest(guestId: String): Result<UserEntity> = withContext(Dispatchers.IO) {
        try {
            val safeGuestId = guestId.ifBlank { "guest_local" }
            val guestUser = UserEntity(
                id = safeGuestId,
                name = "Guest Student",
                email = "$safeGuestId@sparkingpathshala.in",
                rollNo = "SP-GUEST",
                classLevel = "Class 10",
                token = "guest_token_$safeGuestId",
                role = "guest"
            )
            userDao.insertUser(guestUser)
            support.insertWelcomeNotificationForUser(guestUser.id)
            Result.success(guestUser)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }
}
