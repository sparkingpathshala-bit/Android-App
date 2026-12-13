package com.sparkingpathshala.app.data.repository

import android.content.Context
import android.net.Uri
import com.sparkingpathshala.app.data.local.AppDatabase
import com.sparkingpathshala.app.data.local.NotificationEntity
import com.sparkingpathshala.app.data.local.UserEntity
import com.sparkingpathshala.app.data.local.isGuest
import com.sparkingpathshala.app.data.remote.ApiService
import com.sparkingpathshala.app.security.SecurityUtils
import com.sparkingpathshala.app.utils.FileUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.File
import java.util.Base64
import kotlin.random.Random

/**
 * Shared internal collaborators, synchronization cursors, and I/O helpers shared across
 * domain repository delegates owned by [AppRepositoryImpl].
 */
internal class RepositorySupport(
    val db: AppDatabase,
    val api: ApiService,
    val okHttpClient: OkHttpClient,
    val appContext: Context?
) {
    val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val userDao = db.userDao()
    val feeDao = db.feeDao()
    val resultDao = db.resultDao()
    val attendanceDao = db.attendanceDao()
    val studyMaterialDao = db.studyMaterialDao()
    val quizDao = db.quizDao()
    val questionDao = db.questionDao()
    val homeworkDao = db.homeworkDao()
    val notificationDao = db.notificationDao()
    val notificationStateStore = NotificationStateStore(appContext)

    val dashboardSyncMutex = Mutex()
    val studyMaterialsSyncMutex = Mutex()
    val homeworkSyncMutex = Mutex()
    val notificationsSyncMutex = Mutex()

    @Volatile var lastDashboardSyncTime = 0L
    @Volatile var lastStudyMaterialsSyncTime = 0L
    @Volatile var lastStudyMaterialsSyncUserId: String? = null
    @Volatile var lastHomeworkSyncIso: String? = null
    @Volatile var lastHomeworkSyncUserId: String? = null
    @Volatile var lastNotificationsSyncIso: String? = null
    @Volatile var lastNotificationsSyncUserId: String? = null

    fun resetSyncCursors() {
        lastDashboardSyncTime = 0L
        lastStudyMaterialsSyncTime = 0L
        lastStudyMaterialsSyncUserId = null
        lastHomeworkSyncIso = null
        lastHomeworkSyncUserId = null
        lastNotificationsSyncIso = null
        lastNotificationsSyncUserId = null
    }

    fun String.toPlainTextBody(): RequestBody =
        toRequestBody("text/plain; charset=utf-8".toMediaType())

    @OptIn(ExperimentalCoroutinesApi::class)
    fun <T> activeUserFlow(
        emptyValue: T,
        block: (UserEntity) -> Flow<T>
    ): Flow<T> = userDao.getUserFlow()
        .distinctUntilChangedBy { it?.id }
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyValue) else block(user)
        }

    suspend fun activeUserIdOrNull(): String? = userDao.getUserDirect()?.id

    suspend fun activeUserIdOrGuest(): String = userDao.getUserDirect()?.id ?: "guest"

    suspend fun insertWelcomeNotificationForUser(userId: String) {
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
                    message = "Explore digital notes, track your attendance & results, or ask doubts to our faculty anytime.",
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

    fun maskErrorMessage(e: Throwable, fallback: String): String =
        SecurityUtils.maskErrorMessage(e, fallback)

    fun <T> safeFailure(e: Throwable, fallback: String): Result<T> =
        Result.failure(Exception(maskErrorMessage(e, fallback)))

    suspend fun getAuthToken(): String {
        val user = userDao.getUserDirect() ?: return ""
        if (user.isGuest() || user.token.isBlank() || user.token.startsWith("guest_")) return ""
        val decryptedToken = SecurityUtils.decrypt(user.token)
        if (decryptedToken.isBlank() || decryptedToken.startsWith("guest_")) return ""
        return "Bearer $decryptedToken"
    }

    suspend fun <T> retryWithExponentialBackoff(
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
                if (e is HttpException && e.code() in 400..499) throw e
                if (e is CancellationException) throw e
                val jitterFactor = 0.7 + Random.nextDouble(0.6)
                val jitteredDelay = (currentDelay * jitterFactor).toLong().coerceIn(250L, maxDelayMs)
                delay(jitteredDelay)
                currentDelay = (currentDelay * factor).toLong().coerceAtMost(maxDelayMs)
            }
        }
        return block()
    }

    fun shouldFallbackMultipartToJson(error: Throwable): Boolean =
        error is HttpException && error.code() in setOf(400, 415, 422)

    fun encodeAttachmentToBase64(file: File): String {
        val maxBytes = 10L * 1024L * 1024L
        if (file.length() > maxBytes) {
            throw IllegalArgumentException("Attachment exceeds 10 MB limit after compression.")
        }
        return Base64.getEncoder().encodeToString(file.readBytes())
    }

    suspend fun encodeUriToBase64ForFallback(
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

    fun isHttpOrRelativeUrl(value: String): Boolean {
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

    fun isDirectHomeworkSource(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.startsWith("data:", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true) ||
            isHttpOrRelativeUrl(trimmed) ||
            FileUtils.looksLikeBase64Payload(trimmed)
    }

    fun resolveApiUrl(pathOrUrl: String): String {
        val trimmed = pathOrUrl.trim()
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            val host = trimmed.substring(7).substringBefore('/').lowercase()
            return if (host == "api.sparkingpathshala.in" || host == "sparkingpathshala.in" || host.endsWith(".sparkingpathshala.in")) {
                "https://" + trimmed.substring(7)
            } else {
                trimmed
            }
        }
        return "https://api.sparkingpathshala.in/" + trimmed.trimStart('/')
    }
}
