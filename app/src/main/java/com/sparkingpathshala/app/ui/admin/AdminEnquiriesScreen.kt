package com.sparkingpathshala.app.ui.admin

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.ContactSupport
import androidx.compose.material.icons.filled.*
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
import com.sparkingpathshala.app.data.remote.EnquiryInfo
import com.sparkingpathshala.app.data.remote.UpdateEnquiryRequest
import com.sparkingpathshala.app.ui.common.AppFilterChip
import com.sparkingpathshala.app.ui.common.AppSearchField
import com.sparkingpathshala.app.ui.common.AppStatusBadge
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.theme.SemanticTone
import com.sparkingpathshala.app.ui.theme.semanticSurfaceColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class EnquiryTabCategory {
    ENQUIRIES,
    ADMISSION,
    AI_COURSE
}

internal fun classifyEnquiry(enquiry: EnquiryInfo): EnquiryTabCategory {
    val subj = enquiry.subject.orEmpty().lowercase()
    val msg = enquiry.message.lowercase()
    if (subj.contains("ai course") || subj.contains("ai basic") || msg.contains("free_ai_course")) {
        return EnquiryTabCategory.AI_COURSE
    }
    if (subj.contains("admission") || subj.contains("registration") || msg.contains("admission_registration")) {
        return EnquiryTabCategory.ADMISSION
    }
    return EnquiryTabCategory.ENQUIRIES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminEnquiriesScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var enquiriesList by remember { mutableStateOf<List<EnquiryInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf("All") }
    var selectedCategory by remember { mutableStateOf(EnquiryTabCategory.ENQUIRIES) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var showEditDialog by remember { mutableStateOf(false) }
    var selectedEnquiry by remember { mutableStateOf<EnquiryInfo?>(null) }
    val coroutineScope = rememberCoroutineScope()
    var sseDebounceJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun loadEnquiries(silent: Boolean = false) {
        if (!silent && enquiriesList.isEmpty()) {
            isLoading = true
        } else {
            isRefreshing = true
        }
        loadError = null
        viewModel.getAdminEnquiries { result ->
            isLoading = false
            isRefreshing = false
            result.onSuccess { list ->
                enquiriesList = list
                loadError = null
            }.onFailure { exception ->
                loadError = exception.localizedMessage ?: "Failed to load enquiries."
                Toast.makeText(context, "Failed to load enquiries: ${exception.localizedMessage}", Toast.LENGTH_LONG).show()
                if (com.sparkingpathshala.app.BuildConfig.DEBUG) {
                    Log.w("AdminEnquiries", "Failed to load enquiries: ${exception.javaClass.simpleName}")
                }
            }
        }
    }

    val isAppInForeground by com.sparkingpathshala.app.core.AppForegroundMonitor.isForeground.collectAsState()

    LaunchedEffect(isAppInForeground) {
        if (!isAppInForeground) return@LaunchedEffect
        // Initial or foreground-resume load
        loadEnquiries(silent = enquiriesList.isNotEmpty())

        // Connect real-time Server-Sent Events stream with 500ms debounce to avoid reload storms
        val call = viewModel.listenToEnquiriesStream {
            sseDebounceJob?.cancel()
            sseDebounceJob = coroutineScope.launch {
                delay(500L)
                loadEnquiries(silent = true)
            }
        }

        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            sseDebounceJob?.cancel()
            call?.cancel()
        }
    }

    var displayedLimit by remember { mutableIntStateOf(15) }

    LaunchedEffect(searchQuery, selectedStatusFilter, selectedCategory) {
        displayedLimit = 15
    }

    val generalEnquiries = remember(enquiriesList) {
        enquiriesList.filter { classifyEnquiry(it) == EnquiryTabCategory.ENQUIRIES }
    }
    val admissionEnquiries = remember(enquiriesList) {
        enquiriesList.filter { classifyEnquiry(it) == EnquiryTabCategory.ADMISSION }
    }
    val aiCourseEnquiries = remember(enquiriesList) {
        enquiriesList.filter { classifyEnquiry(it) == EnquiryTabCategory.AI_COURSE }
    }

    val activeCategoryList = when (selectedCategory) {
        EnquiryTabCategory.ENQUIRIES -> generalEnquiries
        EnquiryTabCategory.ADMISSION -> admissionEnquiries
        EnquiryTabCategory.AI_COURSE -> aiCourseEnquiries
    }

    val filteredEnquiries = remember(activeCategoryList, searchQuery, selectedStatusFilter) {
        var result = activeCategoryList
        if (searchQuery.isNotBlank()) {
            result = result.filter {
                it.name.contains(searchQuery, ignoreCase = true) ||
                it.email.contains(searchQuery, ignoreCase = true) ||
                it.mobile.contains(searchQuery) ||
                (it.subject ?: "").contains(searchQuery, ignoreCase = true)
            }
        }
        if (selectedStatusFilter != "All") {
            result = result.filter { it.status.equals(selectedStatusFilter, ignoreCase = true) }
        }
        result
    }

    val paginatedEnquiries = remember(filteredEnquiries, displayedLimit) {
        filteredEnquiries.take(displayedLimit)
    }

    Scaffold(
        topBar = {
            com.sparkingpathshala.app.ui.common.AppTopBar(
                title = "Student Enquiries",
                onNavigationClick = onBack,
                actions = {
                    IconButton(onClick = { loadEnquiries(silent = false) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Enquiries")
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (isRefreshing) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Separate top-level tabs for General Enquiries, Admission Forms, and Free AI Course
                val categoryTabs = listOf(
                    EnquiryTabCategory.ENQUIRIES to "Enquiries (${generalEnquiries.size})",
                    EnquiryTabCategory.ADMISSION to "Admission (${admissionEnquiries.size})",
                    EnquiryTabCategory.AI_COURSE to "AI Course (${aiCourseEnquiries.size})"
                )
                PrimaryTabRow(
                    selectedTabIndex = categoryTabs.indexOfFirst { it.first == selectedCategory }.coerceAtLeast(0),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    categoryTabs.forEach { (category, label) ->
                        val isSelected = selectedCategory == category
                        Tab(
                            selected = isSelected,
                            onClick = { selectedCategory = category },
                            text = {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                )
                            }
                        )
                    }
                }

                // Search bar
                AppSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = when (selectedCategory) {
                        EnquiryTabCategory.ADMISSION -> "Search admission name, email, or mobile..."
                        EnquiryTabCategory.AI_COURSE -> "Search AI course name, email, or mobile..."
                        EnquiryTabCategory.ENQUIRIES -> "Search enquiry name, email, or mobile..."
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )

                // Status filter chips
                val filterOptions = listOf("All", "Pending", "Contacted", "Closed", "Ignored")
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filterOptions) { status ->
                        AppFilterChip(
                            selected = selectedStatusFilter == status,
                            onClick = { selectedStatusFilter = status },
                            label = status
                        )
                    }
                }

                loadError?.let { err ->
                    val errColors = semanticSurfaceColors(SemanticTone.ERROR)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = errColors.container,
                        border = androidx.compose.foundation.BorderStroke(1.dp, errColors.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(err, color = errColors.content, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { loadEnquiries(silent = false) }) {
                                Text("Retry", color = errColors.content, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else if (filteredEnquiries.isEmpty()) {
                    val emptyTitle = when (selectedCategory) {
                        EnquiryTabCategory.ADMISSION -> "No Admission Forms"
                        EnquiryTabCategory.AI_COURSE -> "No AI Course Forms"
                        EnquiryTabCategory.ENQUIRIES -> "No General Enquiries"
                    }
                    val emptySubtitle = when (selectedCategory) {
                        EnquiryTabCategory.ADMISSION -> "Admission Registration form submissions appear here separately from enquiries and AI course forms."
                        EnquiryTabCategory.AI_COURSE -> "Free Weekly AI Course applications appear here separately from enquiries and admission forms."
                        EnquiryTabCategory.ENQUIRIES -> "General student enquiries from the website or app appear here."
                    }
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Filled.ContactSupport,
                        title = emptyTitle,
                        subtitle = emptySubtitle,
                        actionLabel = "Refresh",
                        onAction = { loadEnquiries(silent = false) },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    )
                } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(paginatedEnquiries, key = { it.id }, contentType = { "enquiry" }) { enq ->
                                EnquiryItemCard(
                                    enquiry = enq,
                                    onQuickApprove = {
                                        viewModel.updateAdminEnquiry(
                                            enq.id,
                                            UpdateEnquiryRequest(status = "admitted", remarks = enq.remarks ?: "Approved by admin")
                                        ) { result ->
                                            if (result.isSuccess) {
                                                Toast.makeText(context, "Approved!", Toast.LENGTH_SHORT).show()
                                                loadEnquiries(silent = true)
                                            } else {
                                                Toast.makeText(context, "Approve failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    onQuickReject = {
                                        viewModel.updateAdminEnquiry(
                                            enq.id,
                                            UpdateEnquiryRequest(status = "rejected", remarks = enq.remarks ?: "Rejected by admin")
                                        ) { result ->
                                            if (result.isSuccess) {
                                                Toast.makeText(context, "Rejected.", Toast.LENGTH_SHORT).show()
                                                loadEnquiries(silent = true)
                                            } else {
                                                Toast.makeText(context, "Reject failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    onClick = {
                                        selectedEnquiry = enq
                                        showEditDialog = true
                                    },
                                    onDelete = {
                                        viewModel.deleteAdminEnquiry(enq.id) { result ->
                                            if (result.isSuccess) {
                                                Toast.makeText(context, "Enquiry deleted successfully.", Toast.LENGTH_SHORT).show()
                                                loadEnquiries()
                                            } else {
                                                Toast.makeText(context, "Delete failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                )
                            }

                            if (filteredEnquiries.size > displayedLimit) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        OutlinedButton(
                                            onClick = { displayedLimit += 15 },
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Load More (${paginatedEnquiries.size} of ${filteredEnquiries.size})", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

    val currentEnquiry = selectedEnquiry
    if (showEditDialog && currentEnquiry != null) {
        EnquiryEditDialog(
            enquiry = currentEnquiry,
            onDismiss = {
                showEditDialog = false
                selectedEnquiry = null
            },
            onSubmit = { status, remarks ->
                showEditDialog = false
                viewModel.updateAdminEnquiry(
                    currentEnquiry.id,
                    UpdateEnquiryRequest(status = status, remarks = remarks)
                ) { result ->
                    selectedEnquiry = null
                    if (result.isSuccess) {
                        Toast.makeText(context, "Enquiry updated successfully.", Toast.LENGTH_SHORT).show()
                        loadEnquiries()
                    } else {
                        Toast.makeText(context, "Update failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }
}

@Composable
fun EnquiryItemCard(
    enquiry: EnquiryInfo,
    onQuickApprove: () -> Unit = {},
    onQuickReject: () -> Unit = {},
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val statusTone = when (enquiry.status.uppercase()) {
        "PENDING", "NEW" -> SemanticTone.WARNING
        "CONTACTED", "ADMITTED", "APPROVED" -> SemanticTone.SUCCESS
        "CLOSED" -> SemanticTone.INFO
        "IGNORED", "REJECTED" -> SemanticTone.ERROR
        else -> SemanticTone.INFO
    }
    val statusLabel = when (enquiry.status.uppercase()) {
        "CONTACTED" -> "APPROVED / CONTACTED"
        "IGNORED" -> "REJECTED / IGNORED"
        else -> enquiry.status.uppercase()
    }
    val isPending = enquiry.status.equals("pending", ignoreCase = true) ||
        enquiry.status.equals("new", ignoreCase = true)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Row for Name, Date, and status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = enquiry.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                AppStatusBadge(text = statusLabel, tone = statusTone)
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Subtitles: Email & Mobile
            Text(
                text = "${enquiry.email} | ${enquiry.mobile}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Tags for Class and Subject
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Text(
                        text = enquiry.classSelection,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                if (!enquiry.subject.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Text(
                            text = enquiry.subject,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(10.dp))

            // Message Body
            Text(
                text = enquiry.message,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            if (!enquiry.remarks.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Comment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Remarks: ${enquiry.remarks}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Footer Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPending) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val okTone = semanticSurfaceColors(SemanticTone.SUCCESS)
                        OutlinedButton(
                            onClick = onQuickApprove,
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, okTone.border),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = okTone.content),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Approve", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        val errTone = semanticSurfaceColors(SemanticTone.ERROR)
                        OutlinedButton(
                            onClick = onQuickReject,
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, errTone.border),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = errTone.content),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reject", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClick) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Update", fontWeight = FontWeight.Bold)
                    }

                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnquiryEditDialog(
    enquiry: EnquiryInfo,
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit
) {
    var status by remember { mutableStateOf(enquiry.status) }
    var remarks by remember { mutableStateOf(enquiry.remarks ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Update Enquiry Status",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Info Section
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(text = "Student: ${enquiry.name}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(text = "Enquiry Message: ${enquiry.message}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                // Status Selection RadioButtons
                Text("Select Action/Status:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                val statusOptions = listOf("Pending", "Contacted", "Closed", "Ignored")
                statusOptions.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { status = option }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = status == option,
                            onClick = { status = option }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = option, fontSize = 14.sp)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Remarks TextField
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Follow-up Remarks / Notes") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(status, remarks) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Save Changes", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
