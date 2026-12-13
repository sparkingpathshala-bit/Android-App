package com.sparkingpathshala.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfRenderer
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sparkingpathshala.app.data.local.AppDatabase
import com.sparkingpathshala.app.data.local.UserEntity
import com.sparkingpathshala.app.data.remote.ApiService
import com.sparkingpathshala.app.data.repository.AppRepositoryImpl
import com.sparkingpathshala.app.security.SecurityUtils
import com.sparkingpathshala.app.ui.homework.openHomeworkFile
import com.sparkingpathshala.app.utils.FileUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File

@RunWith(AndroidJUnit4::class)
class HomeworkDownloadFlowTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: AppRepositoryImpl

    // Minimal valid 1-page PDF document (612x792 pt) parseable by Android PdfRenderer (PDFium)
    private val samplePdfBytes: ByteArray by lazy {
        val obj1 = "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"
        val obj2 = "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n"
        val obj3 = "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] >>\nendobj\n"
        val header = "%PDF-1.4\n"
        val off1 = header.length
        val off2 = off1 + obj1.length
        val off3 = off2 + obj2.length
        val xrefOffset = off3 + obj3.length
        val pdf = buildString {
            append(header)
            append(obj1)
            append(obj2)
            append(obj3)
            append("xref\n0 4\n")
            append("0000000000 65535 f \n")
            append("%010d 00000 n \n".format(off1))
            append("%010d 00000 n \n".format(off2))
            append("%010d 00000 n \n".format(off3))
            append("trailer\n<< /Size 4 /Root 1 0 R >>\nstartxref\n")
            append(xrefOffset)
            append("\n%%EOF\n")
        }
        pdf.toByteArray(Charsets.US_ASCII)
    }

    private val samplePngBytes = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val pdfBase64 = Base64.encodeToString(samplePdfBytes, Base64.NO_WRAP)
        val pngBase64 = Base64.encodeToString(samplePngBytes, Base64.NO_WRAP)

        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val json = when {
                    path.endsWith("/api/student/homework") -> """
                        {
                          "studentClass": "Class 10",
                          "homework": [
                            {
                              "id": 8,
                              "class": "Class 10",
                              "subject": "Mathematics",
                              "topic": "Quadratic Equations",
                              "question_text": "Solve worksheet questions 1 to 10",
                              "image_name": "hw_8.pdf",
                              "image_data": "data:application/pdf;base64,$pdfBase64",
                              "assigned_date": "2026-12-12"
                            },
                            {
                              "id": 9,
                              "class": "Class 10",
                              "subject": "Physics",
                              "topic": "Optics Notes",
                              "question_text": "Read attached PDF",
                              "image_name": "optics_notes",
                              "image_data": "$pdfBase64",
                              "assigned_date": "2026-12-12"
                            },
                            {
                              "id": 10,
                              "class": "Class 10",
                              "subject": "Biology",
                              "topic": "Cell Diagram",
                              "question_text": "Label the diagram",
                              "image_name": "cell.png",
                              "image_data": "$pngBase64",
                              "assigned_date": "2026-12-12"
                            },
                            {
                              "id": 13,
                              "class": "Class 10",
                              "subject": "English",
                              "topic": "Essay",
                              "question_text": "Missing payload",
                              "image_name": "missing.pdf",
                              "image_data": null,
                              "assigned_date": "2026-12-12"
                            }
                          ]
                        }
                    """.trimIndent()
                    path.endsWith("/api/notifications") -> """{"notifications":[],"unreadCount":0}"""
                    else -> """{"message":"ok"}"""
                }
                Response.Builder()
                    .code(200)
                    .message("OK")
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .body(json.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val api = Retrofit.Builder()
            .baseUrl("https://api.sparkingpathshala.in/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)

        repository = AppRepositoryImpl(db, api, okHttpClient, context)

        runBlocking {
            val encryptedToken = SecurityUtils.encrypt("emulator_test_token")
            db.userDao().insertUser(
                UserEntity(
                    id = "emu_stu_1",
                    name = "Emulator Student",
                    email = "student@sparkingpathshala.in",
                    rollNo = "SP-10",
                    classLevel = "Class 10",
                    token = encryptedToken,
                    role = "student",
                    loginTimestamp = System.currentTimeMillis()
                )
            )
            File(context.filesDir, "users/emu_stu_1").deleteRecursively()
        }
    }

    @After
    fun tearDown() {
        File(context.filesDir, "users/emu_stu_1").deleteRecursively()
        db.close()
    }

    @Test
    fun portalHomeworkSyncDownloadAndNativePdfRendererOnEmulator() = runBlocking {
        // 1. Sync homework from mocked portal API
        assertTrue(repository.syncHomework().isSuccess)

        // 2. Download hw_8 (data URL PDF) and verify with Android PdfRenderer via FileProvider
        assertTrue(repository.downloadHomework(context, "8").isSuccess)
        val hw8 = db.homeworkDao().getHomeworkById("emu_stu_1", "8")
        assertNotNull(hw8)
        assertTrue(hw8!!.isDownloaded)
        assertEquals("PDF", hw8.fileType)

        val hw8File = File(hw8.localPath)
        assertTrue("hw_8.pdf must exist on emulator", hw8File.exists() && hw8File.name == "hw_8.pdf")
        assertTrue("hw_8.pdf must pass magic-byte validation", FileUtils.isValidAttachmentFile(hw8File, "PDF"))
        assertArrayEquals(samplePdfBytes, hw8File.readBytes())

        val hw8Uri = FileProvider.getUriForFile(context, "com.sparkingpathshala.app.fileprovider", hw8File)
        val pfd8 = context.contentResolver.openFileDescriptor(hw8Uri, "r")
        assertNotNull("FileProvider must open ParcelFileDescriptor for hw_8.pdf", pfd8)
        pfd8!!.use { fd ->
            PdfRenderer(fd).use { renderer ->
                assertEquals("Native Android PdfRenderer must parse 1 page from hw_8.pdf", 1, renderer.pageCount)
                renderer.openPage(0).use { page ->
                    assertEquals(612, page.width)
                    assertEquals(792, page.height)
                }
            }
        }

        // 3. Download hw_9 (raw Base64 PDF without .pdf extension in image_name)
        assertTrue(repository.downloadHomework(context, "9").isSuccess)
        val hw9 = db.homeworkDao().getHomeworkById("emu_stu_1", "9")!!
        assertEquals("PDF", hw9.fileType)
        val hw9File = File(hw9.localPath)
        assertTrue(hw9File.name.endsWith(".pdf"))
        val hw9Uri = FileProvider.getUriForFile(context, "com.sparkingpathshala.app.fileprovider", hw9File)
        context.contentResolver.openFileDescriptor(hw9Uri, "r")!!.use { fd ->
            PdfRenderer(fd).use { renderer ->
                assertEquals(1, renderer.pageCount)
            }
        }

        // 4. Download hw_10 (raw Base64 PNG)
        assertTrue(repository.downloadHomework(context, "10").isSuccess)
        val hw10 = db.homeworkDao().getHomeworkById("emu_stu_1", "10")!!
        assertEquals("IMAGE", hw10.fileType)
        assertTrue(File(hw10.localPath).name.endsWith(".png"))
        assertArrayEquals(samplePngBytes, File(hw10.localPath).readBytes())

        // 5. Missing image_data must fail cleanly rather than writing filename text into hw_13.pdf
        assertTrue(repository.downloadHomework(context, "13").isFailure)
        assertFalse(db.homeworkDao().getHomeworkById("emu_stu_1", "13")!!.isDownloaded)

        // 6. Verify openHomeworkFile accepts valid PDF and rejects legacy corrupted text-in-PDF
        var openedValid = false
        var openedCorrupt = true
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            openedValid = openHomeworkFile(context, hw8.localPath, hw8.fileType)
        }
        assertTrue("openHomeworkFile must accept valid PDF", openedValid)

        // Simulate legacy corrupted hw_8.pdf (filename written as plain text)
        hw8File.writeText("hw_8.pdf")
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            openedCorrupt = openHomeworkFile(context, hw8.localPath, hw8.fileType)
        }
        assertFalse("openHomeworkFile must reject corrupted hw_8.pdf", openedCorrupt)

        // 7. Re-sync must detect corrupted hw_8.pdf and reset isDownloaded so user can re-download
        assertTrue(repository.syncHomework().isSuccess)
        val healed = repository.getAllHomework().first().first { it.id == "8" }
        assertFalse("Re-sync must clear corrupted download state", healed.isDownloaded)

        // Verify chooser intent target resolves cleanly
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(hw8Uri, "application/pdf")
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        assertNotNull(viewIntent.type)
    }
}
