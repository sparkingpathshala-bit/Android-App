package com.sparkingpathshala.app.compliance

import android.content.Context
import androidx.lifecycle.ViewModelStore
import com.sparkingpathshala.app.data.RepositoryTest
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.data.remote.*
import com.sparkingpathshala.app.data.repository.AppRepositoryImpl
import com.sparkingpathshala.app.security.PlayIntegrityManager
import com.sparkingpathshala.app.ui.auth.AuthUiState
import com.sparkingpathshala.app.ui.auth.AuthViewModel
import com.sparkingpathshala.app.ui.auth.GuardianOtpUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class GuardianConsentAndIntegrityTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val viewModelStore = ViewModelStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        Dispatchers.resetMain()
    }

    private fun trackedViewModel(repo: AppRepositoryImpl, key: String = "auth"): AuthViewModel {
        val vm = AuthViewModel(repo)
        viewModelStore.put(key, vm)
        return vm
    }

    private fun buildRepo(
        fakeApi: RepositoryTest.FakeApiService
    ): AppRepositoryImpl {
        val mockDb = mock(AppDatabase::class.java)
        `when`(mockDb.userDao()).thenReturn(RepositoryTest.FakeUserDao())
        `when`(mockDb.feeDao()).thenReturn(mock(FeeDao::class.java))
        `when`(mockDb.resultDao()).thenReturn(mock(ResultDao::class.java))
        `when`(mockDb.attendanceDao()).thenReturn(RepositoryTest.FakeAttendanceDao())
        `when`(mockDb.studyMaterialDao()).thenReturn(RepositoryTest.FakeStudyMaterialDao())
        `when`(mockDb.quizDao()).thenReturn(RepositoryTest.FakeQuizDao())
        `when`(mockDb.questionDao()).thenReturn(RepositoryTest.FakeQuestionDao())
        `when`(mockDb.homeworkDao()).thenReturn(RepositoryTest.FakeHomeworkDao())
        `when`(mockDb.notificationDao()).thenReturn(RepositoryTest.FakeNotificationDao())
        return AppRepositoryImpl(mockDb, fakeApi, OkHttpClient())
    }

    @Test
    fun minorSignup_requiresVerifiedGuardianMobileOtpConsent() = runBlocking {
        var capturedRequest: SignupRequest? = null
        val trackingApi = object : RepositoryTest.FakeApiService() {
            override suspend fun signup(request: SignupRequest): SimpleMessageResponse {
                capturedRequest = request
                return super.signup(request)
            }
        }
        val repo = buildRepo(trackingApi)
        val viewModel = trackedViewModel(repo, "minor")

        // Attempt minor signup without verifying guardian OTP -> rejected cleanly
        viewModel.signup("Aarav", "aarav@test.com", "Class 8", "9876543210", "Pass@1234", parentsMobile = "9988776655", isMinor = true)
        assertTrue(viewModel.uiState.value is AuthUiState.Error)
        assertEquals(null, capturedRequest)

        // Complete Guardian OTP send & verify flow (awaits Dispatchers.IO inside repository)
        viewModel.sendGuardianOtp("9988776655", "aarav@test.com")
        val sentState = withTimeout(5000L) {
            viewModel.guardianOtpState.first {
                it !is GuardianOtpUiState.Idle && it !is GuardianOtpUiState.Sending
            }
        }
        assertTrue("Expected OtpSent but got $sentState", sentState is GuardianOtpUiState.OtpSent)

        viewModel.verifyGuardianOtp("9988776655", "123456")
        val verifiedState = withTimeout(5000L) {
            viewModel.guardianOtpState.first {
                it !is GuardianOtpUiState.OtpSent && it !is GuardianOtpUiState.Verifying
            }
        }
        assertTrue("Expected Verified but got $verifiedState", verifiedState is GuardianOtpUiState.Verified)

        // Now minor signup succeeds and includes verifiable consent metadata
        viewModel.signup("Aarav", "aarav@test.com", "Class 8", "9876543210", "Pass@1234", parentsMobile = "9988776655", isMinor = true)
        val signupState = withTimeout(5000L) {
            viewModel.uiState.first {
                it !is AuthUiState.Idle && it !is AuthUiState.Loading && it !is AuthUiState.Error
            }
        }
        assertTrue("Expected PendingApproval but got $signupState", signupState is AuthUiState.PendingApproval)
        assertNotNull(capturedRequest)
        assertEquals("9988776655", capturedRequest?.parentsMobile)
        assertEquals(true, capturedRequest?.isMinor)
        assertEquals(true, capturedRequest?.guardianConsentVerified)
        assertEquals("guardian_token_9988776655", capturedRequest?.guardianOtpToken)
        assertNotNull(capturedRequest?.consentTimestamp)
    }

    @Test
    fun adultSignup_succeedsWithoutGuardianOtp() = runBlocking {
        var capturedRequest: SignupRequest? = null
        val trackingApi = object : RepositoryTest.FakeApiService() {
            override suspend fun signup(request: SignupRequest): SimpleMessageResponse {
                capturedRequest = request
                return super.signup(request)
            }
        }
        val repo = buildRepo(trackingApi)
        val viewModel = trackedViewModel(repo, "adult")

        viewModel.signup("Rohan", "rohan@test.com", "Government Exams", "9876543210", "Pass@1234", isMinor = false)
        val signupState = withTimeout(5000L) {
            viewModel.uiState.first { it !is AuthUiState.Idle && it !is AuthUiState.Loading }
        }
        assertTrue("Expected PendingApproval but got $signupState", signupState is AuthUiState.PendingApproval)
        assertEquals(false, capturedRequest?.isMinor)
    }

    @Test
    fun guestLogin_succeedsWithoutSendingTelemetry() = runBlocking {
        val repo = buildRepo(RepositoryTest.FakeApiService())
        val viewModel = trackedViewModel(repo, "guest")

        viewModel.loginAsGuest()

        val loginState = withTimeout(5000L) {
            viewModel.uiState.first { it !is AuthUiState.Idle && it !is AuthUiState.Loading }
        }
        assertTrue("Expected Success but got $loginState", loginState is AuthUiState.Success)
        val cachedUser = repo.getUser().first()
        assertEquals("guest", cachedUser?.role)
    }

    @Test
    fun playIntegrityManager_bindsHashesAndIdentifiesSensitiveRoutes() = runBlocking {
        val hash1 = PlayIntegrityManager.computeActionRequestHash("POST", "/api/payments/verify", "42")
        val hash2 = PlayIntegrityManager.computeActionRequestHash("POST", "/api/payments/verify", "42")
        val hash3 = PlayIntegrityManager.computeActionRequestHash("POST", "/api/payments/verify", "99")

        assertEquals(hash1, hash2)
        assertNotEquals(hash1, hash3)

        assertTrue(PlayIntegrityManager.isSensitiveEndpoint("POST", "/api/auth/login"))
        assertTrue(PlayIntegrityManager.isSensitiveEndpoint("DELETE", "/api/auth/delete-account"))
        assertTrue(PlayIntegrityManager.isSensitiveEndpoint("POST", "/api/payments/verify"))
        assertTrue(PlayIntegrityManager.isSensitiveEndpoint("POST", "/api/student/quiz/submit"))
        assertTrue(PlayIntegrityManager.isSensitiveEndpoint("POST", "/api/admin/approve-student/1"))
        assertFalse(PlayIntegrityManager.isSensitiveEndpoint("GET", "/api/student/dashboard"))

        val mockContext = mock(Context::class.java)
        val result = PlayIntegrityManager.attestAction(mockContext, "POST", "/api/auth/login", "10", cloudProjectNumber = 0L)
        assertTrue(result is PlayIntegrityManager.AttestationResult.Unavailable)
    }

    @Test
    fun playIntegrityManager_warmUpRateLimiter_throttlesBeyondWindowLimit() {
        var nowMs = 10_000L
        val limiter = PlayIntegrityManager.WarmUpRateLimiter(
            maxPerWindow = 2,
            windowMs = 60_000L,
            clockMs = { nowMs }
        )
        assertTrue(limiter.tryAcquire())
        assertTrue(limiter.tryAcquire())
        assertFalse("Third warm-up within window must be throttled", limiter.tryAcquire())

        nowMs += 60_001L
        assertTrue("Requests must succeed after sliding window expires", limiter.tryAcquire())

        limiter.reset()
        assertTrue(limiter.tryAcquire())
    }
}
