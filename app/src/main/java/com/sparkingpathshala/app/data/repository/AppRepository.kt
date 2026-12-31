package com.sparkingpathshala.app.data.repository

import android.content.Context
import android.net.Uri
import com.sparkingpathshala.app.data.local.AppDatabase
import com.sparkingpathshala.app.data.local.AttendanceEntity
import com.sparkingpathshala.app.data.local.FeeEntity
import com.sparkingpathshala.app.data.local.HomeworkEntity
import com.sparkingpathshala.app.data.local.NotificationEntity
import com.sparkingpathshala.app.data.local.QuestionEntity
import com.sparkingpathshala.app.data.local.QuizEntity
import com.sparkingpathshala.app.data.local.ResultEntity
import com.sparkingpathshala.app.data.local.StudyMaterialEntity
import com.sparkingpathshala.app.data.local.UserEntity
import com.sparkingpathshala.app.data.remote.ActiveQuizResponse
import com.sparkingpathshala.app.data.remote.AdminQuizInfo
import com.sparkingpathshala.app.data.remote.AdminRecord
import com.sparkingpathshala.app.data.remote.AdminRecordPayload
import com.sparkingpathshala.app.data.remote.AdminStudentInfo
import com.sparkingpathshala.app.data.remote.AiQuizRequest
import com.sparkingpathshala.app.data.remote.ApiService
import com.sparkingpathshala.app.data.remote.AppVersionResponse
import com.sparkingpathshala.app.data.remote.DoubtReplyResponse
import com.sparkingpathshala.app.data.remote.DoubtResponse
import com.sparkingpathshala.app.data.remote.EnquiryInfo
import com.sparkingpathshala.app.data.remote.ManualQuizRequest
import com.sparkingpathshala.app.data.remote.PendingStudentInfo
import com.sparkingpathshala.app.data.remote.QuizHistoryItem
import com.sparkingpathshala.app.data.remote.SubmitQuizResponse
import com.sparkingpathshala.app.data.remote.TransactionResponse
import com.sparkingpathshala.app.data.remote.UpdateEnquiryRequest
import com.sparkingpathshala.app.data.remote.UpdateStudentRequest
import kotlinx.coroutines.flow.Flow
import okhttp3.Call
import okhttp3.OkHttpClient
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

fun isQuizExpired24Hours(scheduledStart: String, createdAt: String? = null): Boolean {
    val formats = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd HH:mm",
        "dd/MM/yyyy HH:mm",
        "dd-MM-yyyy HH:mm",
        "dd/MM/yyyy",
        "yyyy-MM-dd"
    )
    val now = System.currentTimeMillis()
    val twentyFourHoursMs = 24L * 60 * 60 * 1000

    val candidates = listOfNotNull(scheduledStart.ifBlank { null }, createdAt?.ifBlank { null })
    if (candidates.isEmpty()) return false

    for (str in candidates) {
        val trimmed = str.trim()
        for (fmt in formats) {
            try {
                val sdf = SimpleDateFormat(fmt, Locale.US).apply {
                    timeZone = if (fmt.contains("'Z'")) TimeZone.getTimeZone("UTC") else TimeZone.getTimeZone("Asia/Kolkata")
                    isLenient = false
                }
                val pos = ParsePosition(0)
                val date = sdf.parse(trimmed, pos)
                if (date != null && pos.index == trimmed.length) {
                    return (now - date.time > twentyFourHoursMs)
                }
            } catch (_: Exception) {}
        }
    }
    return false
}

interface AppRepository {
    fun getUser(): Flow<UserEntity?>
    suspend fun login(email: String, password: String): Result<UserEntity>
    suspend fun signup(
        name: String,
        email: String,
        classSelection: String,
        mobile: String,
        password: String,
        parentsMobile: String? = null,
        isMinor: Boolean = true,
        guardianConsentVerified: Boolean = false,
        guardianOtpToken: String? = null,
        consentTimestamp: Long? = null
    ): Result<String>
    suspend fun sendGuardianOtp(parentsMobile: String, studentEmail: String): Result<String>
    suspend fun verifyGuardianOtp(parentsMobile: String, otp: String): Result<String>
    suspend fun logout()
    suspend fun resendSignupVerification(email: String): Result<String> =
        Result.failure(UnsupportedOperationException("Resend verification unavailable"))
    suspend fun forgotPassword(email: String): Result<String>
    suspend fun refreshSessionToken(refreshToken: String): Result<String> = Result.failure(UnsupportedOperationException("Token refresh unavailable"))
    suspend fun deleteAccount(): Result<Unit>
    suspend fun updatePassword(current: String, new: String): Result<Unit>

