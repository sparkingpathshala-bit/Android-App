package com.sparkingpathshala.app.data

import com.sparkingpathshala.app.data.local.AppDatabase
import com.sparkingpathshala.app.data.local.FeeDao
import com.sparkingpathshala.app.data.local.ResultDao
import com.sparkingpathshala.app.data.local.UserEntity
import com.sparkingpathshala.app.data.remote.ActiveQuizResponse
import com.sparkingpathshala.app.data.remote.QuestionResponse
import com.sparkingpathshala.app.data.remote.QuizDetailsResponse
import com.sparkingpathshala.app.data.remote.SubmitQuizRequest
import com.sparkingpathshala.app.data.remote.SubmitQuizResponse
import com.sparkingpathshala.app.data.repository.AppRepositoryImpl
import com.sparkingpathshala.app.security.SecurityUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class SlotQuizAndSseTest {

    @Test
    fun slotQuiz_neverCachesAnswerKeyOrFallsBackToLocalGrading() = runBlocking {
        val fakeUserDao = RepositoryTest.FakeUserDao()
        fakeUserDao.insertUser(
            UserEntity("st_1", "Student", "s@test.com", "SP-1", "Class 10", SecurityUtils.encrypt("jwt_1"), "student")
        )
        val fakeQuizDao = RepositoryTest.FakeQuizDao()
        val fakeQuestionDao = RepositoryTest.FakeQuestionDao()

        val mockDb = mock(AppDatabase::class.java)
        `when`(mockDb.userDao()).thenReturn(fakeUserDao)
        `when`(mockDb.quizDao()).thenReturn(fakeQuizDao)
        `when`(mockDb.questionDao()).thenReturn(fakeQuestionDao)
        `when`(mockDb.feeDao()).thenReturn(mock(FeeDao::class.java))
        `when`(mockDb.resultDao()).thenReturn(mock(ResultDao::class.java))
        `when`(mockDb.attendanceDao()).thenReturn(RepositoryTest.FakeAttendanceDao())
        `when`(mockDb.studyMaterialDao()).thenReturn(RepositoryTest.FakeStudyMaterialDao())
        `when`(mockDb.homeworkDao()).thenReturn(RepositoryTest.FakeHomeworkDao())
        `when`(mockDb.notificationDao()).thenReturn(RepositoryTest.FakeNotificationDao())

        val slotApi = object : RepositoryTest.FakeApiService() {
            override suspend fun getActiveQuiz(token: String): ActiveQuizResponse {
                return ActiveQuizResponse(
                    quiz = QuizDetailsResponse("slot_quiz_101", "Physics", "Optics", "Class 10", "exam", "2026-11-29 10:00"),
                    questions = listOf(
                        QuestionResponse("sq_1", "slot_quiz_101", "Speed of light?", "3e5", "3e8", "3e6", "1e8", "B", "Verified")
                    ),
                    attempted = false
                )
            }

            override suspend fun submitQuiz(token: String, request: SubmitQuizRequest): SubmitQuizResponse {
                throw java.net.SocketTimeoutException("Network dropped during exam submission")
            }
        }

        val repo = AppRepositoryImpl(mockDb, slotApi, OkHttpClient())
        assertTrue(repo.syncQuizzes().isSuccess)

        val storedQuestions = fakeQuestionDao.getQuestionsFlow("st_1", "slot_quiz_101").first()
        assertEquals(1, storedQuestions.size)
        assertEquals("Unattempted slot quiz must withhold answer key from SQLite", -1, storedQuestions[0].correctAnswer)
        assertEquals("", storedQuestions[0].explanation)

        val submitResult = repo.submitQuiz("slot_quiz_101", mapOf("sq_1" to "B"))
        assertTrue("Scheduled slot quiz must fail rather than grade locally offline", submitResult.isFailure)
        assertFalse(fakeQuizDao.getAllQuizzes("st_1").first().attempted)
    }

    @Test
    fun sseBackoff_doublesFromFloorAndClampsAtMax() {
        assertEquals(2_000L, AppRepositoryImpl.computeNextSseBackoffMs(0L))
        assertEquals(2_000L, AppRepositoryImpl.computeNextSseBackoffMs(1_000L))
        assertEquals(4_000L, AppRepositoryImpl.computeNextSseBackoffMs(2_000L))
        assertEquals(16_000L, AppRepositoryImpl.computeNextSseBackoffMs(8_000L))
        assertEquals(AppRepositoryImpl.SSE_MAX_BACKOFF_MS, AppRepositoryImpl.computeNextSseBackoffMs(16_000L))
        assertEquals(AppRepositoryImpl.SSE_MAX_BACKOFF_MS, AppRepositoryImpl.computeNextSseBackoffMs(60_000L))
    }
}
