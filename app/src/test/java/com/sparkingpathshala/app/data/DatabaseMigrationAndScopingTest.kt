package com.sparkingpathshala.app.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.data.remote.*
import com.sparkingpathshala.app.data.repository.AppRepositoryImpl
import com.sparkingpathshala.app.security.SecurityUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.File
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Statement

class DatabaseMigrationAndScopingTest {

    /**
     * SupportSQLiteDatabase bridge backed by a real SQLite 3 JDBC connection
     * to execute Room migrations against real SQLite DDL and data.
     */
    private fun jdbcSupportSqliteDb(conn: Connection): SupportSQLiteDatabase {
        return java.lang.reflect.Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            when (method.name) {
                "execSQL" -> {
                    val sql = args[0] as String
                    conn.createStatement().use { st -> st.execute(sql) }
                    Unit
                }
                "isOpen" -> !conn.isClosed
                "close" -> { conn.close(); Unit }
                else -> throw UnsupportedOperationException("Unexpected method: ${method.name}")
            }
        } as SupportSQLiteDatabase
    }

    private fun resolveSchemaDir(): File {
        val candidates = listOf(
            File("schemas/com.sparkingpathshala.app.data.local.AppDatabase"),
            File("app/schemas/com.sparkingpathshala.app.data.local.AppDatabase")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate Room schemas directory from ${File(".").absolutePath}")
    }

    private fun seedV12SchemaAndSampleData(stmt: Statement, schema12: JsonObject) {
        val entities12 = schema12.getAsJsonObject("database").getAsJsonArray("entities")
        for (el in entities12) {
            val entity = el.asJsonObject
            val tableName = entity.get("tableName").asString
            val createSql = entity.get("createSql").asString.replace("\${TABLE_NAME}", tableName)
            stmt.execute(createSql)
            val indices = entity.getAsJsonArray("indices")
            if (indices != null) {
                for (idxEl in indices) {
                    val idxSql = idxEl.asJsonObject.get("createSql").asString.replace("\${TABLE_NAME}", tableName)
                    stmt.execute(idxSql)
                }
            }
        }

        stmt.execute("INSERT INTO users VALUES ('student_a','Aarav','a@test.com','SP-1','Class 10','v3:tok','student',1000)")
        stmt.execute("INSERT INTO attendance VALUES ('2026-11-29',1,'Present')")
        stmt.execute("INSERT INTO fees VALUES ('fee_1','Nov Fee',2500.0,'2026-11-10',1,'2026-11-05','UTR1','Paid','Nov',2500.0,0.0,'','UPI')")
        stmt.execute("INSERT INTO results VALUES ('res_1','Physics',45.0,50.0,'Evaluation','2026-11-15')")
        stmt.execute("INSERT INTO study_materials VALUES ('mat_1','Optics','desc','Physics','url','/tmp/a.pdf',1,'Class 10','notes','active',NULL)")
        stmt.execute("INSERT INTO quizzes VALUES ('quiz_1','Optics Quiz','desc','Physics',5,'Class 10',0,NULL,5)")
        stmt.execute("INSERT INTO questions VALUES ('q_1','quiz_1','Q?','A','B','C','D',1,'Exp')")
        stmt.execute("INSERT INTO homework VALUES ('hw_1','HW 1','Solve','Math','Class 10',NULL,NULL,'','PDF','/tmp/hw.pdf',1,1000,'2026-11-30',20)")
        stmt.execute("INSERT INTO notifications VALUES ('n_1','student','All',NULL,'Hi','Body','GENERAL',1000,0,NULL,'NORMAL')")
        stmt.execute("INSERT INTO guest_telemetry VALUES ('gt_1','g1','Pixel','p','India','1.2.3.4',1000,2000,5)")
    }

    private fun assertSchemaMatches(stmt: Statement, schemaJson: JsonObject) {
        val entities = schemaJson.getAsJsonObject("database").getAsJsonArray("entities")
        for (el in entities) {
            val entity = el.asJsonObject
            val tableName = entity.get("tableName").asString

            val actualCols = mutableMapOf<String, Pair<String, Int>>()
            val actualPkCols = mutableListOf<Pair<Int, String>>()
            stmt.executeQuery("PRAGMA table_info(`$tableName`)").use { rs ->
                while (rs.next()) {
                    val name = rs.getString("name")
                    val type = rs.getString("type")
                    val notNull = rs.getInt("notnull")
                    val pk = rs.getInt("pk")
                    actualCols[name] = type to notNull
                    if (pk > 0) actualPkCols.add(pk to name)
                }
            }
            val expectedFields = entity.getAsJsonArray("fields")
            assertEquals("Column count mismatch on $tableName", expectedFields.size(), actualCols.size)
            for (fEl in expectedFields) {
                val f = fEl.asJsonObject
                val colName = f.get("columnName").asString
                val affinity = f.get("affinity").asString
                val notNull = if (f.get("notNull")?.asBoolean == true) 1 else 0
                val actual = actualCols[colName]
                assertNotNull("Missing column $tableName.$colName", actual)
                assertEquals("Type mismatch on $tableName.$colName", affinity, actual!!.first)
                assertEquals("NotNull mismatch on $tableName.$colName", notNull, actual.second)
            }

            val expectedPk = entity.getAsJsonObject("primaryKey").getAsJsonArray("columnNames").map { it.asString }
            val actualPkSorted = actualPkCols.sortedBy { it.first }.map { it.second }
            assertEquals("Primary key mismatch on $tableName", expectedPk, actualPkSorted)

            val actualIndices = mutableSetOf<String>()
            stmt.executeQuery("PRAGMA index_list(`$tableName`)").use { rs ->
                while (rs.next()) {
                    val idxName = rs.getString("name")
                    if (!idxName.startsWith("sqlite_autoindex")) {
                        actualIndices.add(idxName)
                    }
                }
            }
            val expectedIndices = (entity.getAsJsonArray("indices")?.map { it.asJsonObject.get("name").asString } ?: emptyList()).toSet()
            assertEquals("Index set mismatch on $tableName", expectedIndices, actualIndices)
        }
    }

    @Test
    fun migration12To13_preservesUserDataAddsCompositeKeysAndMatchesSchema13() {
        val schemaDir = resolveSchemaDir()
        val schema12 = JsonParser.parseString(File(schemaDir, "12.json").readText()).asJsonObject
        val schema13 = JsonParser.parseString(File(schemaDir, "13.json").readText()).asJsonObject

        DriverManager.getConnection("jdbc:sqlite::memory:").use { conn ->
            val stmt = conn.createStatement()
            seedV12SchemaAndSampleData(stmt, schema12)

            AppDatabase.MIGRATION_12_13.migrate(jdbcSupportSqliteDb(conn))

            stmt.executeQuery("SELECT userId, isPresent FROM attendance WHERE date='2026-11-29'").use { rs ->
                assertTrue(rs.next())
                assertEquals("student_a", rs.getString("userId"))
                assertEquals(1, rs.getInt("isPresent"))
            }
            stmt.executeQuery("SELECT userId, localPath FROM study_materials WHERE id='mat_1'").use { rs ->
                assertTrue(rs.next())
                assertEquals("student_a", rs.getString("userId"))
                assertEquals("/tmp/a.pdf", rs.getString("localPath"))
            }
            stmt.executeQuery("SELECT COUNT(*) FROM guest_telemetry").use { rs ->
                assertTrue(rs.next())
                assertEquals("Legacy unconsented guest telemetry must be purged", 0, rs.getInt(1))
            }

            stmt.execute("INSERT INTO attendance (date, isPresent, remarks, userId) VALUES ('2026-11-29', 0, 'Absent', 'student_b')")
            stmt.execute("INSERT INTO study_materials (id, title, description, subject, fileUrl, localPath, isDownloaded, classLevel, category, status, allowedEmails, userId) VALUES ('mat_1', 'Optics', 'd', 'Physics', 'u', '', 0, 'Class 10', 'notes', 'active', NULL, 'student_b')")

            stmt.executeQuery("SELECT COUNT(*) FROM attendance").use { rs ->
                assertTrue(rs.next())
                assertEquals(2, rs.getInt(1))
            }

            assertSchemaMatches(stmt, schema13)
        }
    }

    @Test
    fun migration13To14_dropsGuestTelemetryTableAndMatchesSchema14() {
        val schemaDir = resolveSchemaDir()
        val schema12 = JsonParser.parseString(File(schemaDir, "12.json").readText()).asJsonObject
        val schema14 = JsonParser.parseString(File(schemaDir, "14.json").readText()).asJsonObject

        DriverManager.getConnection("jdbc:sqlite::memory:").use { conn ->
            val stmt = conn.createStatement()
            seedV12SchemaAndSampleData(stmt, schema12)
            val sqliteDb = jdbcSupportSqliteDb(conn)
            AppDatabase.MIGRATION_12_13.migrate(sqliteDb)
            AppDatabase.MIGRATION_13_14.migrate(sqliteDb)

            stmt.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='guest_telemetry'").use { rs ->
                assertFalse("v14 must drop obsolete guest_telemetry table", rs.next())
            }
            stmt.executeQuery("SELECT COUNT(*) FROM users WHERE id='student_a'").use { rs ->
                assertTrue(rs.next())
                assertEquals(1, rs.getInt(1))
            }

            assertSchemaMatches(stmt, schema14)
        }
    }

    @Test
    fun migration14To15_addsCompositeIndexesAndMatchesSchema15() {
        val schemaDir = resolveSchemaDir()
        val schema12 = JsonParser.parseString(File(schemaDir, "12.json").readText()).asJsonObject
        val schema15 = JsonParser.parseString(File(schemaDir, "15.json").readText()).asJsonObject

        DriverManager.getConnection("jdbc:sqlite::memory:").use { conn ->
            val stmt = conn.createStatement()
            seedV12SchemaAndSampleData(stmt, schema12)
            val sqliteDb = jdbcSupportSqliteDb(conn)
            AppDatabase.MIGRATION_12_13.migrate(sqliteDb)
            AppDatabase.MIGRATION_13_14.migrate(sqliteDb)
            AppDatabase.MIGRATION_14_15.migrate(sqliteDb)

            assertSchemaMatches(stmt, schema15)
        }
    }

    @Test
    fun userScoping_isolatesDownloadsAndAcademicRecordsBetweenSiblingsOnSharedDevice() = runBlocking {
        val tempFilesDir = Files.createTempDirectory("shared_device_files").toFile()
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
            val feeDao = object : FeeDao {
                val fees = mutableListOf<FeeEntity>()
                override fun getFeesFlow(userId: String) = kotlinx.coroutines.flow.flowOf(fees.filter { it.userId == userId })
                override suspend fun insertFees(fees: List<FeeEntity>) { this.fees.addAll(fees) }
                override suspend fun clearFeesForUser(userId: String) { fees.removeAll { it.userId == userId } }
                override suspend fun clearFees() { fees.clear() }
            }

            val mockDb = mock(AppDatabase::class.java)
            `when`(mockDb.userDao()).thenReturn(userDao)
            `when`(mockDb.studyMaterialDao()).thenReturn(materialDao)
            `when`(mockDb.feeDao()).thenReturn(feeDao)
            `when`(mockDb.resultDao()).thenReturn(mock(ResultDao::class.java))
            `when`(mockDb.attendanceDao()).thenReturn(RepositoryTest.FakeAttendanceDao())
            `when`(mockDb.quizDao()).thenReturn(RepositoryTest.FakeQuizDao())
            `when`(mockDb.questionDao()).thenReturn(RepositoryTest.FakeQuestionDao())
            `when`(mockDb.homeworkDao()).thenReturn(RepositoryTest.FakeHomeworkDao())
            `when`(mockDb.notificationDao()).thenReturn(RepositoryTest.FakeNotificationDao())

            val fakeApi = object : RepositoryTest.FakeApiService() {
                override suspend fun login(request: LoginRequest): AuthResponse {
                    return if (request.email == "sibling_a@test.com") {
                        AuthResponse("tok_a", UserInfo("sib_a", "Sibling A", request.email, "Class 10", "student", "approved"))
                    } else {
                        AuthResponse("tok_b", UserInfo("sib_b", "Sibling B", request.email, "Class 6", "student", "approved"))
                    }
                }
                override suspend fun getLibraryResources(token: String, category: String, page: Int?, limit: Int?): LibraryResourcesResponse {
                    return if (category == "premium-material" && token.contains("tok_a")) {
                        LibraryResourcesResponse(listOf(
                            LibraryResourceResponse("mat_premium", "JEE Secret Notes", "premium-material", "Class 10", "Physics", "jee.pdf", "1MB", null, "active", "sibling_a@test.com")
                        ))
                    } else {
                        LibraryResourcesResponse(emptyList())
                    }
                }
            }

            val repo = AppRepositoryImpl(mockDb, fakeApi, OkHttpClient(), mockContext)

            // Sibling A logs in, syncs, downloads premium PDF
            assertTrue(repo.login("sibling_a@test.com", "pw").isSuccess)
            assertTrue(repo.syncStudyMaterials().isSuccess)
            assertTrue(repo.downloadMaterial(mockContext, "mat_premium").isSuccess)

            val sibAMaterials = repo.getStudyMaterials().first()
            assertEquals(1, sibAMaterials.size)
            assertTrue(sibAMaterials[0].isDownloaded)
            assertTrue(sibAMaterials[0].localPath.contains("users/sib_a/downloads"))
            assertTrue(File(sibAMaterials[0].localPath).exists())

            // Sibling A logs out -> active flow empties
            repo.logout()
            assertTrue(repo.getStudyMaterials().first().isEmpty())

            // Sibling B logs in -> NEVER sees Sibling A's downloaded premium PDF
            assertTrue(repo.login("sibling_b@test.com", "pw").isSuccess)
            val sibBMaterials = repo.getStudyMaterials().first()
            assertTrue("Sibling B must not see Sibling A's downloaded materials", sibBMaterials.isEmpty())

            // Sibling A logs back in -> still owns their offline file, and deleteAccount purges it
            repo.logout()
            assertTrue(repo.login("sibling_a@test.com", "pw").isSuccess)
            assertEquals(1, repo.getStudyMaterials().first().size)
            val savedPath = repo.getStudyMaterials().first()[0].localPath
            assertTrue(repo.deleteAccount().isSuccess)
            assertFalse("Account deletion must remove user-scoped files from disk", File(savedPath).exists())
        } finally {
            tempFilesDir.deleteRecursively()
        }
    }
}