    fun getFees(): Flow<List<FeeEntity>>
    suspend fun syncFees(): Result<Unit>
    suspend fun initializePayment(month: String, amount: Double): Result<String>
    suspend fun verifyPayment(txnRefId: String, utrNumber: String): Result<Unit>
    suspend fun getStudentTransactions(): Result<List<TransactionResponse>>

    fun getResults(): Flow<List<ResultEntity>>
    suspend fun syncResults(): Result<Unit>

    fun getAttendance(): Flow<List<AttendanceEntity>>
    suspend fun syncAttendance(): Result<Unit>

    fun getStudyMaterials(): Flow<List<StudyMaterialEntity>>
    suspend fun syncStudyMaterials(forceRefresh: Boolean = false): Result<Unit>
    suspend fun downloadMaterial(context: Context, materialId: String): Result<Unit>
    suspend fun fetchMaterialPreviewTempFile(context: Context, materialId: String): Result<java.io.File> =
        Result.failure(UnsupportedOperationException("PDF preview unavailable"))
    suspend fun deleteDownloadedMaterial(materialId: String)
    suspend fun deleteDownloadedHomework(homeworkId: String)

    suspend fun requestOnDemand(subject: String, description: String): Result<String>

    fun getQuizzes(): Flow<List<QuizEntity>>
    fun getQuestions(quizId: String): Flow<List<QuestionEntity>>
    suspend fun saveQuestions(questions: List<QuestionEntity>)
    suspend fun deleteQuestionsByQuizId(quizId: String)
    suspend fun syncQuizzes(): Result<Unit>

    suspend fun getStudentDoubts(): Result<List<DoubtResponse>>
    suspend fun getAdminDoubts(): Result<List<DoubtResponse>>
    suspend fun getDoubtReplies(doubtId: String): Result<List<DoubtReplyResponse>>
    suspend fun submitDoubt(title: String, subject: String, message: String, fileName: String?, fileData: String?): Result<Unit>
    suspend fun submitDoubtMultipart(context: Context, title: String, subject: String, message: String, fileUri: Uri?): Result<Unit>
    suspend fun submitDoubtReply(doubtId: String, message: String, fileName: String?, fileData: String?): Result<Unit>
    suspend fun submitDoubtReplyMultipart(context: Context, doubtId: String, message: String, fileUri: Uri?): Result<Unit>
    suspend fun updateDoubtStatus(doubtId: String, status: String): Result<Unit>
    suspend fun deleteDoubt(doubtId: String): Result<Unit>
    suspend fun submitQuiz(quizId: String, answers: Map<String, String>): Result<SubmitQuizResponse>

    suspend fun getAdminStudents(): Result<List<AdminStudentInfo>>
    suspend fun getAdminRecords(type: String): Result<List<AdminRecord>>
    suspend fun addAdminRecord(payload: AdminRecordPayload): Result<Unit>
    suspend fun updateAdminRecord(id: String, payload: AdminRecordPayload): Result<Unit>
    suspend fun deleteAdminRecord(type: String, id: String): Result<Unit>
    suspend fun uploadStudyMaterial(title: String, category: String, classSelection: String, subject: String, fileName: String, fileSize: String, fileData: String, allowedEmails: String? = null): Result<Unit>
    suspend fun uploadStudyMaterialMultipart(
        context: Context,
        title: String,
        category: String,
        classSelection: String,
        subject: String,
        fileSize: String,
        fileUri: Uri,
        allowedEmails: String? = null
    ): Result<Unit>
    suspend fun deleteResource(id: String): Result<Unit>
    suspend fun updateLibraryResource(id: String, title: String, category: String, classSelection: String, subject: String, status: String, allowedEmails: String? = null): Result<Unit>
    suspend fun getAdminQuizzes(): Result<List<AdminQuizInfo>>
    suspend fun createManualQuiz(quiz: ManualQuizRequest): Result<Unit>
    suspend fun generateAiQuiz(quiz: AiQuizRequest): Result<Unit>
    suspend fun deleteQuiz(quizId: String): Result<Unit>
    suspend fun launchQuiz(quizId: String): Result<Unit>
    suspend fun launchMultipleQuizzes(quizIds: List<String>): Result<Unit>
    suspend fun deleteMultipleQuizzes(quizIds: List<String>): Result<Unit>

