package com.sparkingpathshala.app.data.repository

import android.content.Context
import android.net.Uri
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.data.remote.*
import com.sparkingpathshala.app.utils.FileUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.buffer
import okio.sink
import java.io.File
import java.io.FileOutputStream
import java.lang.Exception
import retrofit2.HttpException
import com.sparkingpathshala.app.security.SecurityUtils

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
                val sdf = java.text.SimpleDateFormat(fmt, java.util.Locale.US).apply {
                    timeZone = if (fmt.contains("'Z'")) java.util.TimeZone.getTimeZone("UTC") else java.util.TimeZone.getTimeZone("Asia/Kolkata")
                    isLenient = false
                }
                val pos = java.text.ParsePosition(0)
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
    suspend fun syncStudyMaterials(): Result<Unit>
    suspend fun downloadMaterial(context: Context, materialId: String): Result<Unit>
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
    
    suspend fun getAdminEnquiries(): Result<List<EnquiryInfo>>
    fun listenToEnquiriesStream(onUpdate: () -> Unit): okhttp3.Call?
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
    suspend fun checkAppVersion(): Result<com.sparkingpathshala.app.data.remote.AppVersionResponse> = Result.success(com.sparkingpathshala.app.data.remote.AppVersionResponse())
}


class AppRepositoryImpl(
    private val db: AppDatabase,
    private val api: ApiService,
    private val okHttpClient: OkHttpClient,
    private val appContext: Context? = null
) : AppRepository {

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val userDao = db.userDao()
    private val feeDao = db.feeDao()
    private val resultDao = db.resultDao()
    private val attendanceDao = db.attendanceDao()
    private val studyMaterialDao = db.studyMaterialDao()
    private val quizDao = db.quizDao()
    private val questionDao = db.questionDao()
    private val homeworkDao = db.homeworkDao()
    private val notificationDao = db.notificationDao()
    private val notificationStateStore = NotificationStateStore(appContext)
    private val dashboardSyncMutex = kotlinx.coroutines.sync.Mutex()
    private val studyMaterialsSyncMutex = kotlinx.coroutines.sync.Mutex()
    private val homeworkSyncMutex = kotlinx.coroutines.sync.Mutex()
    private val notificationsSyncMutex = kotlinx.coroutines.sync.Mutex()
    @Volatile
    private var lastDashboardSyncTime = 0L
    @Volatile
    private var lastStudyMaterialsSyncTime = 0L
    @Volatile
    private var lastStudyMaterialsSyncUserId: String? = null
    @Volatile
    private var lastHomeworkSyncIso: String? = null
    @Volatile
    private var lastHomeworkSyncUserId: String? = null
    @Volatile
    private var lastNotificationsSyncIso: String? = null
    @Volatile
    private var lastNotificationsSyncUserId: String? = null

    private fun resetSyncCursors() {
        lastDashboardSyncTime = 0L
        lastStudyMaterialsSyncTime = 0L
        lastStudyMaterialsSyncUserId = null
        lastHomeworkSyncIso = null
        lastHomeworkSyncUserId = null
        lastNotificationsSyncIso = null
        lastNotificationsSyncUserId = null
    }

    private fun String.toPlainTextBody(): RequestBody =
        toRequestBody("text/plain; charset=utf-8".toMediaType())

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> activeUserFlow(
        emptyValue: T,
        block: (UserEntity) -> Flow<T>
    ): Flow<T> = userDao.getUserFlow()
        .distinctUntilChangedBy { it?.id }
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyValue) else block(user)
        }

    private suspend fun activeUserIdOrNull(): String? = userDao.getUserDirect()?.id

    private suspend fun activeUserIdOrGuest(): String = userDao.getUserDirect()?.id ?: "guest"

    private suspend fun insertWelcomeNotificationForUser(userId: String) {
        try {
            if (notificationStateStore.isWelcomeSuppressed(userId)) return
            notificationDao.deleteNotification(userId, "notif_welcome_announcement")
            notificationDao.insertNotificationIgnore(
                NotificationEntity(
                    id = NotificationStateStore.WELCOME_NOTIFICATION_ID,
                    recipientRole = "all",
                    targetClass = "All",
                    targetUserId = userId,
                    title = "Welcome to Sparking Pathshala!",
                    message = "Your learning dashboard is active. Access your study material, homework, doubts, and performance reports here.",
                    category = "UPDATE",
                    timestamp = System.currentTimeMillis(),
                    priority = "NORMAL",
                    isRead = false,
                    userId = userId
                )
            )
        } catch (_: Exception) {
            // Ignore in mocked tests or if DB not yet open
        }
    }

    private fun maskErrorMessage(e: Throwable, fallback: String): String =
        SecurityUtils.maskErrorMessage(e, fallback)

    private fun <T> safeFailure(e: Throwable, fallback: String): Result<T> =
        Result.failure(Exception(maskErrorMessage(e, fallback)))

    private suspend fun getAuthToken(): String {
        val user = userDao.getUserDirect() ?: return ""
        if (user.isGuest() || user.token.isBlank() || user.token.startsWith("guest_")) return ""
        val decryptedToken = com.sparkingpathshala.app.security.SecurityUtils.decrypt(user.token)
        if (decryptedToken.isBlank() || decryptedToken.startsWith("guest_")) return ""
        return "Bearer $decryptedToken"
    }

    override fun getUser(): Flow<UserEntity?> = userDao.getUserFlow().map { user ->
        if (user != null) {
            val maxSessionAgeMs = 7L * 24 * 60 * 60 * 1000L // Exactly 7 days (auto-logout policy)
            val now = System.currentTimeMillis()

            // Heal uninitialized or legacy timestamp (e.g. 0L from pre-migration records)
            val effectiveTimestamp = if (user.loginTimestamp <= 0L) {
                repositoryScope.launch {
                    try {
                        userDao.insertUser(user.copy(loginTimestamp = now))
                    } catch (_: Exception) {}
                }
                now
            } else {
                user.loginTimestamp
            }

            if (user.role != "guest" && (now - effectiveTimestamp > maxSessionAgeMs)) {
                // Clear DB session strictly after 7 days of token issuance
                repositoryScope.launch {
                    logout()
                }
                null
            } else if (user.role != "guest") {
                val decryptedToken = SecurityUtils.decrypt(user.token)
                if (decryptedToken.isBlank()) {
                    // Reject legacy v2/ECB or undecryptable tokens (fail closed and require re-login)
                    repositoryScope.launch {
                        logout()
                    }
                    null
                } else {
                    user.copy(
                        loginTimestamp = effectiveTimestamp,
                        token = decryptedToken
                    )
                }
            } else {
                user.copy(
                    loginTimestamp = effectiveTimestamp,
                    token = ""
                )
            }
        } else {
            null
        }
    }

    override suspend fun login(email: String, password: String): Result<UserEntity> = withContext(Dispatchers.IO) {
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
                token = com.sparkingpathshala.app.security.SecurityUtils.encrypt(rawToken),
                role = remoteUser.role?.takeIf { it.isNotBlank() } ?: "student",
                loginTimestamp = System.currentTimeMillis()
            )
            try {
                okHttpClient.cache?.evictAll()
            } catch (_: Exception) {}
            userDao.clearUser()
            userDao.insertUser(userEntity)
            insertWelcomeNotificationForUser(userEntity.id)
            Result.success(userEntity.copy(token = rawToken)) // Return decrypted token to caller memory
        } catch (e: HttpException) {
            val errorMsg = SecurityUtils.extractSafeHttpErrorMessage(
                e,
                "Invalid credentials. Please check your details and try again."
            )
            Result.failure(Exception(errorMsg))
        } catch (e: Exception) {
            safeFailure(e, "Login failed. Please check your connection.")
        }
    }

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
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanName = SecurityUtils.sanitizeInput(name, 100)
            val cleanEmail = SecurityUtils.sanitizeEmail(email)
            val cleanClass = SecurityUtils.sanitizeInput(classSelection, 30)
            val cleanMobile = SecurityUtils.sanitizeMobile(mobile)
            val cleanParentsMobile = parentsMobile?.let { SecurityUtils.sanitizeMobile(it) }?.ifBlank { null }
            val cleanPassword = password.trim()

            if (isMinor && (!guardianConsentVerified || cleanParentsMobile == null || cleanParentsMobile.length != 10 || guardianOtpToken.isNullOrBlank())) {
                return@withContext Result.failure(
                    Exception("Verifiable parent/guardian mobile OTP consent is required for students under 18.")
                )
            }

            val response = api.signup(
                SignupRequest(
                    name = cleanName,
                    email = cleanEmail,
                    classSelection = cleanClass,
                    mobile = cleanMobile,
                    password = cleanPassword,
                    parentsMobile = cleanParentsMobile,
                    isMinor = isMinor,
                    guardianConsentVerified = guardianConsentVerified,
                    guardianOtpToken = guardianOtpToken,
                    consentTimestamp = consentTimestamp ?: System.currentTimeMillis()
                )
            )

            // Trigger admin notification for new signup
            val uid = activeUserIdOrNull()
            if (uid != null) {
                val notif = NotificationEntity(
                    id = "notif_reg_${System.currentTimeMillis()}",
                    recipientRole = "admin",
                    targetClass = "All",
                    title = "New Student Registration",
                    message = "$cleanName ($cleanClass) has registered and is pending approval.",
                    category = "SIGNUP",
                    timestamp = System.currentTimeMillis(),
                    priority = "HIGH",
                    userId = uid
                )
                notificationDao.insertNotification(notif)
            }

            Result.success(response.message)
        } catch (e: HttpException) {
            val errorMsg = SecurityUtils.extractSafeHttpErrorMessage(
                e,
                "Registration failed. Please check your details."
            )
            Result.failure(Exception(errorMsg))
        } catch (e: Exception) {
            safeFailure(e, "Registration failed. Please check your connection.")
        }
    }

    override suspend fun sendGuardianOtp(parentsMobile: String, studentEmail: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanGuardianMobile = SecurityUtils.sanitizeMobile(parentsMobile)
            val cleanStudentEmail = SecurityUtils.sanitizeEmail(studentEmail)
            if (cleanGuardianMobile.length != 10) {
                return@withContext Result.failure(Exception("Parent/guardian mobile number must be 10 digits."))
            }
            val response = api.sendGuardianOtp(GuardianOtpSendRequest(cleanGuardianMobile, cleanStudentEmail))
            Result.success(response.message)
        } catch (e: HttpException) {
            Result.failure(Exception(SecurityUtils.extractSafeHttpErrorMessage(e, "Unable to send guardian verification OTP.")))
        } catch (e: Exception) {
            safeFailure(e, "Unable to send guardian verification OTP. Please check your connection.")
        }
    }

    override suspend fun verifyGuardianOtp(parentsMobile: String, otp: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanGuardianMobile = SecurityUtils.sanitizeMobile(parentsMobile)
            val cleanOtp = otp.filter { it.isDigit() }
            if (cleanGuardianMobile.length != 10 || cleanOtp.length !in 4..8) {
                return@withContext Result.failure(Exception("Enter a valid guardian OTP code."))
            }
            val response = api.verifyGuardianOtp(GuardianOtpVerifyRequest(cleanGuardianMobile, cleanOtp))
            val token = response.consentToken
            if (response.verified && !token.isNullOrBlank()) {
                Result.success(token)
            } else {
                Result.failure(Exception(response.message?.takeIf { SecurityUtils.isSafeUserErrorMessage(it) } ?: "Invalid or expired guardian OTP."))
            }
        } catch (e: HttpException) {
            Result.failure(Exception(SecurityUtils.extractSafeHttpErrorMessage(e, "Guardian OTP verification failed.")))
        } catch (e: Exception) {
            safeFailure(e, "Guardian OTP verification failed. Please check your connection.")
        }
    }

    override suspend fun logout() = withContext(Dispatchers.IO) {
        resetSyncCursors()
        com.sparkingpathshala.app.core.AuthSessionManager.clearLocalSession(db, okHttpClient, appContext)
    }

    override suspend fun deleteAccount(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = userDao.getUserDirect()
            val token = getAuthToken()
            if (token.isEmpty() || user == null) return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteAccount(token)
            resetSyncCursors()
            notificationStateStore.clearUser(user.id)
            com.sparkingpathshala.app.core.AuthSessionManager.purgeAllDataForUser(
                db = db,
                okHttpClient = okHttpClient,
                context = appContext,
                userId = user.id
            )
            Result.success(Unit)
        } catch (e: HttpException) {
            Result.failure(Exception(SecurityUtils.extractSafeHttpErrorMessage(e, "Account deletion failed. Please try again.")))
        } catch (e: Exception) {
            safeFailure(e, "Account deletion failed. Please check your connection.")
        }
    }

    override suspend fun updatePassword(current: String, new: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.updatePassword(token, UpdatePasswordRequest(current, new))
            Result.success(Unit)
        } catch (e: HttpException) {
            Result.failure(Exception(SecurityUtils.extractSafeHttpErrorMessage(e, "Password update failed. Please try again.")))
        } catch (e: Exception) {
            safeFailure(e, "Password update failed. Please check your connection.")
        }
    }

    private suspend fun <T> retryWithExponentialBackoff(
        times: Int = 3,
        initialDelayMs: Long = 500,
        maxDelayMs: Long = 2000,
        factor: Double = 2.0,
        block: suspend () -> T
    ): T {
        var currentDelay = initialDelayMs
        repeat(times - 1) {
            try {
                return block()
            } catch (e: Exception) {
                if (e is HttpException && e.code() in 400..499) {
                    throw e
                }
                if (e is kotlinx.coroutines.CancellationException) {
                    throw e
                }
                val jitterFactor = 0.7 + kotlin.random.Random.nextDouble(0.6)
                val jitteredDelay = (currentDelay * jitterFactor).toLong().coerceIn(250L, maxDelayMs)
                kotlinx.coroutines.delay(jitteredDelay)
                currentDelay = (currentDelay * factor).toLong().coerceAtMost(maxDelayMs)
            }
        }
        return block()
    }

    private suspend fun syncDashboard(): Result<Unit> = withContext(Dispatchers.IO) {
        dashboardSyncMutex.withLock {
            val now = System.currentTimeMillis()
            if (now - lastDashboardSyncTime < 15_000L) {
                // Debounce rapid duplicate calls within 15 seconds
                return@withContext Result.success(Unit)
            }
            try {
                val user = userDao.getUserDirect() ?: return@withContext Result.success(Unit)
                val uid = user.id
                val token = getAuthToken()
                if (token.isEmpty()) return@withContext Result.success(Unit)

                val response = retryWithExponentialBackoff { api.getStudentDashboard(token, limit = 100) }

                // Sync Fees atomically scoped by userId
                val fees = response.fees.map {
                    FeeEntity(
                        id = it.id,
                        title = "${it.month} School Fee",
                        amount = it.totalDue,
                        dueDate = it.paymentDate,
                        isPaid = it.status.equals("Paid", ignoreCase = true),
                        paidDate = it.paymentDate,
                        receiptUrl = it.transactionRefNo ?: "",
                        status = it.status,
                        month = it.month,
                        amountPaid = it.amountPaid,
                        adjustedAmount = it.adjustedAmount,
                        remarks = it.remarks,
                        paymentMode = it.paymentMode,
                        userId = uid
                    )
                }
                feeDao.replaceAllFees(uid, fees)

                // Sync Results atomically scoped by userId
                val results = response.results.map {
                    ResultEntity(
                        id = it.id,
                        subject = it.subject,
                        marksObtained = it.marksObtained,
                        maxMarks = it.maxMarks,
                        examType = "Evaluation",
                        date = it.examDate,
                        userId = uid
                    )
                }
                resultDao.replaceAllResults(uid, results)

                // Sync Attendance atomically scoped by userId
                val attendance = response.attendance.map {
                    AttendanceEntity(
                        date = it.date,
                        isPresent = it.status.equals("Present", ignoreCase = true),
                        remarks = it.status,
                        userId = uid
                    )
                }
                attendanceDao.replaceAllAttendance(uid, attendance)

                lastDashboardSyncTime = System.currentTimeMillis()
                Result.success(Unit)
            } catch (e: Exception) {
                if (e is HttpException && e.code() == 401) {
                    try {
                        logout()
                    } catch (logoutEx: Exception) {
                        // Ignore
                    }
                    Result.failure(Exception("Session expired. Please log in again."))
                } else {
                    safeFailure(e, "Failed to sync academic dashboard.")
                }
            }
        }
    }

    override fun getFees(): Flow<List<FeeEntity>> = activeUserFlow(emptyList()) { user ->
        feeDao.getFeesFlow(user.id)
    }

    override suspend fun syncFees(): Result<Unit> = syncDashboard()

    override fun getResults(): Flow<List<ResultEntity>> = activeUserFlow(emptyList()) { user ->
        resultDao.getResultsFlow(user.id)
    }

    override suspend fun syncResults(): Result<Unit> = syncDashboard()

    override fun getAttendance(): Flow<List<AttendanceEntity>> = activeUserFlow(emptyList()) { user ->
        attendanceDao.getAttendanceFlow(user.id)
    }

    override suspend fun syncAttendance(): Result<Unit> = syncDashboard()

    override fun getStudyMaterials(): Flow<List<StudyMaterialEntity>> = activeUserFlow(emptyList()) { user ->
        studyMaterialDao.getAllMaterialsFlow(user.id)
    }

    override suspend fun syncStudyMaterials(): Result<Unit> = withContext(Dispatchers.IO) {
        studyMaterialsSyncMutex.withLock {
            try {
                val token = getAuthToken()
                val user = userDao.getUserDirect()
                val uid = user?.id ?: "guest"
                val now = System.currentTimeMillis()
                if (lastStudyMaterialsSyncUserId == uid && (now - lastStudyMaterialsSyncTime) < 30_000L) {
                    return@withContext Result.success(Unit)
                }
                val allResources = if (user.isAdmin() && token.isNotEmpty()) {
                    try { retryWithExponentialBackoff { api.getAllLibraryResourcesAdmin(token) }.resources } catch (e: Exception) { emptyList() }
                } else {
                    val guides = try { retryWithExponentialBackoff { api.getLibraryResources(token, "guides") }.resources } catch (e: Exception) { emptyList() }
                    val qBanks = try { retryWithExponentialBackoff { api.getLibraryResources(token, "question-bank") }.resources } catch (e: Exception) { emptyList() }
                    val testSeries = try { retryWithExponentialBackoff { api.getLibraryResources(token, "test-series") }.resources } catch (e: Exception) { emptyList() }
                    val notes = try { retryWithExponentialBackoff { api.getLibraryResources(token, "notes") }.resources } catch (e: Exception) { emptyList() }
                    val premium = if (token.isNotEmpty()) {
                        try { retryWithExponentialBackoff { api.getLibraryResources(token, "premium-material") }.resources } catch (e: Exception) { emptyList() }
                    } else emptyList()
                    guides + qBanks + testSeries + notes + premium
                }

                if (allResources.isNotEmpty()) {
                    val downloadedMap = studyMaterialDao.getAllDownloadedMaterials(uid).associateBy { it.id }
                    val materials = allResources.map { res ->
                        val existing = downloadedMap[res.id]
                        val fileExists = existing != null && existing.localPath.isNotBlank() && java.io.File(existing.localPath).exists()
                        StudyMaterialEntity(
                            id = res.id,
                            title = res.title,
                            description = "${res.subject} Material - Category: ${res.category}",
                            subject = res.subject,
                            fileUrl = "api/library/resources/${res.id}/download",
                            localPath = if (fileExists) existing.localPath else "",
                            isDownloaded = fileExists,
                            classLevel = res.classSelection,
                            category = res.category,
                            status = res.status ?: "active",
                            allowedEmails = res.allowedEmails,
                            userId = uid
                        )
                    }
                    studyMaterialDao.replaceMaterials(uid, materials)
                }
                lastStudyMaterialsSyncUserId = uid
                lastStudyMaterialsSyncTime = System.currentTimeMillis()
                Result.success(Unit)
            } catch (e: Exception) {
                safeFailure(e, "Operation failed. Please check your connection and try again.")
            }
        }
    }

    override suspend fun downloadMaterial(context: Context, materialId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))

            val material = studyMaterialDao.getMaterialById(uid, materialId)
                ?: return@withContext Result.failure(Exception("Material not found in database"))

            val response = api.downloadResource(token, materialId)
            if (!response.isSuccessful) {
                throw HttpException(response)
            }
            val body = response.body()
                ?: return@withContext Result.failure(Exception("Empty download stream received."))

            val safeUid = SecurityUtils.sanitizeFileName(uid)
            val downloadsDir = File(context.filesDir, "users/$safeUid/downloads")
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs()
            }

            val targetFile = File(downloadsDir, "material_$materialId.pdf")
            body.use { responseBody ->
                val contentType = responseBody.contentType()?.toString() ?: response.headers()["Content-Type"]
                FileUtils.writeStreamOrJsonBase64ToFile(responseBody, contentType, targetFile)
            }

            val updated = material.copy(
                localPath = targetFile.absolutePath,
                isDownloaded = true,
                userId = uid
            )
            studyMaterialDao.updateMaterial(updated)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun deleteDownloadedMaterial(materialId: String) = withContext(Dispatchers.IO) {
        val uid = activeUserIdOrNull() ?: return@withContext
        val material = studyMaterialDao.getMaterialById(uid, materialId)
        if (material != null && material.isDownloaded) {
            val file = File(material.localPath)
            if (file.exists()) {
                file.delete()
            }
            val updated = material.copy(
                localPath = "",
                isDownloaded = false
            )
            studyMaterialDao.updateMaterial(updated)
        }
    }

    override suspend fun deleteDownloadedHomework(homeworkId: String) = withContext(Dispatchers.IO) {
        val uid = activeUserIdOrNull() ?: return@withContext
        val hw = homeworkDao.getHomeworkById(uid, homeworkId)
        if (hw != null && hw.isDownloaded) {
            if (hw.localPath.isNotBlank()) {
                val file = File(hw.localPath)
                if (file.exists()) file.delete()
            }
            homeworkDao.updateHomework(hw.copy(localPath = "", isDownloaded = false))
        }
    }

    override suspend fun requestOnDemand(subject: String, description: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))

            val response = api.submitDoubt(
                token = token,
                request = DoubtRequest(
                    title = "On-Demand Study Material Request",
                    subject = subject,
                    message = description
                )
            )
            Result.success(response.message)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override fun getQuizzes(): Flow<List<QuizEntity>> = activeUserFlow(emptyList()) { user ->
        quizDao.getQuizzesFlow(user.id)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getQuestions(quizId: String): Flow<List<QuestionEntity>> = userDao.getUserFlow()
        .distinctUntilChangedBy { it?.id }
        .flatMapLatest { user ->
            val uid = user?.id ?: if (quizId == "practice_quiz" || quizId.startsWith("practice_")) "guest" else return@flatMapLatest flowOf(emptyList())
            questionDao.getQuestionsFlow(uid, quizId)
        }

    override suspend fun saveQuestions(questions: List<QuestionEntity>) {
        val uid = activeUserIdOrGuest()
        questionDao.insertQuestions(questions.map { it.copy(userId = uid) })
    }

    override suspend fun deleteQuestionsByQuizId(quizId: String) {
        val uid = activeUserIdOrGuest()
        questionDao.deleteQuestionsByQuizId(uid, quizId)
    }

    override suspend fun syncQuizzes(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            val uid = activeUserIdOrNull() ?: return@withContext Result.success(Unit)
            if (token.isEmpty()) return@withContext Result.success(Unit)

            try {
                val response = retryWithExponentialBackoff { api.getActiveQuiz(token) }
                val alreadyAttempted = response.attempted == true

                val quiz = QuizEntity(
                    id = response.quiz.id,
                    title = "${response.quiz.chapter} Quiz",
                    description = "Active ${response.quiz.quizType} slot quiz for ${response.quiz.subject}. Scheduled start: ${response.quiz.scheduledStart}",
                    subject = response.quiz.subject,
                    numQuestions = response.questions.size,
                    classLevel = response.quiz.classSelection,
                    attempted = alreadyAttempted,
                    score = response.score,
                    totalQuestions = response.totalQuestions,
                    userId = uid
                )

                // Never store answer keys/explanations in Room for unattempted graded slot quizzes
                val questions = response.questions.map {
                    QuestionEntity(
                        id = it.id,
                        quizId = it.quizId,
                        questionText = it.questionText,
                        optionA = it.optionA,
                        optionB = it.optionB,
                        optionC = it.optionC,
                        optionD = it.optionD,
                        correctAnswer = if (alreadyAttempted) {
                            when (it.correctOption?.uppercase()) {
                                "A" -> 0
                                "B" -> 1
                                "C" -> 2
                                "D" -> 3
                                else -> -1
                            }
                        } else {
                            -1
                        },
                        explanation = if (alreadyAttempted) (it.explanation ?: "") else "",
                        userId = uid
                    )
                }
                quizDao.replaceAllQuizzes(uid, listOf(quiz))
                questionDao.replaceQuestions(uid, response.quiz.id, questions)
                Result.success(Unit)
            } catch (e: retrofit2.HttpException) {
                if (e.code() == 404 || e.code() == 401) {
                    quizDao.clearQuizzesForUser(uid)
                    questionDao.clearQuestionsForUser(uid)
                    Result.success(Unit)
                } else {
                    safeFailure(e, "Failed to sync active quiz. Please check your connection.")
                }
            }
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun getStudentDoubts(): Result<List<DoubtResponse>> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val response = api.getStudentDoubts(token)
            Result.success(response.doubts)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun getAdminDoubts(): Result<List<DoubtResponse>> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val response = api.getAdminDoubts(token)
            Result.success(response.doubts)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun getDoubtReplies(doubtId: String): Result<List<DoubtReplyResponse>> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val response = api.getDoubtReplies(token, doubtId)
            Result.success(response.replies)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    private suspend fun insertDoubtNotification(title: String, cleanMessage: String) {
        val currentUser = userDao.getUserDirect() ?: return
        val uid = currentUser.id
        val notif = NotificationEntity(
            id = "notif_doubt_${System.currentTimeMillis()}",
            recipientRole = "admin",
            targetClass = "All",
            title = title,
            message = "${currentUser.name} (${currentUser.classLevel}) asked: \"$cleanMessage\"",
            category = "DOUBT",
            timestamp = System.currentTimeMillis(),
            priority = "HIGH",
            userId = uid
        )
        notificationDao.insertNotification(notif)
    }

    private suspend fun insertDoubtReplyNotification(cleanMessage: String) {
        val currentUser = userDao.getUserDirect() ?: return
        val uid = currentUser.id
        if (currentUser.isAdmin()) {
            val facultyName = currentUser.name.ifBlank { "Faculty" }
            val notif = NotificationEntity(
                id = "notif_rep_${System.currentTimeMillis()}",
                recipientRole = "student",
                targetClass = "All",
                title = "Faculty Replied to Doubt",
                message = "$facultyName replied: \"$cleanMessage\"",
                category = "DOUBT",
                timestamp = System.currentTimeMillis(),
                priority = "HIGH",
                userId = uid
            )
            notificationDao.insertNotification(notif)
        } else {
            val notif = NotificationEntity(
                id = "notif_rep_${System.currentTimeMillis()}",
                recipientRole = "admin",
                targetClass = "All",
                title = "Student Follow-up on Doubt",
                message = "${currentUser.name} (${currentUser.classLevel}) replied: \"$cleanMessage\"",
                category = "DOUBT",
                timestamp = System.currentTimeMillis(),
                priority = "NORMAL",
                userId = uid
            )
            notificationDao.insertNotification(notif)
        }
    }

    private data class StagedDoubtAttachment(
        val fileName: String,
        val tempFile: File,
        val part: okhttp3.MultipartBody.Part
    )

    private suspend fun stageDoubtAttachment(
        context: Context,
        fileUri: Uri
    ): Result<StagedDoubtAttachment> {
        val compressed = FileUtils.compressImageUriToTempFile(context, fileUri).getOrElse { err ->
            return Result.failure(err)
        }
        val mime = if (compressed.first.endsWith(".jpg", true) || compressed.first.endsWith(".jpeg", true)) {
            "image/jpeg"
        } else {
            context.contentResolver.getType(fileUri) ?: "application/octet-stream"
        }
        val part = FileUtils.createFileMultipartPart("file", compressed.first, compressed.second, mime)
        return Result.success(StagedDoubtAttachment(compressed.first, compressed.second, part))
    }

    private fun shouldFallbackMultipartToJson(error: Throwable): Boolean =
        error is HttpException && error.code() in setOf(400, 415, 422)

    private fun encodeAttachmentToBase64(file: File): String {
        val maxBytes = 10L * 1024L * 1024L
        if (file.length() > maxBytes) {
            throw IllegalArgumentException("Attachment exceeds 10 MB limit after compression.")
        }
        return java.util.Base64.getEncoder().encodeToString(file.readBytes())
    }

    private suspend fun encodeUriToBase64ForFallback(
        context: Context,
        uri: Uri,
        fallbackFileName: String? = null
    ): Pair<String, String> {
        var stagedFile: File? = null
        return try {
            val (resolvedName, tempFile) = FileUtils.compressImageUriToTempFile(context, uri).getOrThrow()
            stagedFile = tempFile
            val finalName = resolvedName.ifBlank { fallbackFileName ?: "attachment" }
            finalName to encodeAttachmentToBase64(tempFile)
        } finally {
            try { stagedFile?.delete() } catch (_: Exception) {}
        }
    }

    override suspend fun submitDoubt(
        title: String,
        subject: String,
        message: String,
        fileName: String?,
        fileData: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val cleanTitle = SecurityUtils.sanitizeInput(title, 100)
            val cleanSubject = SecurityUtils.sanitizeInput(subject, 50)
            val cleanMessage = SecurityUtils.sanitizeInput(message, 1000)
            if (cleanTitle.isBlank() || cleanSubject.isBlank() || cleanMessage.isBlank()) {
                return@withContext Result.failure(Exception("Please fill in Subject, Title, and Doubt Description."))
            }

            api.submitDoubt(
                token = token,
                request = DoubtRequest(cleanTitle, cleanSubject, cleanMessage, fileName, fileData)
            )
            insertDoubtNotification("New Doubt: $cleanTitle", cleanMessage)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun submitDoubtMultipart(
        context: Context,
        title: String,
        subject: String,
        message: String,
        fileUri: Uri?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var stagedTempFile: File? = null
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val cleanTitle = SecurityUtils.sanitizeInput(title, 100)
            val cleanSubject = SecurityUtils.sanitizeInput(subject, 50)
            val cleanMessage = SecurityUtils.sanitizeInput(message, 1000)
            if (cleanTitle.isBlank() || cleanSubject.isBlank() || cleanMessage.isBlank()) {
                return@withContext Result.failure(Exception("Please fill in Subject, Title, and Doubt Description."))
            }

            val staged = if (fileUri != null) {
                stageDoubtAttachment(context, fileUri).getOrElse { err ->
                    return@withContext safeFailure(err, "Unable to process attachment.")
                }
            } else {
                null
            }
            stagedTempFile = staged?.tempFile

            try {
                api.submitDoubtMultipart(
                    token = token,
                    title = cleanTitle.toPlainTextBody(),
                    subject = cleanSubject.toPlainTextBody(),
                    message = cleanMessage.toPlainTextBody(),
                    file = staged?.part
                )
            } catch (e: Exception) {
                if (!shouldFallbackMultipartToJson(e)) throw e
                // Legacy Express routes without multer leave req.body empty on multipart requests; retry via JSON.
                api.submitDoubt(
                    token = token,
                    request = DoubtRequest(
                        title = cleanTitle,
                        subject = cleanSubject,
                        message = cleanMessage,
                        fileName = staged?.fileName,
                        fileData = staged?.let { encodeAttachmentToBase64(it.tempFile) }
                    )
                )
            }
            insertDoubtNotification("New Doubt: $cleanTitle", cleanMessage)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        } finally {
            try { stagedTempFile?.delete() } catch (_: Exception) {}
        }
    }

    override suspend fun submitDoubtReply(
        doubtId: String,
        message: String,
        fileName: String?,
        fileData: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val cleanMessage = SecurityUtils.sanitizeInput(message, 1000)
            if (cleanMessage.isBlank() && fileData.isNullOrBlank()) {
                return@withContext Result.failure(Exception("Please write a reply or attach an image."))
            }

            api.submitDoubtReply(
                token = token,
                doubtId = doubtId,
                request = DoubtReplyRequest(cleanMessage, fileName, fileData)
            )
            insertDoubtReplyNotification(cleanMessage)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun submitDoubtReplyMultipart(
        context: Context,
        doubtId: String,
        message: String,
        fileUri: Uri?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var stagedTempFile: File? = null
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val cleanMessage = SecurityUtils.sanitizeInput(message, 1000)
            if (cleanMessage.isBlank() && fileUri == null) {
                return@withContext Result.failure(Exception("Please write a reply or attach an image."))
            }

            val staged = if (fileUri != null) {
                stageDoubtAttachment(context, fileUri).getOrElse { err ->
                    return@withContext safeFailure(err, "Unable to process reply attachment.")
                }
            } else {
                null
            }
            stagedTempFile = staged?.tempFile

            try {
                api.submitDoubtReplyMultipart(
                    token = token,
                    doubtId = doubtId,
                    message = cleanMessage.toPlainTextBody(),
                    file = staged?.part
                )
            } catch (e: Exception) {
                if (!shouldFallbackMultipartToJson(e)) throw e
                api.submitDoubtReply(
                    token = token,
                    doubtId = doubtId,
                    request = DoubtReplyRequest(
                        message = cleanMessage,
                        fileName = staged?.fileName,
                        fileData = staged?.let { encodeAttachmentToBase64(it.tempFile) }
                    )
                )
            }
            insertDoubtReplyNotification(cleanMessage)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        } finally {
            try { stagedTempFile?.delete() } catch (_: Exception) {}
        }
    }

    override suspend fun updateDoubtStatus(doubtId: String, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.updateDoubtStatus(
                token = token,
                doubtId = doubtId,
                request = UpdateDoubtStatusRequest(status)
            )
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun deleteDoubt(doubtId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteDoubt(token, doubtId)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    private suspend fun gradeQuizLocally(userId: String, quizId: String, answers: Map<String, String>): SubmitQuizResponse {
        val dbQuestionsByQuiz = questionDao.getQuestionsFlow(userId, quizId).first()
        val dbQuestionsByIds = if (dbQuestionsByQuiz.size < answers.size) {
            questionDao.getQuestionsByIds(userId, answers.keys.toList())
        } else {
            emptyList()
        }
        val dbEntities = (dbQuestionsByIds + dbQuestionsByQuiz).associateBy { it.id }.values.toList()

        val allEntities = QuestionBank.questions.values.flatten() +
                QuestionBank.primarySubjectQuestions.values.flatten() +
                QuestionBank.secondarySubjectQuestions.values.flatten() +
                QuestionBank.seniorSubjectQuestions.values.flatten()
        val oldPracticeEntities = listOf(
            QuestionEntity("p1", "practice_quiz", "What is the focal length of a flat plane mirror?", "0", "Infinity", "10 cm", "-10 cm", 1, "A plane mirror has an infinite focal length because it doesn't converge or diverge rays."),
            QuestionEntity("p2", "practice_quiz", "Which lens is used to correct myopia?", "Convex", "Concave", "Bifocal", "Cylindrical", 1, "Myopia (short-sightedness) requires a diverging concave lens to bring the image onto the retina."),
            QuestionEntity("p3", "practice_quiz", "The speed of light in vacuum is approximately:", "3 x 10^5 m/s", "3 x 10^8 m/s", "3 x 10^6 m/s", "1.5 x 10^8 m/s", 1, "Light travels at approximately 300,000,000 meters per second (3 x 10^8 m/s) in a vacuum."),
            QuestionEntity("p4", "practice_quiz", "Which color of light deviates the most when passing through a prism?", "Red", "Yellow", "Violet", "Green", 2, "Violet light has the shortest wavelength in the visible spectrum and deviates the most."),
            QuestionEntity("p5", "practice_quiz", "SI unit of power of a lens is:", "Meter", "Dioptre", "Watt", "Decibel", 1, "The power of a lens is measured in Dioptres (D), which is the reciprocal of the focal length in meters.")
        )
        val combined = (allEntities + oldPracticeEntities + dbEntities)
            .associateBy { it.id }.values
        val responses = combined.map { entity ->
            val correctOptStr = when (entity.correctAnswer) {
                0 -> "A"
                1 -> "B"
                2 -> "C"
                3 -> "D"
                else -> "A"
            }
            val correctText = when (entity.correctAnswer) {
                0 -> entity.optionA
                1 -> entity.optionB
                2 -> entity.optionC
                3 -> entity.optionD
                else -> entity.optionA
            }
            val cleanExplanation = if (entity.explanation.isBlank() ||
                entity.explanation.contains("Open Trivia", ignoreCase = true) ||
                entity.explanation.equals("N/A", ignoreCase = true) ||
                entity.explanation.contains("Category:", ignoreCase = true)) {
                "Option ($correctOptStr) \"$correctText\" is the verified correct answer."
            } else {
                entity.explanation
            }
            QuestionResponse(
                id = entity.id,
                quizId = entity.quizId,
                questionText = entity.questionText,
                optionA = entity.optionA,
                optionB = entity.optionB,
                optionC = entity.optionC,
                optionD = entity.optionD,
                correctOption = correctOptStr,
                explanation = cleanExplanation
            )
        }
        val questions = responses.filter { it.id in answers.keys }
        var score = 0
        for (q in questions) {
            val ans = answers[q.id]
            if (ans != null && ans.uppercase() == q.correctOption?.uppercase()) {
                score++
            }
        }
        return SubmitQuizResponse(
            message = "Quiz graded successfully!",
            score = score,
            totalQuestions = if (questions.isNotEmpty()) questions.size else answers.size,
            questions = questions
        )
    }

    override suspend fun submitQuiz(quizId: String, answers: Map<String, String>): Result<SubmitQuizResponse> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            val uid = activeUserIdOrGuest()
            val isGuest = token.isEmpty()
            val isPracticeQuiz = quizId == "practice_quiz" || quizId.startsWith("practice_")

            val response = if (isPracticeQuiz) {
                if (isGuest) {
                    gradeQuizLocally(uid, quizId, answers)
                } else {
                    try {
                        api.submitQuiz(
                            token = token,
                            request = SubmitQuizRequest(quizId, answers)
                        )
                    } catch (_: Exception) {
                        gradeQuizLocally(uid, quizId, answers)
                    }
                }
            } else {
                if (isGuest) {
                    return@withContext Result.failure(Exception("Please log in to submit graded slot quizzes."))
                }
                // Graded slot quizzes must be graded authoritatively on the backend (no local fallback).
                api.submitQuiz(
                    token = token,
                    request = SubmitQuizRequest(quizId, answers)
                )
            }

            // Cache the graded questions in local DB scoped to userId so review screen has them
            val entities = response.questions.map { res ->
                val correctIndex = when (res.correctOption?.uppercase()) {
                    "A" -> 0
                    "B" -> 1
                    "C" -> 2
                    "D" -> 3
                    else -> 0
                }
                val correctText = when (correctIndex) {
                    0 -> res.optionA
                    1 -> res.optionB
                    2 -> res.optionC
                    3 -> res.optionD
                    else -> res.optionA
                }
                val cleanExpl = if (res.explanation.isNullOrBlank() ||
                    res.explanation.contains("Open Trivia", ignoreCase = true) ||
                    res.explanation.equals("N/A", ignoreCase = true) ||
                    res.explanation.contains("Category:", ignoreCase = true)) {
                    "Option (${res.correctOption ?: "A"}) \"$correctText\" is the verified correct answer."
                } else {
                    res.explanation
                }
                QuestionEntity(
                    id = res.id,
                    quizId = res.quizId,
                    questionText = res.questionText,
                    optionA = res.optionA,
                    optionB = res.optionB,
                    optionC = res.optionC,
                    optionD = res.optionD,
                    correctAnswer = correctIndex,
                    explanation = cleanExpl,
                    userId = uid
                )
            }
            if (entities.isNotEmpty()) {
                questionDao.insertQuestions(entities)
            }

            // Also mark as attempted locally to ensure instant vanishing from dashboard
            db.quizDao().updateQuizResult(uid, quizId, true, response.score)

            Result.success(response)
        } catch (e: Exception) {
            safeFailure(e, "Failed to submit quiz. Please check your connection and retry.")
        }
    }

    override suspend fun getAdminStudents(): Result<List<AdminStudentInfo>> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val response = api.getAdminStudents(token, page = 1, limit = 100)
            Result.success(response.students)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun getAdminRecords(type: String): Result<List<AdminRecord>> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val response = api.getAdminRecords(token, type, page = 1, limit = 100)
            Result.success(response.records)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun addAdminRecord(payload: AdminRecordPayload): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.addAdminRecord(token, payload.type, payload.toRequestDto())
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun updateAdminRecord(id: String, payload: AdminRecordPayload): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.updateAdminRecord(token, payload.type, id, payload.toRequestDto())
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun deleteAdminRecord(type: String, id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteAdminRecord(token, type, id)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun uploadStudyMaterial(
        title: String,
        category: String,
        classSelection: String,
        subject: String,
        fileName: String,
        fileSize: String,
        fileData: String,
        allowedEmails: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val payload = UploadStudyMaterialRequest(
                title = title,
                category = category,
                classSelection = classSelection,
                subject = subject,
                fileName = fileName,
                fileSize = fileSize,
                fileData = fileData,
                allowedEmails = allowedEmails
            )
            api.uploadStudyMaterial(token, payload)
            lastStudyMaterialsSyncTime = 0L
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }
 
    override suspend fun uploadStudyMaterialMultipart(
        context: Context,
        title: String,
        category: String,
        classSelection: String,
        subject: String,
        fileSize: String,
        fileUri: Uri,
        allowedEmails: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val filePart = FileUtils.createStreamingMultipartPart(context, "file", fileUri).getOrElse { err ->
                return@withContext safeFailure(err, "Unable to attach file.")
            }
            try {
                api.uploadStudyMaterialMultipart(
                    token = token,
                    title = title.toPlainTextBody(),
                    category = category.toPlainTextBody(),
                    classSelection = classSelection.toPlainTextBody(),
                    subject = subject.toPlainTextBody(),
                    fileSize = fileSize.toPlainTextBody(),
                    allowedEmails = allowedEmails?.takeIf { it.isNotBlank() }?.toPlainTextBody(),
                    file = filePart
                )
            } catch (e: Exception) {
                if (!shouldFallbackMultipartToJson(e)) throw e
                val (resolvedName, encodedBase64) = encodeUriToBase64ForFallback(context, fileUri)
                api.uploadStudyMaterial(
                    token = token,
                    request = UploadStudyMaterialRequest(
                        title = title,
                        category = category,
                        classSelection = classSelection,
                        subject = subject,
                        fileName = resolvedName,
                        fileSize = fileSize,
                        fileData = encodedBase64,
                        allowedEmails = allowedEmails?.takeIf { it.isNotBlank() }
                    )
                )
            }
            lastStudyMaterialsSyncTime = 0L
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun deleteResource(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteResource(token, id)
            db.studyMaterialDao().deleteMaterial(uid, id)
            lastStudyMaterialsSyncTime = 0L
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }
 
    override suspend fun updateLibraryResource(
        id: String,
        title: String,
        category: String,
        classSelection: String,
        subject: String,
        status: String,
        allowedEmails: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val payload = UpdateLibraryResourceRequest(
                title = title,
                category = category,
                classSelection = classSelection,
                subject = subject,
                status = status,
                allowedEmails = allowedEmails
            )
            api.updateLibraryResource(token, id, payload)
            lastStudyMaterialsSyncTime = 0L
            val existing = db.studyMaterialDao().getMaterialById(uid, id)
            if (existing != null) {
                db.studyMaterialDao().updateMaterial(
                    existing.copy(
                        title = title,
                        category = category,
                        classLevel = classSelection,
                        subject = subject,
                        status = status,
                        allowedEmails = allowedEmails
                    )
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun getAdminQuizzes(): Result<List<AdminQuizInfo>> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            val uid = activeUserIdOrGuest()
            if (token.isNotEmpty()) {
                try {
                    val response = api.getAdminQuizzes(token)
                    if (response.quizzes.isNotEmpty()) {
                        val activeQuizzes = response.quizzes.filterNot { isQuizExpired24Hours(it.scheduledStart, it.createdAt) }
                        response.quizzes.filter { isQuizExpired24Hours(it.scheduledStart, it.createdAt) }.forEach {
                            db.quizDao().deleteQuiz(uid, it.id)
                        }
                        return@withContext Result.success(activeQuizzes)
                    }
                } catch (e: Exception) {
                    // Fall back to local database
                }
            }
            val localQuizzes = db.quizDao().getAllQuizzes(uid)
            val nowTimeStr = SecurityUtils.formatIndianDate(System.currentTimeMillis())
            val adminQuizList = localQuizzes
                .filterNot { _ ->
                    isQuizExpired24Hours("2026-08-18 14:00", "2026-08-18")
                }
                .map { q ->
                    AdminQuizInfo(
                        id = q.id,
                        subject = q.subject,
                        classSelection = q.classLevel,
                        chapter = q.title.substringAfter(" - ", q.title),
                        quizType = "30 Min Quiz",
                        scheduledStart = nowTimeStr,
                        isManual = 1,
                        createdAt = "2026-08-18",
                        isLaunched = q.attempted
                    )
                }
            Result.success(adminQuizList)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun createManualQuiz(quiz: ManualQuizRequest): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val quizId = "quiz_man_${System.currentTimeMillis()}"
            val questionEntities = quiz.questions.mapIndexed { idx, q ->
                QuestionEntity(
                    id = "q_man_${quizId}_$idx",
                    quizId = quizId,
                    questionText = q.questionText,
                    optionA = q.optionA,
                    optionB = q.optionB,
                    optionC = q.optionC,
                    optionD = q.optionD,
                    correctAnswer = when (q.correctOption.uppercase()) {
                        "A" -> 0
                        "B" -> 1
                        "C" -> 2
                        "D" -> 3
                        else -> 0
                    },
                    explanation = q.explanation ?: "",
                    userId = uid
                )
            }
            val quizEntity = QuizEntity(
                id = quizId,
                title = "${quiz.subject} - ${quiz.chapter}",
                description = "${quiz.quizType} for ${quiz.classSelection} (${quiz.subject})",
                classLevel = quiz.classSelection,
                subject = quiz.subject,
                numQuestions = questionEntities.size,
                userId = uid
            )
            db.quizDao().insertQuizzes(listOf(quizEntity))
            db.questionDao().insertQuestions(questionEntities)

            val token = getAuthToken()
            if (token.isNotEmpty()) {
                try {
                    api.createManualQuiz(token, quiz)
                } catch (e: Exception) {
                    // Safe ignore if remote backend is unreachable
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun generateAiQuiz(quiz: AiQuizRequest): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val quizId = "quiz_ai_${System.currentTimeMillis()}"
            val bankQuestions = com.sparkingpathshala.app.data.local.QuestionBank.getQuestions(quiz.classSelection, quiz.subject, 10)
            val finalQuestions = if (bankQuestions.isNotEmpty()) {
                bankQuestions.mapIndexed { idx, q ->
                    q.copy(id = "q_ai_${quizId}_$idx", quizId = quizId, userId = uid)
                }
            } else {
                listOf(
                    QuestionEntity(
                        id = "q_ai_${quizId}_0",
                        quizId = quizId,
                        questionText = "Which planet is known as the Red Planet in our solar system?",
                        optionA = "Venus",
                        optionB = "Mars",
                        optionC = "Jupiter",
                        optionD = "Saturn",
                        correctAnswer = 1,
                        explanation = "Mars appears reddish due to iron oxide on its surface.",
                        userId = uid
                    )
                )
            }
            val quizEntity = QuizEntity(
                id = quizId,
                title = "${quiz.subject} - ${quiz.chapter}",
                description = "${quiz.quizType} for ${quiz.classSelection} (${quiz.subject})",
                classLevel = quiz.classSelection,
                subject = quiz.subject,
                numQuestions = finalQuestions.size,
                userId = uid
            )
            db.quizDao().insertQuizzes(listOf(quizEntity))
            db.questionDao().insertQuestions(finalQuestions)

            val token = getAuthToken()
            if (token.isNotEmpty()) {
                try {
                    kotlinx.coroutines.withTimeoutOrNull(4000L) {
                        api.generateAiQuiz(token, quiz)
                    }
                } catch (e: Exception) {
                    // Safe ignore if remote backend is unreachable or timed out
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun deleteQuiz(quizId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            db.quizDao().deleteQuiz(uid, quizId)
            db.questionDao().deleteQuestionsByQuizId(uid, quizId)
            val token = getAuthToken()
            if (token.isNotEmpty()) {
                try {
                    api.deleteQuiz(token, quizId)
                } catch (e: Exception) {
                    // Safe ignore
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun deleteMultipleQuizzes(quizIds: List<String>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            quizIds.forEach { id ->
                db.quizDao().deleteQuiz(uid, id)
                db.questionDao().deleteQuestionsByQuizId(uid, id)
            }
            val token = getAuthToken()
            if (token.isNotEmpty()) {
                supervisorScope {
                    quizIds.map { id ->
                        async {
                            try {
                                api.deleteQuiz(token, id)
                            } catch (e: Exception) {
                                // Ignore
                            }
                        }
                    }.awaitAll()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun launchQuiz(quizId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            db.quizDao().updateQuizResult(uid, quizId, true, 0)
            val token = getAuthToken()
            if (token.isNotEmpty()) {
                try {
                    api.launchQuiz(token, quizId)
                } catch (e: Exception) {
                    // Safe ignore
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun launchMultipleQuizzes(quizIds: List<String>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            quizIds.forEach { id ->
                db.quizDao().updateQuizResult(uid, id, true, 0)
            }
            val token = getAuthToken()
            if (token.isNotEmpty()) {
                try {
                    api.launchMultipleQuizzes(token, LaunchMultipleQuizzesRequest(quizIds))
                } catch (e: Exception) {
                    // Safe ignore
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun getPendingStudents(): Result<List<PendingStudentInfo>> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val response = api.getPendingStudents(token)
            Result.success(response.students)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun approveStudent(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.approveStudent(token, id)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun rejectStudent(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.rejectStudent(token, id)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun deleteStudent(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteStudent(token, id)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun updateStudentStatus(id: String, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.updateStudentStatus(token, id, UpdateStudentStatusRequest(status))
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun updateStudent(id: String, request: UpdateStudentRequest): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.updateStudent(token, id, request)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun initializePayment(month: String, amount: Double): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val response = api.initializePayment(token, InitializePaymentRequest(month, amount))
            Result.success(response.txnRefId)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun verifyPayment(txnRefId: String, utrNumber: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.verifyPayment(token, VerifyPaymentRequest(txnRefId, utrNumber))
            lastDashboardSyncTime = 0L
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun getStudentTransactions(): Result<List<TransactionResponse>> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val response = api.getStudentTransactions(token)
            Result.success(response)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun getAdminEnquiries(): Result<List<EnquiryInfo>> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val responseBody = api.getEnquiries(token).string()
            val clean = responseBody.trim()
            val gson = com.google.gson.Gson()
            val list = if (clean.startsWith("[")) {
                val listType = object : com.google.gson.reflect.TypeToken<List<EnquiryInfo>>() {}.type
                gson.fromJson<List<EnquiryInfo>>(clean, listType)
            } else {
                val wrapper = gson.fromJson(clean, EnquiryResponse::class.java)
                wrapper.enquiries
            }
            Result.success(list)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun updateAdminEnquiry(id: String, request: UpdateEnquiryRequest): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val finalStatus = when (request.status.lowercase()) {
                "pending" -> "pending"
                "contacted", "admitted" -> "contacted"
                "ignored", "rejected" -> "ignored"
                else -> "pending"
            }
            api.updateEnquiry(token, id, UpdateEnquiryRequest(status = finalStatus, remarks = request.remarks))
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun deleteAdminEnquiry(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteEnquiry(token, id)
            Result.success(Unit)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override fun listenToEnquiriesStream(onUpdate: () -> Unit): okhttp3.Call? {
        val sseClient = okHttpClient.newBuilder()
            .readTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()

        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val currentCall = java.util.concurrent.atomic.AtomicReference<okhttp3.Call?>(null)

        val job = repositoryScope.launch {
            var backoffMs = SSE_INITIAL_BACKOFF_MS
            var lastEventId: String? = null

            while (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true && !cancelled.get()) {
                var shouldStop = false
                var receivedFrames = false
                try {
                    val token = getAuthToken()
                    val requestBuilder = okhttp3.Request.Builder()
                        .url("https://api.sparkingpathshala.in/api/enquiries/stream")
                        .header("Accept", "text/event-stream")
                        .header("Cache-Control", "no-store")
                    if (token.isNotBlank()) {
                        requestBuilder.header("Authorization", token)
                    }
                    lastEventId?.takeIf { it.isNotBlank() }?.let { eventId ->
                        requestBuilder.header("Last-Event-ID", eventId)
                    }

                    val localCall = sseClient.newCall(requestBuilder.build())
                    currentCall.set(localCall)

                    localCall.execute().use { response ->
                        if (response.code == 401 || response.code == 403) {
                            shouldStop = true
                        } else if (response.isSuccessful) {
                            backoffMs = SSE_INITIAL_BACKOFF_MS
                            val source = response.body.source()
                            var pendingRetryMs: Long? = null
                            while (!source.exhausted() && !cancelled.get()) {
                                val rawLine = source.readUtf8Line() ?: break
                                val line = rawLine.trimEnd()
                                when {
                                    line.startsWith("id:") -> {
                                        lastEventId = line.substringAfter("id:").trim()
                                    }
                                    line.startsWith("retry:") -> {
                                        line.substringAfter("retry:").trim().toLongOrNull()?.let { hint ->
                                            pendingRetryMs = hint.coerceIn(SSE_INITIAL_BACKOFF_MS, SSE_MAX_BACKOFF_MS)
                                        }
                                    }
                                    line == "data: reload" || line.trim() == "data:reload" -> {
                                        receivedFrames = true
                                        withContext(Dispatchers.Main) {
                                            onUpdate()
                                        }
                                    }
                                }
                            }
                            pendingRetryMs?.let { backoffMs = it }
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Transient stream termination (e.g. Cloudflare ~100s idle timeout) -> reconnect with backoff
                }

                if (shouldStop || cancelled.get()) break
                if (receivedFrames) {
                    backoffMs = SSE_INITIAL_BACKOFF_MS
                }
                kotlinx.coroutines.delay(backoffMs)
                backoffMs = (backoffMs * 2L).coerceAtMost(SSE_MAX_BACKOFF_MS)
            }
        }

        val fallbackCall = sseClient.newCall(
            okhttp3.Request.Builder().url("https://api.sparkingpathshala.in/api/enquiries/stream").build()
        )
        return object : okhttp3.Call {
            override fun cancel() {
                cancelled.set(true)
                currentCall.get()?.cancel()
                job.cancel()
            }
            override fun clone(): okhttp3.Call = (currentCall.get() ?: fallbackCall).clone()
            override fun enqueue(responseCallback: okhttp3.Callback) { currentCall.get()?.enqueue(responseCallback) }
            override fun execute(): okhttp3.Response = currentCall.get()?.execute() ?: throw java.io.IOException("Call not initialized")
            override fun isCanceled(): Boolean = cancelled.get() || (currentCall.get()?.isCanceled() == true) || job.isCancelled
            override fun isExecuted(): Boolean = currentCall.get()?.isExecuted() ?: false
            override fun request(): okhttp3.Request = (currentCall.get() ?: fallbackCall).request()
            override fun timeout(): okio.Timeout = currentCall.get()?.timeout() ?: okio.Timeout.NONE
            override fun addEventListener(eventListener: okhttp3.EventListener) {
                (currentCall.get() ?: fallbackCall).addEventListener(eventListener)
            }
            override fun <T : Any> tag(type: kotlin.reflect.KClass<T>): T? = (currentCall.get() ?: fallbackCall).tag(type)
            override fun <T> tag(type: Class<out T>): T? = (currentCall.get() ?: fallbackCall).tag(type)
            override fun <T : Any> tag(type: kotlin.reflect.KClass<T>, computeIfAbsent: () -> T): T =
                (currentCall.get() ?: fallbackCall).tag(type, computeIfAbsent)
            override fun <T : Any> tag(type: Class<T>, computeIfAbsent: () -> T): T =
                (currentCall.get() ?: fallbackCall).tag(type, computeIfAbsent)
        }
    }

    companion object {
        internal const val SSE_INITIAL_BACKOFF_MS = 1_000L
        internal const val SSE_MAX_BACKOFF_MS = 30_000L

        internal fun computeNextSseBackoffMs(currentBackoffMs: Long): Long =
            (currentBackoffMs.coerceAtLeast(SSE_INITIAL_BACKOFF_MS) * 2L).coerceAtMost(SSE_MAX_BACKOFF_MS)
    }

    // --- Homework Management Implementation ---

    override fun getAllHomework(): Flow<List<HomeworkEntity>> = activeUserFlow(emptyList()) { user ->
        homeworkDao.getAllHomeworkFlow(user.id)
    }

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
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val sanitizedTitle = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(title, 100)
            val sanitizedDesc = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(description, 500)
            val sanitizedSubject = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(subject, 50)
            val sanitizedClass = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(classLevel, 30)
            val sanitizedTopic = topic?.let { com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(it, 100) }
            val sanitizedBatch = batch?.let { com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(it, 50) }

            val homeworkId = "hw_${System.currentTimeMillis()}_${(1000..9999).random()}"
            val normalizedMime = when (fileType.uppercase()) {
                "PDF", "APPLICATION/PDF" -> "application/pdf"
                "IMAGE", "JPG", "PNG", "JPEG" -> "image/jpeg"
                "DOCX", "DOC" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                else -> "text/plain"
            }
            val resolvedType = if (fileData.isNotEmpty()) {
                FileUtils.inferHomeworkFileType(fileName, fileData, fileType)
            } else {
                "TEXT"
            }
            val resolvedDataUrl = if (fileData.isNotEmpty()) {
                if (fileData.startsWith("data:", ignoreCase = true)) fileData else "data:$normalizedMime;base64,$fileData"
            } else {
                ""
            }
            val entity = HomeworkEntity(
                id = homeworkId,
                title = sanitizedTitle,
                description = sanitizedDesc,
                subject = sanitizedSubject,
                classLevel = sanitizedClass,
                topic = sanitizedTopic,
                batch = sanitizedBatch,
                fileUrl = resolvedDataUrl,
                fileType = resolvedType,
                createdAt = System.currentTimeMillis(),
                dueDate = dueDate,
                maxMarks = maxMarks,
                userId = uid
            )
            homeworkDao.insertSingleHomework(entity)

            val token = getAuthToken()
            if (token.isNotEmpty()) {
                runCatching {
                    api.createHomework(
                        token,
                        CreateHomeworkRequest(
                            classLevel = sanitizedClass,
                            subject = sanitizedSubject,
                            topic = sanitizedTopic,
                            questionText = sanitizedDesc,
                            imageName = fileName.ifBlank { null },
                            imageData = fileData.ifBlank { null },
                            assignedDate = dueDate
                        )
                    )
                }
            }

            // Trigger notification for this class
            val notif = NotificationEntity(
                id = "notif_hw_${System.currentTimeMillis()}",
                recipientRole = "student",
                targetClass = sanitizedClass,
                title = "New Homework: $sanitizedTitle",
                message = "New $sanitizedSubject homework has been assigned for $sanitizedClass.",
                category = "HOMEWORK",
                timestamp = System.currentTimeMillis(),
                priority = "HIGH",
                userId = uid
            )
            notificationDao.insertNotification(notif)

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(maskErrorMessage(e, "Failed to upload homework")))
        }
    }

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
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val sanitizedTitle = SecurityUtils.sanitizeInput(title, 100)
            val sanitizedDesc = SecurityUtils.sanitizeInput(description, 500)
            val sanitizedSubject = SecurityUtils.sanitizeInput(subject, 50)
            val sanitizedClass = SecurityUtils.sanitizeInput(classLevel, 30)
            val sanitizedTopic = topic?.let { SecurityUtils.sanitizeInput(it, 100) }
            val sanitizedBatch = batch?.let { SecurityUtils.sanitizeInput(it, 50) }

            val filePart = if (fileUri != null) {
                FileUtils.createStreamingMultipartPart(
                    context = context,
                    partName = "file",
                    uri = fileUri,
                    fallbackFileName = fileName ?: "assignment"
                ).getOrElse { err ->
                    return@withContext safeFailure(err, "Unable to prepare attachment.")
                }
            } else {
                null
            }

            val homeworkId = "hw_${System.currentTimeMillis()}_${(1000..9999).random()}"
            val resolvedLocalType = if (fileUri != null) {
                FileUtils.inferHomeworkFileType(fileName, null, fileType)
            } else {
                "TEXT"
            }
            val stagedLocalFile = if (fileUri != null && context.filesDir != null) {
                runCatching {
                    val safeUid = SecurityUtils.sanitizeFileName(uid)
                    val safeHwId = SecurityUtils.sanitizeFileName(homeworkId)
                    val dir = File(context.filesDir, "users/$safeUid/homework").apply { mkdirs() }
                    val ext = when (resolvedLocalType) {
                        "PDF" -> "pdf"
                        "IMAGE" -> if (fileName?.endsWith(".png", true) == true) "png" else "jpg"
                        "DOCX" -> "docx"
                        else -> "txt"
                    }
                    val dest = File(dir, "hw_${safeHwId}.$ext")
                    context.contentResolver.openInputStream(fileUri)?.use { input ->
                        dest.outputStream().use { out -> input.copyTo(out) }
                    }
                    dest.takeIf { it.exists() && it.length() > 0L }
                }.getOrNull()
            } else {
                null
            }
            val entity = HomeworkEntity(
                id = homeworkId,
                title = sanitizedTitle,
                description = sanitizedDesc,
                subject = sanitizedSubject,
                classLevel = sanitizedClass,
                topic = sanitizedTopic,
                batch = sanitizedBatch,
                fileUrl = stagedLocalFile?.let { "file://${it.absolutePath}" } ?: "",
                fileType = resolvedLocalType,
                localPath = stagedLocalFile?.absolutePath ?: "",
                isDownloaded = stagedLocalFile != null,
                createdAt = System.currentTimeMillis(),
                dueDate = dueDate,
                maxMarks = maxMarks,
                userId = uid
            )
            homeworkDao.insertSingleHomework(entity)

            val token = getAuthToken()
            if (token.isNotEmpty()) {
                runCatching {
                    try {
                        api.createHomeworkMultipart(
                            token = token,
                            classLevel = sanitizedClass.toPlainTextBody(),
                            subject = sanitizedSubject.toPlainTextBody(),
                            topic = sanitizedTopic?.toPlainTextBody(),
                            questionText = sanitizedDesc.toPlainTextBody(),
                            assignedDate = dueDate.ifBlank { "" }.toPlainTextBody(),
                            file = filePart
                        )
                    } catch (e: Exception) {
                        if (!shouldFallbackMultipartToJson(e)) throw e
                        val encoded = fileUri?.let { encodeUriToBase64ForFallback(context, it, fileName) }
                        api.createHomework(
                            token = token,
                            request = CreateHomeworkRequest(
                                classLevel = sanitizedClass,
                                subject = sanitizedSubject,
                                topic = sanitizedTopic,
                                questionText = sanitizedDesc,
                                imageData = encoded?.second,
                                imageName = encoded?.first ?: fileName?.ifBlank { null },
                                assignedDate = dueDate
                            )
                        )
                    }
                }
            }

            notificationDao.insertNotification(
                NotificationEntity(
                    id = "notif_hw_${System.currentTimeMillis()}",
                    recipientRole = "student",
                    targetClass = sanitizedClass,
                    title = "New Homework: $sanitizedTitle",
                    message = "New $sanitizedSubject homework has been assigned for $sanitizedClass.",
                    category = "HOMEWORK",
                    timestamp = System.currentTimeMillis(),
                    priority = "HIGH",
                    userId = uid
                )
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(maskErrorMessage(e, "Failed to upload homework")))
        }
    }

    override suspend fun deleteHomework(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val token = getAuthToken()
            if (token.isNotEmpty()) {
                runCatching { api.deleteHomework(token, id) }
            }
            homeworkDao.deleteHomework(uid, id)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(maskErrorMessage(e, "Failed to delete homework")))
        }
    }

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
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val existing = homeworkDao.getHomeworkById(uid, id)
            if (existing != null) {
                val updated = existing.copy(
                    title = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(title, 100),
                    description = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(description, 500),
                    subject = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(subject, 50),
                    classLevel = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(classLevel, 30),
                    topic = topic?.let { com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(it, 100) },
                    batch = batch?.let { com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(it, 50) },
                    dueDate = dueDate,
                    maxMarks = maxMarks
                )
                homeworkDao.updateHomework(updated)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(maskErrorMessage(e, "Failed to update homework")))
        }
    }

    override suspend fun downloadHomework(context: Context, homeworkId: String): Result<Unit> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            val uid = activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            var hw = homeworkDao.getHomeworkById(uid, homeworkId)
                ?: return@withContext Result.failure(Exception("Homework not found"))

            // Heal legacy cached rows whose fileUrl was stored as a bare filename or empty string
            if (!hw.fileType.equals("TEXT", ignoreCase = true) && !isDirectHomeworkSource(hw.fileUrl)) {
                if (getAuthToken().isNotEmpty()) {
                    lastHomeworkSyncIso = null
                    runCatching { syncHomework() }
                    hw = homeworkDao.getHomeworkById(uid, homeworkId) ?: hw
                }
            }

            val safeUid = SecurityUtils.sanitizeFileName(uid)
            val safeHwId = SecurityUtils.sanitizeFileName(hw.id)
            val dir = File(context.filesDir, "users/$safeUid/homework").apply { mkdirs() }
            val stagingFile = File(dir, "hw_${safeHwId}.download.tmp")
            tempFile = stagingFile
            if (stagingFile.exists()) stagingFile.delete()

            val sourceUrl = hw.fileUrl.trim()
            when {
                sourceUrl.startsWith("data:", ignoreCase = true) -> {
                    FileUtils.streamBase64DataUrlToFile(sourceUrl, stagingFile)
                }
                FileUtils.looksLikeBase64Payload(sourceUrl) -> {
                    FileUtils.decodeRawBase64ToFile(sourceUrl, stagingFile)
                }
                sourceUrl.startsWith("file://", ignoreCase = true) -> {
                    val cached = File(sourceUrl.removePrefix("file://"))
                    if (!cached.exists() || cached.length() <= 0L) {
                        return@withContext Result.failure(Exception("Cached attachment is missing. Please refresh and try again."))
                    }
                    cached.inputStream().use { input ->
                        stagingFile.outputStream().use { out -> input.copyTo(out) }
                    }
                }
                isHttpOrRelativeUrl(sourceUrl) -> {
                    val resolvedUrl = resolveApiUrl(sourceUrl)
                    val reqBuilder = okhttp3.Request.Builder().url(resolvedUrl)
                    val host = runCatching { java.net.URI(resolvedUrl).host }.getOrNull()
                    val token = getAuthToken()
                    if (token.isNotEmpty() && host.equals("api.sparkingpathshala.in", ignoreCase = true)) {
                        reqBuilder.header("Authorization", token)
                    }
                    okHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                        if (!res.isSuccessful) {
                            return@withContext Result.failure(
                                Exception("Failed to download homework attachment (HTTP ${res.code}).")
                            )
                        }
                        val contentType = res.body.contentType()?.toString() ?: res.header("Content-Type")
                        if (contentType?.contains("text/html", ignoreCase = true) == true) {
                            return@withContext Result.failure(
                                Exception("Invalid attachment format received from server.")
                            )
                        }
                        FileUtils.writeStreamOrJsonBase64ToFile(res.body, contentType, stagingFile)
                    }
                }
                hw.fileType.equals("TEXT", ignoreCase = true) -> {
                    stagingFile.writeText(
                        "Assignment: ${hw.title}\nSubject: ${hw.subject}\nClass: ${hw.classLevel}\nTopic: ${hw.topic ?: "N/A"}\n\nInstructions / Content:\n${hw.description}"
                    )
                }
                else -> {
                    return@withContext Result.failure(
                        Exception("Attachment is unavailable for download. Please refresh and try again.")
                    )
                }
            }

            if (!stagingFile.exists() || stagingFile.length() <= 0L) {
                stagingFile.delete()
                return@withContext Result.failure(Exception("Downloaded file is empty."))
            }

            val sniffed = FileUtils.sniffAttachmentFile(stagingFile, hw.fileType, sourceUrl)
            if (sniffed == null || sniffed.isInvalidPayload) {
                stagingFile.delete()
                return@withContext Result.failure(Exception("Downloaded attachment is corrupted or invalid."))
            }

            val (finalFileType, finalExt) = when {
                sniffed.magicMatched -> sniffed.fileType to sniffed.extension
                hw.fileType.equals("TEXT", ignoreCase = true) -> "TEXT" to "txt"
                else -> {
                    stagingFile.delete()
                    return@withContext Result.failure(
                        Exception("File format error: downloaded attachment is not a valid ${hw.fileType} file.")
                    )
                }
            }

            val targetFile = File(dir, "hw_${safeHwId}.$finalExt")
            // Remove any stale files for this homework ID with a different extension
            dir.listFiles()?.forEach { existing ->
                if (existing.name.startsWith("hw_${safeHwId}.") && existing.absolutePath != stagingFile.absolutePath) {
                    existing.delete()
                }
            }
            if (!stagingFile.renameTo(targetFile)) {
                stagingFile.inputStream().use { input ->
                    targetFile.outputStream().use { out -> input.copyTo(out) }
                }
                stagingFile.delete()
            }

            homeworkDao.updateHomework(
                hw.copy(
                    localPath = targetFile.absolutePath,
                    fileType = finalFileType,
                    isDownloaded = true
                )
            )
            Result.success(Unit)
        } catch (e: Exception) {
            tempFile?.delete()
            Result.failure(Exception(maskErrorMessage(e, "Failed to download homework")))
        }
    }

    private fun isHttpOrRelativeUrl(value: String): Boolean {
        if (value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)) {
            return true
        }
        if (FileUtils.looksLikeBase64Payload(value)) return false
        return value.startsWith("/") ||
            value.startsWith("api/", ignoreCase = true) ||
            value.startsWith("uploads/", ignoreCase = true) ||
            value.startsWith("files/", ignoreCase = true) ||
            value.startsWith("homework/", ignoreCase = true)
    }

    private fun isDirectHomeworkSource(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.startsWith("data:", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true) ||
            isHttpOrRelativeUrl(trimmed) ||
            FileUtils.looksLikeBase64Payload(trimmed)
    }

    private fun resolveApiUrl(pathOrUrl: String): String {
        val trimmed = pathOrUrl.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        return "https://api.sparkingpathshala.in/" + trimmed.trimStart('/')
    }

    override suspend fun purgeExpiredHomework(): Int = withContext(Dispatchers.IO) {
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        homeworkDao.purgeOldHomework(thirtyDaysAgo)
    }

    // --- Notification Engine Implementation ---

    override fun getStudentNotifications(role: String, classLevel: String): Flow<List<NotificationEntity>> =
        activeUserFlow(emptyList()) { user ->
            notificationDao.getNotificationsForStudentFlow(user.id, role, classLevel)
        }

    override fun getAdminNotifications(): Flow<List<NotificationEntity>> =
        activeUserFlow(emptyList()) { user ->
            notificationDao.getNotificationsForAdminFlow(user.id)
        }

    override fun getStudentUnreadCount(role: String, classLevel: String): Flow<Int> =
        activeUserFlow(0) { user ->
            notificationDao.getUnreadCountForStudentFlow(user.id, role, classLevel)
        }

    override fun getAdminUnreadCount(): Flow<Int> =
        activeUserFlow(0) { user ->
            notificationDao.getUnreadCountForAdminFlow(user.id)
        }

    override suspend fun markNotificationAsRead(id: String) = withContext(Dispatchers.IO) {
        val uid = activeUserIdOrNull() ?: return@withContext
        val normalizedId = normalizeNotificationId(id)
        notificationDao.markAsRead(uid, id)
        if (normalizedId.isNotBlank() && normalizedId != id) {
            notificationDao.markAsRead(uid, normalizedId)
        }
        notificationStateStore.recordRead(uid, id)
        val token = getAuthToken()
        if (token.isNotEmpty() && normalizedId.isNotBlank()) {
            runCatching { api.markNotificationRead(token, normalizedId) }
        }
        Unit
    }

    override suspend fun markAllNotificationsAsRead() = withContext(Dispatchers.IO) {
        val uid = activeUserIdOrNull() ?: return@withContext
        val existingIds = runCatching { notificationDao.getNotificationIdsForUser(uid) }.getOrElse { emptyList() }
        notificationDao.markAllAsReadForUser(uid)
        notificationStateStore.recordAllRead(uid, existingIds, System.currentTimeMillis())
        val token = getAuthToken()
        if (token.isNotEmpty()) {
            runCatching { api.markAllNotificationsRead(token) }
        }
        Unit
    }

    override suspend fun deleteNotification(id: String) = withContext(Dispatchers.IO) {
        val uid = activeUserIdOrNull() ?: return@withContext
        val normalizedId = normalizeNotificationId(id)
        notificationDao.deleteNotification(uid, id)
        if (normalizedId.isNotBlank() && normalizedId != id) {
            notificationDao.deleteNotification(uid, normalizedId)
        }
        if (normalizedId.isNotBlank() && "$normalizedId.0" != id) {
            notificationDao.deleteNotification(uid, "$normalizedId.0")
        }
        notificationStateStore.recordDeleted(uid, id)
        val token = getAuthToken()
        if (token.isNotEmpty() && normalizedId.isNotBlank()) {
            runCatching { api.deleteNotification(token, normalizedId) }
        }
        Unit
    }

    override suspend fun clearAllNotifications() = withContext(Dispatchers.IO) {
        val uid = activeUserIdOrNull() ?: return@withContext
        val existingIds = runCatching { notificationDao.getNotificationIdsForUser(uid) }.getOrElse { emptyList() }
        notificationDao.clearNotificationsForUser(uid)
        notificationStateStore.recordClearedAll(uid, existingIds, System.currentTimeMillis())
        val token = getAuthToken()
        if (token.isNotEmpty()) {
            runCatching { api.clearAllNotifications(token) }
        }
        Unit
    }

    override suspend fun sendNotification(notification: NotificationEntity) = withContext(Dispatchers.IO) {
        val uid = notification.userId.ifBlank { activeUserIdOrNull() ?: return@withContext }
        notificationDao.insertNotification(notification.copy(userId = uid))
    }

    override suspend fun purgeExpiredNotifications(): Int = withContext(Dispatchers.IO) {
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        val purgedByAge = notificationDao.purgeOldNotifications(thirtyDaysAgo)
        val uid = activeUserIdOrNull()
        val purgedByCap = if (uid != null) notificationDao.trimNotificationHistory(uid, 100) else 0
        purgedByAge + purgedByCap
    }

    override suspend fun loginAsGuest(guestId: String): Result<UserEntity> = withContext(Dispatchers.IO) {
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
            insertWelcomeNotificationForUser(guestUser.id)
            Result.success(guestUser)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun syncHomework(): Result<Unit> = withContext(Dispatchers.IO) {
        homeworkSyncMutex.withLock {
            try {
                val token = getAuthToken()
                val user = userDao.getUserDirect() ?: return@withContext Result.failure(Exception("User not found"))
                val uid = user.id
                val cursor = if (lastHomeworkSyncUserId == uid) lastHomeworkSyncIso else null
                val items = if (user.isAdmin()) {
                    if (token.isEmpty()) emptyList() else api.getAdminHomework(token, page = 1, limit = 50, updatedAfter = cursor).homework
                } else {
                    if (token.isEmpty()) emptyList() else api.getStudentHomework(token, page = 1, limit = 50, updatedAfter = cursor).homework
                }
                val entities = items.map { item ->
                    val rawId = item.id?.toString() ?: ""
                    val idStr = if (rawId.endsWith(".0")) rawId.removeSuffix(".0") else rawId.ifBlank { "hw_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}" }
                    val subjectStr = item.subject?.ifBlank { null } ?: "General"
                    val classStr = item.classLevel?.ifBlank { null } ?: "All"
                    val titleStr = item.topic?.ifBlank { null } ?: item.subject?.ifBlank { null }?.let { "$it Homework" } ?: "General Homework"

                    val attachmentName = item.imageName?.trim()?.ifBlank { null }
                        ?: item.fileName?.trim()?.ifBlank { null }
                    val rawPayload = listOf(item.imageData, item.fileData, item.fileUrl, item.attachmentUrl)
                        .firstNotNullOfOrNull { it?.trim()?.ifBlank { null } }

                    var resolvedFileType = FileUtils.inferHomeworkFileType(attachmentName, rawPayload, item.fileType)
                    var resolvedFileUrl = when {
                        rawPayload == null -> ""
                        rawPayload.startsWith("data:", ignoreCase = true) -> "data:" + rawPayload.substring(5)
                        rawPayload.startsWith("http://", ignoreCase = true) || rawPayload.startsWith("https://", ignoreCase = true) -> rawPayload
                        FileUtils.looksLikeBase64Payload(rawPayload) -> {
                            val compact = rawPayload.filterNot { it.isWhitespace() }
                            val mime = when (resolvedFileType) {
                                "PDF" -> "application/pdf"
                                "IMAGE" -> when {
                                    compact.startsWith("iVBORw0") || attachmentName?.endsWith(".png", true) == true -> "image/png"
                                    compact.startsWith("R0lGOD") || attachmentName?.endsWith(".gif", true) == true -> "image/gif"
                                    compact.startsWith("UklGR") || attachmentName?.endsWith(".webp", true) == true -> "image/webp"
                                    else -> "image/jpeg"
                                }
                                "DOCX" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                else -> "application/octet-stream"
                            }
                            "data:$mime;base64,$compact"
                        }
                        isHttpOrRelativeUrl(rawPayload) -> resolveApiUrl(rawPayload)
                        else -> ""
                    }

                    // Spill oversized inline Base64 payloads (> 256 KB) to disk so Room CursorWindow never overflows
                    val filesDir = appContext?.filesDir
                    if (resolvedFileUrl.startsWith("data:") && resolvedFileUrl.length > 262_144 && filesDir != null) {
                        val safeUid = SecurityUtils.sanitizeFileName(uid)
                        val safeHwId = SecurityUtils.sanitizeFileName(idStr)
                        val cacheDir = File(filesDir, "users/$safeUid/homework_cache").apply { mkdirs() }
                        val cacheFile = File(cacheDir, "hw_${safeHwId}.payload")
                        runCatching {
                            FileUtils.streamBase64DataUrlToFile(resolvedFileUrl, cacheFile)
                            if (cacheFile.exists() && cacheFile.length() > 0L) {
                                val sniffed = FileUtils.sniffAttachmentFile(cacheFile, resolvedFileType, attachmentName)
                                if (sniffed != null && sniffed.magicMatched && !sniffed.isInvalidPayload) {
                                    resolvedFileType = sniffed.fileType
                                }
                                resolvedFileUrl = "file://${cacheFile.absolutePath}"
                            }
                        }
                    }

                    val existing = homeworkDao.getHomeworkById(uid, idStr)
                    val existingLocalFile = existing?.localPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                    val canKeepExistingDownload = existing != null &&
                        existing.isDownloaded &&
                        existingLocalFile != null &&
                        FileUtils.isValidAttachmentFile(existingLocalFile, resolvedFileType) &&
                        (resolvedFileUrl.isBlank() || existing.fileUrl == resolvedFileUrl || resolvedFileUrl.startsWith("file://"))

                    if (existing != null && existing.isDownloaded && existingLocalFile != null && !canKeepExistingDownload) {
                        runCatching { if (existingLocalFile.exists()) existingLocalFile.delete() }
                    }

                    val parsedCreatedAt = parseNotificationTimestampMillis(item.createdAt)
                        ?: existing?.createdAt
                        ?: System.currentTimeMillis()

                    HomeworkEntity(
                        id = idStr,
                        title = titleStr,
                        description = item.questionText ?: "",
                        subject = subjectStr,
                        classLevel = classStr,
                        topic = item.topic,
                        batch = existing?.batch,
                        fileUrl = resolvedFileUrl,
                        fileType = resolvedFileType,
                        localPath = if (canKeepExistingDownload) existing.localPath else "",
                        isDownloaded = canKeepExistingDownload,
                        createdAt = parsedCreatedAt,
                        dueDate = item.assignedDate ?: "",
                        maxMarks = existing?.maxMarks ?: 100,
                        userId = uid
                    )
                }
                if (entities.isNotEmpty()) {
                    homeworkDao.insertHomework(entities)
                }
                lastHomeworkSyncUserId = uid
                lastHomeworkSyncIso = java.time.Instant.now().toString()
                Result.success(Unit)
            } catch (e: Exception) {
                safeFailure(e, "Operation failed. Please check your connection and try again.")
            }
        }
    }

    override suspend fun syncNotifications(): Result<Unit> = withContext(Dispatchers.IO) {
        notificationsSyncMutex.withLock {
            try {
                val token = getAuthToken()
                val uid = activeUserIdOrNull() ?: return@withContext Result.success(Unit)
                if (token.isEmpty()) return@withContext Result.success(Unit)
                val cursor = if (lastNotificationsSyncUserId == uid) lastNotificationsSyncIso else null
                val res = api.getNotifications(token, page = 1, limit = 50, updatedAfter = cursor)
                val state = notificationStateStore.snapshot(uid)
                val localReadIds = runCatching { notificationDao.getReadNotificationIdsForUser(uid).toSet() }.getOrElse { emptySet() }
                val entities = res.notifications.mapNotNull { item ->
                    if (item.isHidden == 1) return@mapNotNull null
                    val idStr = normalizeNotificationId(item.id)
                    if (idStr.isBlank() || idStr in state.deletedIds) return@mapNotNull null

                    val parsedTime = parseNotificationTimestampMillis(item.createdAt)
                    if (parsedTime != null && state.clearedBeforeMs > 0L && parsedTime <= state.clearedBeforeMs) {
                        return@mapNotNull null
                    }

                    val time = parsedTime ?: System.currentTimeMillis()
                    val alreadyRead = item.isRead == 1 ||
                        idStr in localReadIds ||
                        idStr in state.readIds ||
                        (parsedTime != null && state.markedAllReadBeforeMs > 0L && parsedTime <= state.markedAllReadBeforeMs)

                    NotificationEntity(
                        id = idStr,
                        recipientRole = "student",
                        targetClass = "All",
                        targetUserId = uid,
                        title = item.title,
                        message = item.message,
                        category = item.type.uppercase(),
                        isRead = alreadyRead,
                        actionRoute = item.linkTab,
                        timestamp = time,
                        userId = uid
                    )
                }
                if (entities.isNotEmpty()) {
                    notificationDao.insertNotifications(entities)
                }
                lastNotificationsSyncUserId = uid
                lastNotificationsSyncIso = java.time.Instant.now().toString()
                Result.success(Unit)
            } catch (e: Exception) {
                safeFailure(e, "Operation failed. Please check your connection and try again.")
            }
        }
    }

    override suspend fun generatePracticeQuiz(subject: String, numQuestions: Int): Result<ActiveQuizResponse> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            val user = userDao.getUserDirect()
            val classLevel = user?.classLevel ?: "Class 10"
            val res = api.generatePracticeQuiz(
                token,
                PracticeQuizRequest(classLevel = classLevel, subject = subject, numQuestions = numQuestions)
            )
            Result.success(res)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun getQuizHistory(): Result<List<QuizHistoryItem>> = withContext(Dispatchers.IO) {
        try {
            val token = getAuthToken()
            if (token.isEmpty()) return@withContext Result.success(emptyList())
            val res = api.getQuizHistory(token)
            Result.success(res.history)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    override suspend fun checkAppVersion(): Result<com.sparkingpathshala.app.data.remote.AppVersionResponse> = withContext(Dispatchers.IO) {
        try {
            val response = api.getAppVersion()
            Result.success(response)
        } catch (e: Exception) {
            safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }
}
