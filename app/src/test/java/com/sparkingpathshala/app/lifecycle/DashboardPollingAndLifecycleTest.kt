package com.sparkingpathshala.app.lifecycle

import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.data.remote.*
import com.sparkingpathshala.app.data.repository.AppRepository
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.Call
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

internal class CountingSyncRepository(
    private val userFlow: MutableStateFlow<UserEntity?>,
        val versionResponse: AppVersionResponse = AppVersionResponse()
    ) : AppRepository {
        val syncNotificationCalls = AtomicInteger(0)

        override fun getUser(): Flow<UserEntity?> = userFlow
        override suspend fun login(email: String, password: String): Result<UserEntity> = Result.failure(UnsupportedOperationException())
        override suspend fun signup(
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
        ): Result<String> = Result.success("ok")

        override suspend fun sendGuardianOtp(parentsMobile: String, studentEmail: String): Result<String> = Result.success("sent")
        override suspend fun verifyGuardianOtp(parentsMobile: String, otp: String): Result<String> = Result.success("tok")
        override suspend fun logout() { userFlow.value = null }
        override suspend fun forgotPassword(email: String): Result<String> = Result.success("Password reset link sent.")
        override suspend fun deleteAccount(): Result<Unit> = Result.success(Unit)
        override suspend fun updatePassword(current: String, new: String): Result<Unit> = Result.success(Unit)

        override fun getFees(): Flow<List<FeeEntity>> = flowOf(emptyList())
        override suspend fun syncFees(): Result<Unit> = Result.success(Unit)
        override suspend fun initializePayment(month: String, amount: Double): Result<String> = Result.success("txn_1")
        override suspend fun verifyPayment(txnRefId: String, utrNumber: String): Result<Unit> = Result.success(Unit)
        override suspend fun getStudentTransactions(): Result<List<TransactionResponse>> = Result.success(emptyList())

        override fun getResults(): Flow<List<ResultEntity>> = flowOf(emptyList())
        override suspend fun syncResults(): Result<Unit> = Result.success(Unit)

        override fun getAttendance(): Flow<List<AttendanceEntity>> = flowOf(emptyList())
        override suspend fun syncAttendance(): Result<Unit> = Result.success(Unit)

        override fun getStudyMaterials(): Flow<List<StudyMaterialEntity>> = flowOf(emptyList())
        override suspend fun syncStudyMaterials(forceRefresh: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun downloadMaterial(context: Context, materialId: String): Result<Unit> = Result.success(Unit)
        override suspend fun deleteDownloadedMaterial(materialId: String) = Unit
        override suspend fun deleteDownloadedHomework(homeworkId: String) = Unit

        override suspend fun requestOnDemand(subject: String, description: String): Result<String> = Result.success("ok")

        override fun getQuizzes(): Flow<List<QuizEntity>> = flowOf(emptyList())
        override fun getQuestions(quizId: String): Flow<List<QuestionEntity>> = flowOf(emptyList())
        override suspend fun saveQuestions(questions: List<QuestionEntity>) = Unit
        override suspend fun deleteQuestionsByQuizId(quizId: String) = Unit
        override suspend fun syncQuizzes(): Result<Unit> = Result.success(Unit)

        override suspend fun getStudentDoubts(): Result<List<DoubtResponse>> = Result.success(emptyList())
        override suspend fun getAdminDoubts(): Result<List<DoubtResponse>> = Result.success(emptyList())
        override suspend fun getDoubtReplies(doubtId: String): Result<List<DoubtReplyResponse>> = Result.success(emptyList())
        override suspend fun submitDoubt(title: String, subject: String, message: String, fileName: String?, fileData: String?): Result<Unit> = Result.success(Unit)
        override suspend fun submitDoubtMultipart(context: Context, title: String, subject: String, message: String, fileUri: Uri?): Result<Unit> = Result.success(Unit)
        override suspend fun submitDoubtReply(doubtId: String, message: String, fileName: String?, fileData: String?): Result<Unit> = Result.success(Unit)
        override suspend fun submitDoubtReplyMultipart(context: Context, doubtId: String, message: String, fileUri: Uri?): Result<Unit> = Result.success(Unit)
        override suspend fun updateDoubtStatus(doubtId: String, status: String): Result<Unit> = Result.success(Unit)
        override suspend fun deleteDoubt(doubtId: String): Result<Unit> = Result.success(Unit)
        override suspend fun submitQuiz(quizId: String, answers: Map<String, String>): Result<SubmitQuizResponse> =
            Result.failure(UnsupportedOperationException())

        override suspend fun getAdminStudents(): Result<List<AdminStudentInfo>> = Result.success(emptyList())
        override suspend fun getAdminRecords(type: String): Result<List<AdminRecord>> = Result.success(emptyList())
        override suspend fun addAdminRecord(payload: AdminRecordPayload): Result<Unit> = Result.success(Unit)
        override suspend fun updateAdminRecord(id: String, payload: AdminRecordPayload): Result<Unit> = Result.success(Unit)
        override suspend fun deleteAdminRecord(type: String, id: String): Result<Unit> = Result.success(Unit)
        override suspend fun uploadStudyMaterial(
            title: String,
            category: String,
            classSelection: String,
            subject: String,
            fileName: String,
            fileSize: String,
            fileData: String,
            allowedEmails: String?
        ): Result<Unit> = Result.success(Unit)

        override suspend fun uploadStudyMaterialMultipart(
            context: Context,
            title: String,
            category: String,
            classSelection: String,
            subject: String,
            fileSize: String,
            fileUri: Uri,
            allowedEmails: String?
        ): Result<Unit> = Result.success(Unit)

        override suspend fun deleteResource(id: String): Result<Unit> = Result.success(Unit)
        override suspend fun updateLibraryResource(
            id: String,
            title: String,
            category: String,
            classSelection: String,
            subject: String,
            status: String,
            allowedEmails: String?
        ): Result<Unit> = Result.success(Unit)

        override suspend fun getAdminQuizzes(): Result<List<AdminQuizInfo>> = Result.success(emptyList())
        override suspend fun createManualQuiz(quiz: ManualQuizRequest): Result<Unit> = Result.success(Unit)
        override suspend fun generateAiQuiz(quiz: AiQuizRequest): Result<Unit> = Result.success(Unit)
        override suspend fun deleteQuiz(quizId: String): Result<Unit> = Result.success(Unit)
        override suspend fun launchQuiz(quizId: String): Result<Unit> = Result.success(Unit)
        override suspend fun launchMultipleQuizzes(quizIds: List<String>): Result<Unit> = Result.success(Unit)
        override suspend fun deleteMultipleQuizzes(quizIds: List<String>): Result<Unit> = Result.success(Unit)

        override suspend fun getPendingStudents(): Result<List<PendingStudentInfo>> = Result.success(emptyList())
        override suspend fun approveStudent(id: String): Result<Unit> = Result.success(Unit)
        override suspend fun rejectStudent(id: String): Result<Unit> = Result.success(Unit)
        override suspend fun deleteStudent(id: String): Result<Unit> = Result.success(Unit)
        override suspend fun updateStudentStatus(id: String, status: String): Result<Unit> = Result.success(Unit)
        override suspend fun updateStudent(id: String, request: UpdateStudentRequest): Result<Unit> = Result.success(Unit)

        override suspend fun submitEnquiry(request: com.sparkingpathshala.app.data.remote.SubmitEnquiryRequest): Result<String> = Result.success("Submitted")
        override suspend fun getAdminEnquiries(): Result<List<EnquiryInfo>> = Result.success(emptyList())
        override fun listenToEnquiriesStream(onUpdate: () -> Unit): Call? = null
        override suspend fun updateAdminEnquiry(id: String, request: UpdateEnquiryRequest): Result<Unit> = Result.success(Unit)
        override suspend fun deleteAdminEnquiry(id: String): Result<Unit> = Result.success(Unit)

        override fun getAllHomework(): Flow<List<HomeworkEntity>> = flowOf(emptyList())
        override suspend fun uploadHomework(
            title: String,
            description: String,
            subject: String,
            classLevel: String,
            topic: String?,
            batch: String?,
            fileName: String,
            fileData: String,
            fileType: String,
            dueDate: String,
            maxMarks: Int
        ): Result<Unit> = Result.success(Unit)

        override suspend fun uploadHomeworkMultipart(
            context: Context,
            title: String,
            description: String,
            subject: String,
            classLevel: String,
            topic: String?,
            batch: String?,
            fileUri: Uri?,
            fileName: String?,
            fileType: String,
            dueDate: String,
            maxMarks: Int
        ): Result<Unit> = Result.success(Unit)

        override suspend fun deleteHomework(id: String): Result<Unit> = Result.success(Unit)
        override suspend fun updateHomework(
            id: String,
            title: String,
            description: String,
            subject: String,
            classLevel: String,
            topic: String?,
            batch: String?,
            dueDate: String,
            maxMarks: Int
        ): Result<Unit> = Result.success(Unit)

        override suspend fun downloadHomework(context: Context, homeworkId: String): Result<Unit> = Result.success(Unit)
        override suspend fun purgeExpiredHomework(): Int = 0

        override fun getStudentNotifications(role: String, classLevel: String): Flow<List<NotificationEntity>> = flowOf(emptyList())
        override fun getAdminNotifications(): Flow<List<NotificationEntity>> = flowOf(emptyList())
        override fun getStudentUnreadCount(role: String, classLevel: String): Flow<Int> = flowOf(0)
        override fun getAdminUnreadCount(): Flow<Int> = flowOf(0)
        override suspend fun markNotificationAsRead(id: String) = Unit
        override suspend fun markAllNotificationsAsRead() = Unit
        override suspend fun deleteNotification(id: String) = Unit
        override suspend fun clearAllNotifications() = Unit
        override suspend fun sendNotification(notification: NotificationEntity) = Unit
        override suspend fun purgeExpiredNotifications(): Int = 0

        override suspend fun loginAsGuest(guestId: String): Result<UserEntity> =
            Result.failure(UnsupportedOperationException())

        override suspend fun syncHomework(): Result<Unit> = Result.success(Unit)
        override suspend fun syncNotifications(): Result<Unit> {
            syncNotificationCalls.incrementAndGet()
            return Result.success(Unit)
        }

        override suspend fun generatePracticeQuiz(subject: String, numQuestions: Int): Result<ActiveQuizResponse> =
            Result.failure(UnsupportedOperationException())

        override suspend fun getQuizHistory(): Result<List<QuizHistoryItem>> = Result.success(emptyList())
        override suspend fun checkAppVersion(): Result<AppVersionResponse> = Result.success(versionResponse)
    }

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardPollingAndLifecycleTest {

    @Test
    fun notificationFetcher_uses3MinuteInterval_andOnlyPollsWhileAppIsInForeground() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        assertEquals(180_000L, DashboardViewModel.NOTIFICATION_POLL_INTERVAL_MS)

        val userFlow = MutableStateFlow<UserEntity?>(
            UserEntity("stu_1", "Aarav", "aarav@school.in", "SP-1", "Class 10", "tok", "student")
        )
        val foregroundFlow = MutableStateFlow(false)
        var fakeClockMs = 1_000_000L
        val repo = CountingSyncRepository(userFlow)
        val vm = DashboardViewModel(
            repository = repo,
            isAppInForeground = foregroundFlow,
            pollingIntervalMs = DashboardViewModel.NOTIFICATION_POLL_INTERVAL_MS,
            clockMs = { fakeClockMs }
        )

        try {
            // Initial authenticated syncAll() runs once upon user emission
            runCurrent()
            assertEquals(1, repo.syncNotificationCalls.get())

            // App closed/backgrounded for 10 minutes: zero polling calls may fire
            fakeClockMs += 600_000L
            testScheduler.advanceTimeBy(600_000L)
            runCurrent()
            assertEquals("Backgrounded app must perform 0 notification polls", 1, repo.syncNotificationCalls.get())

            // App opened after >= 3 minutes away: performs immediate catch-up fetch
            foregroundFlow.value = true
            runCurrent()
            assertEquals("Returning to foreground after >=3m should trigger catch-up sync", 2, repo.syncNotificationCalls.get())

            // Before 3 minutes elapse in foreground: no 12s polling
            fakeClockMs += 179_000L
            testScheduler.advanceTimeBy(179_000L)
            runCurrent()
            assertEquals("Must not poll before 3-minute interval elapses", 2, repo.syncNotificationCalls.get())

            // At 3-minute mark while foregrounded: fetches once
            fakeClockMs += 1_000L
            testScheduler.advanceTimeBy(1_000L)
            runCurrent()
            assertEquals("Must fetch at 3-minute interval while foregrounded", 3, repo.syncNotificationCalls.get())

            // Another 3 minutes while foregrounded: fetches once more
            fakeClockMs += 180_000L
            testScheduler.advanceTimeBy(180_000L)
            runCurrent()
            assertEquals("Must fetch periodically every 3 minutes while foregrounded", 4, repo.syncNotificationCalls.get())

            // Backgrounded again for 6 minutes: polling pauses completely
            foregroundFlow.value = false
            runCurrent()
            fakeClockMs += 360_000L
            testScheduler.advanceTimeBy(360_000L)
            runCurrent()
            assertEquals("Polling must stop immediately when app goes to background", 4, repo.syncNotificationCalls.get())
        } finally {
            foregroundFlow.value = false
            vm.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
