package com.sparkingpathshala.app.ui.homework

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.data.local.HomeworkEntity
import com.sparkingpathshala.app.data.local.isAdmin
import com.sparkingpathshala.app.data.local.isGuest
import com.sparkingpathshala.app.security.SecurityUtils
import com.sparkingpathshala.app.ui.common.AppFilterChip
import com.sparkingpathshala.app.ui.common.AppSearchField
import com.sparkingpathshala.app.ui.common.AppStatusBadge
import com.sparkingpathshala.app.ui.common.AppTopBar
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.theme.AppOutlinedButton
import com.sparkingpathshala.app.ui.theme.AppPrimaryButton
import com.sparkingpathshala.app.ui.theme.BrandAccent
import com.sparkingpathshala.app.ui.theme.BrandPrimary
import com.sparkingpathshala.app.ui.theme.SemanticTone
import com.sparkingpathshala.app.ui.theme.semanticSurfaceColors
import com.sparkingpathshala.app.utils.DateUtils

enum class HomeworkSortOption(val title: String) {
    LATEST("Latest First"),
    DUE_DATE("Due Date"),
    TITLE("Title A-Z"),
    SUBJECT("Subject")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeworkScreen(
    viewModel: DashboardViewModel,
    paddingValues: PaddingValues = PaddingValues(),
    onOpenDrawer: (() -> Unit)? = null,
    onNavigateBack: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    onNavigateToSignup: () -> Unit = {},
    onNavigateToAdminUpload: () -> Unit = {}
) {
    val context = LocalContext.current
    val user by viewModel.user.collectAsState()
    val homeworkList by viewModel.homeworkList.collectAsState()
    val isSyncing by viewModel.isHomeworkSyncing.collectAsState()

    BackHandler {
        onNavigateBack()
    }

    val isGuest = user.isGuest()
    val isAdmin = user.isAdmin()
    val userClass = user?.classLevel ?: "Class 10"

    LaunchedEffect(Unit) {
        if (!isGuest) {
            viewModel.syncHomework()
        }
    }

    var showUploadDialog by remember { mutableStateOf(false) }
    var editingHomework by remember { mutableStateOf<HomeworkEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedSubject by remember { mutableStateOf("All") }
    var selectedClass by remember { mutableStateOf("All") }
    var filterDownloadedOnly by remember { mutableStateOf(false) }
    var viewingHomework by remember { mutableStateOf<HomeworkEntity?>(null) }
    var previewHomework by remember { mutableStateOf<HomeworkEntity?>(null) }
    val classOptions = remember { com.sparkingpathshala.app.utils.AppConstants.CLASS_OPTIONS_WITH_ALL }
    var sortOption by remember { mutableStateOf(HomeworkSortOption.LATEST) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showGuestGateDialog by remember { mutableStateOf(false) }
    var displayedLimit by remember { mutableIntStateOf(10) }

    LaunchedEffect(searchQuery, selectedSubject, selectedClass, sortOption, filterDownloadedOnly) {
        displayedLimit = 10
    }

    val subjects = remember(homeworkList) {
        val nonAllSubjects = homeworkList
            .map { it.subject.trim() }
            .filter { it.isNotBlank() && !it.equals("All", ignoreCase = true) }
            .distinct()
            .sorted()
        listOf("All") + nonAllSubjects
    }

    // Filter & Sort Homework
    val filteredList = remember(homeworkList, searchQuery, selectedSubject, selectedClass, sortOption, isAdmin, isGuest, userClass, filterDownloadedOnly) {
        homeworkList.filter { item ->
            val itemClass = item.classLevel
            val itemSubject = item.subject
            val itemTitle = item.title
            val itemDesc = item.description
            val itemTopic = item.topic ?: ""

            val matchesClass = if (isAdmin || isGuest) {
                selectedClass == "All" || com.sparkingpathshala.app.ui.common.isClassMatch(itemClass, selectedClass)
            } else {
                com.sparkingpathshala.app.ui.common.isClassMatch(itemClass, userClass)
            }
            val matchesSubject = selectedSubject == "All" || itemSubject.equals(selectedSubject, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() ||
                    itemTitle.contains(searchQuery, ignoreCase = true) ||
                    itemDesc.contains(searchQuery, ignoreCase = true) ||
                    itemTopic.contains(searchQuery, ignoreCase = true)
            val matchesDownloaded = !filterDownloadedOnly || item.isDownloaded
            matchesClass && matchesSubject && matchesQuery && matchesDownloaded
        }.let { list ->
            when (sortOption) {
                HomeworkSortOption.LATEST -> list.sortedByDescending { it.createdAt }
                HomeworkSortOption.DUE_DATE -> list.sortedBy { it.dueDate.ifBlank { "9999" } }
                HomeworkSortOption.TITLE -> list.sortedBy { it.title.lowercase() }
                HomeworkSortOption.SUBJECT -> list.sortedBy { it.subject.lowercase() }
            }
        }
    }

    val paginatedList = filteredList.take(displayedLimit)
    val hasMore = filteredList.size > displayedLimit

    Scaffold(
        topBar = {
            AppTopBar(
                title = "Homework & Assignments",
                subtitle = if (isAdmin) "Manage all classes" else if (isGuest) "Viewing all classes (Guest Mode)" else "Curriculum tasks · $userClass",
                isDrawerMenu = onOpenDrawer != null,
                onNavigationClick = { onOpenDrawer?.invoke() ?: onNavigateBack() },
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
                    if (isAdmin) {
                        IconButton(onClick = { showUploadDialog = true }) {
                            Icon(Icons.Default.AddCircle, contentDescription = "Add Homework", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            HomeworkSortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.title, color = MaterialTheme.colorScheme.onSurface) },
                                    onClick = {
                                        sortOption = option
                                        showSortMenu = false
                                    },
                                    leadingIcon = {
                                        if (sortOption == option) {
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
            if (isAdmin) {
                ExtendedFloatingActionButton(
                    onClick = { showUploadDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Add Homework / Assignment", fontWeight = FontWeight.Bold) }
                )
            }
        }
    ) { scaffoldPadding ->
        val effectiveBottomPadding = maxOf(
            scaffoldPadding.calculateBottomPadding(),
            paddingValues.calculateBottomPadding()
        )
        PullToRefreshBox(
            isRefreshing = isSyncing,
            onRefresh = { if (!isGuest) viewModel.syncHomework() },
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = scaffoldPadding.calculateTopPadding(),
                    bottom = effectiveBottomPadding
                )
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (isSyncing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                )
            }

            // Storage Auto-purge Badge with Close Option
            // If user is Guest, show locked gate with Signup, Login, and Dismiss
            if (isGuest) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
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
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                                tint = BrandPrimary
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Student Portal Required",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Guest users cannot view or download homework and assignments.\n\nPlease Sign Up for an enrolled student profile or Log In to access your assignments.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                lineHeight = 18.sp
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            AppPrimaryButton(
                                text = "Create Student Account",
                                onClick = onNavigateToSignup,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            AppOutlinedButton(
                                text = "Sign In with Existing Account",
                                onClick = onNavigateToLogin,
                                borderColor = BrandPrimary,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = onNavigateBack,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Dismiss", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else {
                // Class Filter Chips for Admin
                if (isAdmin) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(classOptions, key = { "cls_$it" }) { cls ->
                            AppFilterChip(
                                selected = selectedClass == cls,
                                onClick = { selectedClass = cls },
                                label = cls
                            )
                        }
                    }
                }

                // Search Bar
                AppSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "Search homework...",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )

                // Filter Row: Downloaded Toggle + Subject Filter Chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "toggle_downloaded") {
                        AppFilterChip(
                            selected = filterDownloadedOnly,
                            onClick = { filterDownloadedOnly = !filterDownloadedOnly },
                            label = "Downloaded",
                            leadingIcon = if (filterDownloadedOnly) Icons.Default.CheckCircle else Icons.Default.CloudDownload
                        )
                    }
                    if (subjects.size > 1) {
                        items(subjects, key = { "subject_$it" }) { subj ->
                            AppFilterChip(
                                selected = selectedSubject == subj,
                                onClick = { selectedSubject = subj },
                                label = subj
                            )
                        }
                    }
                }

                // Admin Quick Upload Banner
                if (isAdmin) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clickable { showUploadDialog = true },
                        colors = CardDefaults.cardColors(containerColor = BrandPrimary.copy(alpha = 0.08f)),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddCircle,
                                    contentDescription = null,
                                    tint = BrandPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Add Homework / Assignment",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = BrandPrimary
                                    )
                                    Text(
                                        text = "Create or attach tasks for any class level",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = BrandPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Homework Items List
                if (paginatedList.isEmpty()) {
                    EmptyStateView(
                        icon = if (filterDownloadedOnly) Icons.Default.CloudDownload else Icons.Default.AssignmentLate,
                        title = if (filterDownloadedOnly) "No Downloaded Homework" else "No Homework Found",
                        subtitle = if (filterDownloadedOnly) "Download homework assignments to view and solve them offline anytime." else if (searchQuery.isNotEmpty()) "Try changing your search terms or class filters." else if (isAdmin) "No assignments created yet. Tap below to upload one." else "No homework uploaded for $userClass yet. Check back soon!",
                        actionLabel = if (isAdmin && !filterDownloadedOnly) "Add Homework Now" else null,
                        onAction = if (isAdmin && !filterDownloadedOnly) { { showUploadDialog = true } } else null,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 32.dp)
                    )
                } else {
                    val uniquePaginatedList = remember(paginatedList) {
                        paginatedList.distinctBy { it.id }
                    }
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useTwoColumns = maxWidth >= 600.dp
                        if (useTwoColumns) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(uniquePaginatedList, key = { "hw_${it.id}" }) { item ->
                                    HomeworkCard(
                                        item = item,
                                        isAdmin = isAdmin,
                                        onView = { viewingHomework = item },
                                        onEdit = { editingHomework = item },
                                        onDownload = {
                                            if (isGuest) {
                                                showGuestGateDialog = true
                                            } else {
                                                if (item.isDownloaded) {
                                                    val opened = openHomeworkFile(context, item.localPath, item.fileType)
                                                    if (!opened) {
                                                        viewModel.deleteDownloadedHomework(item.id)
                                                    }
                                                } else {
                                                    viewModel.downloadHomework(context, item.id) { res ->
                                                        if (res.isSuccess) {
                                                            Toast.makeText(context, "Homework downloaded successfully!", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, res.exceptionOrNull()?.message ?: "Download failed", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        onDelete = {
                                            viewModel.deleteHomework(item.id) { res ->
                                                if (res.isSuccess) {
                                                    Toast.makeText(context, "Homework deleted", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    )
                                }
                                if (hasMore) {
                                    item(span = { GridItemSpan(2) }) {
                                        AppPrimaryButton(
                                            onClick = { displayedLimit += 10 },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp)
                                        ) {
                                            Text("Load More (${filteredList.size - displayedLimit} remaining)")
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(uniquePaginatedList, key = { "hw_${it.id}" }) { item ->
                                    HomeworkCard(
                                        item = item,
                                        isAdmin = isAdmin,
                                        onView = { viewingHomework = item },
                                        onEdit = { editingHomework = item },
                                        onDownload = {
                                            if (isGuest) {
                                                showGuestGateDialog = true
                                            } else {
                                                if (item.isDownloaded) {
                                                    val opened = openHomeworkFile(context, item.localPath, item.fileType)
                                                    if (!opened) {
                                                        viewModel.deleteDownloadedHomework(item.id)
                                                    }
                                                } else {
                                                    viewModel.downloadHomework(context, item.id) { res ->
                                                        if (res.isSuccess) {
                                                            Toast.makeText(context, "Homework downloaded successfully!", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, res.exceptionOrNull()?.message ?: "Download failed", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        onDelete = {
                                            viewModel.deleteHomework(item.id) { res ->
                                                if (res.isSuccess) {
                                                    Toast.makeText(context, "Homework deleted", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    )
                                }

                                if (hasMore) {
                                    item {
                                        AppPrimaryButton(
                                            onClick = { displayedLimit += 10 },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp)
                                        ) {
                                            Text("Load More (${filteredList.size - displayedLimit} remaining)")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    // Guest Mode Gate Dialog
    if (showGuestGateDialog) {
        AlertDialog(
            onDismissRequest = { showGuestGateDialog = false },
            icon = {
                Icon(Icons.Default.Lock, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(36.dp))
            },
            title = {
                Text("Student Account Required", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            },
            text = {
                Text(
                    "Homework and assignments are exclusive to enrolled students. Please Sign Up or Log In with your student account to access homework tasks and assignments.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppPrimaryButton(
                        text = "Sign Up",
                        onClick = {
                            showGuestGateDialog = false
                            onNavigateToSignup()
                        },
                        gradientColors = listOf(BrandPrimary, Color(0xFF1565C0))
                    )
                    AppOutlinedButton(
                        text = "Log In",
                        onClick = {
                            showGuestGateDialog = false
                            onNavigateToLogin()
                        },
                        borderColor = BrandPrimary
                    )
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showGuestGateDialog = false
                    }
                ) {
                    Text("Dismiss")
                }
            }
        )
    }

    // Direct Upload & Edit Dialog in HomeworkScreen (Cleanly extracted component)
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

    // Homework Preview & Details Dialog
    viewingHomework?.let { selectedHw ->
        val hw = homeworkList.find { it.id == selectedHw.id } ?: selectedHw
        val rawFileType = hw.fileType.ifBlank { "PDF" }.trim()
        val fileIcon = when (rawFileType.uppercase()) {
            "PDF" -> Icons.Default.PictureAsPdf
            "IMAGE" -> Icons.Default.Image
            "DOCX" -> Icons.Default.Description
            else -> Icons.AutoMirrored.Filled.Article
        }
        AlertDialog(
            onDismissRequest = { viewingHomework = null },
            icon = {
                Icon(
                    imageVector = fileIcon,
                    contentDescription = null,
                    tint = BrandPrimary,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(hw.title.ifBlank { "Homework Assignment" }, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = BrandPrimary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "${hw.subject.ifBlank { "GENERAL" }.uppercase()} • ${hw.classLevel}",
                                color = BrandPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (hw.isDownloaded) {
                            AppStatusBadge(
                                text = "Downloaded Offline",
                                tone = SemanticTone.SUCCESS,
                                leadingIcon = Icons.Default.CheckCircle
                            )
                        }
                    }

                    if (!hw.topic.isNullOrBlank() || !hw.batch.isNullOrBlank()) {
                        Text(
                            text = listOfNotNull(
                                hw.topic?.ifBlank { null }?.let { "Topic: $it" },
                                hw.batch?.ifBlank { null }?.let { "Batch: $it" }
                            ).joinToString(" • "),
                            fontSize = 12.sp,
                            color = BrandAccent,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    val rawDue = hw.dueDate
                    if (rawDue.isNotBlank() || hw.maxMarks > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (rawDue.isNotBlank()) {
                                val dangerColors = semanticSurfaceColors(SemanticTone.ERROR)
                                Text(DateUtils.formatDueDateLabel(rawDue), fontSize = 12.sp, color = dangerColors.content, fontWeight = FontWeight.SemiBold)
                            }
                            if (hw.maxMarks > 0) {
                                Text("Max Marks: ${hw.maxMarks}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Text("Instructions / Assignment Task:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = if (!hw.description.isNullOrBlank()) hw.description else "No additional text instructions. Please download or open attachment to solve.",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hw.isDownloaded) {
                        Button(
                            onClick = {
                                val opened = openHomeworkFile(context, hw.localPath, rawFileType)
                                if (!opened) {
                                    viewModel.deleteDownloadedHomework(hw.id)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open File Offline")
                        }
                    } else {
                        if (!isGuest && rawFileType.equals("PDF", ignoreCase = true)) {
                            OutlinedButton(
                                onClick = {
                                    val target = hw
                                    viewingHomework = null
                                    previewHomework = target
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Preview")
                            }
                        }
                        Button(
                            onClick = {
                                if (isGuest) {
                                    showGuestGateDialog = true
                                } else {
                                    viewModel.downloadHomework(context, hw.id) { res ->
                                        if (res.isSuccess) {
                                            Toast.makeText(context, "Downloaded successfully!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, res.exceptionOrNull()?.message ?: "Download failed", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPrimary)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Download")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewingHomework = null }) {
                    Text("Close")
                }
            }
        )
    }

    val activeHwPreview = previewHomework
    if (activeHwPreview != null) {
        val existingHwFile = activeHwPreview.localPath
            .takeIf { activeHwPreview.isDownloaded && !it.isNullOrBlank() }
            ?.let { path -> java.io.File(path) }
            ?.takeIf { it.exists() && it.length() > 0L }
        com.sparkingpathshala.app.ui.common.InAppPdfViewerDialog(
            title = activeHwPreview.title.ifBlank { "Homework PDF" },
            subtitle = if (existingHwFile != null) "Available offline" else "Inline preview • Temp cache",
            existingLocalFile = existingHwFile,
            loadTempPdfFile = { viewModel.fetchHomeworkPreviewTempFile(context, activeHwPreview.id) },
            onOpenExternal = { file -> openHomeworkFile(context, file.absolutePath, activeHwPreview.fileType) },
            onDismiss = { previewHomework = null }
        )
    }
}

@Composable
fun HomeworkCard(
    item: HomeworkEntity,
    isAdmin: Boolean,
    onView: () -> Unit = {},
    onEdit: () -> Unit = {},
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val rawSubject = item.subject.ifBlank { "GENERAL" }.trim()
    val rawTitle = item.title.ifBlank { "Homework Assignment" }
    val rawDesc = item.description
    val rawDue = item.dueDate
    val rawFileType = item.fileType.ifBlank { "PDF" }.trim()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onView() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row: Subject Badge, Class & Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = BrandPrimary.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = rawSubject.uppercase(),
                        color = BrandPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AccessTime, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = SecurityUtils.formatIndianShortDate(item.createdAt),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Title
            Text(
                text = rawTitle,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Topic / Batch pills
            if (!item.topic.isNullOrBlank() || !item.batch.isNullOrBlank()) {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!item.topic.isNullOrBlank()) {
                        Text(
                            text = "Topic: ${item.topic}",
                            fontSize = 11.sp,
                            color = BrandAccent,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (!item.batch.isNullOrBlank()) {
                        Text(
                            text = "• Batch: ${item.batch}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Description
            if (rawDesc.isNotBlank()) {
                Text(
                    text = rawDesc,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 6.dp),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Due Date & Max Marks
            if (rawDue.isNotBlank() || item.maxMarks > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (rawDue.isNotBlank()) {
                        val dangerColors = semanticSurfaceColors(SemanticTone.ERROR)
                        Text(
                            text = DateUtils.formatDueDateLabel(rawDue),
                            fontSize = 12.sp,
                            color = dangerColors.content,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (item.maxMarks > 0) {
                        Text(
                            text = "Max Marks: ${item.maxMarks}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            // Bottom Actions: File indicator & Download/Delete/View
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val fileIcon = when (rawFileType.uppercase()) {
                        "PDF" -> Icons.Default.PictureAsPdf
                        "IMAGE" -> Icons.Default.Image
                        "DOCX" -> Icons.Default.Description
                        else -> Icons.AutoMirrored.Filled.Article
                    }
                    Icon(fileIcon, contentDescription = null, tint = BrandPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = rawFileType.uppercase(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandPrimary
                    )
                    if (item.isDownloaded) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.Default.CheckCircle, contentDescription = "Saved Offline", tint = Color(0xFF2E7D32), modifier = Modifier.size(14.dp))
                        Text("Saved", fontSize = 11.sp, color = Color(0xFF2E7D32), modifier = Modifier.padding(start = 2.dp))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isAdmin) {
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = BrandPrimary)
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFD32F2F))
                        }
                    }

                    OutlinedButton(
                        onClick = onView,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("View", fontSize = 12.sp)
                    }

                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (item.isDownloaded) Color(0xFF2E7D32) else BrandPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (item.isDownloaded) Icons.Default.FolderOpen else Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (item.isDownloaded) "Open File" else "Download", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

fun openHomeworkFile(context: Context, localPath: String?, fileType: String?): Boolean {
    if (localPath.isNullOrBlank()) {
        Toast.makeText(context, "File not downloaded yet. Please tap Download.", Toast.LENGTH_SHORT).show()
        return false
    }
    val file = java.io.File(localPath)
    if (!file.exists() || file.length() <= 0L) {
        Toast.makeText(context, "Local file not found. Please re-download.", Toast.LENGTH_SHORT).show()
        return false
    }
    val safeType = (fileType ?: "PDF").trim().uppercase()
    if (!com.sparkingpathshala.app.utils.FileUtils.isValidAttachmentFile(file, safeType)) {
        Toast.makeText(context, "Downloaded file is corrupted or incomplete. Please tap Download again.", Toast.LENGTH_LONG).show()
        return false
    }
    val mimeType = when (file.extension.lowercase()) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "doc" -> "application/msword"
        "txt" -> "text/plain"
        else -> when (safeType) {
            "PDF" -> "application/pdf"
            "IMAGE", "JPG", "PNG", "JPEG" -> "image/*"
            "DOCX", "DOC" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            else -> "text/plain"
        }
    }
    return try {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "com.sparkingpathshala.app.fileprovider",
            file
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val chooser = android.content.Intent.createChooser(intent, "Open Assignment with")
        chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    } catch (e: Exception) {
        Toast.makeText(context, "Unable to open $safeType file: ${e.localizedMessage ?: "No viewer found"}", Toast.LENGTH_SHORT).show()
        true
    }
}
