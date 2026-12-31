package com.sparkingpathshala.app.ui.admin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.data.remote.AdminAdmissionItem
import com.sparkingpathshala.app.data.remote.PendingStudentInfo
import com.sparkingpathshala.app.ui.common.AppStatusBadge
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.theme.BrandAccent
import com.sparkingpathshala.app.ui.theme.BrandPrimary
import com.sparkingpathshala.app.ui.theme.SemanticTone
import com.sparkingpathshala.app.ui.theme.semanticSurfaceColors

internal fun isAiCourseAdmission(item: AdminAdmissionItem): Boolean {
    val type = item.formType.orEmpty().trim()
    if (type.isNotEmpty()) {
        return type.contains("ai", ignoreCase = true)
    }
    val ref = item.referenceCode.orEmpty().trim().uppercase()
    if (ref.startsWith("AI-") || ref.startsWith("AIC")) return true
    return !item.preferredSlot.isNullOrBlank() || !item.experienceLevel.isNullOrBlank()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminApprovalsScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var studentsList by remember { mutableStateOf<List<PendingStudentInfo>>(emptyList()) }
    var admissionsList by remember { mutableStateOf<List<AdminAdmissionItem>>(emptyList()) }
    var selectedSection by remember { mutableIntStateOf(0) } // 0: Admission Forms, 1: Free AI Course, 2: Account Signups
    var userPickedTab by remember { mutableStateOf(false) }
    var studentsLoaded by remember { mutableStateOf(false) }
    var admissionsLoaded by remember { mutableStateOf(false) }
    var rejectTarget by remember { mutableStateOf<AdminAdmissionItem?>(null) }
    var rejectReason by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf("Newest First") }
    var pendingLimit by remember { mutableIntStateOf(15) }
    var rejectedLimit by remember { mutableIntStateOf(15) }

    LaunchedEffect(searchQuery, sortOption) {
        pendingLimit = 15
        rejectedLimit = 15
    }

    fun loadPending() {
        isLoading = true
        viewModel.getPendingStudents { result ->
            isLoading = false
            studentsLoaded = true
            result.onSuccess {
                studentsList = it
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Failed to load pending approvals: ${err.localizedMessage ?: "Please check your connection."}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        viewModel.getAdminAdmissions { result ->
            admissionsLoaded = true
            result.onSuccess {
                admissionsList = it
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    "Failed to load form applications: ${err.localizedMessage ?: "Please check your connection."}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        loadPending()
    }

    val admissionForms = remember(admissionsList) {
        admissionsList.filterNot(::isAiCourseAdmission)
    }

    val aiCourseForms = remember(admissionsList) {
        admissionsList.filter(::isAiCourseAdmission)
    }

    val pendingStudents = remember(studentsList, searchQuery, sortOption) {
        val base = studentsList.filter { it.status == "pending_approval" }.filter {
            searchQuery.isBlank() ||
                it.name.contains(searchQuery, ignoreCase = true) ||
                it.email.contains(searchQuery, ignoreCase = true) ||
                it.classSelection.contains(searchQuery, ignoreCase = true)
        }
        when (sortOption) {
            "Name A-Z" -> base.sortedBy { it.name.lowercase() }
            else -> base
        }
    }

    LaunchedEffect(studentsLoaded, admissionsLoaded, admissionForms, aiCourseForms, studentsList) {
        if (!userPickedTab && studentsLoaded && admissionsLoaded) {
            val hasPendingAdmission = admissionForms.any { (it.status ?: "pending").equals("pending", ignoreCase = true) }
            val hasPendingAi = aiCourseForms.any { (it.status ?: "pending").equals("pending", ignoreCase = true) }
            val hasPendingSignup = studentsList.any { it.status == "pending_approval" }
            selectedSection = when {
                hasPendingAdmission -> 0
                hasPendingAi -> 1
                hasPendingSignup -> 2
                else -> selectedSection
            }
        }
    }

    val rejectedStudents = remember(studentsList, searchQuery, sortOption) {
        val base = studentsList.filter { it.status == "rejected" }.filter {
            searchQuery.isBlank() ||
                it.name.contains(searchQuery, ignoreCase = true) ||
                it.email.contains(searchQuery, ignoreCase = true) ||
                it.classSelection.contains(searchQuery, ignoreCase = true)
        }
        when (sortOption) {
            "Name A-Z" -> base.sortedBy { it.name.lowercase() }
            else -> base
        }
    }

    if (rejectTarget != null) {
        AlertDialog(
            onDismissRequest = { rejectTarget = null; rejectReason = "" },
            title = { Text("Reject Application", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Add a note explaining why ${rejectTarget?.studentName ?: "this application"} is being rejected:",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        placeholder = { Text("Rejection note / reason...") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                com.sparkingpathshala.app.ui.theme.AppDangerButton(
                    text = "Reject",
                    onClick = {
                        val target = rejectTarget ?: return@AppDangerButton
                        val note = rejectReason.trim().ifBlank { "Rejected by admin" }
                        val isAiTarget = isAiCourseAdmission(target)
                        rejectTarget = null
                        rejectReason = ""
                        val onRejectResult: (Result<String>) -> Unit = { res ->
                            res.onSuccess { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                loadPending()
                            }.onFailure { err ->
                                Toast.makeText(context, err.localizedMessage ?: "Reject failed", Toast.LENGTH_LONG).show()
                            }
                        }
                        if (isAiTarget) {
                            viewModel.rejectAiRegistration(target.id, note, onRejectResult)
                        } else {
                            viewModel.rejectAdmission(target.id, note, onRejectResult)
                        }
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null; rejectReason = "" }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            com.sparkingpathshala.app.ui.common.AppTopBar(
                title = "Student Approvals Portal",
                onNavigationClick = onBack
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(paddingValues)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedSection,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(
                    selected = selectedSection == 0,
                    onClick = { userPickedTab = true; selectedSection = 0 },
                    text = {
                        Text(
                            text = "Admission (${admissionForms.size})",
                            fontWeight = if (selectedSection == 0) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                Tab(
                    selected = selectedSection == 1,
                    onClick = { userPickedTab = true; selectedSection = 1 },
                    text = {
                        Text(
                            text = "AI Course (${aiCourseForms.size})",
                            fontWeight = if (selectedSection == 1) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
                Tab(
                    selected = selectedSection == 2,
                    onClick = { userPickedTab = true; selectedSection = 2 },
                    text = {
                        Text(
                            text = "Signups (${pendingStudents.size})",
                            fontWeight = if (selectedSection == 2) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (selectedSection == 0 || selectedSection == 1) {
                val isAiTab = selectedSection == 1
                val activeSourceList = if (isAiTab) aiCourseForms else admissionForms
                val filteredAdmissions = remember(activeSourceList, searchQuery) {
                    activeSourceList.filter { item ->
                        searchQuery.isBlank() ||
                            (item.studentName ?: "").contains(searchQuery, ignoreCase = true) ||
                            (item.email ?: "").contains(searchQuery, ignoreCase = true) ||
                            (item.referenceCode ?: "").contains(searchQuery, ignoreCase = true) ||
                            (item.classSelection ?: "").contains(searchQuery, ignoreCase = true)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        com.sparkingpathshala.app.ui.common.AppSearchField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = if (isAiTab) {
                                "Search AI course ref, name, email, or class..."
                            } else {
                                "Search admission ref, name, email, or class..."
                            }
                        )
                    }
                    if (filteredAdmissions.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Default.HowToReg,
                                title = if (isAiTab) "No AI Course Forms" else "No Admission Forms",
                                subtitle = if (isAiTab) {
                                    "Email-verified Free Weekly AI Course applications appear here separately for approval."
                                } else {
                                    "Submitted Admission Registration forms appear here separately for approval."
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp)
                            )
                        }
                    } else {
                        items(filteredAdmissions, key = { "adm_${it.id}" }) { app ->
                            val isAi = isAiCourseAdmission(app)
                            val st = (app.status ?: "pending").lowercase()
                            val badgeTone = when (st) {
                                "approved", "admitted" -> SemanticTone.SUCCESS
                                "rejected" -> SemanticTone.ERROR
                                else -> SemanticTone.WARNING
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = app.studentName ?: "Applicant",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        AppStatusBadge(text = st.uppercase(), tone = badgeTone)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (isAi && (app.emailVerified == 1 || !app.emailVerifiedAt.isNullOrBlank())) {
                                            AppStatusBadge(text = "EMAIL VERIFIED", tone = SemanticTone.SUCCESS)
                                        }
                                        if (!app.referenceCode.isNullOrBlank()) {
                                            AppStatusBadge(text = app.referenceCode, tone = SemanticTone.INFO)
                                        }
                                    }
                                    Text(
                                        text = "${app.classSelection ?: "—"} • ${app.email ?: "—"} • ${app.mobile ?: "—"}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isAi) {
                                        val aiMeta = listOfNotNull(
                                            app.preferredSlot?.takeIf { it.isNotBlank() }?.let { "Slot: $it" },
                                            app.experienceLevel?.takeIf { it.isNotBlank() }?.let { "Experience: $it" }
                                        ).joinToString(" • ")
                                        if (aiMeta.isNotBlank()) {
                                            Text(
                                                text = aiMeta,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    } else {
                                        val parentLabel = app.fatherName?.takeIf { it.isNotBlank() }
                                            ?: app.parentName?.takeIf { it.isNotBlank() }
                                        if (parentLabel != null) {
                                            Text(
                                                text = "Parent: $parentLabel",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (!app.schoolName.isNullOrBlank()) {
                                        Text(
                                            text = "School: ${app.schoolName}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!app.rejectionReason.isNullOrBlank()) {
                                        Text(
                                            text = "Note: ${app.rejectionReason}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (st == "pending") {
                                            val ok = semanticSurfaceColors(SemanticTone.SUCCESS)
                                            Button(
                                                onClick = {
                                                    val onApproveResult: (Result<String>) -> Unit = { res ->
                                                        res.onSuccess { msg ->
                                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                            loadPending()
                                                        }.onFailure { err ->
                                                            Toast.makeText(context, err.localizedMessage ?: "Approve failed", Toast.LENGTH_LONG).show()
                                                        }
                                                    }
                                                    if (isAi) {
                                                        viewModel.approveAiRegistration(app.id, onApproveResult)
                                                    } else {
                                                        viewModel.approveAdmission(app.id, onApproveResult)
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = ok.content),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    if (isAi) "Approve Seat" else "Approve & Email ID",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { rejectTarget = app; rejectReason = "" },
                                                shape = RoundedCornerShape(10.dp),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Reject w/ Note", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        } else if (!isAi && (st == "approved" || st == "admitted")) {
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.resendAdmissionCredentials(app.id) { res ->
                                                        res.onSuccess { msg ->
                                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                        }.onFailure { err ->
                                                            Toast.makeText(context, err.localizedMessage ?: "Resend failed", Toast.LENGTH_LONG).show()
                                                        }
                                                    }
                                                },
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text("Resend Credentials", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.sparkingpathshala.app.ui.common.AppSearchField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = "Search student name, email, or class..."
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Newest First", "Name A-Z").forEach { opt ->
                                    com.sparkingpathshala.app.ui.common.AppFilterChip(
                                        selected = sortOption == opt,
                                        onClick = { sortOption = opt },
                                        label = opt
                                    )
                                }
                            }
                        }
                    }

                    // PENDING SECTION
                    item {
                        Text(
                            text = "Pending Student Approvals",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandAccent
                        )
                    }

                    if (pendingStudents.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Default.HowToReg,
                                title = "No Pending Approvals",
                                subtitle = "All student registrations have been reviewed.",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp)
                            )
                        }
                    } else {
                        items(pendingStudents.take(pendingLimit), key = { it.id }, contentType = { "pending_student" }) { student ->
                            ApprovalRowItem(
                                student = student,
                                onApprove = {
                                    viewModel.approveStudent(student.id) { result ->
                                        if (result.isSuccess) {
                                            Toast.makeText(context, "Student Approved!", Toast.LENGTH_SHORT).show()
                                            loadPending()
                                        } else {
                                            Toast.makeText(context, "Approval failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                onReject = {
                                    viewModel.rejectStudent(student.id) { result ->
                                        if (result.isSuccess) {
                                            Toast.makeText(context, "Student Rejected!", Toast.LENGTH_SHORT).show()
                                            loadPending()
                                        } else {
                                            Toast.makeText(context, "Rejection failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                onDelete = {
                                    viewModel.deleteStudent(student.id) { result ->
                                        if (result.isSuccess) {
                                            Toast.makeText(context, "Student Deleted Completely!", Toast.LENGTH_SHORT).show()
                                            loadPending()
                                        } else {
                                            Toast.makeText(context, "Deletion failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            )
                        }
                        if (pendingStudents.size > pendingLimit) {
                            item {
                                com.sparkingpathshala.app.ui.theme.AppPrimaryButton(
                                    onClick = { pendingLimit += 15 },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Load More Pending (${pendingStudents.size - pendingLimit} remaining)")
                                }
                            }
                        }
                    }

                    // REJECTED SECTION
                    item {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Rejected Student Approvals",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandAccent
                        )
                    }

                    if (rejectedStudents.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = "No rejected applications at this time.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                }
                            }
                        }
                    } else {
                        items(rejectedStudents.take(rejectedLimit), key = { it.id }, contentType = { "rejected_student" }) { student ->
                            ApprovalRowItem(
                                student = student,
                                onApprove = {
                                    viewModel.approveStudent(student.id) { result ->
                                        if (result.isSuccess) {
                                            Toast.makeText(context, "Student Approved!", Toast.LENGTH_SHORT).show()
                                            loadPending()
                                        } else {
                                            Toast.makeText(context, "Approval failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                onReject = null, // Already rejected
                                onDelete = {
                                    viewModel.deleteStudent(student.id) { result ->
                                        if (result.isSuccess) {
                                            Toast.makeText(context, "Student Deleted Completely!", Toast.LENGTH_SHORT).show()
                                            loadPending()
                                        } else {
                                            Toast.makeText(context, "Deletion failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            )
                        }
                        if (rejectedStudents.size > rejectedLimit) {
                            item {
                                com.sparkingpathshala.app.ui.theme.AppPrimaryButton(
                                    onClick = { rejectedLimit += 15 },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Load More Rejected (${rejectedStudents.size - rejectedLimit} remaining)")
                                }
                            }
                        }
                    }

                    // FOOTER
                    item {
                        Spacer(modifier = Modifier.height(20.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "All rights reserved Sparking Pathshala 2027.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
fun ApprovalRowItem(
    student: PendingStudentInfo,
    onApprove: () -> Unit,
    onReject: (() -> Unit)?,
    onDelete: () -> Unit
) {
    val borderColor = when (student.status) {
        "pending_approval" -> BrandAccent.copy(alpha = 0.8f)
        "rejected" -> MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
        else -> BrandPrimary.copy(alpha = 0.1f)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Student Main details
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = student.name,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    if (student.isResignup == 1) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Text(
                                text = "RE-SIGNUP",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Email: ",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = student.email,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        fontWeight = FontWeight.SemiBold
                    )
                    
                    student.mobile?.let { mobile ->
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Mobile: ",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = mobile,
                            fontSize = 12.sp,
                            color = BrandAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Class: ",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = student.classSelection,
                        fontSize = 12.sp,
                        color = BrandPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))

            // Action buttons row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onApprove,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandAccent,
                        contentColor = Color.Black
                    ),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    modifier = Modifier.weight(1.0f),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Text("APPROVE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                if (onReject != null) {
                    OutlinedButton(
                        onClick = onReject,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BrandAccent.copy(alpha = 0.8f)),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        modifier = Modifier.weight(1.0f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandAccent),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Text("REJECT", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // DELETE COMPLETELY (Outline button with gray text)
                OutlinedButton(
                    onClick = onDelete,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.LightGray),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    modifier = Modifier.weight(1.2f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Text("DELETE COMPLETELY", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
