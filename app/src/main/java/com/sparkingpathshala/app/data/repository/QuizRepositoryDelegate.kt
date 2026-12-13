package com.sparkingpathshala.app.data.repository

import com.sparkingpathshala.app.data.local.QuestionBank
import com.sparkingpathshala.app.data.local.QuestionEntity
import com.sparkingpathshala.app.data.local.QuizEntity
import com.sparkingpathshala.app.data.remote.ActiveQuizResponse
import com.sparkingpathshala.app.data.remote.AdminQuizInfo
import com.sparkingpathshala.app.data.remote.AiQuizRequest
import com.sparkingpathshala.app.data.remote.LaunchMultipleQuizzesRequest
import com.sparkingpathshala.app.data.remote.ManualQuizRequest
import com.sparkingpathshala.app.data.remote.PracticeQuizRequest
import com.sparkingpathshala.app.data.remote.QuestionResponse
import com.sparkingpathshala.app.data.remote.QuizHistoryItem
import com.sparkingpathshala.app.data.remote.SubmitQuizRequest
import com.sparkingpathshala.app.data.remote.SubmitQuizResponse
import com.sparkingpathshala.app.security.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException

/**
 * Handles student active slot quizzes, local practice grading, quiz history, and admin quiz lifecycle.
 */
