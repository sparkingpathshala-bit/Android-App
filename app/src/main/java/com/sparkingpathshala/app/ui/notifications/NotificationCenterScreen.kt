package com.sparkingpathshala.app.ui.notifications

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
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
import com.sparkingpathshala.app.data.local.NotificationEntity
import com.sparkingpathshala.app.security.SecurityUtils
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.common.AppTopBar
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.theme.BrandPrimary
import com.sparkingpathshala.app.ui.theme.SparkingIconBox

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

    // Immediately fetch latest notifications on opening Notification Center
    LaunchedEffect(Unit) {
        viewModel.syncNotifications()
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0: All, 1: Unread, 2: Alerts
    var sortOption by remember { mutableStateOf("Newest First") }
    var showSortMenu by remember { mutableStateOf(false) }
    var displayedLimit by remember { mutableIntStateOf(15) }
    val tabs = listOf("All (${notifications.size})", "Unread ($unreadCount)", "Alerts")

    LaunchedEffect(selectedTab, sortOption) {
        displayedLimit = 15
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

    Scaffold(
        topBar = {
            AppTopBar(
                title = "Notifications",
                subtitle = if (unreadCount > 0) "$unreadCount unread updates" else "You are all caught up!",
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
                                        text = { Text(opt, color = MaterialTheme.colorScheme.onSurface) },
                                        onClick = { sortOption = opt; showSortMenu = false }
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { viewModel.markAllNotificationsAsRead() }) {
                            Icon(Icons.Default.DoneAll, contentDescription = "Mark all as read", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = {
                            viewModel.clearAllNotifications()
                            Toast.makeText(context, "All notifications cleared", Toast.LENGTH_SHORT).show()
                        }) {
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
            // Tabs
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = BrandPrimary
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, fontSize = 13.sp, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }

            if (filteredNotifications.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.NotificationsNone,
                    title = "No Notifications",
                    subtitle = "Updates on homework, doubts, fees, and test results will appear here.",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(paginatedNotifications, key = { it.id }) { notif ->
                        NotificationCard(
                            notification = notif,
                            onClick = {
                                viewModel.markNotificationAsRead(notif.id)
                                notif.actionRoute?.let { route -> onNavigateToRoute(route) }
                            },
                            onDelete = {
                                viewModel.deleteNotification(notif.id)
                            }
                        )
                    }
                    if (filteredNotifications.size > displayedLimit) {
                        item {
                            com.sparkingpathshala.app.ui.theme.AppPrimaryButton(
                                onClick = { displayedLimit += 15 },
                                modifier = Modifier.fillMaxWidth()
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

@Composable
fun NotificationCard(
    notification: NotificationEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val categoryConfig = remember(notification.category) {
        when (notification.category.uppercase()) {
            "HOMEWORK" -> Pair(Icons.AutoMirrored.Filled.Assignment, Color(0xFF1976D2))
            "DOUBT" -> Pair(Icons.Default.QuestionAnswer, Color(0xFF7B1FA2))
            "FEE" -> Pair(Icons.Default.Payment, Color(0xFFC2185B))
            "RESULTS" -> Pair(Icons.Default.Assessment, Color(0xFF388E3C))
            "ATTENDANCE" -> Pair(Icons.Default.EventBusy, Color(0xFFF57C00))
            "UPDATE" -> Pair(Icons.Default.SystemUpdate, Color(0xFF0097A7))
            "SIGNUP" -> Pair(Icons.Default.PersonAdd, Color(0xFF5D4037))
            "QUIZ" -> Pair(Icons.Default.Quiz, Color(0xFFE64A19))
            "SECURITY" -> Pair(Icons.Default.Security, Color(0xFFD32F2F))
            else -> Pair(Icons.Default.Notifications, BrandPrimary)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (notification.isRead) MaterialTheme.colorScheme.surface else BrandPrimary.copy(alpha = 0.05f)
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (!notification.isRead) BrandPrimary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(if (notification.isRead) 1.dp else 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Squircle Icon Box
            SparkingIconBox(
                icon = categoryConfig.first,
                containerColor = categoryConfig.second.copy(alpha = 0.12f),
                iconTint = categoryConfig.second,
                boxSize = 40.dp,
                iconSize = 22.dp,
                cornerRadius = 12.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = notification.title,
                        fontWeight = if (notification.isRead) FontWeight.SemiBold else FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (!notification.isRead) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(BrandPrimary)
                        )
                    }
                }

                Text(
                    text = notification.message,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 2.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = SecurityUtils.formatIndianDate(notification.timestamp, "dd MMM, hh:mm a"),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(20.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}
