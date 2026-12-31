package com.sparkingpathshala.app.core

import android.content.Context
import androidx.core.content.edit
import com.sparkingpathshala.app.data.local.AppDatabase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Coordinates app-wide authentication session lifecycle events and atomic local session cleanup.
 */
object AuthSessionManager {

    private val _sessionExpiredEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpiredEvent: SharedFlow<Unit> = _sessionExpiredEvent.asSharedFlow()

    private val _mustChangePassword = MutableStateFlow(false)
    val mustChangePassword: StateFlow<Boolean> = _mustChangePassword.asStateFlow()

    fun setMustChangePassword(context: Context?, userId: String?, required: Boolean) {
        _mustChangePassword.value = required
        if (context != null && !userId.isNullOrBlank()) {
            val suffix = com.sparkingpathshala.app.security.SecurityUtils.opaquePrefsKeySuffix(userId)
            runCatching {
                context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)?.edit {
                    putBoolean("must_change_password_$suffix", required)
                }
            }
        }
    }

    fun restoreMustChangePassword(context: Context?, userId: String?) {
        if (context == null || userId.isNullOrBlank()) {
            _mustChangePassword.value = false
            return
        }
        val suffix = com.sparkingpathshala.app.security.SecurityUtils.opaquePrefsKeySuffix(userId)
        val required = runCatching {
            context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                ?.getBoolean("must_change_password_$suffix", false)
        }.getOrNull() ?: false
        _mustChangePassword.value = required
    }

    private val sessionClearMutex = Mutex()
    private val expiryHandlingActive = AtomicBoolean(false)

    /**
     * Emits a session expired event to trigger global logout and navigation back to Login screen.
     */
    fun notifySessionExpired() {
        _sessionExpiredEvent.tryEmit(Unit)
    }

    /**
     * Executes atomic 401 session revocation and expiry notification at most once per active
     * session cycle, preventing duplicate wipes when parallel dashboard requests fail with 401.
     */
    suspend fun handleUnauthorizedRevocation(
        db: AppDatabase,
        okHttpClient: OkHttpClient? = null,
        context: Context? = null,
        httpCache: Cache? = null
    ): Boolean {
        if (!expiryHandlingActive.compareAndSet(false, true)) {
            return false
        }
        return try {
            val hadSession = sessionClearMutex.withLock {
                val activeUser = try {
                    db.userDao().getUserDirect()
                } catch (_: Exception) {
                    null
                }
                clearLocalSessionLocked(db, okHttpClient, context, httpCache)
                activeUser != null
            }
            if (hadSession) {
                notifySessionExpired()
            }
            hadSession
        } finally {
            expiryHandlingActive.set(false)
        }
    }

    /**
     * Single source of truth for clearing authenticated user tables, HTTP disk cache,
     * and non-sensitive login state flags on logout or 401 session revocation.
     *
     * When an active user exists, clears that user's session tables while preserving
     * user-scoped offline downloads so siblings sharing a device cannot access them.
     */
    suspend fun clearLocalSession(
        db: AppDatabase,
        okHttpClient: OkHttpClient?,
        context: Context? = null,
        httpCache: Cache? = null
    ) {
        sessionClearMutex.withLock {
            clearLocalSessionLocked(db, okHttpClient, context, httpCache)
        }
    }

    private suspend fun clearLocalSessionLocked(
        db: AppDatabase,
        okHttpClient: OkHttpClient?,
        context: Context?,
        httpCache: Cache?
    ) {
        try {
            okHttpClient?.cache?.evictAll()
        } catch (_: Exception) {
            // Suppress cache eviction I/O failures
        }
        try {
            httpCache?.evictAll()
        } catch (_: Exception) {
            // Suppress cache eviction I/O failures
        }
        try {
            context?.applicationContext
                ?.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                ?.edit {
                    putBoolean("is_logged_in", false)
                }
        } catch (_: Exception) {}

        val activeUserId = try {
            db.userDao().getUserDirect()?.id
        } catch (_: Exception) {
            null
        }

        db.userDao().clearUser()
        if (!activeUserId.isNullOrBlank()) {
            db.feeDao().clearFeesForUser(activeUserId)
            db.resultDao().clearResultsForUser(activeUserId)
            db.attendanceDao().clearAttendanceForUser(activeUserId)
            db.studyMaterialDao().clearNonDownloadedMaterialsForUser(activeUserId)
            db.quizDao().clearQuizzesForUser(activeUserId)
            db.questionDao().clearQuestionsForUser(activeUserId)
            db.homeworkDao().clearNonDownloadedHomeworkForUser(activeUserId)
            db.notificationDao().clearNotificationsForUser(activeUserId)
        } else {
            db.feeDao().clearFees()
            db.resultDao().clearResults()
            db.attendanceDao().clearAttendance()
            db.studyMaterialDao().clearNonDownloadedMaterials()
            db.quizDao().clearQuizzes()
            db.questionDao().clearQuestions()
            db.homeworkDao().clearNonDownloadedHomework()
            db.notificationDao().clearNotifications()
        }
    }

    /**
     * Permanently deletes all cached database rows and downloaded files for [userId] (DPDP erasure).
     */
    suspend fun purgeAllDataForUser(
        db: AppDatabase,
        okHttpClient: OkHttpClient?,
        context: Context?,
        userId: String
    ) {
        clearLocalSession(db, okHttpClient, context)
        if (userId.isNotBlank()) {
            db.studyMaterialDao().clearMaterialsForUser(userId)
            db.homeworkDao().clearHomeworkForUser(userId)
            try {
                val safeUid = com.sparkingpathshala.app.security.SecurityUtils.sanitizeFileName(userId)
                val userDir = context?.filesDir?.let { java.io.File(it, "users/$safeUid") }
                if (userDir != null && userDir.exists()) {
                    userDir.deleteRecursively()
                }
            } catch (_: Exception) {}
            try {
                val quizPrefs = context?.applicationContext
                    ?.getSharedPreferences("sparking_quiz_prefs", Context.MODE_PRIVATE)
                if (quizPrefs != null) {
                    val hashedSuffix = com.sparkingpathshala.app.security.SecurityUtils.opaquePrefsKeySuffix(userId)
                    val matchingKeys = quizPrefs.all.keys.filter { key ->
                        key.startsWith("seen_questions_${hashedSuffix}_") ||
                            key.startsWith("seen_questions_${userId}_")
                    }
                    if (matchingKeys.isNotEmpty()) {
                        quizPrefs.edit {
                            matchingKeys.forEach { remove(it) }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }
}
