package com.sparkingpathshala.app.lifecycle

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import androidx.lifecycle.viewModelScope
import com.sparkingpathshala.app.core.AppMemoryManager
import com.sparkingpathshala.app.data.RepositoryTest
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.data.remote.*
import com.sparkingpathshala.app.data.repository.AppRepositoryImpl
import com.sparkingpathshala.app.di.ViewModelFactory
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.navigation.BottomBarScreen
import com.sparkingpathshala.app.ui.navigation.NotificationNavigationTarget
import com.sparkingpathshala.app.ui.navigation.Screen
import com.sparkingpathshala.app.utils.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.File
import java.nio.file.Files
import java.util.Base64

@OptIn(ExperimentalCoroutinesApi::class)
class StreamingFileIoAndNavigationTest {

    @Test
    fun fileUtils_streamsRawBinaryChunkedBase64AndMultipartFilesWithoutOom() {
        val tempDir = Files.createTempDirectory("streaming_io_test").toFile()
        try {
            val expectedBytes = ByteArray(256 * 1024) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }

            // 1. Raw binary PDF stream via Okio zero-copy path
            val rawOut = File(tempDir, "raw_download.pdf")
            FileUtils.writeStreamOrJsonBase64ToFile(
                body = expectedBytes.toResponseBody("application/pdf".toMediaType()),
                contentType = "application/pdf",
                targetFile = rawOut
            )
            assertArrayEquals("Raw binary stream must match byte-for-byte", expectedBytes, rawOut.readBytes())

            // 2. Legacy JSON envelope with data URL + escaped slashes decoded incrementally
            val b64 = Base64.getEncoder().encodeToString(expectedBytes)
            val jsonPayload = """{"fileName":"notes.pdf","fileData":"data:application\/pdf;base64,$b64"}"""
            val jsonOut = File(tempDir, "json_download.pdf")
            FileUtils.writeStreamOrJsonBase64ToFile(
                body = jsonPayload.toResponseBody("application/json".toMediaType()),
                contentType = "application/json",
                targetFile = jsonOut
            )
            assertArrayEquals("Chunked Base64 JSON decoder must match original bytes", expectedBytes, jsonOut.readBytes())

            // 3. Direct data URL streaming
            val dataUrlOut = File(tempDir, "data_url.bin")
            FileUtils.streamBase64DataUrlToFile("data:application/octet-stream;base64,$b64", dataUrlOut)
            assertArrayEquals("streamBase64DataUrlToFile must decode accurately", expectedBytes, dataUrlOut.readBytes())

            // 4. Multipart part streams file bytes cleanly via Okio RequestBody
            val part = FileUtils.createFileMultipartPart("file", "raw_download.pdf", rawOut, "image/jpeg")
            assertTrue(part.headers?.get("Content-Disposition").orEmpty().contains("raw_download.pdf"))
            val buffer = Buffer()
            part.body.writeTo(buffer)
            assertArrayEquals(expectedBytes, buffer.readByteArray())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun repository_streamingDownloadMultipartUploadsAndPerUserDeltaSyncCursors() = runBlocking {
        val tempFilesDir = Files.createTempDirectory("streaming_repo_test").toFile()
        try {
            val mockContext = mock(Context::class.java)
            `when`(mockContext.filesDir).thenReturn(tempFilesDir)
            `when`(mockContext.applicationContext).thenReturn(mockContext)

            val activeUserFlow = MutableStateFlow<UserEntity?>(null)
            val userDao = object : UserDao {
                override fun getUserFlow(): Flow<UserEntity?> = activeUserFlow
                override suspend fun getUserDirect(): UserEntity? = activeUserFlow.value
                override suspend fun insertUser(user: UserEntity) { activeUserFlow.value = user }
                override suspend fun clearUser() { activeUserFlow.value = null }
            }
            val materialDao = RepositoryTest.FakeStudyMaterialDao()
            val homeworkDao = RepositoryTest.FakeHomeworkDao()
            val notificationDao = RepositoryTest.FakeNotificationDao()

            val mockDb = mock(AppDatabase::class.java)
            `when`(mockDb.userDao()).thenReturn(userDao)
            `when`(mockDb.feeDao()).thenReturn(mock(FeeDao::class.java))
            `when`(mockDb.resultDao()).thenReturn(mock(ResultDao::class.java))
            `when`(mockDb.attendanceDao()).thenReturn(RepositoryTest.FakeAttendanceDao())
            `when`(mockDb.studyMaterialDao()).thenReturn(materialDao)
            `when`(mockDb.quizDao()).thenReturn(RepositoryTest.FakeQuizDao())
            `when`(mockDb.questionDao()).thenReturn(RepositoryTest.FakeQuestionDao())
            `when`(mockDb.homeworkDao()).thenReturn(homeworkDao)
            `when`(mockDb.notificationDao()).thenReturn(notificationDao)

            val pdfPayload = "%PDF-1.7\nStreaming Study Material Content\n".toByteArray()
            val recordedNotifCursors = mutableListOf<String?>()
            val recordedHwCursors = mutableListOf<String?>()
            var multipartDoubtCalls = 0
            var multipartReplyCalls = 0
            var multipartHomeworkCalls = 0

            val fakeApi = object : RepositoryTest.FakeApiService() {
                override suspend fun login(request: LoginRequest): AuthResponse {
                    return if (request.email.startsWith("sib_a")) {
                        AuthResponse("tok_a", UserInfo("sib_a", "Sibling A", request.email, "Class 10", "student", "approved"))
                    } else {
                        AuthResponse("tok_b", UserInfo("sib_b", "Sibling B", request.email, "Class 8", "student", "approved"))
                    }
                }

                override suspend fun getLibraryResources(token: String, category: String, page: Int?, limit: Int?): LibraryResourcesResponse {
                    return if (category == "notes") {
                        LibraryResourcesResponse(
                            listOf(LibraryResourceResponse("mat_stream", "Stream Notes", "notes", "Class 10", "Physics", "notes.pdf", "42 B", null, "active"))
                        )
                    } else {
                        LibraryResourcesResponse(emptyList())
                    }
                }

                override suspend fun downloadResource(token: String, resourceId: String): retrofit2.Response<okhttp3.ResponseBody> {
                    return retrofit2.Response.success(pdfPayload.toResponseBody("application/pdf".toMediaType()))
                }

                override suspend fun submitDoubtMultipart(
                    token: String,
                    title: RequestBody,
                    subject: RequestBody,
                    message: RequestBody,
                    file: MultipartBody.Part?
                ): SimpleMessageResponse {
                    multipartDoubtCalls++
                    return SimpleMessageResponse("Success")
                }

                override suspend fun submitDoubtReplyMultipart(
                    token: String,
                    doubtId: String,
                    message: RequestBody,
                    file: MultipartBody.Part?
                ): SimpleMessageResponse {
                    multipartReplyCalls++
                    return SimpleMessageResponse("Success")
                }

                override suspend fun createHomeworkMultipart(
                    token: String,
                    classLevel: RequestBody,
                    subject: RequestBody,
                    topic: RequestBody?,
                    questionText: RequestBody?,
                    assignedDate: RequestBody,
                    file: MultipartBody.Part?
                ): SimpleMessageResponse {
                    multipartHomeworkCalls++
                    return SimpleMessageResponse("Success")
                }

                override suspend fun getStudentHomework(token: String, page: Int?, limit: Int?, updatedAfter: String?): StudentHomeworkResponse {
                    recordedHwCursors.add(updatedAfter)
                    return StudentHomeworkResponse("Class 10", emptyList())
                }

                override suspend fun getNotifications(token: String, page: Int?, limit: Int?, updatedAfter: String?): NotificationsListResponse {
                    recordedNotifCursors.add(updatedAfter)
                    return NotificationsListResponse(emptyList(), 0)
                }
            }

            val repo = AppRepositoryImpl(mockDb, fakeApi, OkHttpClient(), mockContext)

            assertTrue(repo.login("sib_a@school.in", "pw").isSuccess)
            assertTrue(repo.syncStudyMaterials().isSuccess)
            assertTrue(repo.downloadMaterial(mockContext, "mat_stream").isSuccess)
            val savedMaterial = repo.getStudyMaterials().first().first()
            assertTrue(savedMaterial.isDownloaded)
            val downloadedFile = File(savedMaterial.localPath)
            assertTrue(downloadedFile.exists())
            assertArrayEquals(pdfPayload, downloadedFile.readBytes())

            assertTrue(repo.submitDoubtMultipart(mockContext, "Wave Optics", "Physics", "Clarify fringes", null).isSuccess)
            assertTrue(repo.submitDoubtReplyMultipart(mockContext, "d_1", "Thank you", null).isSuccess)
            assertTrue(
                repo.uploadHomeworkMultipart(
                    context = mockContext,
                    title = "Optics HW",
                    description = "Solve Q1-Q5",
                    subject = "Physics",
                    classLevel = "Class 10",
                    topic = "Optics",
                    batch = null,
                    fileUri = null,
                    fileName = null,
                    fileType = "TEXT",
                    dueDate = "2026-11-30",
                    maxMarks = 20
                ).isSuccess
            )
            assertEquals(1, multipartDoubtCalls)
            assertEquals(1, multipartReplyCalls)
            assertEquals(1, multipartHomeworkCalls)

            assertTrue(repo.syncHomework().isSuccess)
            assertTrue(repo.syncHomework().isSuccess)
            assertTrue(repo.syncNotifications().isSuccess)
            assertTrue(repo.syncNotifications().isSuccess)
            assertNull("First homework sync must omit updated_after", recordedHwCursors[0])
            assertNotNull("Second homework sync must send recorded cursor", recordedHwCursors[1])
            assertNull("First notification sync must omit updated_after", recordedNotifCursors[0])
            assertNotNull("Second notification sync must send recorded cursor", recordedNotifCursors[1])

            repo.logout()
            assertTrue(repo.login("sib_b@school.in", "pw").isSuccess)
            assertTrue(repo.syncHomework().isSuccess)
            assertTrue(repo.syncNotifications().isSuccess)
            assertNull("Delta cursor must reset after logout/user switch", recordedHwCursors[2])
            assertNull("Notification cursor must reset after logout/user switch", recordedNotifCursors[2])
        } finally {
            tempFilesDir.deleteRecursively()
        }
    }

    @Test
    fun appMemoryManager_handlesTrimSignalsSafelyWithoutCrashing() {
        val mockApp = mock(Application::class.java)
        val client = OkHttpClient()
        AppMemoryManager.init(mockApp, client)

        AppMemoryManager.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        AppMemoryManager.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        AppMemoryManager.onTrimMemory(10)

        assertEquals(0, client.connectionPool.connectionCount())
    }

    @Test
    fun viewModelFactory_createsAuthAndDashboardViewModelsWithoutReflectionCrash() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val userFlow = MutableStateFlow<UserEntity?>(null)
        val repo = CountingSyncRepository(userFlow)
        val factory = ViewModelFactory(repo)

        val authVm = factory.create(com.sparkingpathshala.app.ui.auth.AuthViewModel::class.java)
        val dashboardVm = factory.create(DashboardViewModel::class.java)
        try {
            assertNotNull(authVm)
            assertNotNull(dashboardVm)
        } finally {
            dashboardVm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun navigation_resolveNotificationTarget_mapsKnownRoutesSafelyAndRejectsUnknownRoutes() {
        assertEquals(NotificationNavigationTarget.NavRoute(Screen.Fees.route), Screen.resolveNotificationTarget("fees"))
        assertEquals(NotificationNavigationTarget.NavRoute(Screen.Fees.route), Screen.resolveNotificationTarget("PAYMENT"))
        assertEquals(NotificationNavigationTarget.NavRoute(Screen.Results.route), Screen.resolveNotificationTarget("results"))
        assertEquals(NotificationNavigationTarget.NavRoute(Screen.Attendance.route), Screen.resolveNotificationTarget("attendance"))
        assertEquals(NotificationNavigationTarget.NavRoute(Screen.Homework.route), Screen.resolveNotificationTarget("homework"))
        assertEquals(NotificationNavigationTarget.NavRoute(Screen.OnDemand.route), Screen.resolveNotificationTarget("doubts"))
        assertEquals(NotificationNavigationTarget.NavRoute(Screen.Downloads.route), Screen.resolveNotificationTarget("downloads"))
        assertEquals(NotificationNavigationTarget.NavRoute(Screen.PremiumMaterial.route), Screen.resolveNotificationTarget("premium"))
        assertEquals(NotificationNavigationTarget.NavRoute(Screen.QuizList.route), Screen.resolveNotificationTarget("quiz"))
        assertEquals(NotificationNavigationTarget.DashboardTab(BottomBarScreen.MATERIAL), Screen.resolveNotificationTarget("library"))
        assertEquals(NotificationNavigationTarget.DashboardTab(BottomBarScreen.PROFILE), Screen.resolveNotificationTarget("profile"))

        assertEquals(NotificationNavigationTarget.DashboardTab(BottomBarScreen.HOME), Screen.resolveNotificationTarget("admin_records/0"))
        assertEquals(NotificationNavigationTarget.DashboardTab(BottomBarScreen.HOME), Screen.resolveNotificationTarget(null))
        assertEquals(NotificationNavigationTarget.DashboardTab(BottomBarScreen.HOME), Screen.resolveNotificationTarget(""))
    }

    @Test
    fun billingAndRbac_noHardcodedPersonalUpiAndNoEmailPrivilegeEscalation() = runBlocking {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val userFlow = MutableStateFlow<UserEntity?>(null)
        val repo = CountingSyncRepository(
            userFlow = userFlow,
            versionResponse = AppVersionResponse(
                latestVersionCode = 11,
                latestVersionName = "1.1",
                forceUpdate = false,
                upiVpa = "sparking@icici",
                upiPayeeName = "Sparking Pathshala Academy"
            )
        )
        val foregroundFlow = MutableStateFlow(false)
        val vm = DashboardViewModel(repo, foregroundFlow)

        try {
            assertEquals("", vm.institutionUpiConfig.value.upiVpa)

            vm.checkAppVersion(11)
            withTimeout(2_000) {
                while (vm.institutionUpiConfig.value.upiVpa.isEmpty()) {
                    delay(10)
                }
            }
            assertEquals("sparking@icici", vm.institutionUpiConfig.value.upiVpa)
            assertEquals("Sparking Pathshala Academy", vm.institutionUpiConfig.value.payeeName)

            val studentWithOwnerEmail = UserEntity("s1", "Student", "sajjanmallik@sparkingpathshala.in", "SP-1", "Class 10", "tok", "student")
            val ownerUser = UserEntity("o1", "Owner", "principal@school.in", "OWN-1", "All", "tok", "owner")
            assertFalse(studentWithOwnerEmail.isAdmin())
            assertTrue(ownerUser.isAdmin())
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun syncStudyMaterials_enforcesCooldown_andResetsOnLogout() = runBlocking {
        val mockDb = mock(AppDatabase::class.java)
        val fakeUserDao = com.sparkingpathshala.app.data.RepositoryTest.FakeUserDao()
        `when`(mockDb.userDao()).thenReturn(fakeUserDao)
        `when`(mockDb.feeDao()).thenReturn(mock(FeeDao::class.java))
        `when`(mockDb.resultDao()).thenReturn(mock(ResultDao::class.java))
        `when`(mockDb.attendanceDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeAttendanceDao())
        `when`(mockDb.studyMaterialDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeStudyMaterialDao())
        `when`(mockDb.quizDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeQuizDao())
        `when`(mockDb.questionDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeQuestionDao())
        `when`(mockDb.homeworkDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeHomeworkDao())
        `when`(mockDb.notificationDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeNotificationDao())

        var libraryFetchCalls = 0
        val fakeApi = object : com.sparkingpathshala.app.data.RepositoryTest.FakeApiService() {
            override suspend fun login(request: LoginRequest): AuthResponse =
                AuthResponse("tok_stu", UserInfo("stu_cool", "Student", request.email, "Class 10", "student", "approved"))

            override suspend fun getLibraryResources(token: String, category: String, page: Int?, limit: Int?): LibraryResourcesResponse {
                libraryFetchCalls++
                return LibraryResourcesResponse(emptyList())
            }
        }

        val repo = AppRepositoryImpl(mockDb, fakeApi, OkHttpClient())
        assertTrue(repo.login("stu@school.in", "pw").isSuccess)

        assertTrue(repo.syncStudyMaterials().isSuccess)
        val firstRoundCalls = libraryFetchCalls
        assertEquals(5, firstRoundCalls)

        // Immediate second call within 30s cooldown must not hit the API again
        assertTrue(repo.syncStudyMaterials().isSuccess)
        assertEquals("Study material sync within cooldown must skip duplicate API calls", firstRoundCalls, libraryFetchCalls)

        // Logout resets cooldown cursors so next user login syncs fresh
        repo.logout()
        assertTrue(repo.login("stu@school.in", "pw").isSuccess)
        assertTrue(repo.syncStudyMaterials().isSuccess)
        assertEquals(10, libraryFetchCalls)
    }

    @Test
    fun concurrentLoad_100ParallelSyncs_deduplicatesAndHandles429WithoutLogout() = runBlocking {
        val mockDb = mock(AppDatabase::class.java)
        val fakeUserDao = com.sparkingpathshala.app.data.RepositoryTest.FakeUserDao()
        `when`(mockDb.userDao()).thenReturn(fakeUserDao)
        `when`(mockDb.feeDao()).thenReturn(mock(FeeDao::class.java))
        `when`(mockDb.resultDao()).thenReturn(mock(ResultDao::class.java))
        `when`(mockDb.attendanceDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeAttendanceDao())
        `when`(mockDb.studyMaterialDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeStudyMaterialDao())
        `when`(mockDb.quizDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeQuizDao())
        `when`(mockDb.questionDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeQuestionDao())
        `when`(mockDb.homeworkDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeHomeworkDao())
        `when`(mockDb.notificationDao()).thenReturn(com.sparkingpathshala.app.data.RepositoryTest.FakeNotificationDao())

        val dashboardCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val libraryCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val notifCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val fakeApi = object : com.sparkingpathshala.app.data.RepositoryTest.FakeApiService() {
            override suspend fun login(request: LoginRequest): AuthResponse =
                AuthResponse("tok_load", UserInfo("stu_load", "Load Student", request.email, "Class 10", "student", "approved"))

            override suspend fun getStudentDashboard(token: String, updatedAfter: String?, limit: Int?): DashboardResponse {
                dashboardCalls.incrementAndGet()
                kotlinx.coroutines.delay(15)
                return DashboardResponse(emptyList(), emptyList(), emptyList())
            }

            override suspend fun getLibraryResources(token: String, category: String, page: Int?, limit: Int?): LibraryResourcesResponse {
                libraryCalls.incrementAndGet()
                kotlinx.coroutines.delay(5)
                return LibraryResourcesResponse(emptyList())
            }

            override suspend fun getNotifications(token: String, page: Int?, limit: Int?, updatedAfter: String?): NotificationsListResponse {
                val n = notifCalls.incrementAndGet()
                if (n % 5 == 0) {
                    throw retrofit2.HttpException(
                        retrofit2.Response.error<NotificationsListResponse>(
                            429,
                            """{"error":"Too many requests"}""".toResponseBody(null)
                        )
                    )
                }
                return NotificationsListResponse(emptyList(), 0)
            }
        }

        val repo = AppRepositoryImpl(mockDb, fakeApi, OkHttpClient())
        assertTrue(repo.login("load@school.in", "pw").isSuccess)

        coroutineScope {
            val jobs = (1..100).map { idx ->
                async(Dispatchers.IO) {
                    when (idx % 4) {
                        0 -> repo.syncFees()
                        1 -> repo.syncStudyMaterials()
                        2 -> repo.syncHomework()
                        else -> repo.syncNotifications()
                    }
                }
            }
            jobs.awaitAll()
        }

        assertEquals("Dashboard 15s cooldown + mutex must collapse 25 concurrent syncs to 1 call", 1, dashboardCalls.get())
        assertEquals("Study material 30s cooldown + mutex must collapse 25 concurrent syncs to 5 category calls", 5, libraryCalls.get())
        assertNotNull("Active user session must remain intact even after HTTP 429 rate-limit responses", repo.getUser().first())
    }

    @Test
    fun homeworkSyncAndDownload_decodesDataUrlRawBase64AndHttpStreamsAndRejectsCorruptPayloads() = runBlocking {
        val tempFilesDir = Files.createTempDirectory("homework_download_test").toFile()
        try {
            val mockContext = mock(Context::class.java)
            `when`(mockContext.filesDir).thenReturn(tempFilesDir)
            `when`(mockContext.applicationContext).thenReturn(mockContext)

            val activeUserFlow = MutableStateFlow<UserEntity?>(null)
            val userDao = object : UserDao {
                override fun getUserFlow(): Flow<UserEntity?> = activeUserFlow
                override suspend fun getUserDirect(): UserEntity? = activeUserFlow.value
                override suspend fun insertUser(user: UserEntity) { activeUserFlow.value = user }
                override suspend fun clearUser() { activeUserFlow.value = null }
            }
            val homeworkDao = RepositoryTest.FakeHomeworkDao()

            val mockDb = mock(AppDatabase::class.java)
            `when`(mockDb.userDao()).thenReturn(userDao)
            `when`(mockDb.feeDao()).thenReturn(mock(FeeDao::class.java))
            `when`(mockDb.resultDao()).thenReturn(mock(ResultDao::class.java))
            `when`(mockDb.attendanceDao()).thenReturn(RepositoryTest.FakeAttendanceDao())
            `when`(mockDb.studyMaterialDao()).thenReturn(RepositoryTest.FakeStudyMaterialDao())
            `when`(mockDb.quizDao()).thenReturn(RepositoryTest.FakeQuizDao())
            `when`(mockDb.questionDao()).thenReturn(RepositoryTest.FakeQuestionDao())
            `when`(mockDb.homeworkDao()).thenReturn(homeworkDao)
            `when`(mockDb.notificationDao()).thenReturn(RepositoryTest.FakeNotificationDao())

            val pdfBytes = "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF".toByteArray()
            val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D)
            val pdfB64 = Base64.getEncoder().encodeToString(pdfBytes)
            val pngB64 = Base64.getEncoder().encodeToString(pngBytes)

            var lastAuthHeaderForApiHost: String? = null
            var lastAuthHeaderForCdnHost: String? = null
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val url = req.url.toString()
                    when {
                        url.contains("cdn.example.com/sheet.pdf") -> {
                            lastAuthHeaderForCdnHost = req.header("Authorization")
                            okhttp3.Response.Builder()
                                .code(200)
                                .message("OK")
                                .request(req)
                                .protocol(okhttp3.Protocol.HTTP_1_1)
                                .body(pdfBytes.toResponseBody("application/pdf".toMediaType()))
                                .build()
                        }
                        url.contains("api.sparkingpathshala.in/api/hw/11/file") -> {
                            lastAuthHeaderForApiHost = req.header("Authorization")
                            val json = """{"image_data":"data:application\/pdf;base64,$pdfB64"}"""
                            okhttp3.Response.Builder()
                                .code(200)
                                .message("OK")
                                .request(req)
                                .protocol(okhttp3.Protocol.HTTP_1_1)
                                .body(json.toResponseBody("application/json".toMediaType()))
                                .build()
                        }
                        url.contains("api.sparkingpathshala.in/api/hw/12/file") -> {
                            okhttp3.Response.Builder()
                                .code(200)
                                .message("OK")
                                .request(req)
                                .protocol(okhttp3.Protocol.HTTP_1_1)
                                .body("<!DOCTYPE html><html><body>Login</body></html>".toResponseBody("text/html".toMediaType()))
                                .build()
                        }
                        else -> okhttp3.Response.Builder()
                            .code(404)
                            .message("Not Found")
                            .request(req)
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .body("Not found".toResponseBody("text/plain".toMediaType()))
                            .build()
                    }
                }
                .build()

            val fakeApi = object : RepositoryTest.FakeApiService() {
                override suspend fun login(request: LoginRequest): AuthResponse =
                    AuthResponse("tok_hw", UserInfo("stu_hw", "Student HW", request.email, "Class 10", "student", "approved"))

                override suspend fun getStudentHomework(token: String, page: Int?, limit: Int?, updatedAfter: String?): StudentHomeworkResponse {
                    return StudentHomeworkResponse(
                        studentClass = "Class 10",
                        homework = listOf(
                            RemoteHomeworkItem(8, "Class 10", "Maths", "Algebra", "Solve Ex 1", "hw_8.pdf", "data:application/pdf;base64,$pdfB64"),
                            RemoteHomeworkItem(9, "Class 10", "Physics", "Optics", "Read notes", "notes_no_ext", pdfB64),
                            RemoteHomeworkItem(10, "Class 10", "Biology", "Cell", "Draw diagram", "cell.png", pngB64),
                            RemoteHomeworkItem(11, "Class 10", "Chemistry", "Acids", "Lab sheet", "sheet.pdf", "/api/hw/11/file"),
                            RemoteHomeworkItem(12, "Class 10", "History", "Mughal", "Broken HTML", "broken.pdf", "https://api.sparkingpathshala.in/api/hw/12/file"),
                            RemoteHomeworkItem(13, "Class 10", "English", "Essay", "Missing data", "missing.pdf", null),
                            RemoteHomeworkItem(14, "Class 10", "Hindi", "Grammar", "Write 10 sentences", null, null),
                            RemoteHomeworkItem(15, "Class 10", "Maths", "CDN PDF", "CDN attachment", "cdn.pdf", "https://cdn.example.com/sheet.pdf")
                        )
                    )
                }
            }

            val repo = AppRepositoryImpl(mockDb, fakeApi, client, mockContext)
            assertTrue(repo.login("hw@school.in", "pw").isSuccess)
            assertTrue(repo.syncHomework().isSuccess)

            // 1. Data URL PDF downloads valid PDF bytes
            assertTrue(repo.downloadHomework(mockContext, "8").isSuccess)
            val hw8 = homeworkDao.getHomeworkById("stu_hw", "8")!!
            assertTrue(hw8.isDownloaded)
            assertEquals("PDF", hw8.fileType)
            assertTrue(hw8.localPath.endsWith("hw_8.pdf"))
            assertArrayEquals(pdfBytes, File(hw8.localPath).readBytes())
            assertTrue(FileUtils.isValidAttachmentFile(File(hw8.localPath), "PDF"))

            // 2. Raw Base64 PDF without extension or data: prefix still detects PDF and decodes valid bytes
            assertTrue(repo.downloadHomework(mockContext, "9").isSuccess)
            val hw9 = homeworkDao.getHomeworkById("stu_hw", "9")!!
            assertEquals("PDF", hw9.fileType)
            assertTrue(hw9.localPath.endsWith("hw_9.pdf"))
            assertArrayEquals(pdfBytes, File(hw9.localPath).readBytes())

            // 3. Raw Base64 PNG saves .png with IMAGE type
            assertTrue(repo.downloadHomework(mockContext, "10").isSuccess)
            val hw10 = homeworkDao.getHomeworkById("stu_hw", "10")!!
            assertEquals("IMAGE", hw10.fileType)
            assertTrue(hw10.localPath.endsWith("hw_10.png"))
            assertArrayEquals(pngBytes, File(hw10.localPath).readBytes())

            // 4. Relative API URL receives Authorization header and unwraps JSON image_data Base64
            assertTrue(repo.downloadHomework(mockContext, "11").isSuccess)
            val hw11 = homeworkDao.getHomeworkById("stu_hw", "11")!!
            assertEquals("Bearer tok_hw", lastAuthHeaderForApiHost)
            assertArrayEquals(pdfBytes, File(hw11.localPath).readBytes())

            // 5. External CDN URL does NOT receive Authorization header
            assertTrue(repo.downloadHomework(mockContext, "15").isSuccess)
            assertNull(lastAuthHeaderForCdnHost)
            assertArrayEquals(pdfBytes, File(homeworkDao.getHomeworkById("stu_hw", "15")!!.localPath).readBytes())

            // 6. HTML error page must fail cleanly rather than saving HTML as hw_12.pdf
            assertTrue(repo.downloadHomework(mockContext, "12").isFailure)
            assertFalse(homeworkDao.getHomeworkById("stu_hw", "12")!!.isDownloaded)

            // 7. Missing imageData with .pdf imageName must fail cleanly rather than writing filename text into hw_13.pdf
            assertTrue(repo.downloadHomework(mockContext, "13").isFailure)
            assertFalse(homeworkDao.getHomeworkById("stu_hw", "13")!!.isDownloaded)

            // 8. Text-only homework saves .txt instructions
            assertTrue(repo.downloadHomework(mockContext, "14").isSuccess)
            val hw14 = homeworkDao.getHomeworkById("stu_hw", "14")!!
            assertEquals("TEXT", hw14.fileType)
            assertTrue(hw14.localPath.endsWith("hw_14.txt"))
            assertTrue(File(hw14.localPath).readText().contains("Write 10 sentences"))

            // 9. Re-sync preserves valid hw_8 download and invalidates corrupted hw_9 file
            File(hw9.localPath).writeText("notes_no_ext")
            assertFalse(FileUtils.isValidAttachmentFile(File(hw9.localPath), "PDF"))
            assertTrue(repo.syncHomework().isSuccess)
            assertTrue("Valid downloaded PDF must remain downloaded after sync", homeworkDao.getHomeworkById("stu_hw", "8")!!.isDownloaded)
            assertFalse("Corrupted cached PDF must be invalidated on sync", homeworkDao.getHomeworkById("stu_hw", "9")!!.isDownloaded)
        } finally {
            tempFilesDir.deleteRecursively()
        }
    }
}
