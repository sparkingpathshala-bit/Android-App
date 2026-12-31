package com.sparkingpathshala.app.data.repository

import android.content.Context
import android.net.Uri
import com.sparkingpathshala.app.data.local.NotificationEntity
import com.sparkingpathshala.app.data.local.isAdmin
import com.sparkingpathshala.app.data.remote.DoubtReplyRequest
import com.sparkingpathshala.app.data.remote.DoubtReplyResponse
import com.sparkingpathshala.app.data.remote.DoubtRequest
import com.sparkingpathshala.app.data.remote.DoubtResponse
import com.sparkingpathshala.app.data.remote.UpdateDoubtStatusRequest
import com.sparkingpathshala.app.security.SecurityUtils
import com.sparkingpathshala.app.utils.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MultipartBody
import java.io.File
import java.time.Instant

/**
 * Coordinates student/faculty doubt forums, on-demand study requests, and notification syncing
 * with durable suppression of dismissed/read items via [NotificationStateStore].
 */
internal class DoubtNotificationRepositoryDelegate(
    private val support: RepositorySupport
) {
    private val api = support.api

    private data class StagedDoubtAttachment(
        val fileName: String,
        val tempFile: File,
        val part: MultipartBody.Part
    )

    suspend fun requestOnDemand(subject: String, description: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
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
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun getStudentDoubts(): Result<List<DoubtResponse>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            Result.success(api.getStudentDoubts(token).doubts)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun getAdminDoubts(): Result<List<DoubtResponse>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            Result.success(api.getAdminDoubts(token).doubts)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun getDoubtReplies(doubtId: String): Result<List<DoubtReplyResponse>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            Result.success(api.getDoubtReplies(token, doubtId).replies)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    private suspend fun insertDoubtNotification(title: String, cleanMessage: String) {
        val currentUser = support.userDao.getUserDirect() ?: return
        support.notificationDao.insertNotification(
            NotificationEntity(
                id = "notif_doubt_${System.currentTimeMillis()}",
                recipientRole = "admin",
                targetClass = "All",
                title = title,
                message = "${currentUser.name} (${currentUser.classLevel}) asked: \"$cleanMessage\"",
                category = "DOUBT",
                timestamp = System.currentTimeMillis(),
                priority = "HIGH",
                userId = currentUser.id
            )
        )
    }

    private suspend fun insertDoubtReplyNotification(cleanMessage: String) {
        val currentUser = support.userDao.getUserDirect() ?: return
        val uid = currentUser.id
        if (currentUser.isAdmin()) {
            val facultyName = currentUser.name.ifBlank { "Faculty" }
            support.notificationDao.insertNotification(
                NotificationEntity(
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
            )
        } else {
            support.notificationDao.insertNotification(
                NotificationEntity(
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
            )
        }
    }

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

    suspend fun submitDoubt(
        title: String,
        subject: String,
        message: String,
        fileName: String?,
        fileData: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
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
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun submitDoubtMultipart(
        context: Context,
        title: String,
        subject: String,
        message: String,
        fileUri: Uri?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        with(support) {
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
    }

    suspend fun submitDoubtReply(
        doubtId: String,
        message: String,
        fileName: String?,
        fileData: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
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
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun submitDoubtReplyMultipart(
        context: Context,
        doubtId: String,
        message: String,
        fileUri: Uri?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        with(support) {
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
    }

    suspend fun updateDoubtStatus(doubtId: String, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.updateDoubtStatus(token = token, doubtId = doubtId, request = UpdateDoubtStatusRequest(status))
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun deleteDoubt(doubtId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteDoubt(token, doubtId)
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    fun getStudentNotifications(role: String, classLevel: String): Flow<List<NotificationEntity>> =
        support.activeUserFlow(emptyList()) { user ->
            support.notificationDao.getNotificationsForStudentFlow(user.id, role, classLevel)
        }

    fun getAdminNotifications(): Flow<List<NotificationEntity>> =
        support.activeUserFlow(emptyList()) { user ->
            support.notificationDao.getNotificationsForAdminFlow(user.id)
        }

    fun getStudentUnreadCount(role: String, classLevel: String): Flow<Int> =
        support.activeUserFlow(0) { user ->
            support.notificationDao.getUnreadCountForStudentFlow(user.id, role, classLevel)
        }

    fun getAdminUnreadCount(): Flow<Int> =
        support.activeUserFlow(0) { user ->
            support.notificationDao.getUnreadCountForAdminFlow(user.id)
        }

    suspend fun markNotificationAsRead(id: String) = withContext(Dispatchers.IO) {
        val uid = support.activeUserIdOrNull() ?: return@withContext
        val normalizedId = normalizeNotificationId(id)
        support.notificationDao.markAsRead(uid, id)
        if (normalizedId.isNotBlank() && normalizedId != id) {
            support.notificationDao.markAsRead(uid, normalizedId)
        }
        support.notificationStateStore.recordRead(uid, id)
        val token = support.getAuthToken()
        if (token.isNotEmpty() && normalizedId.isNotBlank()) {
            runCatching { api.markNotificationRead(token, normalizedId) }
        }
        Unit
    }

    suspend fun markAllNotificationsAsRead() = withContext(Dispatchers.IO) {
        val uid = support.activeUserIdOrNull() ?: return@withContext
        val existingIds = runCatching { support.notificationDao.getNotificationIdsForUser(uid) }.getOrElse { emptyList() }
        support.notificationDao.markAllAsReadForUser(uid)
        support.notificationStateStore.recordAllRead(uid, existingIds, System.currentTimeMillis())
        val token = support.getAuthToken()
        if (token.isNotEmpty()) {
            runCatching { api.markAllNotificationsRead(token) }
        }
        Unit
    }

    suspend fun deleteNotification(id: String) = withContext(Dispatchers.IO) {
        val uid = support.activeUserIdOrNull() ?: return@withContext
        val normalizedId = normalizeNotificationId(id)
        support.notificationDao.deleteNotification(uid, id)
        if (normalizedId.isNotBlank() && normalizedId != id) {
            support.notificationDao.deleteNotification(uid, normalizedId)
        }
        if (normalizedId.isNotBlank() && "$normalizedId.0" != id) {
            support.notificationDao.deleteNotification(uid, "$normalizedId.0")
        }
        support.notificationStateStore.recordDeleted(uid, id)
        val token = support.getAuthToken()
        if (token.isNotEmpty() && normalizedId.isNotBlank()) {
            runCatching { api.deleteNotification(token, normalizedId) }
        }
        Unit
    }

    suspend fun clearAllNotifications() = withContext(Dispatchers.IO) {
        val uid = support.activeUserIdOrNull() ?: return@withContext
        val existingIds = runCatching { support.notificationDao.getNotificationIdsForUser(uid) }.getOrElse { emptyList() }
        support.notificationDao.clearNotificationsForUser(uid)
        support.notificationStateStore.recordClearedAll(uid, existingIds, System.currentTimeMillis())
        val token = support.getAuthToken()
        if (token.isNotEmpty()) {
            runCatching { api.clearAllNotifications(token) }
        }
        Unit
    }

    suspend fun sendNotification(notification: NotificationEntity) = withContext(Dispatchers.IO) {
        val uid = notification.userId.ifBlank { support.activeUserIdOrNull() ?: return@withContext }
        support.notificationDao.insertNotification(notification.copy(userId = uid))
    }

    suspend fun purgeExpiredNotifications(): Int = withContext(Dispatchers.IO) {
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        val purgedByAge = support.notificationDao.purgeOldNotifications(thirtyDaysAgo)
        val uid = support.activeUserIdOrNull()
        val purgedByCap = if (uid != null) support.notificationDao.trimNotificationHistory(uid, 100) else 0
        purgedByAge + purgedByCap
    }

    suspend fun syncNotifications(): Result<Unit> = withContext(Dispatchers.IO) {
        support.notificationsSyncMutex.withLock {
            try {
                val token = support.getAuthToken()
                val uid = support.activeUserIdOrNull() ?: return@withContext Result.success(Unit)
                if (token.isEmpty()) return@withContext Result.success(Unit)
                val cursor = if (support.lastNotificationsSyncUserId == uid) support.lastNotificationsSyncIso else null
                val res = api.getNotifications(token, page = 1, limit = 50, updatedAfter = cursor)
                val state = support.notificationStateStore.snapshot(uid)
                val localReadIds = runCatching { support.notificationDao.getReadNotificationIdsForUser(uid).toSet() }.getOrElse { emptySet() }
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

                    val parsedRoute = item.linkTab?.takeIf { it.isNotBlank() } ?: run {
                        val combinedText = "${item.title} ${item.message}".lowercase()
                        when {
                            combinedText.contains("admission form") ||
                                combinedText.contains("new student registration") ||
                                combinedText.contains("ai course") -> "admin_approvals"
                            else -> null
                        }
                    }

                    NotificationEntity(
                        id = idStr,
                        recipientRole = "all",
                        targetClass = "All",
                        targetUserId = uid,
                        title = item.title,
                        message = item.message,
                        category = item.type.uppercase(),
                        isRead = alreadyRead,
                        actionRoute = parsedRoute,
                        timestamp = time,
                        userId = uid
                    )
                }
                if (entities.isNotEmpty()) {
                    support.notificationDao.insertNotifications(entities)
                }

                // Synthesize live admin alerts ONLY for pending items not already represented by a server notification
                val currentUser = runCatching { support.userDao.getUserDirect() }.getOrNull()
                if (currentUser != null && currentUser.isAdmin()) {
                    val serverNotificationTexts = entities.map { "${it.title} ${it.message}".lowercase() }
                    val adminAlerts = mutableListOf<NotificationEntity>()
                    val activeSignupAlertIds = mutableSetOf<String>()
                    val pendingStudentsResult = runCatching { api.getPendingStudents(token).students }
                    pendingStudentsResult.onSuccess { list ->
                        list.filter {
                            it.status.equals("pending_approval", ignoreCase = true) ||
                                it.status.equals("pending", ignoreCase = true)
                        }.forEach { student ->
                            val alertId = "pending_signup_${student.id}"
                            val studentKey = student.name.trim().lowercase()
                            val emailKey = student.email.trim().lowercase()
                            val coveredByServer = serverNotificationTexts.any { text ->
                                (text.contains("registration") || text.contains("signup")) &&
                                    ((studentKey.isNotBlank() && text.contains(studentKey)) ||
                                        (emailKey.isNotBlank() && text.contains(emailKey)))
                            }
                            if (!coveredByServer) {
                                activeSignupAlertIds += alertId
                            }
                            if (!coveredByServer && alertId !in state.deletedIds) {
                                val alreadyRead = alertId in localReadIds || alertId in state.readIds
                                adminAlerts += NotificationEntity(
                                    id = alertId,
                                    recipientRole = "admin",
                                    targetClass = "All",
                                    targetUserId = uid,
                                    title = "Pending Signup Approval",
                                    message = "${student.name} (${student.classSelection}) • ${student.email} is waiting for admin approval.",
                                    category = "SIGNUP",
                                    isRead = alreadyRead,
                                    priority = "HIGH",
                                    actionRoute = "admin_approvals",
                                    timestamp = System.currentTimeMillis(),
                                    userId = uid
                                )
                            }
                        }
                    }

                    val activeAdmissionAlertIds = mutableSetOf<String>()
                    val pendingFormsResult = runCatching {
                        val raw = api.getAdminAdmissions(token).string().trim()
                        parseAdminAdmissionsJson(raw, defaultFormType = "admission")
                            .filter { (it.status ?: "pending").equals("pending", ignoreCase = true) }
                    }
                    val pendingAiResult = runCatching {
                        val raw = api.getAdminAiRegistrations(token).string().trim()
                        parseAdminAdmissionsJson(raw, defaultFormType = "ai_course")
                            .filter { (it.status ?: "pending").equals("pending", ignoreCase = true) }
                    }
                    val combinedPendingForms = buildList {
                        pendingFormsResult.getOrNull()?.let(::addAll)
                        pendingAiResult.getOrNull()?.let(::addAll)
                    }
                    combinedPendingForms.forEach { item ->
                        val isAi = (item.formType ?: "").contains("ai", ignoreCase = true) ||
                            (item.referenceCode ?: "").uppercase().startsWith("AI-") ||
                            (item.referenceCode ?: "").uppercase().startsWith("SPAI")
                        val prefix = if (isAi) "pending_ai_" else "pending_admission_"
                        val alertId = "$prefix${item.id}"
                        val refKey = item.referenceCode.orEmpty().trim().lowercase()
                        val nameKey = item.studentName.orEmpty().trim().lowercase()
                        val coveredByServer = serverNotificationTexts.any { text ->
                            (refKey.isNotBlank() && text.contains(refKey)) ||
                                ((text.contains("admission") || text.contains("ai course")) &&
                                    nameKey.isNotBlank() && text.contains(nameKey))
                        }
                        if (!coveredByServer) {
                            activeAdmissionAlertIds += alertId
                        }
                        if (!coveredByServer && alertId !in state.deletedIds) {
                            val alreadyRead = alertId in localReadIds || alertId in state.readIds
                            val applicant = item.studentName ?: "Applicant"
                            val cls = item.classSelection ?: "—"
                            adminAlerts += NotificationEntity(
                                id = alertId,
                                recipientRole = "admin",
                                targetClass = "All",
                                targetUserId = uid,
                                title = if (isAi) "New AI Course Application" else "New Admission Registration",
                                message = "$applicant ($cls) • ${item.email ?: item.mobile ?: "—"} is waiting for approval.",
                                category = if (isAi) "AI_COURSE" else "ADMISSION",
                                isRead = alreadyRead,
                                priority = "HIGH",
                                actionRoute = "admin_approvals",
                                timestamp = parseNotificationTimestampMillis(item.createdAt) ?: System.currentTimeMillis(),
                                userId = uid
                            )
                        }
                    }

                    // Clean up resolved synthetic alerts only for feeds that fetched cleanly
                    val existingIds = runCatching { support.notificationDao.getNotificationIdsForUser(uid) }.getOrElse { emptyList() }
                    existingIds.forEach { existingId ->
                        val staleSignup = pendingStudentsResult.isSuccess &&
                            existingId.startsWith("pending_signup_") &&
                            existingId !in activeSignupAlertIds
                        val staleAdmission = pendingFormsResult.isSuccess &&
                            existingId.startsWith("pending_admission_") &&
                            existingId !in activeAdmissionAlertIds
                        val staleAi = pendingAiResult.isSuccess &&
                            existingId.startsWith("pending_ai_") &&
                            existingId !in activeAdmissionAlertIds
                        if (staleSignup || staleAdmission || staleAi) {
                            support.notificationDao.deleteNotification(uid, existingId)
                        }
                    }

                    if (adminAlerts.isNotEmpty()) {
                        support.notificationDao.insertNotifications(adminAlerts)
                    }
                }

                support.lastNotificationsSyncUserId = uid
                support.lastNotificationsSyncIso = Instant.now().toString()
                Result.success(Unit)
            } catch (e: Exception) {
                support.safeFailure(e, "Operation failed. Please check your connection and try again.")
            }
        }
    }
}
