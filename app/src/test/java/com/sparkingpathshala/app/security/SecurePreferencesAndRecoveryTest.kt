package com.sparkingpathshala.app.security

import android.content.Context
import android.content.SharedPreferences
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.data.remote.ApiService
import com.sparkingpathshala.app.data.repository.AppRepositoryImpl
import com.sparkingpathshala.app.security.SecurePreferencesStore
import com.sparkingpathshala.app.security.SecurityUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.io.File
import java.nio.file.Files

class SecurePreferencesAndRecoveryTest {

    @Test
    fun aesGcm_rejectsTamperedPlaintextAndLegacyTokens() {
        val secret = "header.payload.signature"
        val encrypted1 = SecurityUtils.encrypt(secret)
        val encrypted2 = SecurityUtils.encrypt(secret)
        assertTrue(encrypted1.startsWith("v3:"))
        assertTrue(encrypted2.startsWith("v3:"))
        assertFalse("Cipher must generate a fresh random IV per call", encrypted1 == encrypted2)
        assertEquals(secret, SecurityUtils.decrypt(encrypted1))
        assertEquals(secret, SecurityUtils.decrypt(encrypted2))

        // Tamper ciphertext byte
        val raw = java.util.Base64.getDecoder().decode(encrypted1.substringAfter("v3:"))
        raw[raw.size - 1] = (raw[raw.size - 1].toInt() xor 0xFF).toByte()
        val tampered = "v3:" + java.util.Base64.getEncoder().encodeToString(raw)

        assertEquals("", SecurityUtils.decrypt(tampered))
        assertEquals("", SecurityUtils.decrypt("raw_plaintext_token"))
        assertEquals("", SecurityUtils.decrypt("v2:AAAA"))
        assertEquals("", SecurityUtils.decrypt("v3:short"))
    }

