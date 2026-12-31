package com.sparkingpathshala.app.ui.admin

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.data.local.HomeworkEntity
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.homework.HomeworkUploadDialog
import com.sparkingpathshala.app.ui.theme.BrandAccent
import com.sparkingpathshala.app.ui.theme.BrandPrimary
import com.sparkingpathshala.app.ui.theme.SemanticTone
import com.sparkingpathshala.app.ui.theme.semanticSurfaceColors

private val CLASS_OPTIONS = com.sparkingpathshala.app.utils.AppConstants.CLASS_OPTIONS_WITH_ALL

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminHomeworkScreen(
    viewModel: DashboardViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val homeworkList by viewModel.homeworkList.collectAsState()
    val isSyncing by viewModel.isHomeworkSyncing.collectAsState()

    BackHandler {
        onNavigateBack()
    }

    LaunchedEffect(Unit) {
        viewModel.syncHomework()
    }

    var showUploadDialog by remember { mutableStateOf(false) }
    var editingHomework by remember { mutableStateOf<HomeworkEntity?>(null) }
    var selectedClassFilter by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf("Latest First") }
    var showSortMenu by remember { mutableStateOf(false) }
    var displayedLimit by remember { mutableIntStateOf(10) }

    LaunchedEffect(selectedClassFilter, searchQuery, sortOption) {
        displayedLimit = 10
    }

    val filteredList = remember(homeworkList, selectedClassFilter, searchQuery, sortOption) {
        homeworkList.filter { item ->
            val matchesClass = selectedClassFilter == "All" ||
                item.classLevel.equals(selectedClassFilter, ignoreCase = true) ||
                item.classLevel.equals("All", ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.description.contains(searchQuery, ignoreCase = true) ||
                item.subject.contains(searchQuery, ignoreCase = true) ||
                (item.topic?.contains(searchQuery, ignoreCase = true) == true)
            matchesClass && matchesSearch
        }.let { list ->
            when (sortOption) {
                "Due Date" -> list.sortedBy { it.dueDate.ifBlank { "9999" } }
                "Title A-Z" -> list.sortedBy { it.title.lowercase() }
                "Subject" -> list.sortedBy { it.subject.lowercase() }
                else -> list.sortedByDescending { it.createdAt }
            }
        }
    }

    Scaffold(
        topBar = {
            com.sparkingpathshala.app.ui.common.AppTopBar(
                title = "Admin: Homework Hub",
                onNavigationClick = onNavigateBack,
                actions = {
                    IconButton(
                        onClick = { viewModel.syncHomework() },
                        enabled = !isSyncing
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Homework")
                        }
                    }
                    IconButton(onClick = { showUploadDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Upload Homework", tint = MaterialTheme.colorScheme.primary)
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort Homework")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            listOf("Latest First", "Due Date", "Title A-Z", "Subject").forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt, color = MaterialTheme.colorScheme.onSurface) },
                                    onClick = {
                                        sortOption = opt
                                        showSortMenu = false
                                    },
                                    leadingIcon = {
                                        if (sortOption == opt) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showUploadDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                icon = { Icon(Icons.Default.UploadFile, contentDescription = null) },
                text = { Text("New Homework") }
            )
        }
    ) { padding ->
        var showPurgeNotice by remember { mutableStateOf(true) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (isSyncing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                )
            }

            // Dismissible Storage Purge Banner
            if (showPurgeNotice) {
                val tone = semanticSurfaceColors(SemanticTone.SUCCESS)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = tone.container
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Storage, contentDescription = null, tint = tone.content, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Homework older than 30 days auto purged",
                            fontSize = 12.sp,
                            color = tone.content,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showPurgeNotice = false },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                tint = tone.content,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Search Bar
            com.sparkingpathshala.app.ui.common.AppSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search homework...",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            // Class Filter Chips
            SecondaryScrollableTabRow(
                selectedTabIndex = CLASS_OPTIONS.indexOf(selectedClassFilter).coerceAtLeast(0),
                edgePadding = 16.dp,
                divider = {}
            ) {
                CLASS_OPTIONS.forEach { cls ->
                    Tab(
                        selected = selectedClassFilter == cls,
                        onClick = { selectedClassFilter = cls },
                        text = { Text(cls, fontSize = 12.sp) }
                    )
                }
            }

            // List
            if (filteredList.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.UploadFile,
                    title = "No Homework Uploaded",
                    subtitle = "No homework or assignments uploaded for $selectedClassFilter yet.",
                    actionLabel = "New Homework",
                    onAction = { showUploadDialog = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                )
            } else {
                val uniqueFilteredList = remember(filteredList) {
                    filteredList.distinctBy { it.id }
                }
                val paginatedAdminHomework = remember(uniqueFilteredList, displayedLimit) {
                    uniqueFilteredList.take(displayedLimit)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(paginatedAdminHomework, key = { "admin_hw_${it.id}" }) { item ->
                        val rawTitle = item.title
                        val rawDesc = item.description
                        val isAssignment = rawTitle.startsWith("[Assignment]", ignoreCase = true) || rawDesc.contains("Assignment", ignoreCase = true)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            elevation = CardDefaults.cardElevation(2.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (isAssignment) BrandAccent.copy(alpha = 0.15f) else BrandPrimary.copy(alpha = 0.1f)
                                        ) {
                                            Text(
                                                text = if (isAssignment) "Assignment" else "Homework",
                                                color = if (isAssignment) BrandAccent else BrandPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Color.LightGray.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = "${item.classLevel} • ${item.subject}",
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (!item.topic.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(item.topic, fontSize = 11.sp, color = BrandAccent, fontWeight = FontWeight.Medium)
                                        }
                                    }

                                    Row {
                                        IconButton(onClick = { editingHomework = item }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = BrandPrimary, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = {
                                            viewModel.deleteHomework(item.id) { res ->
                                                if (res.isSuccess) {
                                                    Toast.makeText(context, "Deleted homework", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFD32F2F), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                val cleanTitle = rawTitle.removePrefix("[Assignment]").removePrefix("[Homework]").trim().ifBlank { "Homework Task" }
                                Text(cleanTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
                                if (rawDesc.isNotBlank()) {
                                    Text(rawDesc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp), maxLines = 2)
                                }
                                val rawDue = item.dueDate
                                if (rawDue.isNotBlank()) {
                                    Text(
                                        text = com.sparkingpathshala.app.utils.DateUtils.formatDueDateLabel(rawDue),
                                        fontSize = 11.sp,
                                        color = semanticSurfaceColors(SemanticTone.ERROR).content,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (uniqueFilteredList.size > displayedLimit) {
                        item {
                            com.sparkingpathshala.app.ui.theme.AppPrimaryButton(
                                onClick = { displayedLimit += 10 },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            ) {
                                Text("Load More (${uniqueFilteredList.size - displayedLimit} remaining)")
                            }
                        }
                    }
                }
            }
        }
    }

    // Upload & Edit Dialog (Extracted component to eliminate duplication)
    if (showUploadDialog || editingHomework != null) {
        HomeworkUploadDialog(
            editingHomework = editingHomework,
            viewModel = viewModel,
            onDismiss = {
                showUploadDialog = false
                editingHomework = null
            },
            onSuccess = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                showUploadDialog = false
                editingHomework = null
                viewModel.syncHomework()
            }
        )
    }
}