    suspend fun getPendingStudents(): Result<List<PendingStudentInfo>>
    suspend fun approveStudent(id: String): Result<Unit>
    suspend fun rejectStudent(id: String): Result<Unit>
    suspend fun deleteStudent(id: String): Result<Unit>
    suspend fun updateStudentStatus(id: String, status: String): Result<Unit>
    suspend fun updateStudent(id: String, request: UpdateStudentRequest): Result<Unit>

    suspend fun submitEnquiry(request: com.sparkingpathshala.app.data.remote.SubmitEnquiryRequest): Result<String>
    suspend fun getAdmissionFormMeta(): Result<com.sparkingpathshala.app.data.remote.FormMetaResponse> =
        Result.success(com.sparkingpathshala.app.data.remote.FormMetaResponse())
    suspend fun submitCoachingAdmission(
        context: Context,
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
        photoUri: Uri?,
        signatureUri: Uri?,
        formToken: String,
        turnstileToken: String = ""
    ): Result<String> = Result.failure(UnsupportedOperationException("Admissions API unavailable"))
    suspend fun submitAiCourseRegistration(
        request: com.sparkingpathshala.app.data.remote.AiCourseRegistrationRequest
    ): Result<String> = Result.failure(UnsupportedOperationException("AI Course API unavailable"))
    suspend fun getAdminAdmissions(
        status: String? = null,
        type: String? = null
    ): Result<List<com.sparkingpathshala.app.data.remote.AdminAdmissionItem>> = Result.success(emptyList())
    suspend fun approveAdmission(id: String): Result<String> = Result.failure(UnsupportedOperationException("Admissions API unavailable"))
    suspend fun rejectAdmission(id: String, reason: String): Result<String> = Result.failure(UnsupportedOperationException("Admissions API unavailable"))
    suspend fun approveAiRegistration(id: String): Result<String> = Result.failure(UnsupportedOperationException("AI Course API unavailable"))
    suspend fun rejectAiRegistration(id: String, reason: String): Result<String> = Result.failure(UnsupportedOperationException("AI Course API unavailable"))
    suspend fun resendAdmissionCredentials(id: String): Result<String> = Result.failure(UnsupportedOperationException("Admissions API unavailable"))
    suspend fun getAdminEnquiries(): Result<List<EnquiryInfo>>
    fun listenToEnquiriesStream(onUpdate: () -> Unit): Call?
    suspend fun updateAdminEnquiry(id: String, request: UpdateEnquiryRequest): Result<Unit>
    suspend fun deleteAdminEnquiry(id: String): Result<Unit>

    // Homework Management
    fun getAllHomework(): Flow<List<HomeworkEntity>>
    suspend fun uploadHomework(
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
    ): Result<Unit>
    suspend fun uploadHomeworkMultipart(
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
    ): Result<Unit>
    suspend fun deleteHomework(id: String): Result<Unit>
    suspend fun updateHomework(
        id: String,
        title: String,
        description: String,
        subject: String,
        classLevel: String,
        topic: String?,
        batch: String?,
        dueDate: String,
        maxMarks: Int
    ): Result<Unit>
    suspend fun downloadHomework(context: Context, homeworkId: String): Result<Unit>
    suspend fun fetchHomeworkPreviewTempFile(context: Context, homeworkId: String): Result<java.io.File> =
        Result.failure(UnsupportedOperationException("Homework PDF preview unavailable"))
    suspend fun purgeExpiredHomework(): Int

