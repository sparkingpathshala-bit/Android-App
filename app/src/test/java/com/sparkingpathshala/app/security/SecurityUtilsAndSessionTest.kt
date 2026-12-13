package com.sparkingpathshala.app.security

import android.content.Context
import com.sparkingpathshala.app.core.AppCrashHandler
import com.sparkingpathshala.app.core.AuthSessionManager
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.data.remote.*
import com.sparkingpathshala.app.data.repository.AppRepositoryImpl
import com.sparkingpathshala.app.security.SecurityUtils
import kotlinx.coroutines.runBlocking
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import retrofit2.HttpException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.file.Files
import javax.net.ssl.SSLPeerUnverifiedException

class SecurityUtilsAndSessionTest {

    @Test
    fun maskErrorMessage_blocksRawExceptionsIpsSqlAndHostnames() {
        val sqlErr = RuntimeException("SQLiteConstraintException: UNIQUE constraint failed: attendance.date")
        val ipErr = IllegalStateException("Failed connecting to 10.20.30.40:8080")
        val hostErr = RuntimeException("Host https://api.sparkingpathshala.in/internal failed")
        val gsonErr = RuntimeException("com.google.gson.JsonSyntaxException: Expected BEGIN_OBJECT")

        assertEquals("Safe fallback", SecurityUtils.maskErrorMessage(sqlErr, "Safe fallback"))
        assertEquals("Safe fallback", SecurityUtils.maskErrorMessage(ipErr, "Safe fallback"))
        assertEquals("Safe fallback", SecurityUtils.maskErrorMessage(hostErr, "Safe fallback"))
        assertEquals("Safe fallback", SecurityUtils.maskErrorMessage(gsonErr, "Safe fallback"))
    }

    @Test
    fun maskErrorMessage_handlesNetworkSslAndHttpCodesSafely() {
        val offline = UnknownHostException("Unable to resolve host api.sparkingpathshala.in")
        assertTrue(SecurityUtils.maskErrorMessage(offline, "fallback").contains("offline", ignoreCase = true))

        val timeout = SocketTimeoutException("timeout")
        assertTrue(SecurityUtils.maskErrorMessage(timeout, "fallback").contains("timed out", ignoreCase = true))

        val ssl = SSLPeerUnverifiedException("Hostname api.sparkingpathshala.in not verified")
        assertTrue(SecurityUtils.maskErrorMessage(ssl, "fallback").contains("Secure connection", ignoreCase = true))

        val http401 = HttpException(
            retrofit2.Response.error<String>(
                401,
                """{"error":"jwt expired"}""".toResponseBody("application/json".toMediaType())
            )
        )
        assertEquals("Session expired. Please log in again.", SecurityUtils.maskErrorMessage(http401, "fallback"))

        val unsafe400 = HttpException(
            retrofit2.Response.error<String>(
                400,
                """{"error":"SELECT * FROM users failed on 172.16.0.1"}""".toResponseBody("application/json".toMediaType())
            )
        )
        assertEquals("Safe fallback", SecurityUtils.maskErrorMessage(unsafe400, "Safe fallback"))

        val safe400 = HttpException(
            retrofit2.Response.error<String>(
                400,
                """{"error":"Account already exists"}""".toResponseBody("application/json".toMediaType())
            )
        )
        assertEquals("Account already exists", SecurityUtils.maskErrorMessage(safe400, "Safe fallback"))
    }

