package com.sparkingpathshala.app.data.local

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users LIMIT 1")
    fun getUserFlow(): Flow<UserEntity?>

    @Query("SELECT * FROM users LIMIT 1")
    suspend fun getUserDirect(): UserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserEntity)

    @Query("DELETE FROM users")
    suspend fun clearUser()
}

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendance WHERE userId = :userId ORDER BY date DESC")
    fun getAttendanceFlow(userId: String): Flow<List<AttendanceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendance(attendance: List<AttendanceEntity>)

    @Query("DELETE FROM attendance WHERE userId = :userId")
    suspend fun clearAttendanceForUser(userId: String)

    @Query("DELETE FROM attendance")
    suspend fun clearAttendance()

    @Transaction
    suspend fun replaceAllAttendance(userId: String, attendance: List<AttendanceEntity>) {
        clearAttendanceForUser(userId)
        insertAttendance(attendance.map { it.copy(userId = userId) })
    }
}

@Dao
interface FeeDao {
    @Query("SELECT * FROM fees WHERE userId = :userId ORDER BY dueDate ASC")
    fun getFeesFlow(userId: String): Flow<List<FeeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFees(fees: List<FeeEntity>)

    @Query("DELETE FROM fees WHERE userId = :userId")
    suspend fun clearFeesForUser(userId: String)

    @Query("DELETE FROM fees")
    suspend fun clearFees()

    @Transaction
    suspend fun replaceAllFees(userId: String, fees: List<FeeEntity>) {
        clearFeesForUser(userId)
        insertFees(fees.map { it.copy(userId = userId) })
    }
}

@Dao
interface ResultDao {
    @Query("SELECT * FROM results WHERE userId = :userId ORDER BY date DESC")
    fun getResultsFlow(userId: String): Flow<List<ResultEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResults(results: List<ResultEntity>)

    @Query("DELETE FROM results WHERE userId = :userId")
    suspend fun clearResultsForUser(userId: String)

    @Query("DELETE FROM results")
    suspend fun clearResults()

    @Transaction
    suspend fun replaceAllResults(userId: String, results: List<ResultEntity>) {
        clearResultsForUser(userId)
        insertResults(results.map { it.copy(userId = userId) })
    }
}

@Dao
interface StudyMaterialDao {
    @Query("SELECT * FROM study_materials WHERE userId = :userId ORDER BY title ASC")
    fun getAllMaterialsFlow(userId: String): Flow<List<StudyMaterialEntity>>

    @Query("SELECT * FROM study_materials WHERE userId = :userId AND classLevel = :classLevel ORDER BY title ASC")
    fun getMaterialsByClassFlow(userId: String, classLevel: String): Flow<List<StudyMaterialEntity>>

    @Query("SELECT * FROM study_materials WHERE userId = :userId AND id = :id LIMIT 1")
    suspend fun getMaterialById(userId: String, id: String): StudyMaterialEntity?

    @Query("SELECT * FROM study_materials WHERE userId = :userId AND isDownloaded = 1")
    suspend fun getAllDownloadedMaterials(userId: String): List<StudyMaterialEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMaterials(materials: List<StudyMaterialEntity>)

    @Update
    suspend fun updateMaterial(material: StudyMaterialEntity)

    @Query("DELETE FROM study_materials WHERE userId = :userId")
    suspend fun clearMaterialsForUser(userId: String)

    @Query("DELETE FROM study_materials")
    suspend fun clearMaterials()

    @Query("DELETE FROM study_materials WHERE userId = :userId AND isDownloaded = 0")
    suspend fun clearNonDownloadedMaterialsForUser(userId: String)

    @Query("DELETE FROM study_materials WHERE isDownloaded = 0")
    suspend fun clearNonDownloadedMaterials()

    @Query("DELETE FROM study_materials WHERE userId = :userId AND id = :id")
    suspend fun deleteMaterial(userId: String, id: String)

    @Transaction
    suspend fun replaceMaterials(userId: String, materials: List<StudyMaterialEntity>) {
        clearNonDownloadedMaterialsForUser(userId)
        insertMaterials(materials.map { it.copy(userId = userId) })
    }
}

@Dao
interface QuizDao {
    @Query("SELECT * FROM quizzes WHERE userId = :userId ORDER BY title ASC")
    fun getQuizzesFlow(userId: String): Flow<List<QuizEntity>>

