package com.sparkingpathshala.app.ui.quiz

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.data.local.QuizEntity
import com.sparkingpathshala.app.data.local.isAdmin
import com.sparkingpathshala.app.data.local.isGuest
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.common.AppFilterChip
import com.sparkingpathshala.app.ui.common.AppStatusBadge
import com.sparkingpathshala.app.ui.common.AppTopBar
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.theme.*


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizListScreen(
    viewModel: DashboardViewModel,
    paddingValues: PaddingValues = PaddingValues(),
    onOpenDrawer: (() -> Unit)? = null,
    onNavigateToPlayQuiz: (String) -> Unit,
    onNavigateToAdminQuizzes: () -> Unit = {},
    onBack: () -> Unit
) {
    val currentUser by viewModel.user.collectAsState()
    val isGuest = currentUser.isGuest()
    val isAdmin = currentUser.isAdmin()

    if (isAdmin) {
        Scaffold(
            topBar = {
                AppTopBar(
                    title = "Quiz Arena",
                    isDrawerMenu = onOpenDrawer != null,
                    onNavigationClick = { onOpenDrawer?.invoke() ?: onBack() }
                )
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = BrandPrimary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Admin Mode: Quiz Arena",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Quiz participation and scoring is strictly designed for Enrolled Students and Guest Learners.\n\nAs an Administrator, you can create, schedule, AI-generate, and manage quizzes in the Quiz Arena Builder.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            lineHeight = 18.sp
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = onNavigateToAdminQuizzes,
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Assignment, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Quiz Arena Builder", fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Back to Dashboard", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        return
    }

    val guestSelectedClass by viewModel.guestSelectedClass.collectAsState()
    val enrolledClass = if (isGuest) guestSelectedClass else (currentUser?.classLevel ?: "Class 10")

    LaunchedEffect(Unit) {
        viewModel.syncQuizzes()
    }

    val quizzes by viewModel.quizzes.collectAsState()
    val classQuizzes = remember(quizzes, enrolledClass, isGuest) {
        quizzes.filter { 
            if (isGuest) !it.attempted
            else (com.sparkingpathshala.app.ui.common.isClassMatch(it.classLevel, enrolledClass) && !it.attempted)
        }
    }

    var selectedFilterSubject by remember { mutableStateOf("All") }
    val assignedSubjects = remember(classQuizzes) {
        listOf("All") + classQuizzes.map { it.subject }.distinct().sorted()
    }
    
    val filteredAssignedQuizzes = remember(classQuizzes, selectedFilterSubject) {
        if (selectedFilterSubject == "All") classQuizzes
        else classQuizzes.filter { it.subject == selectedFilterSubject }
    }

    val isDark = LocalThemeIsDark.current
    val brandColor = MaterialTheme.colorScheme.primary
    val cardBg = MaterialTheme.colorScheme.surface
    val cardBorderColor = if (isDark) BrandAccent.copy(alpha = 0.3f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)

    val streams = remember { listOf("All", "PCM", "PCB", "Arts", "Commerce") }
    var selectedStream by remember { mutableStateOf("All") }

    val practiceSubjects = remember(enrolledClass, selectedStream) {
        val numberPart = enrolledClass.filter { it.isDigit() }.toIntOrNull()
        if (numberPart != null) {
            when {
                numberPart in 1..5 -> {
                    listOf("Math", "Hindi", "English", "EVS", "SST", "Computer", "GK", "Mental Math")
                }
                numberPart in 6..9 -> {
                    listOf("Math", "Science", "Hindi", "English", "SST", "Computer", "GK", "Hindi Grammar", "English Grammar", "Sanskrit")
                }
                else -> { // Class 10 to 12
                    when (selectedStream) {
                        "All" -> listOf("Physics", "Chemistry", "Math", "Biology", "English", "GK", "Sanskrit", "Geography", "History", "Political Science", "Hindi")
                        "PCM" -> listOf("Physics", "Chemistry", "Math", "English", "GK", "Hindi", "Sanskrit")
                        "PCB" -> listOf("Physics", "Chemistry", "Biology", "English", "GK", "Hindi", "Sanskrit")
                        "Arts" -> listOf("Geography", "History", "Political Science", "English", "Hindi", "Sanskrit", "GK")
                        "Commerce" -> listOf("Math", "English", "GK", "Hindi", "Economics", "Accountancy", "Business Studies")
                        else -> listOf("Physics", "Chemistry", "Math", "Biology", "English", "GK", "Sanskrit", "Geography", "History", "Political Science", "Hindi")
                    }
                }
            }
        } else {
            if (enrolledClass.contains("JEE", ignoreCase = true) || enrolledClass.contains("NEET", ignoreCase = true)) {
                listOf("Physics", "Chemistry", "Math", "Biology", "English")
            } else {
                listOf("Math", "Hindi", "English", "EVS", "SST", "Computer", "GK", "Mental Math")
            }
        }
    }
    var selectedPracticeSubject by remember(practiceSubjects) { mutableStateOf(practiceSubjects.firstOrNull() ?: "Math") }
    var expandedSubjectDropdown by remember { mutableStateOf(false) }
    var selectedQuestionCount by remember { mutableIntStateOf(5) }
    var assignedLimit by remember(selectedFilterSubject) { mutableIntStateOf(10) }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "Quiz Arena",
                subtitle = if (isGuest) "Preview · $enrolledClass" else "Practice & Assigned · $enrolledClass",
                isDrawerMenu = onOpenDrawer != null,
                onNavigationClick = { onOpenDrawer?.invoke() ?: onBack() }
            )
        }
    ) { scaffoldPadding ->
        val effectiveBottomPadding = maxOf(
            scaffoldPadding.calculateBottomPadding(),
            paddingValues.calculateBottomPadding()
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(
                    top = scaffoldPadding.calculateTopPadding(),
                    bottom = effectiveBottomPadding
                )
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            // 1. Personalized Practice Quiz Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = BrandAccent,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Personalized Practice Quiz",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = brandColor
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Test your skills with CBSE/ICSE board-aligned practice questions curated specifically for your class.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        if (isGuest) {
                            var expandedGuestClass by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = guestSelectedClass,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Select Class Level", color = if (isDark) Color.LightGray else MaterialTheme.colorScheme.onSurfaceVariant) },
                                    trailingIcon = {
                                        IconButton(onClick = { expandedGuestClass = true }) {
                                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Dropdown", tint = brandColor)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = brandColor,
                                        unfocusedBorderColor = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else Color.LightGray,
                                        focusedTextColor = if (isDark) Color.White else Color.Black,
                                        unfocusedTextColor = if (isDark) Color.LightGray else Color.DarkGray
                                    )
                                )
                                DropdownMenu(
                                    expanded = expandedGuestClass,
                                    onDismissRequest = { expandedGuestClass = false }
                                ) {
                                    (1..12).forEach { num ->
                                        val className = "Class $num"
                                        DropdownMenuItem(
                                            text = { Text(className, color = MaterialTheme.colorScheme.onSurface) },
                                            onClick = {
                                                viewModel.setGuestSelectedClass(className)
                                                expandedGuestClass = false
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                        }

                        val numberPart = enrolledClass.filter { it.isDigit() }.toIntOrNull()
                        if (numberPart != null && numberPart >= 10) {
                            Text(
                                text = "Select Stream / Subject Group",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = brandColor,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                streams.forEach { stream ->
                                    AppFilterChip(
                                        selected = selectedStream == stream,
                                        onClick = { selectedStream = stream },
                                        label = stream,
                                        leadingIcon = if (selectedStream == stream) Icons.Default.Check else null
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        // Subject Dropdown
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = selectedPracticeSubject,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Select Practice Subject", color = if (isDark) Color.LightGray else MaterialTheme.colorScheme.onSurfaceVariant) },
                                trailingIcon = {
                                    IconButton(onClick = { expandedSubjectDropdown = true }) {
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Dropdown", tint = brandColor)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = brandColor,
                                    unfocusedBorderColor = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else Color.LightGray,
                                    focusedTextColor = if (isDark) Color.White else Color.Black,
                                    unfocusedTextColor = if (isDark) Color.LightGray else Color.DarkGray
                                )
                            )

                            DropdownMenu(
                                expanded = expandedSubjectDropdown,
                                onDismissRequest = { expandedSubjectDropdown = false },
                                modifier = Modifier.fillMaxWidth(0.85f)
                            ) {
                                practiceSubjects.forEach { subj ->
                                    DropdownMenuItem(
                                        text = { Text(subj, color = MaterialTheme.colorScheme.onSurface) },
                                        onClick = {
                                            selectedPracticeSubject = subj
                                            expandedSubjectDropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Question Count Selector
                        Text(
                            text = "Number of Questions",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = brandColor,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(5, 7, 10, 15).forEach { count ->
                                AppFilterChip(
                                    selected = selectedQuestionCount == count,
                                    onClick = { selectedQuestionCount = count },
                                    label = "$count Qs",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        AppPrimaryButton(
                            onClick = {
                                onNavigateToPlayQuiz("practice_${enrolledClass}_${selectedPracticeSubject}_$selectedQuestionCount")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Start Practice Quiz",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }

            // Section Title: Teacher Assigned Quizzes
            item {
                Text(
                    text = "Teacher Assigned Quizzes",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = brandColor,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            // Horizontal Tab Chips for assigned quizzes filter
            if (classQuizzes.isNotEmpty()) {
                item {
                    val tabIdx = assignedSubjects.indexOf(selectedFilterSubject).let { if (it == -1) 0 else it }
                    PrimaryScrollableTabRow(
                        selectedTabIndex = tabIdx,
                        edgePadding = 0.dp,
                        containerColor = Color.Transparent,
                        contentColor = brandColor,
                        divider = {}
                    ) {
                        assignedSubjects.forEach { subject ->
                            Tab(
                                selected = selectedFilterSubject == subject,
                                onClick = { selectedFilterSubject = subject },
                                text = { Text(subject, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                }
            }

            if (filteredAssignedQuizzes.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Default.Quiz,
                        title = "No Quizzes Assigned",
                        subtitle = "There are no teacher-assigned quizzes for $selectedFilterSubject right now. Test your skills with the practice quiz above!",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                    )
                }
            } else {
                items(filteredAssignedQuizzes.take(assignedLimit), key = { it.id }, contentType = { "assigned_quiz" }) { quiz ->
                    QuizCardItem(quiz = quiz, onStart = { onNavigateToPlayQuiz(quiz.id) })
                }
                if (filteredAssignedQuizzes.size > assignedLimit) {
                    item {
                        AppPrimaryButton(
                            onClick = { assignedLimit += 10 },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Load More (${filteredAssignedQuizzes.size - assignedLimit} remaining)")
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(36.dp)) }
        }
    }
}

@Composable
fun QuizCardItem(
    quiz: QuizEntity,
    onStart: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppStatusBadge(
                    text = quiz.subject.uppercase(),
                    tone = SemanticTone.SUCCESS
                )
                Text(
                    text = "${quiz.numQuestions} Qs",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = quiz.title,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = quiz.description,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = Color.LightGray.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(12.dp))

            val isAttempted = quiz.id != "practice_quiz" && quiz.attempted
            AppPrimaryButton(
                onClick = onStart,
                containerColor = if (isAttempted) Color(0xFF2E7D32) else BrandPrimary,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Icon(if (isAttempted) Icons.Default.CheckCircle else Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isAttempted) "View Results" else "Start Quiz", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}