    @Test
    fun crashHandler_redactsSecretsAndDelegatesToDefaultHandler() {
        val tempDir = Files.createTempDirectory("crash_test").toFile()
        try {
            val mockContext = mock(Context::class.java)
            `when`(mockContext.filesDir).thenReturn(tempDir)
            `when`(mockContext.applicationContext).thenReturn(mockContext)

            var delegated = false
            val defaultHandler = Thread.UncaughtExceptionHandler { _, _ -> delegated = true }
            val handler = AppCrashHandler(mockContext, defaultHandler)

            val secretCrash = IllegalStateException(
                "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjMifQ.sig leaked for student@sparkingpathshala.in at 10.0.0.5 on api.sparkingpathshala.in"
            )
            handler.uncaughtException(Thread.currentThread(), secretCrash)

            assertTrue("Default handler must always be invoked for Play Vitals", delegated)
            val logContent = AppCrashHandler.getLatestCrashLog(mockContext)
            assertNotNull(logContent)
            assertFalse(logContent!!.contains("eyJhbGciOiJIUzI1NiJ9"))
            assertFalse(logContent.contains("student@sparkingpathshala.in"))
            assertFalse(logContent.contains("10.0.0.5"))
            assertFalse(logContent.contains("api.sparkingpathshala.in"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun clearLocalSession_evictsOkHttpDiskCacheAndClearsDaos() = runBlocking {
        val cacheDir = Files.createTempDirectory("okhttp_cache_test").toFile()
        val serverSocket = java.net.ServerSocket(0)
        val serverThread = Thread {
            try {
                serverSocket.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val body = """{"secret":"student_ledger"}"""
                    val httpResponse = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: application/json\r\n")
                        append("Cache-Control: public, max-age=3600\r\n")
                        append("Content-Length: ${body.toByteArray().size}\r\n")
                        append("Connection: close\r\n\r\n")
                        append(body)
                    }
                    socket.getOutputStream().write(httpResponse.toByteArray())
                    socket.getOutputStream().flush()
                }
            } catch (_: Exception) {}
        }.apply { isDaemon = true; start() }
        try {
            val cache = Cache(cacheDir, 1024L * 1024L)
            val client = OkHttpClient.Builder()
                .cache(cache)
                .build()

            client.newCall(
                Request.Builder().url("http://127.0.0.1:${serverSocket.localPort}/api/student/dashboard").build()
            ).execute().use { res ->
                res.body.string()
            }
            assertTrue("Cache must hold entry before logout", cache.size() > 0L)

            val mockDb = mock(AppDatabase::class.java)
            val userDao = mock(UserDao::class.java)
            val feeDao = mock(FeeDao::class.java)
            val resultDao = mock(ResultDao::class.java)
            val attendanceDao = mock(AttendanceDao::class.java)
            val studyMaterialDao = mock(StudyMaterialDao::class.java)
            val quizDao = mock(QuizDao::class.java)
            val questionDao = mock(QuestionDao::class.java)
            val homeworkDao = mock(HomeworkDao::class.java)
            val notificationDao = mock(NotificationDao::class.java)

            `when`(mockDb.userDao()).thenReturn(userDao)
            `when`(mockDb.feeDao()).thenReturn(feeDao)
            `when`(mockDb.resultDao()).thenReturn(resultDao)
            `when`(mockDb.attendanceDao()).thenReturn(attendanceDao)
            `when`(mockDb.studyMaterialDao()).thenReturn(studyMaterialDao)
            `when`(mockDb.quizDao()).thenReturn(quizDao)
            `when`(mockDb.questionDao()).thenReturn(questionDao)
            `when`(mockDb.homeworkDao()).thenReturn(homeworkDao)
            `when`(mockDb.notificationDao()).thenReturn(notificationDao)

            AuthSessionManager.clearLocalSession(mockDb, client, null)

            assertEquals("OkHttp cache must be completely evicted on logout/401", 0L, cache.size())
            verify(userDao).clearUser()
            verify(feeDao).clearFees()
            verify(resultDao).clearResults()
            verify(attendanceDao).clearAttendance()
            verify(studyMaterialDao).clearNonDownloadedMaterials()
            verify(quizDao).clearQuizzes()
            verify(questionDao).clearQuestions()
            verify(homeworkDao).clearNonDownloadedHomework()
            verify(notificationDao).clearNotifications()
        } finally {
            try { serverSocket.close() } catch (_: Exception) {}
            try { serverThread.join(1000) } catch (_: Exception) {}
            cacheDir.deleteRecursively()
        }
    }

    @Test
    fun repository_masksRawBackendOrDbExceptions() = runBlocking {
        val mockDb = mock(AppDatabase::class.java)
        val userDao = mock(UserDao::class.java)
        `when`(mockDb.userDao()).thenReturn(userDao)
        `when`(mockDb.feeDao()).thenReturn(mock(FeeDao::class.java))
        `when`(mockDb.resultDao()).thenReturn(mock(ResultDao::class.java))
        `when`(mockDb.attendanceDao()).thenReturn(mock(AttendanceDao::class.java))
        `when`(mockDb.studyMaterialDao()).thenReturn(mock(StudyMaterialDao::class.java))
        `when`(mockDb.quizDao()).thenReturn(mock(QuizDao::class.java))
        `when`(mockDb.questionDao()).thenReturn(mock(QuestionDao::class.java))
        `when`(mockDb.homeworkDao()).thenReturn(mock(HomeworkDao::class.java))
        `when`(mockDb.notificationDao()).thenReturn(mock(NotificationDao::class.java))

        val failingApi = mock(ApiService::class.java)
        `when`(failingApi.login(LoginRequest("a@b.com", "pass")))
            .thenThrow(RuntimeException("SQLiteException near SELECT * FROM users on 192.168.0.10"))

        val repo = AppRepositoryImpl(mockDb, failingApi, OkHttpClient())
        val result = repo.login("a@b.com", "pass")

        assertTrue(result.isFailure)
        val errMsg = result.exceptionOrNull()?.message ?: ""
        assertFalse("Must never leak raw SQL/IP details", errMsg.contains("SQLite") || errMsg.contains("192.168"))
        assertEquals("Login failed. Please check your connection.", errMsg)
    }

    @Test
    fun opaquePrefsKeySuffix_returnsNonPiiDeterministicHash() {
        val hashA = SecurityUtils.opaquePrefsKeySuffix("student@sparkingpathshala.in")
        val hashA2 = SecurityUtils.opaquePrefsKeySuffix("  student@sparkingpathshala.in ")
        val hashB = SecurityUtils.opaquePrefsKeySuffix("other@sparkingpathshala.in")
        val guestHash = SecurityUtils.opaquePrefsKeySuffix(null)

        assertEquals(24, hashA.length)
        assertEquals(hashA, hashA2)
        assertFalse(hashA == hashB)
        assertFalse(hashA.contains("student"))
        assertEquals(guestHash, SecurityUtils.opaquePrefsKeySuffix("  "))
    }

    @Test
    fun redactSensitiveText_redactsUrlsBearerJwtsEmailsAndIps() {
        val raw = "Failed calling https://api.sparkingpathshala.in/v1/fees for user@school.in from 10.20.30.40 with Bearer abc.def"
        val redacted = SecurityUtils.redactSensitiveText(raw)
        assertFalse(redacted.contains("https://"))
        assertFalse(redacted.contains("user@school.in"))
        assertFalse(redacted.contains("10.20.30.40"))
        assertFalse(redacted.contains("abc.def"))
        assertTrue(redacted.contains("[REDACTED_URL]"))
        assertTrue(redacted.contains("[REDACTED_EMAIL]"))
        assertTrue(redacted.contains("[REDACTED_IP]"))
        assertTrue(redacted.contains("Bearer [REDACTED]"))
    }

    @Test
    fun maskErrorMessage_distinguishesTypedNetworkKeystoreAndJsonFailuresSafely() {
        val connectErr = java.net.ConnectException("Failed to connect to api.sparkingpathshala.in/172.67.167.161:443")
        val keystoreErr = java.security.KeyStoreException("Key permanently invalidated")
        val jsonErr = com.google.gson.JsonSyntaxException("Expected BEGIN_OBJECT at line 1")

        val connectMsg = SecurityUtils.maskErrorMessage(connectErr, "fallback")
        val keystoreMsg = SecurityUtils.maskErrorMessage(keystoreErr, "fallback")
        val jsonMsg = SecurityUtils.maskErrorMessage(jsonErr, "fallback")

        assertTrue(connectMsg.contains("server", ignoreCase = true))
        assertFalse(connectMsg.contains("172.67.167.161") || connectMsg.contains("sparkingpathshala"))
        assertTrue(keystoreMsg.contains("keystore", ignoreCase = true))
        assertFalse(keystoreMsg.contains("permanently invalidated"))
        assertTrue(jsonMsg.contains("server response", ignoreCase = true))
        assertFalse(jsonMsg.contains("BEGIN_OBJECT"))
    }

    @Test
    fun login_handlesMissingOptionalUserFieldsFromGsonGracefully() = runBlocking {
        val mockDb = mock(AppDatabase::class.java)
        val userDao = mock(UserDao::class.java)
        val notificationDao = mock(NotificationDao::class.java)
        `when`(mockDb.userDao()).thenReturn(userDao)
        `when`(mockDb.feeDao()).thenReturn(mock(FeeDao::class.java))
        `when`(mockDb.resultDao()).thenReturn(mock(ResultDao::class.java))
        `when`(mockDb.attendanceDao()).thenReturn(mock(AttendanceDao::class.java))
        `when`(mockDb.studyMaterialDao()).thenReturn(mock(StudyMaterialDao::class.java))
        `when`(mockDb.quizDao()).thenReturn(mock(QuizDao::class.java))
        `when`(mockDb.questionDao()).thenReturn(mock(QuestionDao::class.java))
        `when`(mockDb.homeworkDao()).thenReturn(mock(HomeworkDao::class.java))
        `when`(mockDb.notificationDao()).thenReturn(notificationDao)

        // Simulate Gson UnsafeAllocator payload missing "class" and "status" on admin login
        val adminPayload = com.google.gson.Gson().fromJson(
            """{"token":"jwt_admin_tok","user":{"id":"adm_1","name":"Admin","email":"admin@test.com","role":"admin"}}""",
            AuthResponse::class.java
        )
        val api = mock(ApiService::class.java)
        `when`(api.login(LoginRequest("admin@test.com", "secret123"))).thenReturn(adminPayload)

        val repo = AppRepositoryImpl(mockDb, api, OkHttpClient())
        val result = repo.login("admin@test.com", "secret123")

        assertTrue("Login should succeed when optional class/status fields are omitted", result.isSuccess)
        val user = result.getOrNull()!!
        assertEquals("adm_1", user.id)
        assertEquals("All", user.classLevel)
        assertEquals("admin", user.role)
        assertEquals("jwt_admin_tok", user.token)
    }

    @Test
    fun auth401Interceptor_ignoresOptionalEndpoints_andRevokesOnCoreEndpoint() {
        val serverSocket = java.net.ServerSocket(0)
        val serverThread = Thread {
            try {
                repeat(3) {
                    serverSocket.accept().use { socket ->
                        val reader = socket.getInputStream().bufferedReader()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val httpResponse = "HTTP/1.1 401 Unauthorized\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}"
                        socket.getOutputStream().write(httpResponse.toByteArray())
                        socket.getOutputStream().flush()
                    }
                }
            } catch (_: Exception) {}
        }.apply { isDaemon = true; start() }

        val mockDb = mock(AppDatabase::class.java)
        val fakeUserDao = com.sparkingpathshala.app.data.RepositoryTest.FakeUserDao()
        runBlocking {
            fakeUserDao.insertUser(
                UserEntity("stu_401", "Student", "s@test.com", "SP-1", "Class 10", SecurityUtils.encrypt("tok"), "student")
            )
        }
        `when`(mockDb.userDao()).thenReturn(fakeUserDao)
        `when`(mockDb.feeDao()).thenReturn(mock(FeeDao::class.java))
        `when`(mockDb.resultDao()).thenReturn(mock(ResultDao::class.java))
        `when`(mockDb.attendanceDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeAttendanceDao())
        `when`(mockDb.studyMaterialDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeStudyMaterialDao())
        `when`(mockDb.quizDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeQuizDao())
        `when`(mockDb.questionDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeQuestionDao())
        `when`(mockDb.homeworkDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeHomeworkDao())
        `when`(mockDb.notificationDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeNotificationDao())

        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
        val client = OkHttpClient.Builder()
            .addInterceptor(
                com.sparkingpathshala.app.data.remote.NetworkClientFactory.buildAuth401Interceptor(
                    database = mockDb,
                    applicationScope = scope,
                    httpCache = null,
                    context = null
                )
            )
            .build()

        try {
            val base = "http://127.0.0.1:${serverSocket.localPort}"
            client.newCall(Request.Builder().url("$base/api/student/quiz/active").header("Authorization", "Bearer tok").build()).execute().close()
            client.newCall(Request.Builder().url("$base/api/library/resources/premium-material").header("Authorization", "Bearer tok").build()).execute().close()
            Thread.sleep(150)
            runBlocking {
                assertTrue("Optional endpoints returning 401 must not revoke active session", fakeUserDao.getUserDirect() != null)
            }

            client.newCall(Request.Builder().url("$base/api/student/dashboard").header("Authorization", "Bearer tok").build()).execute().close()
            Thread.sleep(250)
            runBlocking {
                assertEquals("Core endpoint returning 401 must clear active session", null, fakeUserDao.getUserDirect())
            }
        } finally {
            try { serverSocket.close() } catch (_: Exception) {}
            try { serverThread.join(1000) } catch (_: Exception) {}
        }
    }

    @Test
    fun escapeCsvCell_neutralizesFormulasAndEscapesQuotes() {
        assertEquals("\"\"", SecurityUtils.escapeCsvCell(null))
        assertEquals("\"Tuition Fee\"", SecurityUtils.escapeCsvCell("Tuition Fee"))
        assertEquals("\"'=CMD('calc')\"", SecurityUtils.escapeCsvCell("=CMD('calc')"))
        assertEquals("\"'+1+2\"", SecurityUtils.escapeCsvCell("+1+2"))
        assertEquals("\"'-100\"", SecurityUtils.escapeCsvCell("-100"))
        assertEquals("\"'@SUM(A1)\"", SecurityUtils.escapeCsvCell("@SUM(A1)"))
        assertEquals("\"April, \"\"Paid\"\"\"", SecurityUtils.escapeCsvCell("April, \"Paid\""))
    }
}