    @Query("SELECT * FROM quizzes WHERE userId = :userId ORDER BY title ASC")
    suspend fun getAllQuizzes(userId: String): List<QuizEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuizzes(quizzes: List<QuizEntity>)

    @Query("UPDATE quizzes SET attempted = :attempted, score = :score WHERE userId = :userId AND id = :quizId")
    suspend fun updateQuizResult(userId: String, quizId: String, attempted: Boolean, score: Int)

    @Query("DELETE FROM quizzes WHERE userId = :userId AND id = :id")
    suspend fun deleteQuiz(userId: String, id: String)

    @Query("DELETE FROM quizzes WHERE userId = :userId")
    suspend fun clearQuizzesForUser(userId: String)

    @Query("DELETE FROM quizzes")
    suspend fun clearQuizzes()

    @Transaction
    suspend fun replaceAllQuizzes(userId: String, quizzes: List<QuizEntity>) {
        clearQuizzesForUser(userId)
        insertQuizzes(quizzes.map { it.copy(userId = userId) })
    }
}

@Dao
interface QuestionDao {
    @Query("SELECT * FROM questions WHERE userId = :userId AND quizId = :quizId ORDER BY id ASC")
    fun getQuestionsFlow(userId: String, quizId: String): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE userId = :userId AND id IN (:ids)")
    suspend fun getQuestionsByIds(userId: String, ids: List<String>): List<QuestionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestions(questions: List<QuestionEntity>)

    @Query("DELETE FROM questions WHERE userId = :userId AND quizId = :quizId")
    suspend fun deleteQuestionsByQuizId(userId: String, quizId: String)

    @Query("DELETE FROM questions WHERE userId = :userId")
    suspend fun clearQuestionsForUser(userId: String)

    @Query("DELETE FROM questions")
    suspend fun clearQuestions()

    @Transaction
    suspend fun replaceQuestions(userId: String, quizId: String, questions: List<QuestionEntity>) {
        deleteQuestionsByQuizId(userId, quizId)
        insertQuestions(questions.map { it.copy(userId = userId) })
    }
}

@Dao
interface HomeworkDao {
    @Query("SELECT * FROM homework WHERE userId = :userId ORDER BY createdAt DESC")
    fun getAllHomeworkFlow(userId: String): Flow<List<HomeworkEntity>>