    @Test
    fun securePreferencesStore_encryptsWithTinkAndRecoversFromCorruption() = runBlocking {
        AeadConfig.register()
        val tempDir = Files.createTempDirectory("datastore_tink_test").toFile()
        val dsFile = File(tempDir, "sparking_secure_prefs.preferences_pb")
        try {
            var activeAead = KeysetHandle.newBuilder()
                .addEntry(KeysetHandle.generateEntryFromParameters(PredefinedAeadParameters.AES256_GCM).withRandomId().makePrimary())
                .build()
                .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
            var corruptionCallbackTriggered = false

            val store = SecurePreferencesStore(
                dataStoreFileProvider = { dsFile },
                aeadProvider = { activeAead },
                onKeysetCorrupted = { corruptionCallbackTriggered = true }
            )

            store.putInt("version_code", 33)
            assertEquals(33, store.getInt("version_code", -1))

            val (pass1, regen1) = store.getOrCreateDatabasePassphrase()
            assertEquals(32, pass1.size)
            assertFalse(regen1)

            // Verify raw DataStore file on disk does NOT contain plaintext value
            val diskBytes = dsFile.readBytes().toString(Charsets.UTF_8)
            assertFalse(diskBytes.contains(java.util.Base64.getEncoder().encodeToString(pass1)))

            // Re-reading returns identical passphrase
            val (pass2, regen2) = store.getOrCreateDatabasePassphrase()
            assertArrayEquals(pass1, pass2)
            assertFalse(regen2)

            // Simulate OEM KeyStore key rotation/corruption (AEADBadTagException)
            activeAead = KeysetHandle.newBuilder()
                .addEntry(KeysetHandle.generateEntryFromParameters(PredefinedAeadParameters.AES256_GCM).withRandomId().makePrimary())
                .build()
                .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
            store.invalidateAeadForTesting()

            val readAfterCorruption = store.getString("version_code")
            assertNull("Corrupted ciphertext must fail closed and return null", readAfterCorruption)
            assertTrue("Corruption recovery callback must execute", corruptionCallbackTriggered)

            // Store remains usable after deterministic reset
            store.putInt("version_code", 34)
            assertEquals(34, store.getInt("version_code", -1))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun databaseEncryptionHelper_detectsPlaintextSqliteHeaderOnly() {
        val plaintextHeader = "SQLite format 3\u0000more_bytes".toByteArray(Charsets.US_ASCII)
        val encryptedHeader = ByteArray(32) { it.toByte() }
        val shortHeader = "SQLite".toByteArray(Charsets.US_ASCII)

        assertTrue(DatabaseEncryptionHelper.isPlaintextSqliteHeader(plaintextHeader))
        assertFalse(DatabaseEncryptionHelper.isPlaintextSqliteHeader(encryptedHeader))
        assertFalse(DatabaseEncryptionHelper.isPlaintextSqliteHeader(shortHeader))
    }

    @Test
    fun repositoryGetUser_rejectsLegacyTokenAndTriggersLogout() = runBlocking {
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

        val legacyUser = UserEntity(
            id = "u1",
            name = "Student",
            email = "s@test.com",
            rollNo = "SP-1",
            classLevel = "Class 10",
            token = "v2:legacy_cbc_ciphertext",
            role = "student",
            loginTimestamp = System.currentTimeMillis()
        )
        `when`(userDao.getUserFlow()).thenReturn(flowOf(legacyUser))

        val repo = AppRepositoryImpl(mockDb, mock(ApiService::class.java), OkHttpClient())
        val emitted = repo.getUser().first()

        assertNull("Legacy v2/ECB tokens must invalidate session and emit null", emitted)
        // Give repositoryScope.launch a brief moment to invoke logout
        kotlinx.coroutines.delay(50)
        verify(userDao).clearUser()
    }

    @Test
    fun recoverOrPrepareDatabaseFile_deletesUnreadableDbAndClearsSessionAndCaches() {
        val tempRoot = Files.createTempDirectory("db_recovery_test").toFile()
        try {
            val cacheDir = File(tempRoot, "cache").apply { mkdirs() }
            val httpCacheDir = File(cacheDir, "http_cache").apply { mkdirs() }
            val cachedBlob = File(httpCacheDir, "cached_entry").apply { writeText("stale") }
            val dbFile = File(tempRoot, "sparking_pathshala.db").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val walFile = File(tempRoot, "sparking_pathshala.db-wal").apply { writeBytes(byteArrayOf(5, 6)) }

            val appPrefs = mock(SharedPreferences::class.java)
            val appEditor = mock(SharedPreferences.Editor::class.java)
            `when`(appPrefs.edit()).thenReturn(appEditor)
            `when`(appEditor.putBoolean("is_logged_in", false)).thenReturn(appEditor)

            val recPrefs = mock(SharedPreferences::class.java)
            val recEditor = mock(SharedPreferences.Editor::class.java)
            `when`(recPrefs.edit()).thenReturn(recEditor)
            `when`(recEditor.putBoolean("db_recovery_pending", false)).thenReturn(recEditor)

            val mockContext = mock(Context::class.java)
            `when`(mockContext.cacheDir).thenReturn(cacheDir)
            `when`(mockContext.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)).thenReturn(appPrefs)
            `when`(mockContext.getSharedPreferences("sparking_recovery_prefs", Context.MODE_PRIVATE)).thenReturn(recPrefs)

            val recovered = DatabaseEncryptionHelper.recoverOrPrepareDatabaseFile(
                context = mockContext,
                dbFile = dbFile,
                passphrase = ByteArray(32),
                keyWasRegenerated = false,
                canDecryptDb = { _, _ -> false }
            )

            assertTrue("Unreadable encrypted DB must trigger recovery", recovered)
            assertFalse(dbFile.exists())
            assertFalse(walFile.exists())
            assertFalse(cachedBlob.exists())
            verify(appEditor).putBoolean("is_logged_in", false)
            verify(appEditor).apply()
            verify(recEditor).putBoolean("db_recovery_pending", false)
            verify(recEditor).apply()
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
