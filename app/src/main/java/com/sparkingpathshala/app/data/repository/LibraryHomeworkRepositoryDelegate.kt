package com.sparkingpathshala.app.data.repository

import android.content.Context
import android.net.Uri
import com.sparkingpathshala.app.data.local.HomeworkEntity
import com.sparkingpathshala.app.data.local.NotificationEntity
import com.sparkingpathshala.app.data.local.StudyMaterialEntity
import com.sparkingpathshala.app.data.local.isAdmin
import com.sparkingpathshala.app.data.remote.CreateHomeworkRequest
import com.sparkingpathshala.app.security.SecurityUtils
import com.sparkingpathshala.app.utils.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import retrofit2.HttpException
import java.io.File
import java.net.URI
import java.time.Instant
import java.util.UUID

/**
 * Manages Digital Library study materials and student/admin homework syncing, uploads,
 * offline file downloads, sniffing/healing, and 30-day cache retention.
 */
internal class LibraryHomeworkRepositoryDelegate(
    private val support: RepositorySupport
) {
    private val api = support.api

    fun getStudyMaterials(): Flow<List<StudyMaterialEntity>> = support.activeUserFlow(emptyList()) { user ->
        support.studyMaterialDao.getAllMaterialsFlow(user.id)
    }

    suspend fun syncStudyMaterials(forceRefresh: Boolean = false): Result<Unit> = withContext(Dispatchers.IO) {
        support.studyMaterialsSyncMutex.withLock {
            try {
                val token = support.getAuthToken()
                val user = support.userDao.getUserDirect()
                val uid = user?.id ?: "guest"
                val now = System.currentTimeMillis()
                if (!forceRefresh && support.lastStudyMaterialsSyncUserId == uid && (now - support.lastStudyMaterialsSyncTime) < 30_000L) {
                    return@withContext Result.success(Unit)
                }
                var allSucceeded = true
                val allResources = if (user.isAdmin() && token.isNotEmpty()) {
                    try {
                        support.retryWithExponentialBackoff { api.getAllLibraryResourcesAdmin(token) }.resources
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        allSucceeded = false
                        emptyList()
                    }
                } else {
                    val categories = buildList {
                        add("guides")
                        add("question-bank")
                        add("test-series")
                        add("notes")
                        if (token.isNotEmpty()) add("premium-material")
                    }
                    categories.flatMap { cat ->
                        try {
                            support.retryWithExponentialBackoff { api.getLibraryResources(token, cat) }.resources
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            allSucceeded = false
                            emptyList()
                        }
                    }
                }.distinctBy { it.id }

                if (allResources.isNotEmpty() || allSucceeded) {
                    val downloadedMap = support.studyMaterialDao.getAllDownloadedMaterials(uid).associateBy { it.id }
                    // Deduplicate identical backend rows (same title, category, class, subject), keeping downloaded copy if any
                    val uniqueResources = allResources
                        .groupBy { res ->
                            listOf(
                                res.title.trim().lowercase(),
                                res.category.trim().lowercase(),
                                res.classSelection.trim().lowercase(),
                                res.subject.trim().lowercase()
                            ).joinToString("|")
                        }
                        .values
                        .map { group -> group.firstOrNull { downloadedMap.containsKey(it.id) } ?: group.first() }

                    val materials = uniqueResources.map { res ->
                        val existing = downloadedMap[res.id]
                        val fileExists = existing != null && existing.localPath.isNotBlank() && File(existing.localPath).exists()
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
                    support.studyMaterialDao.replaceMaterials(uid, materials)
                }
                if (allSucceeded) {
                    support.lastStudyMaterialsSyncUserId = uid
                    support.lastStudyMaterialsSyncTime = System.currentTimeMillis()
                }
                if (!allSucceeded && allResources.isEmpty()) {
                    return@withContext Result.failure(Exception("Unable to refresh study materials. Please check your connection."))
                }
                Result.success(Unit)
            } catch (e: Exception) {
                support.safeFailure(e, "Operation failed. Please check your connection and try again.")
            }
        }
    }

    suspend fun downloadMaterial(context: Context, materialId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))

            val material = support.studyMaterialDao.getMaterialById(uid, materialId)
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

            if (!targetFile.exists() || targetFile.length() == 0L) {
                targetFile.delete()
                return@withContext Result.failure(Exception("Downloaded file was empty. Please try again."))
            }

            val updated = material.copy(
                localPath = targetFile.absolutePath,
                isDownloaded = true,
                userId = uid
            )
            support.studyMaterialDao.updateMaterial(updated)
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun fetchMaterialPreviewTempFile(context: Context, materialId: String): Result<File> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Please log in to preview study materials."))
            val response = api.downloadResource(token, materialId)
            if (!response.isSuccessful) {
                throw HttpException(response)
            }
            val body = response.body()
                ?: return@withContext Result.failure(Exception("Empty preview stream received."))
            val safeId = SecurityUtils.sanitizeFileName(materialId)
            val targetFile = File(context.cacheDir, "preview_material_${safeId}_${System.currentTimeMillis()}.pdf")
            tempFile = targetFile
            body.use { responseBody ->
                val contentType = responseBody.contentType()?.toString() ?: response.headers()["Content-Type"]
                FileUtils.writeStreamOrJsonBase64ToFile(responseBody, contentType, targetFile)
            }
            if (!targetFile.exists() || targetFile.length() == 0L) {
                targetFile.delete()
                return@withContext Result.failure(Exception("PDF preview was empty. Please try again."))
            }
            Result.success(targetFile)
        } catch (e: Exception) {
            runCatching { tempFile?.delete() }
            support.safeFailure(e, "Unable to load PDF preview. Please check your connection.")
        }
    }

    suspend fun fetchHomeworkPreviewTempFile(context: Context, homeworkId: String): Result<File> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Please log in to preview homework."))
            var hw = support.homeworkDao.getHomeworkById(uid, homeworkId)
                ?: return@withContext Result.failure(Exception("Homework not found."))
            if (!hw.fileType.equals("TEXT", ignoreCase = true) && !support.isDirectHomeworkSource(hw.fileUrl)) {
                if (support.getAuthToken().isNotEmpty()) {
                    support.lastHomeworkSyncIso = null
                    runCatching { syncHomework() }
                    hw = support.homeworkDao.getHomeworkById(uid, homeworkId) ?: hw
                }
            }
            val safeHwId = SecurityUtils.sanitizeFileName(hw.id)
            val targetFile = File(context.cacheDir, "preview_hw_${safeHwId}_${System.currentTimeMillis()}.pdf")
            tempFile = targetFile
            val sourceUrl = hw.fileUrl.trim()
            when {
                sourceUrl.startsWith("data:", ignoreCase = true) -> {
                    FileUtils.streamBase64DataUrlToFile(sourceUrl, targetFile)
                }
                FileUtils.looksLikeBase64Payload(sourceUrl) -> {
                    FileUtils.decodeRawBase64ToFile(sourceUrl, targetFile)
                }
                sourceUrl.startsWith("file://", ignoreCase = true) -> {
                    val cached = File(sourceUrl.removePrefix("file://"))
                    if (!cached.exists() || cached.length() <= 0L) {
                        return@withContext Result.failure(Exception("Attachment is unavailable for preview."))
                    }
                    cached.inputStream().use { input ->
                        targetFile.outputStream().use { out -> input.copyTo(out) }
                    }
                }
                support.isHttpOrRelativeUrl(sourceUrl) -> {
                    val resolvedUrl = support.resolveApiUrl(sourceUrl)
                    val reqBuilder = Request.Builder().url(resolvedUrl)
                    val host = runCatching { URI(resolvedUrl).host }.getOrNull()
                    val token = support.getAuthToken()
                    if (token.isNotEmpty() && host.equals("api.sparkingpathshala.in", ignoreCase = true)) {
                        reqBuilder.header("Authorization", token)
                    }
                    support.okHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                        if (!res.isSuccessful) {
                            return@withContext Result.failure(Exception("Failed to load preview (HTTP ${res.code})."))
                        }
                        val contentType = res.body.contentType()?.toString() ?: res.header("Content-Type")
                        if (contentType?.contains("text/html", ignoreCase = true) == true) {
                            return@withContext Result.failure(Exception("Invalid attachment format received from server."))
                        }
                        FileUtils.writeStreamOrJsonBase64ToFile(res.body, contentType, targetFile)
                    }
                }
                else -> {
                    return@withContext Result.failure(Exception("No PDF attachment available to preview."))
                }
            }
            if (!targetFile.exists() || targetFile.length() == 0L) {
                targetFile.delete()
                return@withContext Result.failure(Exception("PDF preview was empty. Please try again."))
            }
            Result.success(targetFile)
        } catch (e: Exception) {
            runCatching { tempFile?.delete() }
            support.safeFailure(e, "Unable to load homework PDF preview. Please check your connection.")
        }
    }

    suspend fun deleteDownloadedMaterial(materialId: String) = withContext(Dispatchers.IO) {
        val uid = support.activeUserIdOrNull() ?: return@withContext
        val material = support.studyMaterialDao.getMaterialById(uid, materialId)
        if (material != null && material.isDownloaded) {
            val file = File(material.localPath)
            if (file.exists()) file.delete()
            support.studyMaterialDao.updateMaterial(material.copy(localPath = "", isDownloaded = false))
        }
    }

    fun getAllHomework(): Flow<List<HomeworkEntity>> = support.activeUserFlow(emptyList()) { user ->
        support.homeworkDao.getAllHomeworkFlow(user.id)
    }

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
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val sanitizedTitle = SecurityUtils.sanitizeInput(title, 100)
            val sanitizedDesc = SecurityUtils.sanitizeInput(description, 500)
            val sanitizedSubject = SecurityUtils.sanitizeInput(subject, 50)
            val sanitizedClass = SecurityUtils.sanitizeInput(classLevel, 30)
            val sanitizedTopic = topic?.let { SecurityUtils.sanitizeInput(it, 100) }
            val sanitizedBatch = batch?.let { SecurityUtils.sanitizeInput(it, 50) }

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
            support.homeworkDao.insertSingleHomework(entity)

            val token = support.getAuthToken()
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

            support.notificationDao.insertNotification(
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
            Result.failure(Exception(support.maskErrorMessage(e, "Failed to upload homework")))
        }
    }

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
    ): Result<Unit> = withContext(Dispatchers.IO) {
        with(support) {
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
    }

    suspend fun deleteHomework(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val token = support.getAuthToken()
            if (token.isNotEmpty()) {
                runCatching { api.deleteHomework(token, id) }
            }
            support.homeworkDao.deleteHomework(uid, id)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(support.maskErrorMessage(e, "Failed to delete homework")))
        }
    }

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
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val existing = support.homeworkDao.getHomeworkById(uid, id)
            if (existing != null) {
                val updated = existing.copy(
                    title = SecurityUtils.sanitizeInput(title, 100),
                    description = SecurityUtils.sanitizeInput(description, 500),
                    subject = SecurityUtils.sanitizeInput(subject, 50),
                    classLevel = SecurityUtils.sanitizeInput(classLevel, 30),
                    topic = topic?.let { SecurityUtils.sanitizeInput(it, 100) },
                    batch = batch?.let { SecurityUtils.sanitizeInput(it, 50) },
                    dueDate = dueDate,
                    maxMarks = maxMarks
                )
                support.homeworkDao.updateHomework(updated)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(support.maskErrorMessage(e, "Failed to update homework")))
        }
    }

    suspend fun downloadHomework(context: Context, homeworkId: String): Result<Unit> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            var hw = support.homeworkDao.getHomeworkById(uid, homeworkId)
                ?: return@withContext Result.failure(Exception("Homework not found"))

            if (!hw.fileType.equals("TEXT", ignoreCase = true) && !support.isDirectHomeworkSource(hw.fileUrl)) {
                if (support.getAuthToken().isNotEmpty()) {
                    support.lastHomeworkSyncIso = null
                    runCatching { syncHomework() }
                    hw = support.homeworkDao.getHomeworkById(uid, homeworkId) ?: hw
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
                support.isHttpOrRelativeUrl(sourceUrl) -> {
                    val resolvedUrl = support.resolveApiUrl(sourceUrl)
                    val reqBuilder = Request.Builder().url(resolvedUrl)
                    val host = runCatching { URI(resolvedUrl).host }.getOrNull()
                    val token = support.getAuthToken()
                    if (token.isNotEmpty() && host.equals("api.sparkingpathshala.in", ignoreCase = true)) {
                        reqBuilder.header("Authorization", token)
                    }
                    support.okHttpClient.newCall(reqBuilder.build()).execute().use { res ->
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

            support.homeworkDao.updateHomework(
                hw.copy(
                    localPath = targetFile.absolutePath,
                    fileType = finalFileType,
                    isDownloaded = true
                )
            )
            Result.success(Unit)
        } catch (e: Exception) {
            tempFile?.delete()
            Result.failure(Exception(support.maskErrorMessage(e, "Failed to download homework")))
        }
    }

    suspend fun deleteDownloadedHomework(homeworkId: String) = withContext(Dispatchers.IO) {
        val uid = support.activeUserIdOrNull() ?: return@withContext
        val hw = support.homeworkDao.getHomeworkById(uid, homeworkId)
        if (hw != null && hw.isDownloaded) {
            if (hw.localPath.isNotBlank()) {
                val file = File(hw.localPath)
                if (file.exists()) file.delete()
            }
            support.homeworkDao.updateHomework(hw.copy(localPath = "", isDownloaded = false))
        }
    }

    suspend fun purgeExpiredHomework(): Int = withContext(Dispatchers.IO) {
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        support.homeworkDao.purgeOldHomework(thirtyDaysAgo)
    }

    suspend fun syncHomework(): Result<Unit> = withContext(Dispatchers.IO) {
        support.homeworkSyncMutex.withLock {
            try {
                val token = support.getAuthToken()
                val user = support.userDao.getUserDirect() ?: return@withContext Result.failure(Exception("User not found"))
                val uid = user.id
                val cursor = if (support.lastHomeworkSyncUserId == uid) support.lastHomeworkSyncIso else null
                val items = if (user.isAdmin()) {
                    if (token.isEmpty()) emptyList() else api.getAdminHomework(token, page = 1, limit = 50, updatedAfter = cursor).homework
                } else {
                    if (token.isEmpty()) emptyList() else api.getStudentHomework(token, page = 1, limit = 50, updatedAfter = cursor).homework
                }
                val entities = items.map { item ->
                    val rawId = item.id?.toString() ?: ""
                    val idStr = if (rawId.endsWith(".0")) rawId.removeSuffix(".0") else rawId.ifBlank { "hw_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}" }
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
                        support.isHttpOrRelativeUrl(rawPayload) -> support.resolveApiUrl(rawPayload)
                        else -> ""
                    }

                    val filesDir = support.appContext?.filesDir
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

                    val existing = support.homeworkDao.getHomeworkById(uid, idStr)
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
                    support.homeworkDao.insertHomework(entities)
                }
                support.lastHomeworkSyncUserId = uid
                support.lastHomeworkSyncIso = Instant.now().toString()
                Result.success(Unit)
            } catch (e: Exception) {
                support.safeFailure(e, "Operation failed. Please check your connection and try again.")
            }
        }
    }
}
