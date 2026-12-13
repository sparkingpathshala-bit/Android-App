package com.sparkingpathshala.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.sparkingpathshala.app.data.local.QuestionEntity
import com.sparkingpathshala.app.data.local.UserEntity
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.quiz.QuizPlayScreen
import com.sparkingpathshala.app.ui.theme.SparkingPathshalaTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test

class QuizFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    class FakeRepository : FakeAppRepository() {
        override fun getUser(): Flow<UserEntity?> = flowOf(UserEntity("1", "Sajjan", "student@sparkingpathshala.in", "123", "Class 10", "token"))
        
        override fun getQuestions(quizId: String): Flow<List<QuestionEntity>> {
            return flowOf(
                listOf(
                    QuestionEntity("q1", quizId, "Question number one?", "A1", "B1", "C1", "D1", 0, "Exp 1")
                )
            )
        }
    }

    @Test
    fun testQuizPlayScreenDisplaysQuestions() {
        val fakeRepo = FakeRepository()
        val viewModel = DashboardViewModel(fakeRepo)

        composeTestRule.setContent {
            SparkingPathshalaTheme {
                QuizPlayScreen(
                    viewModel = viewModel,
                    quizId = "slot_quiz_1",
                    onBack = {}
                )
            }
        }

        // Verify question display, answer selection, and Submit button enablement
        composeTestRule.onNodeWithText("Question number one?", substring = true).assertExists()
        composeTestRule.onNodeWithText("Answer All Questions to Submit (0/1)").assertExists()
        composeTestRule.onNodeWithText("A1", substring = true).performClick()
        composeTestRule.onNodeWithText("Submit Quiz for Grading").assertExists()
    }
}