    // Notifications Engine
    fun getStudentNotifications(role: String = "student", classLevel: String): Flow<List<NotificationEntity>>
    fun getAdminNotifications(): Flow<List<NotificationEntity>>
    fun getStudentUnreadCount(role: String = "student", classLevel: String): Flow<Int>
    fun getAdminUnreadCount(): Flow<Int>
    suspend fun markNotificationAsRead(id: String)
    suspend fun markAllNotificationsAsRead()
    suspend fun deleteNotification(id: String)
    suspend fun clearAllNotifications()
    suspend fun sendNotification(notification: NotificationEntity)
    suspend fun purgeExpiredNotifications(): Int

    suspend fun loginAsGuest(guestId: String = "guest_local"): Result<UserEntity>

    suspend fun syncHomework(): Result<Unit>
    suspend fun syncNotifications(): Result<Unit>
    suspend fun generatePracticeQuiz(subject: String, numQuestions: Int = 10): Result<ActiveQuizResponse>
    suspend fun getQuizHistory(): Result<List<QuizHistoryItem>>
    suspend fun checkAppVersion(): Result<AppVersionResponse> = Result.success(AppVersionResponse())
}

/**
 * Unified repository facade delegating domain responsibilities across internal cohesive delegates.
 */
class AppRepositoryImpl(
    private val db: AppDatabase,
    private val api: ApiService,
    private val okHttpClient: OkHttpClient,
    private val appContext: Context? = null
) : AppRepository {

    private val support = RepositorySupport(db, api, okHttpClient, appContext)
    private val auth = AuthRepositoryDelegate(support)
    private val academic = AcademicRepositoryDelegate(support, onUnauthorizedLogout = { auth.logout() })
    private val libraryHomework = LibraryHomeworkRepositoryDelegate(support)
    private val quiz = QuizRepositoryDelegate(support)
    private val doubtNotification = DoubtNotificationRepositoryDelegate(support)
    private val admin = AdminRepositoryDelegate(support)

    override fun getUser(): Flow<UserEntity?> = auth.getUser()
    override suspend fun login(email: String, password: String): Result<UserEntity> = auth.login(email, password)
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
    ): Result<String> = auth.signup(name, email, classSelection, mobile, password, parentsMobile, isMinor, guardianConsentVerified, guardianOtpToken, consentTimestamp)
    override suspend fun sendGuardianOtp(parentsMobile: String, studentEmail: String): Result<String> = auth.sendGuardianOtp(parentsMobile, studentEmail)
    override suspend fun verifyGuardianOtp(parentsMobile: String, otp: String): Result<String> = auth.verifyGuardianOtp(parentsMobile, otp)
    override suspend fun logout() = auth.logout()
    override suspend fun resendSignupVerification(email: String): Result<String> = auth.resendSignupVerification(email)
    override suspend fun forgotPassword(email: String): Result<String> = auth.forgotPassword(email)
    override suspend fun refreshSessionToken(refreshToken: String): Result<String> = auth.refreshSessionToken(refreshToken)
    override suspend fun deleteAccount(): Result<Unit> = auth.deleteAccount()
    override suspend fun updatePassword(current: String, new: String): Result<Unit> = auth.updatePassword(current, new)
    override suspend fun loginAsGuest(guestId: String): Result<UserEntity> = auth.loginAsGuest(guestId)

    override fun getFees(): Flow<List<FeeEntity>> = academic.getFees()
    override suspend fun syncFees(): Result<Unit> = academic.syncDashboard()
    override suspend fun initializePayment(month: String, amount: Double): Result<String> = academic.initializePayment(month, amount)
    override suspend fun verifyPayment(txnRefId: String, utrNumber: String): Result<Unit> = academic.verifyPayment(txnRefId, utrNumber)
    override suspend fun getStudentTransactions(): Result<List<TransactionResponse>> = academic.getStudentTransactions()
    override fun getResults(): Flow<List<ResultEntity>> = academic.getResults()
    override suspend fun syncResults(): Result<Unit> = academic.syncDashboard()
    override fun getAttendance(): Flow<List<AttendanceEntity>> = academic.getAttendance()
    override suspend fun syncAttendance(): Result<Unit> = academic.syncDashboard()

    override fun getStudyMaterials(): Flow<List<StudyMaterialEntity>> = libraryHomework.getStudyMaterials()
    override suspend fun syncStudyMaterials(forceRefresh: Boolean): Result<Unit> = libraryHomework.syncStudyMaterials(forceRefresh)
    override suspend fun downloadMaterial(context: Context, materialId: String): Result<Unit> = libraryHomework.downloadMaterial(context, materialId)
    override suspend fun fetchMaterialPreviewTempFile(context: Context, materialId: String): Result<java.io.File> = libraryHomework.fetchMaterialPreviewTempFile(context, materialId)
    override suspend fun deleteDownloadedMaterial(materialId: String) = libraryHomework.deleteDownloadedMaterial(materialId)
    override fun getAllHomework(): Flow<List<HomeworkEntity>> = libraryHomework.getAllHomework()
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
    ): Result<Unit> = libraryHomework.uploadHomework(title, description, subject, classLevel, topic, batch, fileName, fileData, fileType, dueDate, maxMarks)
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
    ): Result<Unit> = libraryHomework.uploadHomeworkMultipart(context, title, description, subject, classLevel, topic, batch, fileUri, fileName, fileType, dueDate, maxMarks)
    override suspend fun deleteHomework(id: String): Result<Unit> = libraryHomework.deleteHomework(id)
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
    ): Result<Unit> = libraryHomework.updateHomework(id, title, description, subject, classLevel, topic, batch, dueDate, maxMarks)
    override suspend fun downloadHomework(context: Context, homeworkId: String): Result<Unit> = libraryHomework.downloadHomework(context, homeworkId)
    override suspend fun fetchHomeworkPreviewTempFile(context: Context, homeworkId: String): Result<java.io.File> = libraryHomework.fetchHomeworkPreviewTempFile(context, homeworkId)
    override suspend fun deleteDownloadedHomework(homeworkId: String) = libraryHomework.deleteDownloadedHomework(homeworkId)
    override suspend fun purgeExpiredHomework(): Int = libraryHomework.purgeExpiredHomework()
    override suspend fun syncHomework(): Result<Unit> = libraryHomework.syncHomework()

    override fun getQuizzes(): Flow<List<QuizEntity>> = quiz.getQuizzes()
    override fun getQuestions(quizId: String): Flow<List<QuestionEntity>> = quiz.getQuestions(quizId)
    override suspend fun saveQuestions(questions: List<QuestionEntity>) = quiz.saveQuestions(questions)
    override suspend fun deleteQuestionsByQuizId(quizId: String) = quiz.deleteQuestionsByQuizId(quizId)
    override suspend fun syncQuizzes(): Result<Unit> = quiz.syncQuizzes()
    override suspend fun submitQuiz(quizId: String, answers: Map<String, String>): Result<SubmitQuizResponse> = quiz.submitQuiz(quizId, answers)
    override suspend fun getAdminQuizzes(): Result<List<AdminQuizInfo>> = quiz.getAdminQuizzes()
    override suspend fun createManualQuiz(quiz: ManualQuizRequest): Result<Unit> = this.quiz.createManualQuiz(quiz)
    override suspend fun generateAiQuiz(quiz: AiQuizRequest): Result<Unit> = this.quiz.generateAiQuiz(quiz)
    override suspend fun deleteQuiz(quizId: String): Result<Unit> = quiz.deleteQuiz(quizId)
    override suspend fun launchQuiz(quizId: String): Result<Unit> = quiz.launchQuiz(quizId)
    override suspend fun launchMultipleQuizzes(quizIds: List<String>): Result<Unit> = quiz.launchMultipleQuizzes(quizIds)
    override suspend fun deleteMultipleQuizzes(quizIds: List<String>): Result<Unit> = quiz.deleteMultipleQuizzes(quizIds)
    override suspend fun generatePracticeQuiz(subject: String, numQuestions: Int): Result<ActiveQuizResponse> = quiz.generatePracticeQuiz(subject, numQuestions)
    override suspend fun getQuizHistory(): Result<List<QuizHistoryItem>> = quiz.getQuizHistory()

    override suspend fun requestOnDemand(subject: String, description: String): Result<String> = doubtNotification.requestOnDemand(subject, description)
    override suspend fun getStudentDoubts(): Result<List<DoubtResponse>> = doubtNotification.getStudentDoubts()
    override suspend fun getAdminDoubts(): Result<List<DoubtResponse>> = doubtNotification.getAdminDoubts()
    override suspend fun getDoubtReplies(doubtId: String): Result<List<DoubtReplyResponse>> = doubtNotification.getDoubtReplies(doubtId)
    override suspend fun submitDoubt(title: String, subject: String, message: String, fileName: String?, fileData: String?): Result<Unit> = doubtNotification.submitDoubt(title, subject, message, fileName, fileData)
    override suspend fun submitDoubtMultipart(context: Context, title: String, subject: String, message: String, fileUri: Uri?): Result<Unit> = doubtNotification.submitDoubtMultipart(context, title, subject, message, fileUri)
    override suspend fun submitDoubtReply(doubtId: String, message: String, fileName: String?, fileData: String?): Result<Unit> = doubtNotification.submitDoubtReply(doubtId, message, fileName, fileData)
    override suspend fun submitDoubtReplyMultipart(context: Context, doubtId: String, message: String, fileUri: Uri?): Result<Unit> = doubtNotification.submitDoubtReplyMultipart(context, doubtId, message, fileUri)
    override suspend fun updateDoubtStatus(doubtId: String, status: String): Result<Unit> = doubtNotification.updateDoubtStatus(doubtId, status)
    override suspend fun deleteDoubt(doubtId: String): Result<Unit> = doubtNotification.deleteDoubt(doubtId)
    override fun getStudentNotifications(role: String, classLevel: String): Flow<List<NotificationEntity>> = doubtNotification.getStudentNotifications(role, classLevel)
    override fun getAdminNotifications(): Flow<List<NotificationEntity>> = doubtNotification.getAdminNotifications()
    override fun getStudentUnreadCount(role: String, classLevel: String): Flow<Int> = doubtNotification.getStudentUnreadCount(role, classLevel)
    override fun getAdminUnreadCount(): Flow<Int> = doubtNotification.getAdminUnreadCount()
    override suspend fun markNotificationAsRead(id: String) = doubtNotification.markNotificationAsRead(id)
    override suspend fun markAllNotificationsAsRead() = doubtNotification.markAllNotificationsAsRead()
    override suspend fun deleteNotification(id: String) = doubtNotification.deleteNotification(id)
    override suspend fun clearAllNotifications() = doubtNotification.clearAllNotifications()
    override suspend fun sendNotification(notification: NotificationEntity) = doubtNotification.sendNotification(notification)
    override suspend fun purgeExpiredNotifications(): Int = doubtNotification.purgeExpiredNotifications()
    override suspend fun syncNotifications(): Result<Unit> = doubtNotification.syncNotifications()

    override suspend fun getAdminStudents(): Result<List<AdminStudentInfo>> = admin.getAdminStudents()
    override suspend fun getAdminRecords(type: String): Result<List<AdminRecord>> = admin.getAdminRecords(type)
    override suspend fun addAdminRecord(payload: AdminRecordPayload): Result<Unit> = admin.addAdminRecord(payload)
    override suspend fun updateAdminRecord(id: String, payload: AdminRecordPayload): Result<Unit> = admin.updateAdminRecord(id, payload)
    override suspend fun deleteAdminRecord(type: String, id: String): Result<Unit> = admin.deleteAdminRecord(type, id)
    override suspend fun uploadStudyMaterial(title: String, category: String, classSelection: String, subject: String, fileName: String, fileSize: String, fileData: String, allowedEmails: String?): Result<Unit> = admin.uploadStudyMaterial(title, category, classSelection, subject, fileName, fileSize, fileData, allowedEmails)
    override suspend fun uploadStudyMaterialMultipart(
        context: Context,
        title: String,
        category: String,
        classSelection: String,
        subject: String,
        fileSize: String,
        fileUri: Uri,
        allowedEmails: String?
    ): Result<Unit> = admin.uploadStudyMaterialMultipart(context, title, category, classSelection, subject, fileSize, fileUri, allowedEmails)
    override suspend fun deleteResource(id: String): Result<Unit> = admin.deleteResource(id)
    override suspend fun updateLibraryResource(id: String, title: String, category: String, classSelection: String, subject: String, status: String, allowedEmails: String?): Result<Unit> = admin.updateLibraryResource(id, title, category, classSelection, subject, status, allowedEmails)
    override suspend fun getPendingStudents(): Result<List<PendingStudentInfo>> = admin.getPendingStudents()
    override suspend fun approveStudent(id: String): Result<Unit> = admin.approveStudent(id)
    override suspend fun rejectStudent(id: String): Result<Unit> = admin.rejectStudent(id)
    override suspend fun deleteStudent(id: String): Result<Unit> = admin.deleteStudent(id)
    override suspend fun updateStudentStatus(id: String, status: String): Result<Unit> = admin.updateStudentStatus(id, status)
    override suspend fun updateStudent(id: String, request: UpdateStudentRequest): Result<Unit> = admin.updateStudent(id, request)
    override suspend fun submitEnquiry(request: com.sparkingpathshala.app.data.remote.SubmitEnquiryRequest): Result<String> = admin.submitEnquiry(request)
    override suspend fun getAdmissionFormMeta(): Result<com.sparkingpathshala.app.data.remote.FormMetaResponse> = admin.getAdmissionFormMeta()
    override suspend fun submitCoachingAdmission(
        context: Context,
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
        photoUri: Uri?,
        signatureUri: Uri?,
        formToken: String,
        turnstileToken: String
    ): Result<String> = admin.submitCoachingAdmission(
        context, studentName, dob, fatherName, motherName, classSelection, schoolName,
        permanentAddress, mobile, altMobile, email, marksheetType, marksheetValue,
        termsAccepted, photoUri, signatureUri, formToken, turnstileToken
    )
    override suspend fun submitAiCourseRegistration(
        request: com.sparkingpathshala.app.data.remote.AiCourseRegistrationRequest
    ): Result<String> = admin.submitAiCourseRegistration(request)
    override suspend fun getAdminAdmissions(
        status: String?,
        type: String?
    ): Result<List<com.sparkingpathshala.app.data.remote.AdminAdmissionItem>> = admin.getAdminAdmissions(status, type)
    override suspend fun approveAdmission(id: String): Result<String> = admin.approveAdmission(id)
    override suspend fun rejectAdmission(id: String, reason: String): Result<String> = admin.rejectAdmission(id, reason)
    override suspend fun approveAiRegistration(id: String): Result<String> = admin.approveAiRegistration(id)
    override suspend fun rejectAiRegistration(id: String, reason: String): Result<String> = admin.rejectAiRegistration(id, reason)
    override suspend fun resendAdmissionCredentials(id: String): Result<String> = admin.resendAdmissionCredentials(id)
    override suspend fun getAdminEnquiries(): Result<List<EnquiryInfo>> = admin.getAdminEnquiries()
    override fun listenToEnquiriesStream(onUpdate: () -> Unit): Call = admin.listenToEnquiriesStream(onUpdate)
    override suspend fun updateAdminEnquiry(id: String, request: UpdateEnquiryRequest): Result<Unit> = admin.updateAdminEnquiry(id, request)
    override suspend fun deleteAdminEnquiry(id: String): Result<Unit> = admin.deleteAdminEnquiry(id)
    override suspend fun checkAppVersion(): Result<AppVersionResponse> = admin.checkAppVersion()

    companion object {
        internal const val SSE_INITIAL_BACKOFF_MS = 1_000L
        internal const val SSE_MAX_BACKOFF_MS = 30_000L

        internal fun computeNextSseBackoffMs(currentBackoffMs: Long): Long =
            (currentBackoffMs.coerceAtLeast(SSE_INITIAL_BACKOFF_MS) * 2L).coerceAtMost(SSE_MAX_BACKOFF_MS)
    }
}
