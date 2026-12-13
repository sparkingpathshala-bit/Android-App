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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.data.remote.PendingStudentInfo
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.theme.BrandAccent
import com.sparkingpathshala.app.ui.theme.BrandPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminApprovalsScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var studentsList by remember { mutableStateOf<List<PendingStudentInfo>>(emptyList()) }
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
            studentsList = result.getOrElse { emptyList() }
        }
    }

    LaunchedEffect(Unit) {
        loadPending()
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

    Scaffold(
        topBar = {
            com.sparkingpathshala.app.ui.common.AppTopBar(
                title = "Student Approvals Portal",
                onNavigationClick = onBack
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(paddingValues)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = BrandPrimary
                )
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
                                text = "All rights reserved Sparking Pathshala 2026.",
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
