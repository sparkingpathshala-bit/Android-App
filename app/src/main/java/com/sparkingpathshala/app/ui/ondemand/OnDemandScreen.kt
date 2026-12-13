package com.sparkingpathshala.app.ui.ondemand

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.sparkingpathshala.app.data.remote.DoubtResponse
import com.sparkingpathshala.app.data.remote.DoubtReplyResponse
import com.sparkingpathshala.app.data.local.isAdmin
import com.sparkingpathshala.app.data.local.isGuest
import com.sparkingpathshala.app.security.SecurityUtils
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.common.AppTopBar
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.theme.*

sealed interface DoubtView {
    object List : DoubtView
    object Create : DoubtView
    data class Detail(val doubt: DoubtResponse) : DoubtView
}

private val DoubtViewSaver = mapSaver<DoubtView>(
    save = { view ->
        when (view) {
            is DoubtView.List -> mapOf("type" to "list")
            is DoubtView.Create -> mapOf("type" to "create")
            // Omit fileData from Bundle state to avoid TransactionTooLargeException on base64 attachments
            is DoubtView.Detail -> mapOf(
                "type" to "detail",
                "id" to view.doubt.id,
                "studentEmail" to view.doubt.studentEmail,
                "studentName" to view.doubt.studentName,
                "title" to view.doubt.title,
                "subject" to view.doubt.subject,
                "message" to view.doubt.message,
                "fileName" to view.doubt.fileName,
                "status" to view.doubt.status,
                "createdAt" to view.doubt.createdAt
            )
        }
    },
    restore = { map ->
        when (map["type"] as? String) {
            "create" -> DoubtView.Create
            "detail" -> DoubtView.Detail(
                DoubtResponse(
                    id = map["id"] as? String ?: "",
                    studentEmail = map["studentEmail"] as? String ?: "",
                    studentName = map["studentName"] as? String ?: "",
                    title = map["title"] as? String ?: "",
                    subject = map["subject"] as? String ?: "",
                    message = map["message"] as? String ?: "",
                    fileName = map["fileName"] as? String,
                    fileData = null,
                    status = map["status"] as? String ?: "pending",
                    createdAt = map["createdAt"] as? String ?: ""
                )
            )
            else -> DoubtView.List
        }
    }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnDemandScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    onNavigateToLogin: () -> Unit = {},
    onNavigateToSignup: () -> Unit = {}
) {
    val context = LocalContext.current
    val currentUser by viewModel.user.collectAsState()
    val isGuest = currentUser.isGuest()
    var showGuestDialog by remember { mutableStateOf(false) }
    
    var currentView by rememberSaveable(stateSaver = DoubtViewSaver) { mutableStateOf<DoubtView>(DoubtView.List) }

    if (showGuestDialog) {
        AlertDialog(
            onDismissRequest = { showGuestDialog = false },
            icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = BrandAccent, modifier = Modifier.size(32.dp)) },
            title = { Text("Sign Up or Log In Required", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = BrandPrimary) },
            text = {
                Text(
                    "Guest users cannot submit doubt tickets. Please create an account or log in to ask doubts directly to our expert faculty.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            },
            confirmButton = {
                AppPrimaryButton(
                    text = "Sign Up",
                    onClick = {
                        showGuestDialog = false
                        onNavigateToSignup()
                    },
                    gradientColors = listOf(BrandPrimary, Color(0xFF1565C0))
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showGuestDialog = false }) {
                        Text("Dismiss", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AppOutlinedButton(
                        text = "Log In",
                        onClick = {
                            showGuestDialog = false
                            onNavigateToLogin()
                        },
                        borderColor = BrandPrimary
                    )
                }
            }
        )
    }

    androidx.activity.compose.BackHandler(enabled = currentView != DoubtView.List) {
        currentView = DoubtView.List
    }

    var doubtsList by remember { mutableStateOf<List<DoubtResponse>>(emptyList()) }
    var repliesList by remember { mutableStateOf<List<DoubtReplyResponse>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    // Fetch lists dynamically
    val refreshData = {
        isLoading = true
        if (currentView is DoubtView.List) {
            if (currentUser.isAdmin()) {
                viewModel.getAdminDoubts { result ->
                    isLoading = false
                    result.onSuccess { doubtsList = it }
                    result.onFailure {
                        Toast.makeText(context, "Error fetching doubts: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                viewModel.getStudentDoubts { result ->
                    isLoading = false
                    result.onSuccess { doubtsList = it }
                    result.onFailure {
                        Toast.makeText(context, "Error fetching doubts: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } else if (currentView is DoubtView.Detail) {
            val doubtId = (currentView as DoubtView.Detail).doubt.id
            viewModel.getDoubtReplies(doubtId) { result ->
                isLoading = false
                result.onSuccess { repliesList = it }
                result.onFailure {
                    Toast.makeText(context, "Error fetching replies: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(currentUser, currentView) {
        refreshData()
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = when (currentView) {
                    is DoubtView.List -> if (currentUser.isAdmin()) "Student Doubt Tickets" else "Ask Doubt Forum"
                    is DoubtView.Create -> "Ask a Doubt"
                    is DoubtView.Detail -> "Doubt Ticket Details"
                },
                onNavigationClick = {
                    when (currentView) {
                        is DoubtView.List -> onBack()
                        else -> currentView = DoubtView.List
                    }
                },
                actions = {
                    if (currentView is DoubtView.Detail) {
                        val selectedDoubt = (currentView as DoubtView.Detail).doubt
                        // Refresh button
                        IconButton(onClick = { refreshData() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh replies")
                        }
                        
                        // Admin options: Change status & Delete
                        if (currentUser.isAdmin()) {
                            var statusExpanded by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { statusExpanded = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Doubt Action Menu")
                                }
                                DropdownMenu(
                                    expanded = statusExpanded,
                                    onDismissRequest = { statusExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Mark Pending") },
                                        onClick = {
                                            statusExpanded = false
                                            isLoading = true
                                            viewModel.updateDoubtStatus(selectedDoubt.id, "pending") { res ->
                                                isLoading = false
                                                res.onSuccess {
                                                    Toast.makeText(context, "Status updated to Pending", Toast.LENGTH_SHORT).show()
                                                    currentView = DoubtView.List
                                                }
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Mark Replied") },
                                        onClick = {
                                            statusExpanded = false
                                            isLoading = true
                                            viewModel.updateDoubtStatus(selectedDoubt.id, "replied") { res ->
                                                isLoading = false
                                                res.onSuccess {
                                                    Toast.makeText(context, "Status updated to Replied", Toast.LENGTH_SHORT).show()
                                                    currentView = DoubtView.List
                                                }
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Mark Resolved") },
                                        onClick = {
                                            statusExpanded = false
                                            isLoading = true
                                            viewModel.updateDoubtStatus(selectedDoubt.id, "resolved") { res ->
                                                isLoading = false
                                                res.onSuccess {
                                                    Toast.makeText(context, "Status updated to Resolved", Toast.LENGTH_SHORT).show()
                                                    currentView = DoubtView.List
                                                }
                                            }
                                        }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Delete Ticket", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            statusExpanded = false
                                            isLoading = true
                                            viewModel.deleteDoubt(selectedDoubt.id) { res ->
                                                isLoading = false
                                                res.onSuccess {
                                                    Toast.makeText(context, "Ticket Deleted Successfully", Toast.LENGTH_SHORT).show()
                                                    currentView = DoubtView.List
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (currentView is DoubtView.List && currentUser?.role != "admin") {
                FloatingActionButton(
                    onClick = {
                        if (isGuest) {
                            showGuestDialog = true
                        } else {
                            currentView = DoubtView.Create
                        }
                    },
                    containerColor = BrandAccent,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Ask Doubt")
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(paddingValues)
        ) {
            when (currentView) {
                is DoubtView.List -> {
                    DoubtListContent(
                        doubts = doubtsList,
                        isLoading = isLoading,
                        isAdmin = currentUser.isAdmin(),
                        onDoubtClick = { currentView = DoubtView.Detail(it) },
                        onRefresh = { refreshData() }
                    )
                }
                is DoubtView.Create -> {
                    AskDoubtForm(
                        viewModel = viewModel,
                        onSuccess = {
                            Toast.makeText(context, "Doubt Submitted Successfully!", Toast.LENGTH_LONG).show()
                            currentView = DoubtView.List
                        }
                    )
                }
                is DoubtView.Detail -> {
                    val activeDoubt = (currentView as DoubtView.Detail).doubt
                    DoubtDetailChat(
                        doubt = activeDoubt,
                        replies = repliesList,
                        viewModel = viewModel,
                        currentUserEmail = currentUser?.email ?: "",
                        isLoading = isLoading,
                        onReplySuccess = {
                            refreshData()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun DoubtListContent(
    doubts: List<DoubtResponse>,
    isLoading: Boolean,
    isAdmin: Boolean,
    onDoubtClick: (DoubtResponse) -> Unit,
    onRefresh: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("All") }
    var sortOption by remember { mutableStateOf("Newest First") }
    var showSortMenu by remember { mutableStateOf(false) }
    var displayedLimit by remember { mutableIntStateOf(10) }

    LaunchedEffect(searchQuery, statusFilter, sortOption) {
        displayedLimit = 10
    }

    val filteredDoubts = remember(doubts, searchQuery, statusFilter, sortOption) {
        doubts.filter { d ->
            val matchesStatus = statusFilter == "All" || d.status.equals(statusFilter, ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() ||
                d.title.contains(searchQuery, ignoreCase = true) ||
                d.message.contains(searchQuery, ignoreCase = true) ||
                d.subject.contains(searchQuery, ignoreCase = true) ||
                d.studentName.contains(searchQuery, ignoreCase = true)
            matchesStatus && matchesSearch
        }.let { list ->
            when (sortOption) {
                "Oldest First" -> list.sortedBy { it.createdAt }
                else -> list.sortedByDescending { it.createdAt }
            }
        }
    }
    val paginatedDoubts = remember(filteredDoubts, displayedLimit) {
        filteredDoubts.take(displayedLimit)
    }

    if (isLoading && doubts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
    } else if (doubts.isEmpty()) {
        EmptyStateView(
            icon = Icons.Default.Forum,
            title = "No Doubts Found",
            subtitle = if (isAdmin) "All student doubt tickets are cleared!" else "Have a question? Tap the '+' button below to submit a doubt to your faculty.",
            actionLabel = "Refresh",
            onAction = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp)
        )
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                com.sparkingpathshala.app.ui.common.AppSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "Search doubts...",
                    modifier = Modifier.weight(1f)
                )
                Box {
                    OutlinedButton(
                        onClick = { showSortMenu = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)
                    ) {
                        Text(if (sortOption == "Newest First") "Newest" else "Oldest", fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        listOf("Newest First", "Oldest First").forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt, color = MaterialTheme.colorScheme.onSurface) },
                                onClick = { sortOption = opt; showSortMenu = false }
                            )
                        }
                    }
                }
            }
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                items(listOf("All", "Pending", "Replied", "Resolved")) { st ->
                    com.sparkingpathshala.app.ui.common.AppFilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = st
                    )
                }
            }
            if (filteredDoubts.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.Forum,
                    title = "No Matching Doubts",
                    subtitle = "No doubts match your current search or status filter.",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(paginatedDoubts, key = { it.id }, contentType = { "doubt" }) { doubt ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDoubtClick(doubt) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Subject bubble
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = BrandPrimary.copy(alpha = 0.1f),
                                border = androidx.compose.foundation.BorderStroke(0.5.dp, BrandAccent.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = doubt.subject.uppercase(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            
                            // Status pill
                            val statusColor = when (doubt.status.lowercase()) {
                                "pending" -> Color(0xFFD84315) // orange-red
                                "replied" -> Color(0xFF1E88E5) // blue
                                "resolved" -> Color(0xFF2E7D32) // green
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = statusColor.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = doubt.status.uppercase(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = doubt.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = doubt.message,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isAdmin) "Student: ${doubt.studentName}" else "You",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                            
                            Text(
                                text = formatShortDate(doubt.createdAt),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (doubt.status.lowercase() == "replied") {
                            Spacer(modifier = Modifier.height(8.dp))
                            val infoColors = semanticSurfaceColors(SemanticTone.INFO)
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = infoColors.container,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ChatBubble,
                                        contentDescription = null,
                                        tint = infoColors.content,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isAdmin) "Student replied. View thread." else "Admin replied. View thread.",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = infoColors.content
                                    )
                                }
                            }
                        } else if (doubt.status.lowercase() == "pending" && isAdmin) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val warnColors = semanticSurfaceColors(SemanticTone.WARNING)
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = warnColors.container,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = warnColors.content,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Awaiting your reply.",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = warnColors.content
                                    )
                                }
                            }
                        }
                    }
                }
            }
                    if (filteredDoubts.size > displayedLimit) {
                        item {
                            AppPrimaryButton(
                                text = "Load More (${filteredDoubts.size - displayedLimit} remaining)",
                                onClick = { displayedLimit += 10 },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun decodeThumbnailPreview(context: Context, uri: Uri): android.graphics.Bitmap? = runCatching {
    val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { s ->
        android.graphics.BitmapFactory.decodeStream(s, null, opts)
    }
    if (opts.outWidth > 0 && opts.outHeight > 0) {
        opts.inSampleSize = com.sparkingpathshala.app.utils.FileUtils.calculateInSampleSize(opts, 384, 384)
        opts.inJustDecodeBounds = false
        opts.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
        context.contentResolver.openInputStream(uri)?.use { s ->
            android.graphics.BitmapFactory.decodeStream(s, null, opts)
        }
    } else {
        null
    }
}.getOrNull()

@Composable
fun AskDoubtForm(
    viewModel: DashboardViewModel,
    onSuccess: () -> Unit
) {
    val context = LocalContext.current
    var subject by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var attachedUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var attachedFileName by rememberSaveable { mutableStateOf<String?>(null) }
    val attachedUri = remember(attachedUriString) { attachedUriString?.let(Uri::parse) }
    var attachedPreview by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var isProcessingFile by remember { mutableStateOf(false) }
    var showValidationErrors by rememberSaveable { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(attachedUriString) {
        val currentUri = attachedUri
        if (currentUri != null && attachedPreview == null) {
            attachedPreview = withContext(Dispatchers.IO) { decodeThumbnailPreview(context, currentUri) }
        } else if (currentUri == null) {
            attachedPreview = null
        }
    }

    // Launcher for file picker; prepares lightweight thumbnail preview without Base64 heap allocation
    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            isProcessingFile = true
            coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val sizeMb = com.sparkingpathshala.app.utils.FileUtils.getFileSizeMB(context, it)
                    if (sizeMb > com.sparkingpathshala.app.utils.FileUtils.MAX_FILE_SIZE_MB) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            isProcessingFile = false
                            Toast.makeText(context, "File exceeds ${com.sparkingpathshala.app.utils.FileUtils.MAX_FILE_SIZE_MB.toInt()} MB limit.", Toast.LENGTH_SHORT).show()
                        }
                        return@launch
                    }
                    val name = com.sparkingpathshala.app.utils.FileUtils.getUriFileName(context, it)
                    val previewBmp = decodeThumbnailPreview(context, it)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        isProcessingFile = false
                        attachedUriString = it.toString()
                        attachedFileName = name
                        attachedPreview = previewBmp
                    }
                } catch (e: Exception) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        isProcessingFile = false
                        Toast.makeText(context, "Error processing image file.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val cleanSubject = remember(subject) { SecurityUtils.sanitizeInput(subject, 50) }
    val cleanTitle = remember(title) { SecurityUtils.sanitizeInput(title, 100) }
    val cleanMessage = remember(message) { SecurityUtils.sanitizeInput(message, 1000) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Ask a Teacher",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = BrandPrimary
        )
        Text(
            text = "Describe your academic doubt, attach an optional reference image, and our educators will reply shortly.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
        )

        val subjectBlankError = showValidationErrors && cleanSubject.isBlank()
        OutlinedTextField(
            value = subject,
            onValueChange = { subject = it },
            label = { Text("Subject * (e.g. Physics, Chemistry, Maths)") },
            singleLine = true,
            isError = subjectBlankError,
            supportingText = if (subjectBlankError) {
                { Text("Subject is required") }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        val titleBlankError = showValidationErrors && cleanTitle.isBlank()
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Doubt Title * (e.g. Optics Convex Lens Formula)") },
            singleLine = true,
            isError = titleBlankError,
            supportingText = if (titleBlankError) {
                { Text("Doubt title is required") }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        val messageBlankError = showValidationErrors && cleanMessage.isBlank()
        OutlinedTextField(
            value = message,
            onValueChange = { message = it },
            label = { Text("Describe your doubt in detail *") },
            minLines = 4,
            maxLines = 8,
            isError = messageBlankError,
            supportingText = if (messageBlankError) {
                { Text("Doubt description is required") }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Image attachment container
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = Color.LightGray.copy(alpha = 0.15f),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.LightGray.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (attachedUri != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Image, contentDescription = null, tint = BrandAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = attachedFileName ?: "Image Attached",
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = {
                            attachedUriString = null
                            attachedFileName = null
                            attachedPreview = null
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.Red)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val bmp = attachedPreview
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = attachedFileName ?: "Doubt attachment preview",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickerLauncher.launch("image/*") }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = BrandPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Attach Reference Image (Max 20MB)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = BrandPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (isSubmitting) {
            CircularProgressIndicator(color = BrandAccent)
        } else {
            Button(
                onClick = {
                    if (cleanSubject.isBlank() || cleanTitle.isBlank() || cleanMessage.isBlank()) {
                        showValidationErrors = true
                        Toast.makeText(context, "Please fill in Subject, Title, and Doubt Description.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (!SecurityUtils.isNetworkAvailable(context)) {
                        Toast.makeText(context, "You are offline. Please connect to the internet to submit your doubt.", Toast.LENGTH_LONG).show()
                        return@Button
                    }
                    showValidationErrors = false
                    isSubmitting = true
                    viewModel.submitDoubtMultipart(context, cleanTitle, cleanSubject, cleanMessage, attachedUri) { res ->
                        isSubmitting = false
                        res.onSuccess { onSuccess() }.onFailure {
                            val errorMsg = if (!SecurityUtils.isNetworkAvailable(context) || it is java.io.IOException) {
                                "You are offline. Please connect to the internet to submit your doubt."
                            } else {
                                it.localizedMessage ?: "Submission failed. Please try again."
                            }
                            Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                enabled = !isSubmitting && !isProcessingFile,
                colors = ButtonDefaults.buttonColors(containerColor = BrandPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Submit Doubt", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun DoubtDetailChat(
    doubt: DoubtResponse,
    replies: List<DoubtReplyResponse>,
    viewModel: DashboardViewModel,
    currentUserEmail: String,
    isLoading: Boolean,
    onReplySuccess: () -> Unit
) {
    val context = LocalContext.current
    var replyMessage by rememberSaveable { mutableStateOf("") }
    var replyUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var replyFileName by rememberSaveable { mutableStateOf<String?>(null) }
    val replyUri = remember(replyUriString) { replyUriString?.let(Uri::parse) }
    var isSending by remember { mutableStateOf(false) }
    var isProcessingReplyFile by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            isProcessingReplyFile = true
            coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val sizeMb = com.sparkingpathshala.app.utils.FileUtils.getFileSizeMB(context, it)
                    if (sizeMb > com.sparkingpathshala.app.utils.FileUtils.MAX_FILE_SIZE_MB) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            isProcessingReplyFile = false
                            Toast.makeText(context, "Image exceeds ${com.sparkingpathshala.app.utils.FileUtils.MAX_FILE_SIZE_MB.toInt()} MB limit.", Toast.LENGTH_SHORT).show()
                        }
                        return@launch
                    }
                    val name = com.sparkingpathshala.app.utils.FileUtils.getUriFileName(context, it)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        isProcessingReplyFile = false
                        replyUriString = it.toString()
                        replyFileName = name
                    }
                } catch (_: Exception) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        isProcessingReplyFile = false
                        Toast.makeText(context, "Error reading attachment.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Chat list container
        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp)
            ) {
                // 1. Render Parent Doubt card as the first item
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BrandAccent.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "SUBJECT: ${doubt.subject.uppercase()}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = BrandPrimary
                                )
                                Text(
                                    text = formatShortDate(doubt.createdAt),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(6.dp))
                            
                            Text(
                                text = doubt.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = BrandPrimary
                            )
                            
                            Spacer(modifier = Modifier.height(8.dp))
                            
                            Text(
                                text = doubt.message,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            
                            if (doubt.fileData != null) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text("Attached image:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(4.dp))
                                Base64Image(
                                    base64Str = doubt.fileData,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "By: ${doubt.studentName} (${doubt.studentEmail})",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Discussion Forum Thread",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }

                // 2. Render Loading or List of replies
                if (isLoading && replies.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = BrandAccent, modifier = Modifier.size(24.dp))
                        }
                    }
                } else {
                    items(replies, key = { it.id }, contentType = { "reply" }) { reply ->
                        val isMe = reply.senderEmail == currentUserEmail
                        
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
                        ) {
                            // Sender tags
                            Text(
                                text = "${reply.senderName} (${reply.senderRole.uppercase()})",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 12.dp,
                                    topEnd = 12.dp,
                                    bottomStart = if (isMe) 12.dp else 0.dp,
                                    bottomEnd = if (isMe) 0.dp else 12.dp
                                ),
                                color = if (isMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.widthIn(max = 280.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = reply.message,
                                        fontSize = 14.sp,
                                        color = if (isMe) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    
                                    if (reply.fileData != null) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Base64Image(
                                            base64Str = reply.fileData,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 180.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                    }
                                    
                                    Spacer(modifier = Modifier.height(4.dp))
                                    
                                    Text(
                                        text = formatShortTime(reply.createdAt),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reply Input Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Preview attached reply file
            if (replyUri != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Image, contentDescription = null, tint = BrandAccent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(replyFileName ?: "Reply Image Attached", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = {
                        replyUriString = null
                        replyFileName = null
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color.Red)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Paperclip icon
                IconButton(onClick = { pickerLauncher.launch("image/*") }) {
                    Icon(
                        imageVector = Icons.Default.AttachFile,
                        contentDescription = "Attach image",
                        tint = BrandPrimary
                    )
                }

                OutlinedTextField(
                    value = replyMessage,
                    onValueChange = { replyMessage = it },
                    placeholder = { Text("Write a reply...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedBorderColor = BrandAccent,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )

                Spacer(modifier = Modifier.width(8.dp))

                if (isSending) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = BrandAccent)
                } else {
                    IconButton(
                        onClick = {
                            if (!SecurityUtils.isNetworkAvailable(context)) {
                                Toast.makeText(context, "You are offline. Please connect to the internet to send a reply.", Toast.LENGTH_LONG).show()
                                return@IconButton
                            }
                            if (replyMessage.isBlank() && replyUri == null) return@IconButton
                            isSending = true
                            viewModel.submitDoubtReplyMultipart(context, doubt.id, replyMessage, replyUri) { res ->
                                isSending = false
                                res.onSuccess {
                                    replyMessage = ""
                                    replyUriString = null
                                    replyFileName = null
                                    onReplySuccess()
                                }.onFailure {
                                    val errorMsg = if (!SecurityUtils.isNetworkAvailable(context) || it is java.io.IOException) {
                                        "You are offline. Please connect to the internet to send a reply."
                                    } else {
                                        it.localizedMessage ?: "Error sending reply."
                                    }
                                    Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier
                            .background(BrandPrimary, CircleShape)
                            .size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

// Utility functions delegating to central robust utils
fun formatShortDate(isoString: String): String =
    com.sparkingpathshala.app.utils.DateUtils.formatToUserLocalTime(isoString, "dd MMM, hh:mm a")

fun formatShortTime(isoString: String): String =
    com.sparkingpathshala.app.utils.DateUtils.formatToUserLocalTime(isoString, "hh:mm a")

@Composable
fun Base64Image(base64Str: String?, modifier: Modifier = Modifier) {
    AsyncBase64Image(base64Str, modifier)
}



