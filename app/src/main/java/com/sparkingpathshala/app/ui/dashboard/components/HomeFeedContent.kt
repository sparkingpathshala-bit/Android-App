package com.sparkingpathshala.app.ui.dashboard.components

import android.widget.Toast
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.ui.common.AppStatusBadge
import com.sparkingpathshala.app.ui.common.DeleteAccountConfirmationDialog
import com.sparkingpathshala.app.ui.common.LogoutConfirmationDialog
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.dashboard.SyncState
import com.sparkingpathshala.app.ui.theme.*
import com.sparkingpathshala.app.utils.AppConstants

@Composable
fun HomeTabContent(
    viewModel: DashboardViewModel,
    paddingValues: PaddingValues = PaddingValues(),
    onOpenDrawer: () -> Unit = {},
    onNavigateToFees: () -> Unit,
    onNavigateToResults: () -> Unit,
    onNavigateToAttendance: () -> Unit,
    onNavigateToOnDemand: () -> Unit,
    onNavigateToPremiumMaterial: () -> Unit = {},
    onNavigateToHomework: () -> Unit = {},
    onNavigateToAdminHomework: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onNavigateToDownloads: () -> Unit = {},
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
    onNavigateToAdminRecords: (Int) -> Unit = { _ -> },
    onNavigateToAdminStudyMaterial: () -> Unit = {},
    onNavigateToAdminApprovals: () -> Unit = {},
    onNavigateToQuiz: () -> Unit = {},
    onNavigateToAdminQuizzes: () -> Unit = {},
    onNavigateToAdminStudents: () -> Unit = {},
    onNavigateToAdminEnquiries: () -> Unit = {}
) {
    val user by viewModel.user.collectAsState()
    val unreadNotifCount by viewModel.unreadNotificationCount.collectAsState()
    val versionInfo by viewModel.versionInfo.collectAsState()
    val context = LocalContext.current
    val isBillingAdmin = user.isAdmin()

    var totalStudentsCount by remember { mutableIntStateOf(0) }
    var pendingApprovalsCount by remember { mutableIntStateOf(0) }
    var totalDoubtTicketsCount by remember { mutableIntStateOf(0) }
    var activeQuizzesCount by remember { mutableIntStateOf(0) }
    var pendingSignupsCount by remember { mutableIntStateOf(0) }
    var pendingFormsCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(user?.id, user?.role) {
        if (user.isAdmin()) {
            viewModel.getAdminStudents { res ->
                res.onSuccess { totalStudentsCount = it.size }
            }
            viewModel.getPendingStudents { res ->
                res.onSuccess {
                    pendingSignupsCount = it.count { s ->
                        s.status == "pending_approval" || s.status == "pending"
                    }
                    pendingApprovalsCount = pendingSignupsCount + pendingFormsCount
                }
            }
            viewModel.getAdminAdmissions { res ->
                res.onSuccess { list ->
                    pendingFormsCount = list.count { item ->
                        (item.status ?: "pending").equals("pending", ignoreCase = true)
                    }
                    pendingApprovalsCount = pendingSignupsCount + pendingFormsCount
                }
            }
            viewModel.getAdminDoubts { res ->
                res.onSuccess { totalDoubtTicketsCount = it.count { d -> d.status.lowercase() != "resolved" } }
            }
            viewModel.getAdminQuizzes { res ->
                res.onSuccess { activeQuizzesCount = it.size }
            }
        }
    }

    val fees by viewModel.fees.collectAsState()
    val results by viewModel.results.collectAsState()
    val attendance by viewModel.attendance.collectAsState()
    val quizzes by viewModel.quizzes.collectAsState()
    val homeworkList by viewModel.homeworkList.collectAsState()
    val guestSelectedClass by viewModel.guestSelectedClass.collectAsState()
    val downloadedCount by viewModel.downloadedCount.collectAsState()
    val syncState by viewModel.syncState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isGuest = user.isGuest()

    val pendingFees = remember(fees) {
        fees.filter { !it.isPaid }.sumOf { it.amount }
    }
    val formattedPendingFees = remember(pendingFees) {
        val formatter = java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("en-IN"))
        val rounded = pendingFees.toLong()
        if (pendingFees == rounded.toDouble()) {
            "₹${formatter.format(rounded)}"
        } else {
            "₹${String.format(java.util.Locale.forLanguageTag("en-IN"), "%,.2f", pendingFees)}"
        }
    }
    val attendancePercentage: Int? = remember(attendance) {
        val totalAttendanceDays = attendance.size
        val presentDays = attendance.count { it.isPresent }
        if (totalAttendanceDays > 0) {
            (presentDays.toFloat() / totalAttendanceDays * 100).toInt()
        } else null
    }

    val averageScore: Int? = remember(results) {
        val valid = results.filter { it.maxMarks > 0 }
        if (valid.isNotEmpty()) {
            (valid.sumOf { it.marksObtained / it.maxMarks } / valid.size * 100).toInt()
        } else null
    }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showGuestClassMenu by remember { mutableStateOf(false) }
    val prefs = remember { context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE) }
    var noticeTitle by remember { mutableStateOf(prefs.getString("notice_title", "") ?: "") }
    var noticeBody by remember { mutableStateOf(prefs.getString("notice_body", "") ?: "") }
    var noticeNote by remember { mutableStateOf(prefs.getString("notice_note", "") ?: "") }
    var showNoticeBanner by remember { mutableStateOf(!prefs.getBoolean("notice_dismissed_key", false)) }
    var showEditNoticeDialog by remember { mutableStateOf(false) }

    if (showEditNoticeDialog) {
        FacultyNoticeEditDialog(
            initialTitle = noticeTitle,
            initialBody = noticeBody,
            initialNote = noticeNote,
            onDismiss = { showEditNoticeDialog = false },
            onPublish = { editTitle, editBody, editNote ->
                noticeTitle = editTitle
                noticeBody = editBody
                noticeNote = editNote
                showNoticeBanner = true
                prefs.edit {
                    putString("notice_title", editTitle)
                    putString("notice_body", editBody)
                    putString("notice_note", editNote)
                    putBoolean("notice_dismissed_key", false)
                }
                viewModel.sendNoticeAnnouncement(editTitle, editBody, editNote)
                showEditNoticeDialog = false
                Toast.makeText(context, "Notice published to all students!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    DeleteAccountConfirmationDialog(
        show = showDeleteDialog,
        onDismiss = { showDeleteDialog = false },
        onConfirm = onDeleteAccount
    )

    LogoutConfirmationDialog(
        show = showLogoutDialog,
        onDismiss = { showLogoutDialog = false },
        onConfirm = onLogout
    )

    val activeClassLabel = if (isGuest) guestSelectedClass else (user?.classLevel ?: "Class 10")
    val homeScrollState = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.syncAll(forceRefresh = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = paddingValues.calculateBottomPadding())
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(homeScrollState)
        ) {
            // Dashboard Hero Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = BrandGradient,
                        shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
                    )
                    .statusBarsPadding()
                    .padding(top = 16.dp, bottom = 24.dp, start = 20.dp, end = 20.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFFFFFBF5))
                                    .clickable(onClickLabel = "Open Navigation Menu", onClick = onOpenDrawer),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(id = com.sparkingpathshala.app.R.drawable.brand_logo),
                                    contentDescription = "Sparking Pathshala Logo - Tap to open menu",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column {
                                val timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
                                val calendar = java.util.Calendar.getInstance(timeZone)
                                val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)
                                val greeting = when (hour) {
                                    in 0..11 -> "Good Morning"
                                    in 12..16 -> "Good Afternoon"
                                    else -> "Good Evening"
                                }
                                Text(
                                    text = "$greeting,",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = user?.name ?: "Student",
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subText = if (user.isAdmin()) "Administrator Portal" else "$activeClassLabel • CBSE / State"
                                Box {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White.copy(alpha = 0.18f),
                                        modifier = Modifier
                                            .padding(top = 3.dp)
                                            .then(if (isGuest) Modifier.clickable { showGuestClassMenu = true } else Modifier)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = subText,
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (isGuest) {
                                                Spacer(modifier = Modifier.width(2.dp))
                                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Select Class", tint = Color.White, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                    if (isGuest) {
                                        val menuTextColor = MaterialTheme.colorScheme.onSurface
                                        DropdownMenu(
                                            expanded = showGuestClassMenu,
                                            onDismissRequest = { showGuestClassMenu = false }
                                        ) {
                                            AppConstants.ALL_CLASSES.forEach { cls ->
                                                DropdownMenuItem(
                                                    text = { Text(cls, color = menuTextColor) },
                                                    onClick = {
                                                        viewModel.setGuestSelectedClass(cls)
                                                        showGuestClassMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewModel.syncAll(forceRefresh = true) },
                                enabled = !isRefreshing,
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(Color.White.copy(alpha = 0.15f), CircleShape)
                            ) {
                                if (isRefreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = "Sync", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            IconButton(
                                onClick = onNavigateToNotifications,
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(Color.White.copy(alpha = 0.15f), CircleShape)
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadNotifCount > 0) {
                                            Badge(containerColor = StatusError, contentColor = Color.White) {
                                                Text("$unreadNotifCount", fontSize = 10.sp)
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Real Academic Goal / Guest Preview Card (never shows fake XP/streaks to real students)
                    val attemptedQuizCount = remember(quizzes) { quizzes.count { it.attempted } }
                    val totalQuizCount = quizzes.size
                    val pendingHomeworkCount = remember(homeworkList) { homeworkList.count { !it.isDownloaded } }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Black.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, BrandAccent.copy(alpha = 0.40f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (isGuest) Icons.Default.Explore else Icons.Default.AutoGraph,
                                        contentDescription = null,
                                        tint = BrandAccentDarkMode,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = when {
                                            isGuest -> "Sample Preview • $guestSelectedClass"
                                            user.isAdmin() -> "Institution Control Center"
                                            else -> "Your Study Progress"
                                        },
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = BrandAccentDarkMode
                                ) {
                                    Text(
                                        text = when {
                                            isGuest -> "Guest Mode"
                                            user.isAdmin() -> "$totalStudentsCount ${if (totalStudentsCount == 1) "Student" else "Students"}"
                                            else -> "$attemptedQuizCount Quizzes"
                                        },
                                        color = Color(0xFF0F172A),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = when {
                                        isGuest -> "Explore practice quizzes & library resources"
                                        user.isAdmin() -> {
                                            val apprWord = if (pendingApprovalsCount == 1) "approval" else "approvals"
                                            val doubtWord = if (totalDoubtTicketsCount == 1) "doubt" else "doubts"
                                            "$pendingApprovalsCount pending $apprWord • $totalDoubtTicketsCount open $doubtWord"
                                        }
                                        totalQuizCount > 0 || pendingHomeworkCount > 0 -> {
                                            val taskWord = if (pendingHomeworkCount == 1) "task" else "tasks"
                                            val quizWord = if (totalQuizCount == 1) "quiz" else "quizzes"
                                            "$pendingHomeworkCount homework $taskWord • $totalQuizCount active $quizWord"
                                        }
                                        else -> "Ready for a quick practice quiz?"
                                    },
                                    color = Color.White.copy(alpha = 0.90f),
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color.White,
                                    modifier = Modifier.clickable {
                                        if (user.isAdmin()) onNavigateToAdminApprovals() else onNavigateToQuiz()
                                    }
                                ) {
                                    Text(
                                        text = if (user.isAdmin()) "Manage →" else "Practice →",
                                        color = BrandCrimson,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Sync Error Banner
            if (syncState is SyncState.Error) {
                val errColors = semanticSurfaceColors(SemanticTone.ERROR)
                Surface(
                    color = errColors.container,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, errColors.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = errColors.content, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = (syncState as SyncState.Error).message,
                                fontSize = 11.sp,
                                color = errColors.content
                            )
                        }
                        TextButton(
                            onClick = { viewModel.syncAll(forceRefresh = true) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Retry", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = errColors.content)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Urgent Faculty Notice Banner (only shown if published or in Guest Sample Preview)
            val hasCustomNotice = noticeTitle.isNotBlank() || noticeBody.isNotBlank()
            if (showNoticeBanner && (hasCustomNotice || isGuest)) {
                FacultyNoticeBanner(
                    title = if (hasCustomNotice) noticeTitle else "Sample Preview: Faculty Notice",
                    body = if (hasCustomNotice) noticeBody else "Scheduled announcements and revision reminders from your teachers appear here.",
                    note = if (hasCustomNotice) noticeNote else "",
                    isAdmin = user.isAdmin(),
                    onDismiss = {
                        showNoticeBanner = false
                        prefs.edit { putBoolean("notice_dismissed_key", true) }
                    },
                    onEdit = { showEditNoticeDialog = true }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Version Update Grace Period Banner
            if (versionInfo.status == DashboardViewModel.ForceUpdateStatus.GRACE_PERIOD_ACTIVE) {
                val warnColors = semanticSurfaceColors(SemanticTone.WARNING)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = warnColors.container,
                    border = BorderStroke(1.dp, warnColors.border)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = warnColors.content)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("New Version Available (${versionInfo.latestVersionName})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = warnColors.content)
                            Text("Update within ${versionInfo.daysRemainingInGrace} days.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AppPrimaryButton(
                            text = "Update",
                            onClick = {
                                try {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, "market://details?id=com.sparkingpathshala.app".toUri())
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    val webIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=com.sparkingpathshala.app".toUri())
                                    context.startActivity(webIntent)
                                }
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Sample Preview Highlight Card (Guest Mode only — never shown as fake live schedule to real students)
            if (isGuest) {
                val primaryTone = semanticSurfaceColors(SemanticTone.PRIMARY)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(primaryTone.container, CircleShape)
                                    .border(1.dp, primaryTone.border, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.School, contentDescription = null, tint = primaryTone.content, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                AppStatusBadge(text = "SAMPLE PREVIEW", tone = SemanticTone.WARNING)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Ask Doubts & Class Support",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("Connect with faculty on $guestSelectedClass topics", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        AppPrimaryButton(
                            text = "Explore",
                            onClick = onNavigateToQuiz
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }

            // Quick Actions Hub
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (user.isAdmin()) "Admin Controls" else "Learning Hub",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "All Tools →",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onOpenDrawer() }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action Pills Grid
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    if (user.isAdmin()) {
                        val successColors = semanticSurfaceColors(SemanticTone.SUCCESS)
                        val warnColors = semanticSurfaceColors(SemanticTone.WARNING)
                        val primaryColors = semanticSurfaceColors(SemanticTone.PRIMARY)
                        val infoColors = semanticSurfaceColors(SemanticTone.INFO)
                        val adminShortcuts = remember(isBillingAdmin, successColors, warnColors, primaryColors, infoColors) {
                            buildList {
                                add(Triple("Attendance", Icons.Default.CheckCircle, (successColors.container to successColors.content) to { onNavigateToAdminRecords(0) }))
                                add(Triple("Test Results", Icons.AutoMirrored.Filled.FactCheck, (warnColors.container to warnColors.content) to { onNavigateToAdminRecords(1) }))
                                if (isBillingAdmin) {
                                    add(Triple("Fee Ledger", Icons.Default.Payments, (primaryColors.container to primaryColors.content) to { onNavigateToAdminRecords(2) }))
                                }
                                add(Triple("Students", Icons.Default.People, (infoColors.container to infoColors.content) to onNavigateToAdminStudents))
                                add(Triple("Upload Notes", Icons.Default.CloudUpload, (successColors.container to successColors.content) to onNavigateToAdminStudyMaterial))
                                add(Triple("Quiz Builder", Icons.AutoMirrored.Filled.Assignment, (warnColors.container to warnColors.content) to onNavigateToAdminQuizzes))
                            }
                        }
                        adminShortcuts.chunked(3).forEachIndexed { idx, row ->
                            if (idx > 0) Spacer(modifier = Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                row.forEach { item ->
                                    val (title, icon, colorsAndAction) = item
                                    val (colors, action) = colorsAndAction
                                    ActionShortcutItem(title, icon, colors.first, colors.second, action)
                                }
                                repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }
                    } else {
                        val successColors = semanticSurfaceColors(SemanticTone.SUCCESS)
                        val warnColors = semanticSurfaceColors(SemanticTone.WARNING)
                        val primaryColors = semanticSurfaceColors(SemanticTone.PRIMARY)
                        val infoColors = semanticSurfaceColors(SemanticTone.INFO)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ActionShortcutItem("Speed Quiz", Icons.Default.Extension, warnColors.container, warnColors.content, onNavigateToQuiz)
                            ActionShortcutItem("Homework", Icons.AutoMirrored.Filled.Assignment, primaryColors.container, primaryColors.content, onNavigateToHomework)
                            ActionShortcutItem("NCERT Notes", Icons.Default.Book, successColors.container, successColors.content, onNavigateToDownloads)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ActionShortcutItem("Ask Doubt", Icons.AutoMirrored.Filled.LiveHelp, primaryColors.container, primaryColors.content, onNavigateToOnDemand)
                            ActionShortcutItem("Report Card", Icons.AutoMirrored.Filled.FactCheck, infoColors.container, infoColors.content, onNavigateToResults)
                            ActionShortcutItem("Fee Receipts", Icons.Default.Payments, successColors.container, successColors.content, onNavigateToFees)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Student Overview (2x2 Cards)
            Text(
                text = if (user.isAdmin()) "Batch Health Overview" else "Academic Progress Vitals",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (!user.isAdmin()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val attendanceColors = semanticSurfaceColors(
                            when {
                                attendancePercentage == null -> SemanticTone.INFO
                                attendancePercentage >= 75 -> SemanticTone.SUCCESS
                                else -> SemanticTone.ERROR
                            }
                        )
                        StatCard(
                            title = "Attendance",
                            value = attendancePercentage?.let { "$it%" } ?: "—",
                            icon = Icons.Default.CalendarToday,
                            iconColor = attendanceColors.content,
                            onClick = onNavigateToAttendance,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (attendancePercentage == null) {
                                Text(
                                    text = "No logs yet",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { attendancePercentage / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = attendanceColors.content,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }

                        val isDue = pendingFees > 0
                        StatCard(
                            title = "Pending Fees",
                            value = formattedPendingFees,
                            icon = Icons.Default.CurrencyRupee,
                            iconColor = semanticSurfaceColors(if (isDue) SemanticTone.ERROR else SemanticTone.SUCCESS).content,
                            onClick = onNavigateToFees,
                            modifier = Modifier.weight(1f)
                        ) {
                            AppStatusBadge(
                                text = if (isDue) "PAY DUE" else "PAID IN FULL",
                                tone = if (isDue) SemanticTone.ERROR else SemanticTone.SUCCESS
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val primaryContent = MaterialTheme.colorScheme.primary
                        StatCard(
                            title = "Average Mark",
                            value = averageScore?.let { "$it%" } ?: "—",
                            icon = Icons.Default.Assessment,
                            iconColor = primaryContent,
                            onClick = onNavigateToResults,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (averageScore == null) {
                                Text(
                                    text = "No scores yet",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { averageScore / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = primaryContent,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }

                        StatCard(
                            title = "Offline Notes",
                            value = "$downloadedCount Files",
                            icon = Icons.Default.FileDownload,
                            iconColor = semanticSurfaceColors(SemanticTone.INFO).content,
                            onClick = onNavigateToDownloads,
                            modifier = Modifier.weight(1f)
                        ) {
                            AppStatusBadge(
                                text = if (downloadedCount > 0) "OFFLINE READY" else "NO FILES YET",
                                tone = SemanticTone.INFO
                            )
                        }
                    }
                }
            } else {
                // Admin Health Overview
                val adminPrimary = semanticSurfaceColors(SemanticTone.PRIMARY).content
                val adminSuccess = semanticSurfaceColors(SemanticTone.SUCCESS).content
                val adminError = semanticSurfaceColors(SemanticTone.ERROR).content
                val adminWarn = semanticSurfaceColors(SemanticTone.WARNING).content
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard(
                            title = "Total Enrolled",
                            value = "$totalStudentsCount",
                            icon = Icons.Default.People,
                            iconColor = adminPrimary,
                            onClick = onNavigateToAdminStudents,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Active Batches", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        val hasPending = pendingApprovalsCount > 0
                        StatCard(
                            title = "Pending Approvals",
                            value = "$pendingApprovalsCount",
                            icon = Icons.Default.HowToReg,
                            iconColor = if (hasPending) adminError else adminSuccess,
                            onClick = onNavigateToAdminApprovals,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (hasPending) "Review Required" else "All Cleared", fontSize = 11.sp, color = if (hasPending) adminError else adminSuccess, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatCard(
                            title = "Open Doubts",
                            value = "$totalDoubtTicketsCount",
                            icon = Icons.AutoMirrored.Filled.LiveHelp,
                            iconColor = adminWarn,
                            onClick = onNavigateToOnDemand,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Awaiting Faculty", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        StatCard(
                            title = "Active Quizzes",
                            value = "$activeQuizzesCount",
                            icon = Icons.Default.Extension,
                            iconColor = adminSuccess,
                            onClick = onNavigateToAdminQuizzes,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Running Live", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Real Subject Performance Cards (derived from student's actual test results; Sample Preview in Guest Mode only)
            val subjectSummaries = remember(results) {
                results.filter { it.maxMarks > 0 }
                    .groupBy { it.subject.ifBlank { "General" } }
                    .mapValues { (_, list) ->
                        val avg = (list.sumOf { it.marksObtained / it.maxMarks } / list.size * 100).toInt().coerceIn(0, 100)
                        avg to list.size
                    }
            }
            if (isGuest || subjectSummaries.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isGuest) "Subjects Overview" else "Subject Performance",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isGuest) {
                        AppStatusBadge(text = "SAMPLE PREVIEW", tone = SemanticTone.WARNING)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isGuest) {
                        listOf(
                            Triple("Mathematics", "Practice MCQs", 0.75f),
                            Triple("Physics", "Core Concepts", 0.60f),
                            Triple("Chemistry", "NCERT Drills", 0.85f)
                        ).forEach { (subj, subtitle, progress) ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .width(170.dp)
                                    .clickable { onNavigateToQuiz() }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(subj, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                    Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                        }
                    } else {
                        subjectSummaries.forEach { (subj, stats) ->
                            val (avgPct, testCount) = stats
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .width(170.dp)
                                    .clickable { onNavigateToResults() }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(subj, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("$testCount ${if (testCount == 1) "test" else "tests"} • $avgPct%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        progress = { avgPct / 100f },
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!user.isAdmin()) {
            Spacer(modifier = Modifier.height(24.dp))

            // Daily Practice Quiz Prompt
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "QUICK PRACTICE CHALLENGE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        AppStatusBadge(
                            text = if (isGuest) "SAMPLE PREVIEW" else activeClassLabel.uppercase(),
                            tone = SemanticTone.PRIMARY
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Sharpen your concepts with a quick class-level MCQ drill in the Quiz Arena.",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    AppPrimaryButton(
                        text = "Start Practice Quiz →",
                        onClick = onNavigateToQuiz,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
        }

        // Pinned Status Bar Scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(BrandGradient)
                .zIndex(10f)
        )
    }
}
