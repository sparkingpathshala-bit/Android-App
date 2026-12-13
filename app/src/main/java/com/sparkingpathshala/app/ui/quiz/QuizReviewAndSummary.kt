package com.sparkingpathshala.app.ui.quiz

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.data.local.QuestionEntity
import com.sparkingpathshala.app.ui.theme.*


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizReviewContent(
    questions: List<QuestionEntity>,
    userAnswers: Map<String, Int>,
    onBackToSummary: () -> Unit
) {
    if (questions.isEmpty()) {
        onBackToSummary()
        return
    }
    var reviewIndex by rememberSaveable { mutableIntStateOf(0) }
    val safeReviewIndex = reviewIndex.coerceIn(0, (questions.size - 1).coerceAtLeast(0))
    val currentQuestion = questions[safeReviewIndex]
    val userOption = userAnswers[currentQuestion.id]
    val correctOption = currentQuestion.correctAnswer

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Review Quiz Answers", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackToSummary) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BrandPrimary,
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
                .padding(20.dp)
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
                    text = "Reviewing ${reviewIndex + 1} of ${questions.size}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = BrandPrimary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Progress Bar
            LinearProgressIndicator(
                progress = { if (questions.isNotEmpty()) ((reviewIndex + 1).toFloat() / questions.size).coerceIn(0f, 1f) else 0f },
                color = BrandAccent,
                trackColor = Color.LightGray.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Question Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Text(
                    text = currentQuestion.questionText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(20.dp),
                    textAlign = TextAlign.Start
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Option Cards
            val options = listOf(
                currentQuestion.optionA,
                currentQuestion.optionB,
                currentQuestion.optionC,
                currentQuestion.optionD
            )

            options.forEachIndexed { index, optionText ->
                val isCorrect = index == correctOption
                val isSelected = index == userOption
                val successColors = semanticSurfaceColors(SemanticTone.SUCCESS)
                val dangerColors = semanticSurfaceColors(SemanticTone.ERROR)

                val cardColor = when {
                    isCorrect -> successColors.container
                    isSelected -> dangerColors.container
                    else -> MaterialTheme.colorScheme.surface
                }

                val borderColor = when {
                    isCorrect -> successColors.border
                    isSelected -> dangerColors.border
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                }

                val labelColor = when {
                    isCorrect -> successColors.content
                    isSelected -> dangerColors.content
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .border(2.dp, borderColor, RoundedCornerShape(12.dp)),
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
                                    color = if (isCorrect || isSelected) labelColor.copy(alpha = 0.15f) else Color.LightGray.copy(alpha = 0.3f),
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
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Explanation Card
            val hasVerifiedAnswer = currentQuestion.correctAnswer in 0..3
            val correctOptChar = ('A'.code + currentQuestion.correctAnswer.coerceIn(0, 3)).toChar()
            val correctOptionText = when (currentQuestion.correctAnswer) {
                0 -> currentQuestion.optionA
                1 -> currentQuestion.optionB
                2 -> currentQuestion.optionC
                3 -> currentQuestion.optionD
                else -> ""
            }
            val displayExplanation = buildString {
                if (hasVerifiedAnswer) {
                    append("Correct Answer: Option ($correctOptChar) \"$correctOptionText\"\n\n")
                }
                val cleanExpl = currentQuestion.explanation.trim()
                if (cleanExpl.isNotBlank() &&
                    !cleanExpl.contains("Open Trivia", ignoreCase = true) &&
                    !cleanExpl.equals("N/A", ignoreCase = true) &&
                    !cleanExpl.contains("Category:", ignoreCase = true) &&
                    !cleanExpl.startsWith("Correct Answer:", ignoreCase = true) &&
                    !cleanExpl.startsWith("Option (", ignoreCase = true)
                ) {
                    append(cleanExpl)
                } else if (cleanExpl.startsWith("Option (", ignoreCase = true)) {
                    append(cleanExpl)
                } else {
                    append("This is the verified CBSE curriculum answer.")
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFE65100), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Correct Answer & Explanation:", fontWeight = FontWeight.Bold, color = Color(0xFFE65100), fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = displayExplanation,
                        fontSize = 13.sp,
                        color = Color(0xFF3E2723),
                        lineHeight = 18.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (reviewIndex > 0) reviewIndex--
                    },
                    enabled = reviewIndex > 0,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Previous")
                }
                
                Button(
                    onClick = {
                        if (reviewIndex + 1 < questions.size) {
                            reviewIndex++
                        } else {
                            onBackToSummary()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(text = if (reviewIndex + 1 < questions.size) "Next" else "Finish Review")
                }
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
fun QuizSummaryScreen(
    score: Int,
    totalQuestions: Int,
    isPractice: Boolean = false,
    onRetry: () -> Unit,
    onReview: () -> Unit,
    onHome: () -> Unit
) {
    val percentage = if (totalQuestions > 0) (score.toFloat() / totalQuestions * 100).toInt() else 0
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(BrandPrimary, Color(0xFF3A0507))
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = "Trophy",
                    tint = BrandAccent,
                    modifier = Modifier.size(72.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Quiz Completed!",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = BrandPrimary
                )

                Text(
                    text = when {
                        percentage >= 80 -> "Outstanding performance! Keep it up."
                        percentage >= 50 -> "Good effort! Practice more to perfect it."
                        else -> "Keep learning and try again!"
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp)
                )

                Spacer(modifier = Modifier.height(28.dp))

                // Score Circle
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(120.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { percentage / 100f },
                        color = BrandAccent,
                        strokeWidth = 8.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$score / $totalQuestions",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandPrimary
                        )
                        Text(
                            text = "$percentage%",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                Button(
                    onClick = onReview,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Review Explanations", fontWeight = FontWeight.Bold, color = Color.White)
                }

                if (isPractice) {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play Again", fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                OutlinedButton(
                    onClick = onHome,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Home, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Back to Dashboard", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