    @Query("SELECT * FROM homework WHERE userId = :userId AND id = :id LIMIT 1")
    suspend fun getHomeworkById(userId: String, id: String): HomeworkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHomework(items: List<HomeworkEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSingleHomework(item: HomeworkEntity)

    @Update
    suspend fun updateHomework(item: HomeworkEntity)

    @Query("DELETE FROM homework WHERE userId = :userId AND id = :id")
    suspend fun deleteHomework(userId: String, id: String)

    @Query("DELETE FROM homework WHERE createdAt < :cutoffTimestamp")
    suspend fun purgeOldHomework(cutoffTimestamp: Long): Int

    @Query("DELETE FROM homework WHERE userId = :userId AND isDownloaded = 0")
    suspend fun clearNonDownloadedHomeworkForUser(userId: String)

    @Query("DELETE FROM homework WHERE isDownloaded = 0")
    suspend fun clearNonDownloadedHomework()

    @Query("DELETE FROM homework WHERE userId = :userId")
    suspend fun clearHomeworkForUser(userId: String)

    @Query("DELETE FROM homework")
    suspend fun clearHomework()
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE userId = :userId AND (recipientRole = 'all' OR recipientRole = :role) AND (targetClass = 'All' OR targetClass = 'all' OR targetClass = :classLevel OR :classLevel = 'All') ORDER BY timestamp DESC")
    fun getNotificationsForStudentFlow(userId: String, role: String, classLevel: String): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM notifications WHERE userId = :userId AND (recipientRole = 'all' OR recipientRole = 'admin') ORDER BY timestamp DESC")
    fun getNotificationsForAdminFlow(userId: String): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE userId = :userId AND (recipientRole = 'all' OR recipientRole = :role) AND (targetClass = 'All' OR targetClass = 'all' OR targetClass = :classLevel OR :classLevel = 'All') AND isRead = 0")
    fun getUnreadCountForStudentFlow(userId: String, role: String, classLevel: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM notifications WHERE userId = :userId AND (recipientRole = 'all' OR recipientRole = 'admin') AND isRead = 0")
    fun getUnreadCountForAdminFlow(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: NotificationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotifications(notifications: List<NotificationEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNotificationIgnore(notification: NotificationEntity)

    @Query("SELECT id FROM notifications WHERE userId = :userId")
    suspend fun getNotificationIdsForUser(userId: String): List<String>

    @Query("SELECT id FROM notifications WHERE userId = :userId AND isRead = 1")
    suspend fun getReadNotificationIdsForUser(userId: String): List<String>

    @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId AND id = :id")
    suspend fun markAsRead(userId: String, id: String)

    @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId")
    suspend fun markAllAsReadForUser(userId: String)

    @Query("DELETE FROM notifications WHERE userId = :userId AND id = :id")
    suspend fun deleteNotification(userId: String, id: String)

    @Query("DELETE FROM notifications WHERE userId = :userId")
    suspend fun clearNotificationsForUser(userId: String)

    @Query("DELETE FROM notifications")
    suspend fun clearNotifications()

    @Query("DELETE FROM notifications WHERE timestamp < :cutoffTimestamp")
    suspend fun purgeOldNotifications(cutoffTimestamp: Long): Int

    @Query("DELETE FROM notifications WHERE userId = :userId AND id NOT IN (SELECT id FROM notifications WHERE userId = :userId ORDER BY timestamp DESC LIMIT :keepLimit)")
    suspend fun trimNotificationHistory(userId: String, keepLimit: Int): Int
}

@Database(
    entities = [
        UserEntity::class,
        AttendanceEntity::class,
        FeeEntity::class,
        ResultEntity::class,
        StudyMaterialEntity::class,
        QuizEntity::class,
        QuestionEntity::class,
        HomeworkEntity::class,
        NotificationEntity::class
    ],
    version = 15,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun feeDao(): FeeDao
    abstract fun resultDao(): ResultDao
    abstract fun studyMaterialDao(): StudyMaterialDao
    abstract fun quizDao(): QuizDao
    abstract fun questionDao(): QuestionDao
    abstract fun homeworkDao(): HomeworkDao
    abstract fun notificationDao(): NotificationDao

    companion object {
        private const val DATABASE_NAME = "sparking_pathshala_db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Non-destructive migration from Room v12 to v13:
         * - Adds `userId` scoping and composite primary keys across all student/admin tables
         *   so siblings on shared devices never cross-contaminate records or downloads.
         * - Preserves active logged-in user's cached records under their `users.id`.
         * - Purges legacy unconsented `guest_telemetry` records under DPDP Act §9.
         */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. attendance
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `attendance_new` (
                        `date` TEXT NOT NULL,
                        `isPresent` INTEGER NOT NULL,
                        `remarks` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        PRIMARY KEY(`userId`, `date`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `attendance_new` (`date`, `isPresent`, `remarks`, `userId`)
                    SELECT `date`, `isPresent`, `remarks`, COALESCE((SELECT `id` FROM `users` LIMIT 1), '')
                    FROM `attendance`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `attendance`")
                db.execSQL("ALTER TABLE `attendance_new` RENAME TO `attendance`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_attendance_userId_date` ON `attendance` (`userId`, `date`)")

                // 2. fees
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fees_new` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `isPaid` INTEGER NOT NULL,
                        `paidDate` TEXT NOT NULL,
                        `receiptUrl` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `month` TEXT NOT NULL,
                        `amountPaid` REAL NOT NULL,
                        `adjustedAmount` REAL NOT NULL,
                        `remarks` TEXT NOT NULL,
                        `paymentMode` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `fees_new` (
                        `id`, `title`, `amount`, `dueDate`, `isPaid`, `paidDate`, `receiptUrl`,
                        `status`, `month`, `amountPaid`, `adjustedAmount`, `remarks`, `paymentMode`, `userId`
                    )
                    SELECT
                        `id`, `title`, `amount`, `dueDate`, `isPaid`, `paidDate`, `receiptUrl`,
                        `status`, `month`, `amountPaid`, `adjustedAmount`, `remarks`, `paymentMode`,
                        COALESCE((SELECT `id` FROM `users` LIMIT 1), '')
                    FROM `fees`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `fees`")
                db.execSQL("ALTER TABLE `fees_new` RENAME TO `fees`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fees_userId` ON `fees` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fees_dueDate` ON `fees` (`dueDate`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fees_status` ON `fees` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fees_isPaid` ON `fees` (`isPaid`)")

                // 3. results
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `results_new` (
                        `id` TEXT NOT NULL,
                        `subject` TEXT NOT NULL,
                        `marksObtained` REAL NOT NULL,
                        `maxMarks` REAL NOT NULL,
                        `examType` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `results_new` (
                        `id`, `subject`, `marksObtained`, `maxMarks`, `examType`, `date`, `userId`
                    )
                    SELECT
                        `id`, `subject`, `marksObtained`, `maxMarks`, `examType`, `date`,
                        COALESCE((SELECT `id` FROM `users` LIMIT 1), '')
                    FROM `results`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `results`")
                db.execSQL("ALTER TABLE `results_new` RENAME TO `results`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_results_userId` ON `results` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_results_date` ON `results` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_results_subject` ON `results` (`subject`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_results_examType` ON `results` (`examType`)")

                // 4. study_materials
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_materials_new` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `subject` TEXT NOT NULL,
                        `fileUrl` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `isDownloaded` INTEGER NOT NULL,
                        `classLevel` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `allowedEmails` TEXT,
                        `userId` TEXT NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `study_materials_new` (
                        `id`, `title`, `description`, `subject`, `fileUrl`, `localPath`,
                        `isDownloaded`, `classLevel`, `category`, `status`, `allowedEmails`, `userId`
                    )
                    SELECT
                        `id`, `title`, `description`, `subject`, `fileUrl`, `localPath`,
                        `isDownloaded`, `classLevel`, `category`, `status`, `allowedEmails`,
                        COALESCE((SELECT `id` FROM `users` LIMIT 1), '')
                    FROM `study_materials`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `study_materials`")
                db.execSQL("ALTER TABLE `study_materials_new` RENAME TO `study_materials`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_materials_userId` ON `study_materials` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_materials_classLevel` ON `study_materials` (`classLevel`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_materials_subject` ON `study_materials` (`subject`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_materials_category` ON `study_materials` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_materials_isDownloaded` ON `study_materials` (`isDownloaded`)")

                // 5. quizzes
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quizzes_new` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `subject` TEXT NOT NULL,
                        `numQuestions` INTEGER NOT NULL,
                        `classLevel` TEXT NOT NULL,
                        `attempted` INTEGER NOT NULL,
                        `score` INTEGER,
                        `totalQuestions` INTEGER,
                        `userId` TEXT NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `quizzes_new` (
                        `id`, `title`, `description`, `subject`, `numQuestions`, `classLevel`,
                        `attempted`, `score`, `totalQuestions`, `userId`
                    )
                    SELECT
                        `id`, `title`, `description`, `subject`, `numQuestions`, `classLevel`,
                        `attempted`, `score`, `totalQuestions`,
                        COALESCE((SELECT `id` FROM `users` LIMIT 1), '')
                    FROM `quizzes`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `quizzes`")
                db.execSQL("ALTER TABLE `quizzes_new` RENAME TO `quizzes`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_quizzes_userId` ON `quizzes` (`userId`)")

                // 6. questions
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `questions_new` (
                        `id` TEXT NOT NULL,
                        `quizId` TEXT NOT NULL,
                        `questionText` TEXT NOT NULL,
                        `optionA` TEXT NOT NULL,
                        `optionB` TEXT NOT NULL,
                        `optionC` TEXT NOT NULL,
                        `optionD` TEXT NOT NULL,
                        `correctAnswer` INTEGER NOT NULL,
                        `explanation` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `questions_new` (
                        `id`, `quizId`, `questionText`, `optionA`, `optionB`, `optionC`,
                        `optionD`, `correctAnswer`, `explanation`, `userId`
                    )
                    SELECT
                        `id`, `quizId`, `questionText`, `optionA`, `optionB`, `optionC`,
                        `optionD`, `correctAnswer`, `explanation`,
                        COALESCE((SELECT `id` FROM `users` LIMIT 1), '')
                    FROM `questions`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `questions`")
                db.execSQL("ALTER TABLE `questions_new` RENAME TO `questions`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_userId_quizId` ON `questions` (`userId`, `quizId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_quizId` ON `questions` (`quizId`)")

                // 7. homework
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `homework_new` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `subject` TEXT NOT NULL,
                        `classLevel` TEXT NOT NULL,
                        `topic` TEXT,
                        `batch` TEXT,
                        `fileUrl` TEXT NOT NULL,
                        `fileType` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `isDownloaded` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `maxMarks` INTEGER NOT NULL,
                        `userId` TEXT NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `homework_new` (
                        `id`, `title`, `description`, `subject`, `classLevel`, `topic`, `batch`,
                        `fileUrl`, `fileType`, `localPath`, `isDownloaded`, `createdAt`, `dueDate`,
                        `maxMarks`, `userId`
                    )
                    SELECT
                        `id`, `title`, `description`, `subject`, `classLevel`, `topic`, `batch`,
                        `fileUrl`, `fileType`, `localPath`, `isDownloaded`, `createdAt`, `dueDate`,
                        `maxMarks`, COALESCE((SELECT `id` FROM `users` LIMIT 1), '')
                    FROM `homework`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `homework`")
                db.execSQL("ALTER TABLE `homework_new` RENAME TO `homework`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_homework_userId` ON `homework` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_homework_classLevel` ON `homework` (`classLevel`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_homework_createdAt` ON `homework` (`createdAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_homework_subject` ON `homework` (`subject`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_homework_dueDate` ON `homework` (`dueDate`)")

                // 8. notifications
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notifications_new` (
                        `id` TEXT NOT NULL,
                        `recipientRole` TEXT NOT NULL,
                        `targetClass` TEXT NOT NULL,
                        `targetUserId` TEXT,
                        `title` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `isRead` INTEGER NOT NULL,
                        `actionRoute` TEXT,
                        `priority` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `notifications_new` (
                        `id`, `recipientRole`, `targetClass`, `targetUserId`, `title`, `message`,
                        `category`, `timestamp`, `isRead`, `actionRoute`, `priority`, `userId`
                    )
                    SELECT
                        `id`, `recipientRole`, `targetClass`, `targetUserId`, `title`, `message`,
                        `category`, `timestamp`, `isRead`, `actionRoute`, `priority`,
                        COALESCE(`targetUserId`, (SELECT `id` FROM `users` LIMIT 1), '')
                    FROM `notifications`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `notifications`")
                db.execSQL("ALTER TABLE `notifications_new` RENAME TO `notifications`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_userId` ON `notifications` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_timestamp` ON `notifications` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_recipientRole_targetClass` ON `notifications` (`recipientRole`, `targetClass`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_isRead` ON `notifications` (`isRead`)")

                // 9. Purge legacy unconsented guest telemetry under DPDP Act §9
                db.execSQL("DELETE FROM `guest_telemetry`")
            }
        }

        /**
         * Schema cleanup migration from Room v13 to v14:
         * - Drops the unused `guest_telemetry` table permanently disabled under DPDP Act §9.
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `guest_telemetry`")
            }
        }

        /**
         * Performance migration from Room v14 to v15:
         * - Adds composite indexes on `fees`, `results`, `study_materials`, and `homework`
         *   aligned with user-scoped DAO query predicates and sort orders.
         */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fees_userId_dueDate` ON `fees` (`userId`, `dueDate`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_results_userId_date` ON `results` (`userId`, `date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_materials_userId_classLevel_title` ON `study_materials` (`userId`, `classLevel`, `title`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_materials_userId_isDownloaded` ON `study_materials` (`userId`, `isDownloaded`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_homework_userId_classLevel_createdAt` ON `homework` (`userId`, `classLevel`, `createdAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_homework_userId_isDownloaded` ON `homework` (`userId`, `isDownloaded`)")
            }
        }

        fun getDatabase(context: android.content.Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                val factory = DatabaseEncryptionHelper.createOpenHelperFactory(appContext, DATABASE_NAME)
                val instance = Room.databaseBuilder(
                    appContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .openHelperFactory(factory)
                    .addMigrations(MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)
                    .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
