package com.sparkingpathshala.app.data.repository

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.sparkingpathshala.app.data.remote.AdminRecord
import com.sparkingpathshala.app.data.remote.AdminRecordPayload
import com.sparkingpathshala.app.data.remote.AdminStudentInfo
import com.sparkingpathshala.app.data.remote.AppVersionResponse
import com.sparkingpathshala.app.data.remote.EnquiryInfo
import com.sparkingpathshala.app.data.remote.EnquiryResponse
import com.sparkingpathshala.app.data.remote.PendingStudentInfo
import com.sparkingpathshala.app.data.remote.UpdateEnquiryRequest
import com.sparkingpathshala.app.data.remote.UpdateLibraryResourceRequest
import com.sparkingpathshala.app.data.remote.UpdateStudentRequest
import com.sparkingpathshala.app.data.remote.UpdateStudentStatusRequest
import com.sparkingpathshala.app.data.remote.UploadStudyMaterialRequest
import com.sparkingpathshala.app.utils.FileUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.EventListener
import okhttp3.Request
import okhttp3.Response
import okio.Timeout
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.reflect.KClass

/**
 * Coordinates administrative student management, academic record CRUD, library curation,
 * admissions enquiries (including SSE streaming), and app version checks.
 */
internal class AdminRepositoryDelegate(
    private val support: RepositorySupport
) {
    private val api = support.api

    suspend fun getAdminStudents(): Result<List<AdminStudentInfo>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val pageSize = 100
            val maxPages = 10
            val collected = mutableListOf<AdminStudentInfo>()
            var page = 1
            while (page <= maxPages) {
                val batch = api.getAdminStudents(token, page = page, limit = pageSize).students
                collected.addAll(batch)
                if (batch.size < pageSize) break
                page++
            }
            Result.success(collected.distinctBy { it.id })
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun getAdminRecords(type: String): Result<List<AdminRecord>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val pageSize = 100
            val maxPages = 10
            val collected = mutableListOf<AdminRecord>()
            var page = 1
            while (page <= maxPages) {
                val batch = api.getAdminRecords(token, type, page = page, limit = pageSize).records
                collected.addAll(batch)
                if (batch.size < pageSize) break
                page++
            }
            Result.success(collected.distinctBy { it.id })
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun addAdminRecord(payload: AdminRecordPayload): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.addAdminRecord(token, payload.type, payload.toRequestDto())
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun updateAdminRecord(id: String, payload: AdminRecordPayload): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.updateAdminRecord(token, payload.type, id, payload.toRequestDto())
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun deleteAdminRecord(type: String, id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteAdminRecord(token, type, id)
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun uploadStudyMaterial(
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
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.uploadStudyMaterial(
                token,
                UploadStudyMaterialRequest(
                    title = title,
                    category = category,
                    classSelection = classSelection,
                    subject = subject,
                    fileName = fileName,
                    fileSize = fileSize,
                    fileData = fileData,
                    allowedEmails = allowedEmails
                )
            )
            support.lastStudyMaterialsSyncTime = 0L
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun uploadStudyMaterialMultipart(
        context: Context,
        title: String,
        category: String,
        classSelection: String,
        subject: String,
        fileSize: String,
        fileUri: Uri,
        allowedEmails: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        with(support) {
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
    }

    suspend fun deleteResource(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteResource(token, id)
            support.studyMaterialDao.deleteMaterial(uid, id)
            support.lastStudyMaterialsSyncTime = 0L
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun updateLibraryResource(
        id: String,
        title: String,
        category: String,
        classSelection: String,
        subject: String,
        status: String,
        allowedEmails: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            api.updateLibraryResource(
                token,
                id,
                UpdateLibraryResourceRequest(
                    title = title,
                    category = category,
                    classSelection = classSelection,
                    subject = subject,
                    status = status,
                    allowedEmails = allowedEmails
                )
            )
            support.lastStudyMaterialsSyncTime = 0L
            val existing = support.studyMaterialDao.getMaterialById(uid, id)
            if (existing != null) {
                support.studyMaterialDao.updateMaterial(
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
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun getPendingStudents(): Result<List<PendingStudentInfo>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            Result.success(api.getPendingStudents(token).students)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun approveStudent(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.approveStudent(token, id)
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun rejectStudent(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.rejectStudent(token, id)
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun deleteStudent(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteStudent(token, id)
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun updateStudentStatus(id: String, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.updateStudentStatus(token, id, UpdateStudentStatusRequest(status))
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun updateStudent(id: String, request: UpdateStudentRequest): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.updateStudent(token, id, request)
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun getAdmissionFormMeta(): Result<com.sparkingpathshala.app.data.remote.FormMetaResponse> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(api.getAdmissionFormMeta())
            } catch (e: Exception) {
                support.safeFailure(e, "Unable to initialize secure form token. Please check your connection.")
            }
        }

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
    ): Result<String> = withContext(Dispatchers.IO) {
        with(support) {
            try {
                val fields = mapOf(
                    "studentName" to com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(studentName, 100).toPlainTextBody(),
                    "dob" to dob.trim().toPlainTextBody(),
                    "fatherName" to com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(fatherName, 100).toPlainTextBody(),
                    "motherName" to com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(motherName, 100).toPlainTextBody(),
                    "classSelection" to com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(classSelection, 60).toPlainTextBody(),
                    "schoolName" to com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(schoolName, 160).toPlainTextBody(),
                    "permanentAddress" to com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(permanentAddress, 500).toPlainTextBody(),
                    "mobile" to com.sparkingpathshala.app.security.SecurityUtils.sanitizeMobile(mobile).toPlainTextBody(),
                    "altMobile" to com.sparkingpathshala.app.security.SecurityUtils.sanitizeMobile(altMobile).toPlainTextBody(),
                    "email" to com.sparkingpathshala.app.security.SecurityUtils.sanitizeEmail(email).toPlainTextBody(),
                    "marksheetType" to marksheetType.trim().toPlainTextBody(),
                    "marksheetValue" to marksheetValue.trim().toPlainTextBody(),
                    "termsAccepted" to termsAccepted.toString().toPlainTextBody(),
                    "formToken" to formToken.toPlainTextBody(),
                    "turnstileToken" to turnstileToken.toPlainTextBody(),
                    "website_url" to "".toPlainTextBody()
                )
                val photoPart = photoUri?.let {
                    FileUtils.createStreamingMultipartPart(context, "photo", it).getOrElse { err ->
                        return@withContext safeFailure(err, "Unable to attach passport photo.")
                    }
                }
                val signaturePart = signatureUri?.let {
                    FileUtils.createStreamingMultipartPart(context, "signature", it).getOrElse { err ->
                        return@withContext safeFailure(err, "Unable to attach parent signature.")
                    }
                }
                val response = api.submitCoachingAdmission(fields, photoPart, signaturePart)
                val ref = response.referenceCode?.takeIf { it.isNotBlank() } ?: "SUBMITTED"
                Result.success(ref)
            } catch (e: retrofit2.HttpException) {
                val msg = com.sparkingpathshala.app.security.SecurityUtils.extractSafeHttpErrorMessage(
                    e,
                    when (e.code()) {
                        409 -> "A registration with this email or mobile already exists."
                        429 -> "Too many attempts. Please wait a minute and try again."
                        else -> "Could not submit the admission form. Please check your details."
                    }
                )
                Result.failure(Exception(msg))
            } catch (e: Exception) {
                safeFailure(e, "Could not submit admission form. Please check your connection.")
            }
        }
    }

    suspend fun submitAiCourseRegistration(
        request: com.sparkingpathshala.app.data.remote.AiCourseRegistrationRequest
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val sanitized = request.copy(
                studentName = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(request.studentName, 100),
                schoolName = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(request.schoolName, 160),
                parentName = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(request.parentName, 100),
                mobile = com.sparkingpathshala.app.security.SecurityUtils.sanitizeMobile(request.mobile),
                email = com.sparkingpathshala.app.security.SecurityUtils.sanitizeEmail(request.email),
                websiteUrl = ""
            )
            val response = api.submitAiCourseRegistration(sanitized)
            val ref = response.referenceCode?.takeIf { it.isNotBlank() } ?: "AI-SUBMITTED"
            Result.success(ref)
        } catch (e: retrofit2.HttpException) {
            val msg = com.sparkingpathshala.app.security.SecurityUtils.extractSafeHttpErrorMessage(
                e,
                when (e.code()) {
                    409 -> "Already registered with this email (or mobile limit of 2 siblings reached)."
                    429 -> "Too many attempts. Please wait a minute and try again."
                    else -> "Could not submit AI course registration. Please check your details."
                }
            )
            Result.failure(Exception(msg))
        } catch (e: Exception) {
            support.safeFailure(e, "Could not submit AI course registration. Please check your connection.")
        }
    }

    suspend fun getAdminAdmissions(
        status: String? = null,
        type: String? = null
    ): Result<List<com.sparkingpathshala.app.data.remote.AdminAdmissionItem>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val fetchAdmissions = type == null || !type.contains("ai", ignoreCase = true)
            val fetchAi = type == null || type.contains("ai", ignoreCase = true)

            val admissionsRes = if (fetchAdmissions) {
                runCatching {
                    val raw = api.getAdminAdmissions(token, status, type).string().trim()
                    parseAdminAdmissionsJson(raw, defaultFormType = "admission")
                }
            } else null

            val aiRes = if (fetchAi) {
                runCatching {
                    val raw = api.getAdminAiRegistrations(token, status).string().trim()
                    parseAdminAdmissionsJson(raw, defaultFormType = "ai_course")
                }
            } else null

            val anySuccess = (admissionsRes?.isSuccess == true) || (aiRes?.isSuccess == true)
            if (!anySuccess) {
                val err = admissionsRes?.exceptionOrNull() ?: aiRes?.exceptionOrNull()
                return@withContext Result.failure(err ?: Exception("Failed to load form applications."))
            }

            val combined = buildList {
                admissionsRes?.getOrNull()?.let(::addAll)
                aiRes?.getOrNull()?.let(::addAll)
            }.distinctBy { "${it.formType.orEmpty().lowercase()}:${it.id}" }

            Result.success(combined)
        } catch (e: Exception) {
            support.safeFailure(e, "Failed to load admission applications.")
        }
    }

    suspend fun approveAdmission(id: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val res = api.approveAdmission(token, id)
            Result.success(res.message.ifBlank { "Approved! Login ID & temporary password emailed." })
        } catch (e: Exception) {
            support.safeFailure(e, "Approval failed. Please retry.")
        }
    }

    suspend fun rejectAdmission(id: String, reason: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val cleanReason = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(reason, 500)
            val res = api.rejectAdmission(token, id, com.sparkingpathshala.app.data.remote.RejectAdmissionRequest(cleanReason))
            Result.success(res.message.ifBlank { "Application rejected with note." })
        } catch (e: Exception) {
            support.safeFailure(e, "Rejection failed. Please retry.")
        }
    }

    suspend fun approveAiRegistration(id: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val res = api.approveAiRegistration(token, id)
            Result.success(res.message.ifBlank { "AI course seat confirmed! Confirmation email sent." })
        } catch (e: Exception) {
            support.safeFailure(e, "AI course approval failed. Please retry.")
        }
    }

    suspend fun rejectAiRegistration(id: String, reason: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val cleanReason = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(reason, 500)
            val res = api.rejectAiRegistration(token, id, com.sparkingpathshala.app.data.remote.RejectAdmissionRequest(cleanReason))
            Result.success(res.message.ifBlank { "AI course registration rejected." })
        } catch (e: Exception) {
            support.safeFailure(e, "AI course rejection failed. Please retry.")
        }
    }

    suspend fun resendAdmissionCredentials(id: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val res = api.resendAdmissionCredentials(token, id)
            Result.success(res.message.ifBlank { "Credentials resent via email." })
        } catch (e: Exception) {
            support.safeFailure(e, "Unable to resend credentials.")
        }
    }

    suspend fun submitEnquiry(
        request: com.sparkingpathshala.app.data.remote.SubmitEnquiryRequest
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val sanitized = request.copy(
                name = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(request.name, 100),
                email = com.sparkingpathshala.app.security.SecurityUtils.sanitizeEmail(request.email),
                mobile = com.sparkingpathshala.app.security.SecurityUtils.sanitizeMobile(request.mobile),
                classSelection = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(request.classSelection, 60),
                subject = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(request.subject, 80),
                message = com.sparkingpathshala.app.security.SecurityUtils.sanitizeInput(request.message, 1500)
            )
            val response = api.submitEnquiry(sanitized)
            Result.success(response.message.ifBlank { "Form submitted successfully! Our team will contact you shortly." })
        } catch (e: retrofit2.HttpException) {
            val fallback = if (e.code() == 404 || e.code() == 405) {
                "Online form endpoint is unavailable right now. Please submit at sparkingpathshala.in or call +91-8383967339."
            } else {
                com.sparkingpathshala.app.security.SecurityUtils.extractSafeHttpErrorMessage(
                    e,
                    "Unable to submit form right now. Please try again or call +91-8383967339."
                )
            }
            Result.failure(Exception(fallback))
        } catch (e: Exception) {
            support.safeFailure(e, "Unable to submit form. Please check your connection and try again.")
        }
    }

    suspend fun getAdminEnquiries(): Result<List<EnquiryInfo>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            val responseBody = api.getEnquiries(token).string()
            val clean = responseBody.trim()
            val gson = Gson()
            val list = if (clean.startsWith("[")) {
                val listType = object : TypeToken<List<EnquiryInfo>>() {}.type
                gson.fromJson<List<EnquiryInfo>>(clean, listType)
            } else {
                gson.fromJson(clean, EnquiryResponse::class.java).enquiries
            }
            Result.success(list)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun updateAdminEnquiry(id: String, request: UpdateEnquiryRequest): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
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
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun deleteAdminEnquiry(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.failure(Exception("Not authenticated"))
            api.deleteEnquiry(token, id)
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    fun listenToEnquiriesStream(onUpdate: () -> Unit): Call {
        val sseClient = support.okHttpClient.newBuilder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()

        val cancelled = AtomicBoolean(false)
        val currentCall = AtomicReference<Call?>(null)

        val job = support.repositoryScope.launch {
            var backoffMs = AppRepositoryImpl.SSE_INITIAL_BACKOFF_MS
            var lastEventId: String? = null

            while (currentCoroutineContext()[Job]?.isActive == true && !cancelled.get()) {
                var shouldStop = false
                var receivedFrames = false
                try {
                    val token = support.getAuthToken()
                    val requestBuilder = Request.Builder()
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
                            backoffMs = AppRepositoryImpl.SSE_INITIAL_BACKOFF_MS
                            val source = response.body.source()
                            var pendingRetryMs: Long? = null
                            while (!source.exhausted() && !cancelled.get()) {
                                val rawLine = source.readUtf8Line() ?: break
                                val line = rawLine.trimEnd()
                                when {
                                    line.startsWith("id:") -> lastEventId = line.substringAfter("id:").trim()
                                    line.startsWith("retry:") -> {
                                        line.substringAfter("retry:").trim().toLongOrNull()?.let { hint ->
                                            pendingRetryMs = hint.coerceIn(AppRepositoryImpl.SSE_INITIAL_BACKOFF_MS, AppRepositoryImpl.SSE_MAX_BACKOFF_MS)
                                        }
                                    }
                                    line == "data: reload" || line.trim() == "data:reload" -> {
                                        receivedFrames = true
                                        withContext(Dispatchers.Main) { onUpdate() }
                                    }
                                }
                            }
                            pendingRetryMs?.let { backoffMs = it }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Transient stream termination -> reconnect with backoff
                }

                if (shouldStop || cancelled.get()) break
                if (receivedFrames) {
                    backoffMs = AppRepositoryImpl.SSE_INITIAL_BACKOFF_MS
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2L).coerceAtMost(AppRepositoryImpl.SSE_MAX_BACKOFF_MS)
            }
        }

        val fallbackCall = sseClient.newCall(
            Request.Builder().url("https://api.sparkingpathshala.in/api/enquiries/stream").build()
        )
        return object : Call {
            override fun cancel() {
                cancelled.set(true)
                currentCall.get()?.cancel()
                job.cancel()
            }
            override fun clone(): Call = (currentCall.get() ?: fallbackCall).clone()
            override fun enqueue(responseCallback: Callback) { currentCall.get()?.enqueue(responseCallback) }
            override fun execute(): Response = currentCall.get()?.execute() ?: throw IOException("Call not initialized")
            override fun isCanceled(): Boolean = cancelled.get() || (currentCall.get()?.isCanceled() == true) || job.isCancelled
            override fun isExecuted(): Boolean = currentCall.get()?.isExecuted() ?: false
            override fun request(): Request = (currentCall.get() ?: fallbackCall).request()
            override fun timeout(): Timeout = currentCall.get()?.timeout() ?: Timeout.NONE
            override fun addEventListener(eventListener: EventListener) {
                (currentCall.get() ?: fallbackCall).addEventListener(eventListener)
            }
            override fun <T : Any> tag(type: KClass<T>): T? = (currentCall.get() ?: fallbackCall).tag(type)
            override fun <T> tag(type: Class<out T>): T? = (currentCall.get() ?: fallbackCall).tag(type)
            override fun <T : Any> tag(type: KClass<T>, computeIfAbsent: () -> T): T =
                (currentCall.get() ?: fallbackCall).tag(type, computeIfAbsent)
            override fun <T : Any> tag(type: Class<T>, computeIfAbsent: () -> T): T =
                (currentCall.get() ?: fallbackCall).tag(type, computeIfAbsent)
        }
    }

    suspend fun checkAppVersion(): Result<AppVersionResponse> = withContext(Dispatchers.IO) {
        try {
            Result.success(api.getAppVersion())
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }
}

internal fun parseAdminAdmissionsJson(
    raw: String,
    defaultFormType: String
): List<com.sparkingpathshala.app.data.remote.AdminAdmissionItem> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()
    val gson = Gson()
    val items: List<com.sparkingpathshala.app.data.remote.AdminAdmissionItem> = if (trimmed.startsWith("[")) {
        val listType = object : TypeToken<List<com.sparkingpathshala.app.data.remote.AdminAdmissionItem>>() {}.type
        gson.fromJson(trimmed, listType)
    } else {
        val resp = gson.fromJson(trimmed, com.sparkingpathshala.app.data.remote.AdminAdmissionsResponse::class.java)
        resp?.applications
            ?: resp?.registrations
            ?: resp?.admissions
            ?: resp?.items
            ?: emptyList()
    }
    return items.map { item ->
        if (item.formType.isNullOrBlank()) item.copy(formType = defaultFormType) else item
    }
}