internal class QuizRepositoryDelegate(
    private val support: RepositorySupport
) {
    private val api = support.api

    fun getQuizzes(): Flow<List<QuizEntity>> = support.activeUserFlow(emptyList()) { user ->
        support.quizDao.getQuizzesFlow(user.id)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getQuestions(quizId: String): Flow<List<QuestionEntity>> = support.userDao.getUserFlow()
        .distinctUntilChangedBy { it?.id }
        .flatMapLatest { user ->
            val uid = user?.id ?: if (quizId == "practice_quiz" || quizId.startsWith("practice_")) "guest" else return@flatMapLatest flowOf(emptyList())
            support.questionDao.getQuestionsFlow(uid, quizId)
        }

    suspend fun saveQuestions(questions: List<QuestionEntity>) {
        val uid = support.activeUserIdOrGuest()
        support.questionDao.insertQuestions(questions.map { it.copy(userId = uid) })
    }

    suspend fun deleteQuestionsByQuizId(quizId: String) {
        val uid = support.activeUserIdOrGuest()
        support.questionDao.deleteQuestionsByQuizId(uid, quizId)
    }

    suspend fun syncQuizzes(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.success(Unit)
            if (token.isEmpty()) return@withContext Result.success(Unit)

            try {
                val response = support.retryWithExponentialBackoff { api.getActiveQuiz(token) }
                val alreadyAttempted = response.attempted == true

                val formattedStart = com.sparkingpathshala.app.utils.DateUtils.formatReadableDateTime(
                    response.quiz.scheduledStart,
                    response.quiz.scheduledStart
                )
                val quiz = QuizEntity(
                    id = response.quiz.id,
                    title = "${response.quiz.chapter} Quiz",
                    description = "Active ${response.quiz.quizType} slot quiz for ${response.quiz.subject} • $formattedStart",
                    subject = response.quiz.subject,
                    numQuestions = response.questions.size,
                    classLevel = response.quiz.classSelection,
                    attempted = alreadyAttempted,
                    score = response.score,
                    totalQuestions = response.totalQuestions,
                    userId = uid
                )

                val questions = response.questions.map {
                    QuestionEntity(
                        id = it.id,
                        quizId = it.quizId,
                        questionText = it.questionText,
                        optionA = it.optionA,
                        optionB = it.optionB,
                        optionC = it.optionC,
                        optionD = it.optionD,
                        correctAnswer = if (alreadyAttempted) {
                            when (it.correctOption?.uppercase()) {
                                "A" -> 0
                                "B" -> 1
                                "C" -> 2
                                "D" -> 3
                                else -> -1
                            }
                        } else {
                            -1
                        },
                        explanation = if (alreadyAttempted) (it.explanation ?: "") else "",
                        userId = uid
                    )
                }
                support.quizDao.replaceAllQuizzes(uid, listOf(quiz))
                support.questionDao.replaceQuestions(uid, response.quiz.id, questions)
                Result.success(Unit)
            } catch (e: HttpException) {
                if (e.code() == 404 || e.code() == 401) {
                    support.quizDao.clearQuizzesForUser(uid)
                    support.questionDao.clearQuestionsForUser(uid)
                    Result.success(Unit)
                } else {
                    support.safeFailure(e, "Failed to sync active quiz. Please check your connection.")
                }
            }
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    private suspend fun gradeQuizLocally(userId: String, quizId: String, answers: Map<String, String>): SubmitQuizResponse {
        val dbQuestionsByQuiz = support.questionDao.getQuestionsFlow(userId, quizId).first()
        val dbQuestionsByIds = if (dbQuestionsByQuiz.size < answers.size) {
            support.questionDao.getQuestionsByIds(userId, answers.keys.toList())
        } else {
            emptyList()
        }
        val dbEntities = (dbQuestionsByIds + dbQuestionsByQuiz).associateBy { it.id }.values.toList()

        val allEntities = QuestionBank.questions.values.flatten() +
            QuestionBank.primarySubjectQuestions.values.flatten() +
            QuestionBank.secondarySubjectQuestions.values.flatten() +
            QuestionBank.seniorSubjectQuestions.values.flatten()
        val oldPracticeEntities = listOf(
            QuestionEntity("p1", "practice_quiz", "What is the focal length of a flat plane mirror?", "0", "Infinity", "10 cm", "-10 cm", 1, "A plane mirror has an infinite focal length because it doesn't converge or diverge rays."),
            QuestionEntity("p2", "practice_quiz", "Which lens is used to correct myopia?", "Convex", "Concave", "Bifocal", "Cylindrical", 1, "Myopia (short-sightedness) requires a diverging concave lens to bring the image onto the retina."),
            QuestionEntity("p3", "practice_quiz", "The speed of light in vacuum is approximately:", "3 x 10^5 m/s", "3 x 10^8 m/s", "3 x 10^6 m/s", "1.5 x 10^8 m/s", 1, "Light travels at approximately 300,000,000 meters per second (3 x 10^8 m/s) in a vacuum."),
            QuestionEntity("p4", "practice_quiz", "Which color of light deviates the most when passing through a prism?", "Red", "Yellow", "Violet", "Green", 2, "Violet light has the shortest wavelength in the visible spectrum and deviates the most."),
            QuestionEntity("p5", "practice_quiz", "SI unit of power of a lens is:", "Meter", "Dioptre", "Watt", "Decibel", 1, "The power of a lens is measured in Dioptres (D), which is the reciprocal of the focal length in meters.")
        )
        val combined = (allEntities + oldPracticeEntities + dbEntities).associateBy { it.id }.values
        val responses = combined.map { entity ->
            val correctOptStr = when (entity.correctAnswer) {
                0 -> "A"
                1 -> "B"
                2 -> "C"
                3 -> "D"
                else -> "A"
            }
            val correctText = when (entity.correctAnswer) {
                0 -> entity.optionA
                1 -> entity.optionB
                2 -> entity.optionC
                3 -> entity.optionD
                else -> entity.optionA
            }
            val cleanExplanation = if (entity.explanation.isBlank() ||
                entity.explanation.contains("Open Trivia", ignoreCase = true) ||
                entity.explanation.equals("N/A", ignoreCase = true) ||
                entity.explanation.contains("Category:", ignoreCase = true)
            ) {
                "Option ($correctOptStr) \"$correctText\" is the verified correct answer."
            } else {
                entity.explanation
            }
            QuestionResponse(
                id = entity.id,
                quizId = entity.quizId,
                questionText = entity.questionText,
                optionA = entity.optionA,
                optionB = entity.optionB,
                optionC = entity.optionC,
                optionD = entity.optionD,
                correctOption = correctOptStr,
                explanation = cleanExplanation
            )
        }
        val questions = responses.filter { it.id in answers.keys }
        var score = 0
        for (q in questions) {
            val ans = answers[q.id]
            if (ans != null && ans.uppercase() == q.correctOption?.uppercase()) {
                score++
            }
        }
        return SubmitQuizResponse(
            message = "Quiz graded successfully!",
            score = score,
            totalQuestions = if (questions.isNotEmpty()) questions.size else answers.size,
            questions = questions
        )
    }

    suspend fun submitQuiz(quizId: String, answers: Map<String, String>): Result<SubmitQuizResponse> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            val uid = support.activeUserIdOrGuest()
            val isGuest = token.isEmpty()
            val isPracticeQuiz = quizId == "practice_quiz" || quizId.startsWith("practice_")

            val response = if (isPracticeQuiz) {
                if (isGuest) {
                    gradeQuizLocally(uid, quizId, answers)
                } else {
                    try {
                        api.submitQuiz(token = token, request = SubmitQuizRequest(quizId, answers))
                    } catch (_: Exception) {
                        gradeQuizLocally(uid, quizId, answers)
                    }
                }
            } else {
                if (isGuest) {
                    return@withContext Result.failure(Exception("Please log in to submit graded slot quizzes."))
                }
                api.submitQuiz(token = token, request = SubmitQuizRequest(quizId, answers))
            }

            val entities = response.questions.map { res ->
                val correctIndex = when (res.correctOption?.uppercase()) {
                    "A" -> 0
                    "B" -> 1
                    "C" -> 2
                    "D" -> 3
                    else -> 0
                }
                val correctText = when (correctIndex) {
                    0 -> res.optionA
                    1 -> res.optionB
                    2 -> res.optionC
                    3 -> res.optionD
                    else -> res.optionA
                }
                val cleanExpl = if (res.explanation.isNullOrBlank() ||
                    res.explanation.contains("Open Trivia", ignoreCase = true) ||
                    res.explanation.equals("N/A", ignoreCase = true) ||
                    res.explanation.contains("Category:", ignoreCase = true)
                ) {
                    "Option (${res.correctOption ?: "A"}) \"$correctText\" is the verified correct answer."
                } else {
                    res.explanation
                }
                QuestionEntity(
                    id = res.id,
                    quizId = res.quizId,
                    questionText = res.questionText,
                    optionA = res.optionA,
                    optionB = res.optionB,
                    optionC = res.optionC,
                    optionD = res.optionD,
                    correctAnswer = correctIndex,
                    explanation = cleanExpl,
                    userId = uid
                )
            }
            if (entities.isNotEmpty()) {
                support.questionDao.insertQuestions(entities)
            }
            support.quizDao.updateQuizResult(uid, quizId, true, response.score)
            Result.success(response)
        } catch (e: Exception) {
            support.safeFailure(e, "Failed to submit quiz. Please check your connection and retry.")
        }
    }

    suspend fun getAdminQuizzes(): Result<List<AdminQuizInfo>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            val uid = support.activeUserIdOrGuest()
            if (token.isNotEmpty()) {
                val response = try {
                    api.getAdminQuizzes(token)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: HttpException) {
                    return@withContext support.safeFailure(e, "Failed to load quizzes from server.")
                } catch (_: java.io.IOException) {
                    null
                }
                if (response != null && response.quizzes.isNotEmpty()) {
                    val activeQuizzes = response.quizzes.filterNot { isQuizExpired24Hours(it.scheduledStart, it.createdAt) }
                    response.quizzes.filter { isQuizExpired24Hours(it.scheduledStart, it.createdAt) }.forEach {
                        support.quizDao.deleteQuiz(uid, it.id)
                    }
                    return@withContext Result.success(activeQuizzes)
                }
            }
            val localQuizzes = support.quizDao.getAllQuizzes(uid)
            val nowTimeStr = SecurityUtils.formatIndianDate(System.currentTimeMillis())
            val adminQuizList = localQuizzes.map { q ->
                AdminQuizInfo(
                    id = q.id,
                    subject = q.subject,
                    classSelection = q.classLevel,
                    chapter = q.title.substringAfter(" - ", q.title),
                    quizType = "30 Min Quiz",
                    scheduledStart = nowTimeStr,
                    isManual = 1,
                    createdAt = nowTimeStr,
                    isLaunched = q.attempted
                )
            }
            Result.success(adminQuizList)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    private suspend inline fun syncQuizMutation(
        fallbackMessage: String,
        crossinline block: suspend () -> Unit
    ): Result<Unit> {
        return try {
            block()
            Result.success(Unit)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: HttpException) {
            support.safeFailure(e, fallbackMessage)
        } catch (_: java.io.IOException) {
            // Allow offline-first Room mutation to persist cleanly until connectivity resumes
            Result.success(Unit)
        } catch (e: Exception) {
            support.safeFailure(e, fallbackMessage)
        }
    }

    suspend fun createManualQuiz(quiz: ManualQuizRequest): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val quizId = "quiz_man_${System.currentTimeMillis()}"
            val questionEntities = quiz.questions.mapIndexed { idx, q ->
                QuestionEntity(
                    id = "q_man_${quizId}_$idx",
                    quizId = quizId,
                    questionText = q.questionText,
                    optionA = q.optionA,
                    optionB = q.optionB,
                    optionC = q.optionC,
                    optionD = q.optionD,
                    correctAnswer = when (q.correctOption.uppercase()) {
                        "A" -> 0
                        "B" -> 1
                        "C" -> 2
                        "D" -> 3
                        else -> 0
                    },
                    explanation = q.explanation ?: "",
                    userId = uid
                )
            }
            val quizEntity = QuizEntity(
                id = quizId,
                title = "${quiz.subject} - ${quiz.chapter}",
                description = "${quiz.quizType} for ${quiz.classSelection} (${quiz.subject})",
                classLevel = quiz.classSelection,
                subject = quiz.subject,
                numQuestions = questionEntities.size,
                userId = uid
            )
            support.quizDao.insertQuizzes(listOf(quizEntity))
            support.questionDao.insertQuestions(questionEntities)

            val token = support.getAuthToken()
            if (token.isNotEmpty()) {
                return@withContext syncQuizMutation("Failed to save manual quiz on server.") {
                    api.createManualQuiz(token, quiz)
                }
            }
            Result.success(Unit)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun generateAiQuiz(quiz: AiQuizRequest): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            val quizId = "quiz_ai_${System.currentTimeMillis()}"
            val bankQuestions = QuestionBank.getQuestions(quiz.classSelection, quiz.subject, 10)
            val finalQuestions = if (bankQuestions.isNotEmpty()) {
                bankQuestions.mapIndexed { idx, q ->
                    q.copy(id = "q_ai_${quizId}_$idx", quizId = quizId, userId = uid)
                }
            } else {
                listOf(
                    QuestionEntity(
                        id = "q_ai_${quizId}_0",
                        quizId = quizId,
                        questionText = "Which planet is known as the Red Planet in our solar system?",
                        optionA = "Venus",
                        optionB = "Mars",
                        optionC = "Jupiter",
                        optionD = "Saturn",
                        correctAnswer = 1,
                        explanation = "Mars appears reddish due to iron oxide on its surface.",
                        userId = uid
                    )
                )
            }
            val quizEntity = QuizEntity(
                id = quizId,
                title = "${quiz.subject} - ${quiz.chapter}",
                description = "${quiz.quizType} for ${quiz.classSelection} (${quiz.subject})",
                classLevel = quiz.classSelection,
                subject = quiz.subject,
                numQuestions = finalQuestions.size,
                userId = uid
            )
            support.quizDao.insertQuizzes(listOf(quizEntity))
            support.questionDao.insertQuestions(finalQuestions)

            val token = support.getAuthToken()
            if (token.isNotEmpty()) {
                return@withContext syncQuizMutation("Failed to sync quiz generation on server.") {
                    withTimeoutOrNull(4000L) { api.generateAiQuiz(token, quiz) }
                }
            }
            Result.success(Unit)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun deleteQuiz(quizId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            support.quizDao.deleteQuiz(uid, quizId)
            support.questionDao.deleteQuestionsByQuizId(uid, quizId)
            val token = support.getAuthToken()
            if (token.isNotEmpty()) {
                return@withContext syncQuizMutation("Failed to delete quiz on server.") {
                    api.deleteQuiz(token, quizId)
                }
            }
            Result.success(Unit)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun deleteMultipleQuizzes(quizIds: List<String>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            quizIds.forEach { id ->
                support.quizDao.deleteQuiz(uid, id)
                support.questionDao.deleteQuestionsByQuizId(uid, id)
            }
            val token = support.getAuthToken()
            if (token.isNotEmpty()) {
                return@withContext syncQuizMutation("Failed to delete selected quizzes on server.") {
                    supervisorScope {
                        quizIds.map { id ->
                            async { api.deleteQuiz(token, id) }
                        }.awaitAll()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun launchQuiz(quizId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            support.quizDao.updateQuizResult(uid, quizId, true, 0)
            val token = support.getAuthToken()
            if (token.isNotEmpty()) {
                return@withContext syncQuizMutation("Failed to launch quiz on server.") {
                    api.launchQuiz(token, quizId)
                }
            }
            Result.success(Unit)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun launchMultipleQuizzes(quizIds: List<String>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val uid = support.activeUserIdOrNull() ?: return@withContext Result.failure(Exception("Not authenticated"))
            quizIds.forEach { id -> support.quizDao.updateQuizResult(uid, id, true, 0) }
            val token = support.getAuthToken()
            if (token.isNotEmpty()) {
                return@withContext syncQuizMutation("Failed to launch selected quizzes on server.") {
                    api.launchMultipleQuizzes(token, LaunchMultipleQuizzesRequest(quizIds))
                }
            }
            Result.success(Unit)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun generatePracticeQuiz(subject: String, numQuestions: Int): Result<ActiveQuizResponse> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            val user = support.userDao.getUserDirect()
            val classLevel = user?.classLevel ?: "Class 10"
            val res = api.generatePracticeQuiz(
                token,
                PracticeQuizRequest(classLevel = classLevel, subject = subject, numQuestions = numQuestions)
            )
            Result.success(res)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }

    suspend fun getQuizHistory(): Result<List<QuizHistoryItem>> = withContext(Dispatchers.IO) {
        try {
            val token = support.getAuthToken()
            if (token.isEmpty()) return@withContext Result.success(emptyList())
            val res = api.getQuizHistory(token)
            Result.success(res.history)
        } catch (e: Exception) {
            support.safeFailure(e, "Operation failed. Please check your connection and try again.")
        }
    }
}
