package com.sparkingpathshala.app.ui.quiz

import android.widget.Toast
import androidx.core.content.edit
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.data.local.QuestionEntity
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.theme.*


val QuestionListSaver = Saver<List<QuestionEntity>, ArrayList<QuestionEntity>>(
    save = { ArrayList(it) },
    restore = { it }
)

@Composable
fun QuizPlayScreen(
    viewModel: DashboardViewModel,
    quizId: String,
    onBack: () -> Unit
) {
    com.sparkingpathshala.app.security.SensitiveAccessibilityGuard()
    val context = LocalContext.current
    var retryTrigger by rememberSaveable { mutableIntStateOf(0) }
    var lastRoundIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val dbQuestions by produceState<List<QuestionEntity>>(
        initialValue = emptyList(),
        key1 = quizId,
        key2 = retryTrigger
    ) {
        value = emptyList()
        viewModel.getQuestionsForQuiz(context, quizId, excludeIds = lastRoundIds).collect {
            value = it
        }
    }
    val quizzes by viewModel.quizzes.collectAsState()
    val currentQuiz = remember(quizzes, quizId) { quizzes.find { it.id == quizId } }
    
    var activeQuestions by rememberSaveable(stateSaver = QuestionListSaver) {
        mutableStateOf<List<QuestionEntity>>(emptyList())
    }
    
    val currentUser by viewModel.user.collectAsState()

    val isPractice = quizId == "practice_quiz" || quizId.startsWith("practice_")
    val practiceParts = remember(quizId) {
        if (quizId.startsWith("practice_") && quizId != "practice_quiz") {
            quizId.substringAfter("practice_").split("_")
        } else null
    }
    val fallbackClass = practiceParts?.getOrNull(0) ?: (currentUser?.classLevel ?: "Class 10")
    val fallbackSubject = practiceParts?.getOrNull(1) ?: "Math"
    val fallbackCount = practiceParts?.getOrNull(2)?.toIntOrNull() ?: 5

    val loadOfflineFallback = {
        if (isPractice) {
            val userId = currentUser?.id ?: "guest"
            val prefs = context.getSharedPreferences("sparking_quiz_prefs", android.content.Context.MODE_PRIVATE)
            val seenKey = "seen_questions_${com.sparkingpathshala.app.security.SecurityUtils.opaquePrefsKeySuffix(userId)}_${quizId}"
            val seenSet = prefs.getStringSet(seenKey, emptySet()) ?: emptySet()
            val local = com.sparkingpathshala.app.data.local.QuestionBank.getQuestions(
                className = fallbackClass,
                subject = fallbackSubject,
                count = fallbackCount,
                seenIds = seenSet,
                excludeIds = lastRoundIds
            )
            if (local.isNotEmpty()) {
                activeQuestions = local
            }
        }
    }

    var showOfflineOption by remember { mutableStateOf(false) }
    LaunchedEffect(activeQuestions, retryTrigger) {
        if (activeQuestions.isEmpty()) {
            kotlinx.coroutines.delay(3000L)
            if (activeQuestions.isEmpty()) {
                showOfflineOption = true
            }
            kotlinx.coroutines.delay(3500L)
            if (activeQuestions.isEmpty()) {
                loadOfflineFallback()
            }
        } else {
            showOfflineOption = false
        }
    }

    LaunchedEffect(dbQuestions, retryTrigger) {
        if (dbQuestions.isNotEmpty() && activeQuestions.isEmpty()) {
            // 1. Deduplicate questions by ID and text to prevent repeats
            val unique = dbQuestions
                .distinctBy { it.id }
                .distinctBy { it.questionText.trim().lowercase() }

            // Extract question count if practice quiz
            val count = if (isPractice) {
                fallbackCount
            } else {
                unique.size
            }

            val isAlreadyAttempted = !isPractice && currentQuiz?.attempted == true
            if (isAlreadyAttempted) {
                activeQuestions = unique.take(count)
            } else if (isPractice) {
                // DashboardViewModel already selected unseen questions for this round; shuffle order only
                activeQuestions = unique.shuffled().take(count)
            } else {
                val userId = currentUser?.id ?: "guest"
                val prefs = context.getSharedPreferences("sparking_quiz_prefs", android.content.Context.MODE_PRIVATE)
                val seenKey = "seen_questions_${com.sparkingpathshala.app.security.SecurityUtils.opaquePrefsKeySuffix(userId)}_${quizId}"
                val seenSet = prefs.getStringSet(seenKey, emptySet()) ?: emptySet()

                // 2. Filter out previously seen questions to ensure freshness
                var filtered = unique.filter { it.id !in seenSet }

                // 3. If all seen or fewer than required count, cycle/reset seen history
                if (filtered.size < count) {
                    prefs.edit { remove(seenKey) }
                    filtered = unique
                }

                // 4. Randomly shuffle questions so every quiz session gives fresh variety
                activeQuestions = filtered.shuffled().take(count)
            }
        }
    }

    val questions = activeQuestions
    
    var currentQuestionIndex by rememberSaveable { mutableIntStateOf(0) }
    val userAnswers = rememberSaveable(
        saver = Saver(
            save = { map -> 
                android.os.Bundle().apply {
                    map.forEach { (k, v) -> putInt(k, v) }
                }
            },
            restore = { bundle -> 
                mutableStateMapOf<String, Int>().apply {
                    bundle.keySet().forEach { k -> put(k, bundle.getInt(k)) }
                }
            }
        )
    ) { mutableStateMapOf<String, Int>() }
    
    var isSubmitting by rememberSaveable { mutableStateOf(false) }
    var showResults by rememberSaveable(currentQuiz) { 
        mutableStateOf(currentQuiz?.attempted == true) 
    }
    var isReviewMode by rememberSaveable { mutableStateOf(false) }
    var finalScore by rememberSaveable(currentQuiz) { 
        mutableIntStateOf(currentQuiz?.score ?: 0) 
    }
    var finalTotalQuestions by rememberSaveable(currentQuiz) { 
        mutableIntStateOf(currentQuiz?.totalQuestions ?: currentQuiz?.numQuestions ?: 0) 
    }
    
    var showExitConfirmation by remember { mutableStateOf(false) }
    var showSubmitConfirmation by remember { mutableStateOf(false) }

    // Intercept system back button
    BackHandler(enabled = !showResults) {
        showExitConfirmation = true
    }

    val performQuizSubmission: () -> Unit = {
        if (!isSubmitting) {
            isSubmitting = true
            val payload = userAnswers.mapValues { entry ->
                ('A'.code + entry.value).toChar().toString()
            }
            viewModel.submitQuiz(quizId, payload) { result ->
                isSubmitting = false
                result.onSuccess { response ->
                    finalScore = response.score
                    finalTotalQuestions = response.totalQuestions

                    val gradedEntities = response.questions.map { res ->
                        QuestionEntity(
                            id = res.id,
                            quizId = res.quizId,
                            questionText = res.questionText,
                            optionA = res.optionA,
                            optionB = res.optionB,
                            optionC = res.optionC,
                            optionD = res.optionD,
                            correctAnswer = when (res.correctOption?.uppercase()) {
                                "A" -> 0
                                "B" -> 1
                                "C" -> 2
                                "D" -> 3
                                else -> 0
                            },
                            explanation = res.explanation ?: "N/A"
                        )
                    }
                    activeQuestions = activeQuestions.map { current ->
                        val graded = gradedEntities.find { it.id == current.id }
                        if (graded != null) {
                            current.copy(
                                correctAnswer = graded.correctAnswer,
                                explanation = if (graded.explanation.isNotBlank() && graded.explanation != "N/A") {
                                    graded.explanation
                                } else {
                                    current.explanation
                                }
                            )
                        } else {
                            current
                        }
                    }

                    showResults = true

                    val userId = currentUser?.id ?: "guest"
                    val prefs = context.getSharedPreferences("sparking_quiz_prefs", android.content.Context.MODE_PRIVATE)
                    val seenKey = "seen_questions_${com.sparkingpathshala.app.security.SecurityUtils.opaquePrefsKeySuffix(userId)}_${quizId}"
                    val seenSet = prefs.getStringSet(seenKey, emptySet())?.toMutableSet() ?: mutableSetOf()
                    seenSet.addAll(activeQuestions.map { it.id })
                    prefs.edit(commit = true) { putStringSet(seenKey, seenSet) }
                }.onFailure { err ->
                    val msg = com.sparkingpathshala.app.security.SecurityUtils.maskErrorMessage(
                        err,
                        "Quiz submission failed. Please retry."
                    )
                    Toast.makeText(context, "Submission failed: $msg", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    if (showSubmitConfirmation) {
        AlertDialog(
            onDismissRequest = { showSubmitConfirmation = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🏁", fontSize = 20.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Submit Quiz for Grading?", fontWeight = FontWeight.Bold, color = BrandRuby)
                }
            },
            text = {
                Column {
                    Text(
                        text = "You have answered ${userAnswers.size} of ${questions.size} questions.",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (userAnswers.size < questions.size) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "⚠️ You have ${questions.size - userAnswers.size} unanswered questions. Unanswered questions will receive 0 marks.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.error,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Submit now to view your score breakdown, solutions, and earn streak XP!",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSubmitConfirmation = false
                        performQuizSubmission()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandRuby),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Submit Now", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitConfirmation = false }) {
                    Text("Review Questions", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    if (showExitConfirmation) {
        AlertDialog(
            onDismissRequest = { showExitConfirmation = false },
            title = { Text("Exit Quiz?", fontWeight = FontWeight.Bold, color = BrandPrimary) },
            text = { Text("Are you sure you want to exit? Your answers and quiz progress will be lost.") },
            confirmButton = {
                Button(
                    onClick = {
                        showExitConfirmation = false
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Exit", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirmation = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    if (questions.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        color = BrandAccent,
                        modifier = Modifier.size(48.dp),
                        strokeWidth = 3.5.dp
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Curating Your Quiz",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Aligning questions with official CBSE NCERT curriculum...",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (showOfflineOption) {
                        Spacer(modifier = Modifier.height(24.dp))
                        AppPrimaryButton(
                            onClick = { loadOfflineFallback() },
                            containerColor = BrandPrimary,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Start Immediately (Offline Bank)", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(onClick = onBack) {
                            Text("Go Back", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    } else if (isSubmitting) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = BrandAccent)
                Spacer(modifier = Modifier.height(16.dp))
                Text("Submitting your answers for grading...", fontWeight = FontWeight.Bold, color = BrandPrimary)
            }
        }
    } else if (showResults) {
        if (isReviewMode) {
            QuizReviewContent(
                questions = questions,
                userAnswers = userAnswers,
                onBackToSummary = { isReviewMode = false }
            )
        } else {
            QuizSummaryScreen(
                score = finalScore,
                totalQuestions = finalTotalQuestions,
                isPractice = quizId == "practice_quiz" || quizId.startsWith("practice_"),
                onRetry = {
                    val finishedIds = activeQuestions.map { it.id }.toSet()
                    lastRoundIds = finishedIds
                    val userId = currentUser?.id ?: "guest"
                    val prefs = context.getSharedPreferences("sparking_quiz_prefs", android.content.Context.MODE_PRIVATE)
                    val seenKey = "seen_questions_${com.sparkingpathshala.app.security.SecurityUtils.opaquePrefsKeySuffix(userId)}_${quizId}"
                    val seenSet = prefs.getStringSet(seenKey, emptySet())?.toMutableSet() ?: mutableSetOf()
                    seenSet.addAll(finishedIds)
                    prefs.edit(commit = true) { putStringSet(seenKey, seenSet) }

                    currentQuestionIndex = 0
                    userAnswers.clear()
                    isSubmitting = false
                    showResults = false
                    isReviewMode = false
                    finalScore = 0
                    finalTotalQuestions = 0
                    activeQuestions = emptyList()
                    retryTrigger++
                },
                onReview = {
                    isReviewMode = true
                },
                onHome = onBack
            )
        }
    } else {
        val safeIndex = currentQuestionIndex.coerceIn(0, (questions.size - 1).coerceAtLeast(0))
        val currentQuestion = questions[safeIndex]
        val selectedOption = userAnswers[currentQuestion.id]
        val allQuestionsAnswered = questions.isNotEmpty() && userAnswers.size == questions.size
        val canSubmit = !isSubmitting && allQuestionsAnswered

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                if (questions.isNotEmpty()) "Question ${currentQuestionIndex + 1} of ${questions.size}" else "Quiz Arena",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text("॥ इतः सम्भवति ॥ · ${currentQuiz?.title ?: "Speed Arena"}", fontSize = 11.sp, color = BrandAccent)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            if (!showResults) {
                                showExitConfirmation = true
                            } else {
                                onBack()
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (canSubmit) BrandAccent else BrandAccent.copy(alpha = 0.4f),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clickable(enabled = canSubmit) {
                                    showSubmitConfirmation = true
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (canSubmit) Color.Black else Color.Black.copy(alpha = 0.45f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "Submit",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    color = if (canSubmit) Color.Black else Color.Black.copy(alpha = 0.45f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "(${userAnswers.size}/${questions.size})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = Color.Black.copy(alpha = if (canSubmit) 0.8f else 0.45f)
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = BrandRuby,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White
                    )
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Progress tracker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = currentQuiz?.subject ?: currentQuiz?.title ?: "MCQ Practice Arena",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandRuby
                    )
                    Text(
                        text = "${userAnswers.size} Answered",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Progress Bar
                LinearProgressIndicator(
                    progress = { if (questions.isNotEmpty()) ((currentQuestionIndex + 1).toFloat() / questions.size).coerceIn(0f, 1f) else 0f },
                    color = BrandAccent,
                    trackColor = Color.LightGray.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Interactive Question Navigator Palette
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    questions.forEachIndexed { idx, q ->
                        val isAnswered = userAnswers.containsKey(q.id)
                        val isCurrent = idx == currentQuestionIndex
                        val canJumpTo = idx <= currentQuestionIndex || isAnswered || (idx == currentQuestionIndex + 1 && selectedOption != null)
                        Surface(
                            shape = CircleShape,
                            color = when {
                                isCurrent -> BrandAccent
                                isAnswered -> BrandRuby
                                else -> Color.LightGray.copy(alpha = 0.35f)
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .clickable(enabled = canJumpTo) { currentQuestionIndex = idx }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${idx + 1}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = when {
                                        isCurrent -> Color.Black
                                        isAnswered -> Color.White
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Question Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Text(
                        text = currentQuestion.questionText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(18.dp),
                        textAlign = TextAlign.Start,
                        lineHeight = 24.sp
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Option Cards
                val options = listOf(
                    currentQuestion.optionA,
                    currentQuestion.optionB,
                    currentQuestion.optionC,
                    currentQuestion.optionD
                )

                options.forEachIndexed { index, optionText ->
                    val isSelected = index == selectedOption
                    val isDark = LocalThemeIsDark.current
                    val cardColor = if (isSelected) {
                        if (isDark) BrandRuby.copy(alpha = 0.25f) else Color(0xFFFFF1F2)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                    val borderColor = if (isSelected) BrandRuby else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    val labelColor = if (isSelected) {
                        if (isDark) Color(0xFFFDA4AF) else BrandRuby
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .border(2.dp, borderColor, RoundedCornerShape(12.dp))
                            .clickable(enabled = selectedOption == null) {
                                userAnswers[currentQuestion.id] = index
                            },
                        colors = CardDefaults.cardColors(containerColor = cardColor),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Circular tag: A, B, C, D
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(
                                        color = if (isSelected) labelColor.copy(alpha = 0.15f) else Color.LightGray.copy(alpha = 0.3f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = ('A'.code + index).toChar().toString(),
                                    fontWeight = FontWeight.Bold,
                                    color = labelColor,
                                    fontSize = 12.sp
                                )
                            }
                            
                            Spacer(modifier = Modifier.width(16.dp))
                            
                            Text(
                                text = optionText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = labelColor
                            )

                            if (isSelected) {
                                Spacer(modifier = Modifier.weight(1f))
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Locked",
                                    tint = BrandRuby,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Navigation Controls (Previous & Next)
                val isLastQuestion = currentQuestionIndex == questions.size - 1

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (currentQuestionIndex > 0) {
                        AppOutlinedButton(
                            onClick = { currentQuestionIndex-- },
                            strokeColor = BrandRuby,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = BrandRuby)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Previous", fontWeight = FontWeight.Bold, color = BrandRuby)
                        }
                    }

                    if (!isLastQuestion) {
                        AppPrimaryButton(
                            onClick = { currentQuestionIndex++ },
                            enabled = selectedOption != null,
                            containerColor = BrandRuby,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Text(
                                "Next Question",
                                fontWeight = FontWeight.Bold,
                                color = if (selectedOption != null) Color.White else Color.White.copy(alpha = 0.7f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = if (selectedOption != null) Color.White else Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }

                if (!isLastQuestion && selectedOption == null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Please select an answer before moving to the next question.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                if (isLastQuestion || allQuestionsAnswered) {
                    Spacer(modifier = Modifier.height(14.dp))

                    AppPrimaryButton(
                        onClick = { showSubmitConfirmation = true },
                        enabled = canSubmit,
                        containerColor = BrandAccent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (canSubmit) Color.Black else Color.White.copy(alpha = 0.7f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (allQuestionsAnswered) {
                                "Submit Quiz for Grading"
                            } else {
                                "Answer All Questions to Submit (${userAnswers.size}/${questions.size})"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = if (canSubmit) Color.Black else Color.White.copy(alpha = 0.7f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }
}
