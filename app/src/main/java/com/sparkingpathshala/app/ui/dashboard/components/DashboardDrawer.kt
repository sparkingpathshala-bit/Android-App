package com.sparkingpathshala.app.ui.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.ui.theme.AppPrimaryButton
import com.sparkingpathshala.app.ui.theme.BrandAccent
import com.sparkingpathshala.app.ui.theme.BrandGradient
import com.sparkingpathshala.app.utils.AppConstants

@Composable
fun DashboardDrawerContent(
    user: UserEntity?,
    unreadNotificationCount: Int = 0,
    onClose: () -> Unit,
    onNavigateToAdminStudents: () -> Unit,
    onNavigateToAdminRecords: (Int) -> Unit,
    onNavigateToAdminApprovals: () -> Unit,
    onNavigateToAdminStudyMaterial: () -> Unit,
    onNavigateToAdminHomework: () -> Unit,
    onNavigateToAdminQuizzes: () -> Unit,
    onNavigateToAdminEnquiries: () -> Unit,
    onNavigateToAttendance: () -> Unit,
    onNavigateToFees: () -> Unit,
    onNavigateToResults: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToPremiumMaterial: () -> Unit,
    onNavigateToOnDemand: () -> Unit,
    onShowLogout: () -> Unit,
    guestSelectedClass: String = "Class 10",
    onGuestSelectedClassChange: (String) -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    onNavigateToSignup: () -> Unit = {}
) {
    ModalDrawerSheet(
        modifier = Modifier
            .widthIn(max = 316.dp)
            .fillMaxHeight(),
        drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        windowInsets = WindowInsets(0, 0, 0, 0)
    ) {
        // Header with user initials avatar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(BrandGradient)
                .statusBarsPadding()
                .padding(top = 18.dp, bottom = 20.dp, start = 18.dp, end = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val avatarInitials = remember(user?.name, user?.role) {
                        if (user.isGuest()) "G"
                        else (user?.name ?: "S")
                            .split(" ")
                            .filter { it.isNotBlank() }
                            .take(2)
                            .mapNotNull { it.firstOrNull()?.uppercase() }
                            .joinToString("")
                            .ifEmpty { "SP" }
                    }
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = Color.White.copy(alpha = 0.2f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.4f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = avatarInitials,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sparking Pathshala",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = if (user.isGuest()) "Guest Explorer" else (user?.name ?: "Student"),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        if (user.isAdmin()) {
                            Text(
                                text = if (user?.role == "billing_admin") "Billing Administrator" else "Administrator & Faculty",
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                                fontSize = 11.sp
                            )
                        } else if (user.isGuest()) {
                        var showClassPicker by remember { mutableStateOf(false) }
                        val guestClasses = remember { AppConstants.ALL_CLASSES + listOf("JEE/NEET Prep", "Government Exams") }
                        Box {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable { showClassPicker = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Preview: $guestSelectedClass",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Change preview class",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showClassPicker,
                                onDismissRequest = { showClassPicker = false }
                            ) {
                                guestClasses.forEach { cls ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = cls,
                                                fontWeight = if (cls == guestSelectedClass) FontWeight.Bold else FontWeight.Normal,
                                                color = if (cls == guestSelectedClass) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            onGuestSelectedClassChange(cls)
                                            showClassPicker = false
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        val safeClass = user?.classLevel?.takeIf { it.isNotBlank() && !it.equals("N/A", ignoreCase = true) }
                        Text(
                            text = safeClass?.let { "Class: $it" } ?: "Student Account",
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                            fontSize = 11.sp
                        )
                    }
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Menu",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val uriHandler = LocalUriHandler.current
        val drawerItemColors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurface
        )

        // Scrollable Menu Items Container for all screen sizes & Admin items
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            if (user.isAdmin()) {
                DrawerSectionHeader("ADMINISTRATION")

                NavigationDrawerItem(
                    label = { Text("Manage Students", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToAdminStudents()
                    },
                    icon = { Icon(Icons.Default.People, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Manage Attendance", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToAdminRecords(0)
                    },
                    icon = { Icon(Icons.Default.CheckCircle, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Student Approvals", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToAdminApprovals()
                    },
                    icon = { Icon(Icons.Default.HowToReg, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Upload Study Material", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToAdminStudyMaterial()
                    },
                    icon = { Icon(Icons.Default.CloudUpload, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Homework Hub", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToAdminHomework()
                    },
                    icon = { Icon(Icons.Default.UploadFile, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Manage Quizzes", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToAdminQuizzes()
                    },
                    icon = { Icon(Icons.Default.Quiz, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Test Results", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToAdminRecords(1)
                    },
                    icon = { Icon(Icons.Default.Assessment, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Fee Records", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToAdminRecords(2)
                    },
                    icon = { Icon(Icons.Default.Receipt, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Student Enquiries", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToAdminEnquiries()
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.ContactSupport, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
            }

            if (user.isStudent()) {
                DrawerSectionHeader("ACADEMIC HUB")

                NavigationDrawerItem(
                    label = { Text("Attendance Status", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToAttendance()
                    },
                    icon = { Icon(Icons.Default.CalendarToday, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Fees Status", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToFees()
                    },
                    icon = { Icon(Icons.Default.Payments, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Test Results", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToResults()
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
            }

            DrawerSectionHeader("LEARNING & RESOURCES")

            NavigationDrawerItem(
                label = { Text("Notifications", fontWeight = FontWeight.Medium) },
                selected = false,
                onClick = {
                    onClose()
                    onNavigateToNotifications()
                },
                icon = { Icon(Icons.Default.Notifications, contentDescription = null) },
                badge = if (unreadNotificationCount > 0) {
                    {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White
                        ) {
                            Text(
                                text = if (unreadNotificationCount > 99) "99+" else "$unreadNotificationCount",
                                fontSize = 10.sp
                            )
                        }
                    }
                } else null,
                colors = drawerItemColors,
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )

            NavigationDrawerItem(
                label = { Text("Offline Downloads", fontWeight = FontWeight.Medium) },
                selected = false,
                onClick = {
                    onClose()
                    onNavigateToDownloads()
                },
                icon = { Icon(Icons.Default.CloudDownload, contentDescription = null) },
                colors = drawerItemColors,
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )

            if (user.isStudent()) {
                NavigationDrawerItem(
                    label = { Text("Premium Material", fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        onClose()
                        onNavigateToPremiumMaterial()
                    },
                    icon = { Icon(Icons.Default.Star, contentDescription = null, tint = BrandAccent) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
            }

            NavigationDrawerItem(
                label = { Text("Ask Doubt", fontWeight = FontWeight.Medium) },
                selected = false,
                onClick = {
                    onClose()
                    onNavigateToOnDemand()
                },
                icon = { Icon(Icons.AutoMirrored.Filled.LiveHelp, contentDescription = null) },
                colors = drawerItemColors,
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )

            DrawerSectionHeader("LEGAL & ACCOUNT")

            NavigationDrawerItem(
                label = { Text("Privacy Policy", fontWeight = FontWeight.Medium) },
                selected = false,
                onClick = {
                    onClose()
                    try {
                        uriHandler.openUri("https://sparkingpathshala.in/privacy-policy")
                    } catch (_: Exception) {
                    }
                },
                icon = { Icon(Icons.Default.PrivacyTip, contentDescription = null) },
                colors = drawerItemColors,
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
            )

            Spacer(modifier = Modifier.height(16.dp))

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (user.isGuest()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppPrimaryButton(
                        onClick = {
                            onClose()
                            onNavigateToLogin()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Sign In", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onClose()
                            onNavigateToSignup()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Create Account", fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                NavigationDrawerItem(
                    label = { Text("Logout", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error) },
                    selected = false,
                    onClick = {
                        onClose()
                        onShowLogout()
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    colors = drawerItemColors,
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "© 2027 Sparking Pathshala • v${com.sparkingpathshala.app.BuildConfig.VERSION_NAME} (${com.sparkingpathshala.app.BuildConfig.VERSION_CODE})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "॥ इतः सम्भवति ॥",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DrawerSectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 28.dp, top = 14.dp, bottom = 6.dp)
    )
}
