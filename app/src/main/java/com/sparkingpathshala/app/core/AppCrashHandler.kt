package com.sparkingpathshala.app.core

import android.content.Context
import android.os.Build
import android.util.Log
import com.sparkingpathshala.app.BuildConfig
import com.sparkingpathshala.app.security.SecurityUtils
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Global Uncaught Exception Handler for Sparking Pathshala.
 * Preserves redacted diagnostic crash summaries locally and delegates to Android's
 * default handler so Google Play Console Vitals and OS crash reporting work cleanly
 * without violating Background Activity Launch (BAL) restrictions.
 */
class AppCrashHandler(
    private val context: Context,
    private val defaultHandler: Thread.UncaughtExceptionHandler?
) : Thread.UncaughtExceptionHandler {

    companion object {
        private const val TAG = "AppCrashHandler"
        private const val CRASH_LOG_FILE = "crash_reports.log"
        private const val MAX_LOG_SIZE_BYTES = 512 * 1024L // 512 KB log cap

        fun install(context: Context) {
            val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
            if (defaultHandler !is AppCrashHandler) {
                Thread.setDefaultUncaughtExceptionHandler(AppCrashHandler(context.applicationContext, defaultHandler))
            }
        }

        fun getLatestCrashLog(context: Context): String? {
            return try {
                val file = File(context.filesDir, CRASH_LOG_FILE)
                if (file.exists() && file.length() > 0) file.readText() else null
            } catch (_: Exception) {
                null
            }
        }

        internal fun formatRedactedCrashEntry(
            threadName: String,
            throwable: Throwable,
            versionName: String = BuildConfig.VERSION_NAME,
            versionCode: Int = BuildConfig.VERSION_CODE,
            osRelease: String = Build.VERSION.RELEASE ?: "unknown",
            sdkInt: Int = Build.VERSION.SDK_INT,
            manufacturer: String = Build.MANUFACTURER ?: "unknown",
            model: String = Build.MODEL ?: "unknown",
            device: String = Build.DEVICE ?: "unknown"
        ): String {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val sanitizedTrace = SecurityUtils.redactSensitiveText(sw.toString())
            val sanitizedMsg = SecurityUtils.redactSensitiveText(throwable.message ?: "")
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())

            return buildString {
                appendLine("================ CRASH REPORT ================")
                appendLine("Timestamp: $timestamp")
                appendLine("App Version: $versionName ($versionCode)")
                appendLine("Android OS: $osRelease (API $sdkInt)")
                appendLine("Device: $manufacturer $model ($device)")
                appendLine("Thread: $threadName")
                appendLine("Exception: ${throwable::class.java.name}: $sanitizedMsg")
                appendLine("Stack Trace:")
                appendLine(sanitizedTrace)
                appendLine("==============================================")
                appendLine()
            }
        }
    }

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        try {
            logCrash(thread, throwable)
        } catch (t: Throwable) {
            try {
                Log.e(TAG, "Failed to write crash dump", t)
            } catch (_: Throwable) {}
        } finally {
            // Always chain to the platform default handler so Play Console Vitals captures crashes
            // and we never perform background activity launches or restart loops.
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun logCrash(thread: Thread, throwable: Throwable) {
        val threadIdentifier = try {
            thread.name
        } catch (_: Exception) {
            "unknown"
        }
        val logEntry = formatRedactedCrashEntry(threadIdentifier, throwable)

        if (BuildConfig.DEBUG) {
            try {
                Log.e(TAG, "Uncaught Exception in thread [$threadIdentifier]", throwable)
            } catch (_: Throwable) {}
        }

        val logFile = File(context.filesDir, CRASH_LOG_FILE)
        try {
            if (logFile.exists() && logFile.length() > MAX_LOG_SIZE_BYTES) {
                logFile.delete()
            }
            FileWriter(logFile, true).use { writer ->
                writer.append(logEntry)
            }
        } catch (_: Exception) {}
    }
}
