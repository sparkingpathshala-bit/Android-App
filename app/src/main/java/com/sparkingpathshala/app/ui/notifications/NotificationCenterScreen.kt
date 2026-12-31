package com.sparkingpathshala.app.ui.notifications

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.data.local.NotificationEntity
import com.sparkingpathshala.app.security.SecurityUtils
import com.sparkingpathshala.app.ui.common.AppFilterChip
import com.sparkingpathshala.app.ui.common.AppStatusBadge
import com.sparkingpathshala.app.ui.common.AppTopBar
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.theme.AppDangerButton
import com.sparkingpathshala.app.ui.theme.AppPrimaryButton
import com.sparkingpathshala.app.ui.theme.SemanticTone
import com.sparkingpathshala.app.ui.theme.SparkingIconBox
import com.sparkingpathshala.app.ui.theme.semanticSurfaceColors
import java.util.Calendar

private data class NotificationCategoryStyle(
    val icon: ImageVector,
    val label: String,
    val tone: SemanticTone
)

private fun categoryStyle(category: String): NotificationCategoryStyle =
    when (category.uppercase()) {
        "HOMEWORK" -> NotificationCategoryStyle(Icons.AutoMirrored.Filled.Assignment, "HOMEWORK", SemanticTone.INFO)
        "DOUBT" -> NotificationCategoryStyle(Icons.Default.QuestionAnswer, "DOUBT", SemanticTone.PRIMARY)
        "FEE" -> NotificationCategoryStyle(Icons.Default.Payment, "FEES", SemanticTone.WARNING)
        "RESULTS" -> NotificationCategoryStyle(Icons.Default.Assessment, "RESULTS", SemanticTone.SUCCESS)
        "ATTENDANCE" -> NotificationCategoryStyle(Icons.Default.EventBusy, "ATTENDANCE", SemanticTone.WARNING)
        "UPDATE" -> NotificationCategoryStyle(Icons.Default.SystemUpdate, "UPDATE", SemanticTone.INFO)
        "SIGNUP" -> NotificationCategoryStyle(Icons.Default.PersonAdd, "APPROVAL", SemanticTone.PRIMARY)
        "QUIZ" -> NotificationCategoryStyle(Icons.Default.Quiz, "QUIZ", SemanticTone.PRIMARY)
        "SECURITY" -> NotificationCategoryStyle(Icons.Default.Security, "SECURITY", SemanticTone.ERROR)
        else -> NotificationCategoryStyle(Icons.Default.Notifications, "NOTICE", SemanticTone.INFO)
    }

private fun dayBucketLabel(timestampMs: Long): String {
    val now = Calendar.getInstance()
    val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
    return when {
        now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR) -> "TODAY"
        now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) - cal.get(Calendar.DAY_OF_YEAR) == 1 -> "YESTERDAY"
        else -> "EARLIER"
    }
}

private fun formatUnreadSubtitle(unreadCount: Int): String = when (unreadCount) {
    0 -> "All caught up!"
    1 -> "1 unread update"
    else -> "$unreadCount unread updates"
}

