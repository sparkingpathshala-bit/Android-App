package com.sparkingpathshala.app.ui

import android.content.Context
import android.net.Uri
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.data.remote.*
import com.sparkingpathshala.app.data.repository.AppRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Open base fake repository providing default no-op implementations for instrumented UI tests.
 * Allows test classes to only override the specific methods needed for their assertions.
 */
open class FakeAppRepository : AppRepository {
    override fun getUser(): Flow<UserEntity?> = flowOf(null)
    override suspend fun login(email: String, password: String): Result<UserEntity> = Result.failure(Exception("Stub"))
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
    ): Result<String> = Result.success("Success")
    override suspend fun sendGuardianOtp(parentsMobile: String, studentEmail: String): Result<String> = Result.success("OTP sent")
    override suspend fun verifyGuardianOtp(parentsMobile: String, otp: String): Result<String> = Result.success("mock_consent_token")
    override suspend fun loginAsGuest(guestId: String): Result<UserEntity> = Result.success(
        UserEntity(guestId, "Guest Student", "guest@sparkingpathshala.in", "SP-GUEST", "All", "mock_token", "guest")
    )
    override suspend fun logout() {}
    override suspend fun forgotPassword(email: String): Result<String> = Result.success("Password reset link sent.")
    override suspend fun deleteAccount(): Result<Unit> = Result.success(Unit)
    override suspend fun updatePassword(current: String, new: String): Result<Unit> = Result.success(Unit)

    override fun getFees(): Flow<List<FeeEntity>> = flowOf(emptyList())
    override suspend fun syncFees(): Result<Unit> = Result.success(Unit)
    override suspend fun initializePayment(month: String, amount: Double): Result<String> = Result.success("mock_txn")
    override suspend fun verifyPayment(txnRefId: String, utrNumber: String): Result<Unit> = Result.success(Unit)
    override suspend fun getStudentTransactions(): Result<List<TransactionResponse>> = Result.success(emptyList())

    override fun getResults(): Flow<List<ResultEntity>> = flowOf(emptyList())
    override suspend fun syncResults(): Result<Unit> = Result.success(Unit)

    override fun getAttendance(): Flow<List<AttendanceEntity>> = flowOf(emptyList())
    override suspend fun syncAttendance(): Result<Unit> = Result.success(Unit)

    override fun getStudyMaterials(): Flow<List<StudyMaterialEntity>> = flowOf(emptyList())
    override suspend fun syncStudyMaterials(forceRefresh: Boolean): Result<Unit> = Result.success(Unit)
    override suspend fun downloadMaterial(context: Context, materialId: String): Result<Unit> = Result.success(Unit)
    override suspend fun deleteDownloadedMaterial(materialId: String) {}
    override suspend fun deleteDownloadedHomework(homeworkId: String) {}

    override suspend fun requestOnDemand(subject: String, description: String): Result<String> = Result.success("Success")

    override fun getQuizzes(): Flow<List<QuizEntity>> = flowOf(emptyList())
    override fun getQuestions(quizId: String): Flow<List<QuestionEntity>> = flowOf(emptyList())
    override suspend fun saveQuestions(questions: List<QuestionEntity>) {}
    override suspend fun deleteQuestionsByQuizId(quizId: String) {}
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
        Result.success(SubmitQuizResponse("Success", 0, 0, emptyList()))

    override suspend fun getAdminStudents(): Result<List<AdminStudentInfo>> = Result.success(emptyList())
    override suspend fun getAdminRecords(type: String): Result<List<AdminRecord>> = Result.success(emptyList())
    override suspend fun addAdminRecord(payload: AdminRecordPayload): Result<Unit> = Result.success(Unit)
    override suspend fun updateAdminRecord(id: String, payload: AdminRecordPayload): Result<Unit> = Result.success(Unit)
    override suspend fun deleteAdminRecord(type: String, id: String): Result<Unit> = Result.success(Unit)
    override suspend fun uploadStudyMaterial(title: String, category: String, classSelection: String, subject: String, fileName: String, fileSize: String, fileData: String, allowedEmails: String?): Result<Unit> = Result.success(Unit)
    override suspend fun uploadStudyMaterialMultipart(context: Context, title: String, category: String, classSelection: String, subject: String, fileSize: String, fileUri: Uri, allowedEmails: String?): Result<Unit> = Result.success(Unit)
    override suspend fun deleteResource(id: String): Result<Unit> = Result.success(Unit)
    override suspend fun updateLibraryResource(id: String, title: String, category: String, classSelection: String, subject: String, status: String, allowedEmails: String?): Result<Unit> = Result.success(Unit)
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
    override fun listenToEnquiriesStream(onUpdate: () -> Unit): okhttp3.Call? = null
    override suspend fun updateAdminEnquiry(id: String, request: UpdateEnquiryRequest): Result<Unit> = Result.success(Unit)
    override suspend fun deleteAdminEnquiry(id: String): Result<Unit> = Result.success(Unit)

    override fun getAllHomework(): Flow<List<HomeworkEntity>> = flowOf(emptyList())
    override suspend fun uploadHomework(title: String, description: String, subject: String, classLevel: String, topic: String?, batch: String?, fileName: String, fileData: String, fileType: String, dueDate: String, maxMarks: Int): Result<Unit> = Result.success(Unit)
    override suspend fun uploadHomeworkMultipart(context: Context, title: String, description: String, subject: String, classLevel: String, topic: String?, batch: String?, fileUri: Uri?, fileName: String?, fileType: String, dueDate: String, maxMarks: Int): Result<Unit> = Result.success(Unit)
    override suspend fun deleteHomework(id: String): Result<Unit> = Result.success(Unit)
    override suspend fun updateHomework(id: String, title: String, description: String, subject: String, classLevel: String, topic: String?, batch: String?, dueDate: String, maxMarks: Int): Result<Unit> = Result.success(Unit)
    override suspend fun downloadHomework(context: Context, homeworkId: String): Result<Unit> = Result.success(Unit)
    override suspend fun purgeExpiredHomework(): Int = 0

    override fun getStudentNotifications(role: String, classLevel: String): Flow<List<NotificationEntity>> = flowOf(emptyList())
    override fun getAdminNotifications(): Flow<List<NotificationEntity>> = flowOf(emptyList())
    override fun getStudentUnreadCount(role: String, classLevel: String): Flow<Int> = flowOf(0)
    override fun getAdminUnreadCount(): Flow<Int> = flowOf(0)
    override suspend fun markNotificationAsRead(id: String) {}
    override suspend fun markAllNotificationsAsRead() {}
    override suspend fun deleteNotification(id: String) {}
    override suspend fun clearAllNotifications() {}
    override suspend fun sendNotification(notification: NotificationEntity) {}
    override suspend fun purgeExpiredNotifications(): Int = 0
    override suspend fun syncHomework(): Result<Unit> = Result.success(Unit)
    override suspend fun syncNotifications(): Result<Unit> = Result.success(Unit)
    override suspend fun generatePracticeQuiz(subject: String, numQuestions: Int): Result<ActiveQuizResponse> = Result.failure(Exception("Not implemented"))
    override suspend fun getQuizHistory(): Result<List<QuizHistoryItem>> = Result.success(emptyList())
}