private fun formatClearAllMessage(count: Int): String = if (count == 1) {
    "This will permanently remove 1 notification from your inbox. You can't undo this action."
} else {
    "This will permanently remove all $count notifications from your inbox. Unread alerts for fees, exams, and homework will be cleared."
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationCenterScreen(
    viewModel: DashboardViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToRoute: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val notifications by viewModel.notifications.collectAsState()
    val unreadCount by viewModel.unreadNotificationCount.collectAsState()
    val isRefreshing by viewModel.isNotificationsSyncing.collectAsState()

    var showClearAllConfirm by remember { mutableStateOf(false) }
    var selectedNotification by remember { mutableStateOf<NotificationEntity?>(null) }

    LaunchedEffect(Unit) {
        viewModel.syncNotifications()
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0: All, 1: Unread, 2: High Priority
    var sortOption by remember { mutableStateOf("Newest First") }
    var showSortMenu by remember { mutableStateOf(false) }
    var displayedLimit by remember { mutableIntStateOf(20) }

    LaunchedEffect(selectedTab, sortOption) {
        displayedLimit = 20
    }

    val alertCount = remember(notifications) {
        notifications.count { it.priority == "HIGH" || it.category == "SECURITY" || it.category == "ATTENDANCE" }
    }

    val filteredNotifications = remember(notifications, selectedTab, sortOption) {
        val tabFiltered = when (selectedTab) {
            1 -> notifications.filter { !it.isRead }
            2 -> notifications.filter { it.priority == "HIGH" || it.category == "SECURITY" || it.category == "ATTENDANCE" }
            else -> notifications
        }
        when (sortOption) {
            "Oldest First" -> tabFiltered.sortedBy { it.timestamp }
            "Priority" -> tabFiltered.sortedWith(
                compareByDescending<NotificationEntity> { it.priority == "HIGH" }.thenByDescending { it.timestamp }
            )
            else -> tabFiltered.sortedByDescending { it.timestamp }
        }
    }

    val paginatedNotifications = remember(filteredNotifications, displayedLimit) {
        filteredNotifications.take(displayedLimit)
    }

    val groupedNotifications = remember(paginatedNotifications, sortOption) {
        if (sortOption == "Newest First") {
            paginatedNotifications.groupBy { dayBucketLabel(it.timestamp) }
        } else {
            mapOf("" to paginatedNotifications)
        }
    }

    // Revamped Clear All Confirmation Popup
    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                val errTone = semanticSurfaceColors(SemanticTone.ERROR)
                SparkingIconBox(
                    icon = Icons.Default.DeleteSweep,
                    containerColor = errTone.container,
                    iconTint = errTone.content,
                    boxSize = 52.dp,
                    iconSize = 26.dp,
                    cornerRadius = 16.dp
                )
            },
            title = {
                Text(
                    text = "Clear All Notifications?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = formatClearAllMessage(notifications.size),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                AppDangerButton(
                    text = "Clear All",
                    onClick = {
                        showClearAllConfirm = false
                        viewModel.clearAllNotifications()
                        Toast.makeText(context, "Notifications cleared", Toast.LENGTH_SHORT).show()
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearAllConfirm = false },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Keep Them", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Modern Notification Detail Popup Sheet
    val activeDetail = selectedNotification
    if (activeDetail != null) {
        val style = categoryStyle(activeDetail.category)
        val toneColors = semanticSurfaceColors(style.tone)
        ModalBottomSheet(
            onDismissRequest = { selectedNotification = null },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SparkingIconBox(
                        icon = style.icon,
                        containerColor = toneColors.container,
                        iconTint = toneColors.content,
                        boxSize = 48.dp,
                        iconSize = 24.dp,
                        cornerRadius = 14.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppStatusBadge(text = style.label, tone = style.tone)
                            if (activeDetail.priority.equals("HIGH", ignoreCase = true)) {
                                AppStatusBadge(text = "IMPORTANT", tone = SemanticTone.ERROR)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = SecurityUtils.formatIndianDate(activeDetail.timestamp, "dd MMM yyyy, hh:mm a"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = activeDetail.title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 25.sp
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = activeDetail.message,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.deleteNotification(activeDetail.id)
                            selectedNotification = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.height(46.dp)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remove", fontWeight = FontWeight.SemiBold)
                    }

                    if (!activeDetail.actionRoute.isNullOrBlank()) {
                        AppPrimaryButton(
                            onClick = {
                                val route = activeDetail.actionRoute
                                selectedNotification = null
                                onNavigateToRoute(route)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text("Open Section", fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    } else {
                        AppPrimaryButton(
                            text = "Done",
                            onClick = { selectedNotification = null },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        )
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "Notifications",
                subtitle = formatUnreadSubtitle(unreadCount),
                onNavigationClick = onNavigateBack,
                isDrawerMenu = false,
                actions = {
                    if (notifications.isNotEmpty()) {
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort Notifications")
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                listOf("Newest First", "Oldest First", "Priority").forEach { opt ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                opt,
                                                fontWeight = if (opt == sortOption) FontWeight.Bold else FontWeight.Normal,
                                                color = if (opt == sortOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        leadingIcon = {
                                            if (opt == sortOption) {
                                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            }
                                        },
                                        onClick = { sortOption = opt; showSortMenu = false }
                                    )
                                }
                            }
                        }
                        if (unreadCount > 0) {
                            IconButton(onClick = {
                                viewModel.markAllNotificationsAsRead()
                                Toast.makeText(context, "All marked as read", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.DoneAll, contentDescription = "Mark all as read", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = { showClearAllConfirm = true }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear All", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Modern pill filter strip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppFilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = "All (${notifications.size})"
                    )
                    AppFilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = "Unread ($unreadCount)"
                    )
                    AppFilterChip(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        label = if (alertCount > 0) "Important ($alertCount)" else "Important"
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.syncNotifications() },
                modifier = Modifier.fillMaxSize()
            ) {
                if (filteredNotifications.isEmpty()) {
                    EmptyStateView(
                        icon = if (selectedTab == 1) Icons.Default.MarkEmailRead else Icons.Default.NotificationsNone,
                        title = when (selectedTab) {
                            1 -> "Zero Unread Updates"
                            2 -> "No Important Alerts"
                            else -> "No Notifications Yet"
                        },
                        subtitle = when (selectedTab) {
                            1 -> "You have reviewed every update. Pull down to check for new ones."
                            2 -> "Urgent fee, exam, attendance, and security notices will appear here."
                            else -> "Homework assignments, doubts, quiz launches, and notices will appear here."
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(32.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        groupedNotifications.forEach { (sectionLabel, itemsInSection) ->
                            if (sectionLabel.isNotBlank()) {
                                item(key = "header_$sectionLabel") {
                                    Text(
                                        text = sectionLabel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.9.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
                                    )
                                }
                            }
                            items(itemsInSection, key = { it.id }) { notif ->
                                NotificationCard(
                                    notification = notif,
                                    onClick = {
                                        if (!notif.isRead) {
                                            viewModel.markNotificationAsRead(notif.id)
                                        }
                                        selectedNotification = notif.copy(isRead = true)
                                    },
                                    onDelete = {
                                        viewModel.deleteNotification(notif.id)
                                    }
                                )
                            }
                        }

                        if (filteredNotifications.size > displayedLimit) {
                            item {
                                AppPrimaryButton(
                                    onClick = { displayedLimit += 20 },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp)
                                ) {
                                    Text("Load More (${filteredNotifications.size - displayedLimit} remaining)")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationCard(
    notification: NotificationEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val style = remember(notification.category) { categoryStyle(notification.category) }
    val toneColors = semanticSurfaceColors(style.tone)
    val isHighPriority = notification.priority.equals("HIGH", ignoreCase = true)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (notification.isRead) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (!notification.isRead) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Subtle unread indicator accent strip
            if (!notification.isRead) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (notification.isRead) 14.dp else 12.dp, top = 12.dp, bottom = 10.dp, end = 6.dp),
                verticalAlignment = Alignment.Top
            ) {
                SparkingIconBox(
                    icon = style.icon,
                    containerColor = toneColors.container,
                    iconTint = toneColors.content,
                    boxSize = 42.dp,
                    iconSize = 21.dp,
                    cornerRadius = 13.dp
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppStatusBadge(text = style.label, tone = style.tone)
                        if (isHighPriority) {
                            AppStatusBadge(text = "IMPORTANT", tone = SemanticTone.ERROR)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        if (!notification.isRead) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = notification.title,
                        fontWeight = if (notification.isRead) FontWeight.SemiBold else FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = notification.message,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = SecurityUtils.formatIndianDate(notification.timestamp, "dd MMM, hh:mm a"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                        )
                        if (!notification.actionRoute.isNullOrBlank()) {
                            Text(
                                text = "View details →",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss notification",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
