package com.sparkingpathshala.app

import android.os.Build
import android.view.WindowManager
import androidx.core.content.edit
import androidx.core.graphics.drawable.toDrawable
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sparkingpathshala.app.di.ViewModelFactory
import com.sparkingpathshala.app.security.ScreenSecurityPolicy
import com.sparkingpathshala.app.data.local.*
import com.sparkingpathshala.app.ui.auth.AuthViewModel
import com.sparkingpathshala.app.ui.auth.LoginScreen
import com.sparkingpathshala.app.ui.auth.SignupScreen
import com.sparkingpathshala.app.ui.dashboard.DashboardScreen
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.dashboard.components.HomeTabContent
import com.sparkingpathshala.app.ui.downloads.DownloadsScreen
import com.sparkingpathshala.app.ui.fees.FeesScreen
import com.sparkingpathshala.app.ui.attendance.AttendanceScreen
import com.sparkingpathshala.app.ui.material.StudyMaterialScreen
import com.sparkingpathshala.app.ui.navigation.BottomBarScreen
import com.sparkingpathshala.app.ui.navigation.NotificationNavigationTarget
import com.sparkingpathshala.app.ui.navigation.Screen
import com.sparkingpathshala.app.ui.ondemand.OnDemandScreen
import com.sparkingpathshala.app.ui.results.ResultsScreen
import com.sparkingpathshala.app.ui.splash.SparkingSplashScreen
import com.sparkingpathshala.app.ui.theme.SparkingPathshalaTheme
import com.sparkingpathshala.app.ui.theme.ThemeMode
import com.sparkingpathshala.app.ui.profile.ProfileScreen
import com.sparkingpathshala.app.ui.admin.AdminRecordsScreen
import com.sparkingpathshala.app.ui.admin.AdminStudyMaterialScreen
import com.sparkingpathshala.app.ui.admin.AdminApprovalsScreen
import com.sparkingpathshala.app.ui.admin.AdminQuizzesScreen
import com.sparkingpathshala.app.ui.admin.AdminStudentsScreen
import com.sparkingpathshala.app.ui.admin.AdminEnquiriesScreen
import com.sparkingpathshala.app.ui.admin.AdminHomeworkScreen
import com.sparkingpathshala.app.ui.quiz.QuizListScreen
import com.sparkingpathshala.app.ui.quiz.QuizPlayScreen
import com.sparkingpathshala.app.ui.homework.HomeworkScreen
import com.sparkingpathshala.app.ui.notifications.NotificationCenterScreen

import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.decorView.isForceDarkAllowed = false
        }
        // Android 15+ edge-to-edge configuration
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 35) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        // Hand off OS splash immediately on frame 1 to display the Compose animated splash screen
        splashScreen.setKeepOnScreenCondition { false }

        if (com.sparkingpathshala.app.security.SecurityUtils.detectSecurityThreats(this)) {
            if (BuildConfig.DEBUG) {
                android.util.Log.e("SecurityCheck", "Active debugger or debug build tampering detected. Closing application.")
            }
            android.widget.Toast.makeText(this, "Security alert: Debugging tools detected. Please disable them to run Sparking Pathshala.", android.widget.Toast.LENGTH_LONG).show()
            finishAffinity()
            return
        }
        
        val app = application as SparkingPathshalaApplication
        val factory = ViewModelFactory(app.repository)
        
        setContent {
            val prefs = remember { getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE) }
            var themeMode by remember { mutableStateOf(ThemeMode.readFromPrefs(prefs)) }
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(darkTheme) {
                window.setBackgroundDrawable(
                    (if (darkTheme) 0xFF0B1120.toInt() else android.graphics.Color.WHITE).toDrawable()
                )
            }

            var currentTab by rememberSaveable { mutableStateOf(BottomBarScreen.HOME) }
            var isDrawerOpen by rememberSaveable { mutableStateOf(false) }
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val activeRoute = navBackStackEntry?.destination?.route
            val useLightStatusBarIcons = darkTheme || (
                activeRoute == Screen.Dashboard.route && (currentTab == BottomBarScreen.HOME || isDrawerOpen)
            )

            SparkingPathshalaTheme(
                darkTheme = darkTheme,
                useLightStatusBarIcons = useLightStatusBarIcons
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val initialHasUser = remember { prefs.getBoolean("is_logged_in", false) }

                    var showSplash by rememberSaveable { mutableStateOf(true) }
                    LaunchedEffect(Unit) {
                        if (showSplash) {
                            kotlinx.coroutines.delay(1200L)
                            showSplash = false
                        }
                    }
                    
                    val authViewModel: AuthViewModel = viewModel(factory = factory)
                    val dashboardViewModel: DashboardViewModel = viewModel(factory = factory)
                    val currentUser by authViewModel.currentUser.collectAsState()
                    val mustChangePassword by com.sparkingpathshala.app.core.AuthSessionManager.mustChangePassword.collectAsState()

                    LaunchedEffect(currentUser?.id) {
                        com.sparkingpathshala.app.core.AuthSessionManager.restoreMustChangePassword(context, currentUser?.id)
                    }

                    // Mandatory first-login temporary password change gate
                    if (currentUser != null && !currentUser.isGuest() && mustChangePassword) {
                        var tempPwd by remember { mutableStateOf("") }
                        var newPwd by remember { mutableStateOf("") }
                        var confirmPwd by remember { mutableStateOf("") }
                        var saving by remember { mutableStateOf(false) }
                        var pwdError by remember { mutableStateOf<String?>(null) }

                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { /* Non-dismissible until temporary password is changed */ },
                            title = {
                                androidx.compose.material3.Text(
                                    "Change Temporary Password",
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                )
                            },
                            text = {
                                androidx.compose.foundation.layout.Column(
                                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
                                ) {
                                    androidx.compose.material3.Text(
                                        "For your security, please replace the temporary password emailed to you before continuing.",
                                        fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    com.sparkingpathshala.app.ui.theme.AppTextField(
                                        value = tempPwd,
                                        onValueChange = { tempPwd = it; pwdError = null },
                                        placeholderText = "Temporary Password",
                                        leadingIcon = androidx.compose.material.icons.Icons.Default.Lock,
                                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    com.sparkingpathshala.app.ui.theme.AppTextField(
                                        value = newPwd,
                                        onValueChange = { newPwd = it; pwdError = null },
                                        placeholderText = "New Password (8+ chars, letter + digit)",
                                        leadingIcon = androidx.compose.material.icons.Icons.Default.Key,
                                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    com.sparkingpathshala.app.ui.theme.AppTextField(
                                        value = confirmPwd,
                                        onValueChange = { confirmPwd = it; pwdError = null },
                                        placeholderText = "Confirm New Password",
                                        leadingIcon = androidx.compose.material.icons.Icons.Default.VerifiedUser,
                                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    pwdError?.let {
                                        androidx.compose.material3.Text(
                                            it,
                                            color = MaterialTheme.colorScheme.error,
                                            fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp)
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                com.sparkingpathshala.app.ui.theme.AppPrimaryButton(
                                    text = if (saving) "Updating..." else "Update Password",
                                    enabled = !saving,
                                    onClick = {
                                        if (tempPwd.isBlank()) {
                                            pwdError = "Enter your temporary password."
                                            return@AppPrimaryButton
                                        }
                                        val check = AuthViewModel.validateSignupPassword(newPwd, confirmPwd)
                                        if (check != null) {
                                            pwdError = check
                                            return@AppPrimaryButton
                                        }
                                        saving = true
                                        dashboardViewModel.updatePassword(tempPwd.trim(), newPwd.trim()) { res ->
                                            saving = false
                                            res.onSuccess {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "Password updated successfully!",
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }.onFailure { err ->
                                                pwdError = err.localizedMessage ?: "Failed to update password."
                                            }
                                        }
                                    }
                                )
                            },
                            dismissButton = {
                                androidx.compose.material3.TextButton(
                                    enabled = !saving,
                                    onClick = { authViewModel.logout() }
                                ) {
                                    androidx.compose.material3.Text("Logout")
                                }
                            }
                        )
                    }

                    // Screenshot / screen capture & Android 14+ accessibility scraping guard
                    LaunchedEffect(activeRoute, currentTab, currentUser?.role) {
                        val activity = context as? android.app.Activity
                        val isAdminUser = currentUser.isAdmin()
                        val effectiveRoute = if (showSplash) null else activeRoute
                        ScreenSecurityPolicy.applyToWindow(
                            window = activity?.window,
                            flagSecure = ScreenSecurityPolicy.requiresFlagSecure(effectiveRoute, currentTab, isAdminUser),
                            accessibilitySensitive = ScreenSecurityPolicy.requiresAccessibilityDataSensitive(effectiveRoute, currentTab, isAdminUser)
                        )
                    }

                    // Route state checker: redirect authenticated users away from Login/Signup and handle logout
                    LaunchedEffect(currentUser) {
                        if (currentUser != null) {
                            prefs.edit { putBoolean("is_logged_in", true) }
                            val currentRoute = navController.currentDestination?.route
                            if (currentRoute == Screen.Login.route || currentRoute == Screen.Signup.route) {
                                navController.navigate(Screen.Dashboard.route) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        } else {
                            currentTab = BottomBarScreen.HOME
                            prefs.edit { putBoolean("is_logged_in", false) }
                            val currentRoute = navController.currentDestination?.route
                            if (currentRoute != null && currentRoute != Screen.Login.route && currentRoute != Screen.Signup.route) {
                                navController.navigate(Screen.Login.route) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    }

                    // Centralized 401 Session Expiration listener
                    LaunchedEffect(Unit) {
                        com.sparkingpathshala.app.core.AuthSessionManager.sessionExpiredEvent.collect {
                            android.widget.Toast.makeText(
                                context,
                                "Your session has expired (7-day security limit). Please log in again.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                            val currentRoute = navController.currentDestination?.route
                            if (currentRoute != Screen.Login.route && currentRoute != Screen.Signup.route) {
                                navController.navigate(Screen.Login.route) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    }

                    // Play Integrity remediation dialog observer (GET_INTEGRITY / GET_LICENSED)
                    LaunchedEffect(Unit) {
                        com.sparkingpathshala.app.security.PlayIntegrityManager.remediationEvents.collect { req ->
                            com.sparkingpathshala.app.security.PlayIntegrityManager.launchRemediationDialog(
                                activity = this@MainActivity,
                                request = req
                            )
                        }
                    }

                    // Compose NavHost immediately behind the splash overlay so cold-start navigation is ready on frame 1
                    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = if (initialHasUser) Screen.Dashboard.route else Screen.Login.route,
                            enterTransition = {
                                slideInHorizontally(animationSpec = tween(220, easing = LinearOutSlowInEasing)) { it / 12 } +
                                    fadeIn(animationSpec = tween(180, easing = LinearOutSlowInEasing))
                            },
                            exitTransition = {
                                slideOutHorizontally(animationSpec = tween(180, easing = FastOutLinearInEasing)) { -it / 16 } +
                                    fadeOut(animationSpec = tween(120, easing = FastOutLinearInEasing))
                            },
                            popEnterTransition = {
                                slideInHorizontally(animationSpec = tween(200, easing = LinearOutSlowInEasing)) { -it / 16 } +
                                    fadeIn(animationSpec = tween(160, easing = LinearOutSlowInEasing))
                            },
                            popExitTransition = {
                                slideOutHorizontally(animationSpec = tween(200, easing = FastOutLinearInEasing)) { it / 12 } +
                                    fadeOut(animationSpec = tween(140, easing = FastOutLinearInEasing))
                            }
                        ) {
                        composable(Screen.Login.route) {
                            LoginScreen(
                                viewModel = authViewModel,
                                onNavigateToSignup = { navController.navigate(Screen.Signup.route) },
                                onLoginSuccess = {
                                    navController.navigate(Screen.Dashboard.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable(Screen.Signup.route) {
                            SignupScreen(
                                viewModel = authViewModel,
                                onNavigateToLogin = { navController.navigate(Screen.Login.route) },
                                onSignupSuccess = {
                                    navController.navigate(Screen.Login.route) {
                                        popUpTo(Screen.Signup.route) { inclusive = true }
                                    }
                                },
                                onGuestLoginSuccess = {
                                    navController.navigate(Screen.Dashboard.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable(Screen.Dashboard.route) {
                            LaunchedEffect(Unit) {
                                dashboardViewModel.checkAppVersion(com.sparkingpathshala.app.BuildConfig.VERSION_CODE)
                            }

                            DashboardScreen(
                                viewModel = dashboardViewModel,
                                currentTab = currentTab,
                                onTabSelected = { currentTab = it },
                                onNavigateToFees = { navController.navigate(Screen.Fees.route) },
                                onNavigateToResults = { navController.navigate(Screen.Results.route) },
                                onNavigateToAttendance = { navController.navigate(Screen.Attendance.route) },
                                onNavigateToOnDemand = { navController.navigate(Screen.OnDemand.route) },
                                onNavigateToPremiumMaterial = { navController.navigate(Screen.PremiumMaterial.route) },
                                onNavigateToHomework = { currentTab = BottomBarScreen.HOMEWORK },
                                onNavigateToAdminHomework = { navController.navigate(Screen.AdminHomework.route) },
                                onNavigateToNotifications = { navController.navigate(Screen.Notifications.route) },
                                onNavigateToDownloads = { navController.navigate(Screen.Downloads.route) },
                                onLogout = { authViewModel.logout() },
                                onNavigateToAdminRecords = { tabIndex -> navController.navigate(Screen.AdminRecords.createRoute(tabIndex)) },
                                onNavigateToAdminStudyMaterial = { navController.navigate(Screen.AdminStudyMaterial.route) },
                                onNavigateToAdminApprovals = { navController.navigate(Screen.AdminApprovals.route) },
                                onNavigateToAdminStudents = { navController.navigate(Screen.AdminStudents.route) },
                                onNavigateToAdminEnquiries = { navController.navigate(Screen.AdminEnquiries.route) },
                                onDrawerStateChanged = { isDrawerOpen = it },
                                onNavigateToLogin = {
                                    authViewModel.logout {
                                        navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
                                    }
                                },
                                onNavigateToSignup = {
                                    authViewModel.logout {
                                        navController.navigate(Screen.Signup.route) { popUpTo(0) { inclusive = true } }
                                    }
                                }
                            ) { paddingValues, onOpenDrawer ->
                                AnimatedContent(
                                    targetState = currentTab,
                                    transitionSpec = {
                                        (fadeIn(animationSpec = tween(180, easing = LinearOutSlowInEasing)) +
                                            scaleIn(initialScale = 0.985f, animationSpec = tween(180, easing = LinearOutSlowInEasing)))
                                            .togetherWith(fadeOut(animationSpec = tween(110, easing = FastOutLinearInEasing)))
                                    },
                                    label = "TabSwitchTransition"
                                ) { activeTab ->
                                    when (activeTab) {
                                        BottomBarScreen.HOME -> HomeTabContent(
                                            viewModel = dashboardViewModel,
                                            paddingValues = paddingValues,
                                            onOpenDrawer = onOpenDrawer,
                                            onNavigateToFees = { navController.navigate(Screen.Fees.route) },
                                            onNavigateToResults = { navController.navigate(Screen.Results.route) },
                                            onNavigateToAttendance = { navController.navigate(Screen.Attendance.route) },
                                            onNavigateToOnDemand = { navController.navigate(Screen.OnDemand.route) },
                                            onNavigateToPremiumMaterial = { navController.navigate(Screen.PremiumMaterial.route) },
                                            onNavigateToHomework = { currentTab = BottomBarScreen.HOMEWORK },
                                            onNavigateToAdminHomework = { navController.navigate(Screen.AdminHomework.route) },
                                            onNavigateToNotifications = { navController.navigate(Screen.Notifications.route) },
                                            onNavigateToDownloads = { navController.navigate(Screen.Downloads.route) },
                                            onLogout = { authViewModel.logout() },
                                            onDeleteAccount = {
                                                authViewModel.deleteAccount { res ->
                                                    res.onFailure { err ->
                                                        android.widget.Toast.makeText(
                                                            context,
                                                            "Account deletion failed: ${err.localizedMessage ?: "Please check internet connection"}",
                                                            android.widget.Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                }
                                            },
                                            onNavigateToAdminRecords = { tabIndex -> navController.navigate(Screen.AdminRecords.createRoute(tabIndex)) },
                                            onNavigateToAdminStudyMaterial = { navController.navigate(Screen.AdminStudyMaterial.route) },
                                            onNavigateToAdminApprovals = { navController.navigate(Screen.AdminApprovals.route) },
                                            onNavigateToQuiz = { navController.navigate(Screen.QuizList.route) },
                                            onNavigateToAdminQuizzes = { navController.navigate(Screen.AdminQuizzes.route) },
                                            onNavigateToAdminStudents = { navController.navigate(Screen.AdminStudents.route) },
                                            onNavigateToAdminEnquiries = { navController.navigate(Screen.AdminEnquiries.route) }
                                        )
                                        BottomBarScreen.HOMEWORK -> HomeworkScreen(
                                            viewModel = dashboardViewModel,
                                            paddingValues = paddingValues,
                                            onOpenDrawer = onOpenDrawer,
                                            onNavigateBack = { currentTab = BottomBarScreen.HOME },
                                            onNavigateToLogin = {
                                                authViewModel.logout {
                                                    navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
                                                }
                                            },
                                            onNavigateToSignup = {
                                                authViewModel.logout {
                                                    navController.navigate(Screen.Signup.route) { popUpTo(0) { inclusive = true } }
                                                }
                                            },
                                            onNavigateToAdminUpload = { navController.navigate(Screen.AdminHomework.route) }
                                        )
                                        BottomBarScreen.MATERIAL -> StudyMaterialScreen(
                                            viewModel = dashboardViewModel,
                                            paddingValues = paddingValues,
                                            onOpenDrawer = onOpenDrawer,
                                            onNavigateToUpload = { navController.navigate(Screen.AdminStudyMaterial.route) },
                                            onNavigateToLogin = {
                                                authViewModel.logout {
                                                    navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
                                                }
                                            },
                                            onNavigateToSignup = {
                                                authViewModel.logout {
                                                    navController.navigate(Screen.Signup.route) { popUpTo(0) { inclusive = true } }
                                                }
                                            }
                                        )
                                        BottomBarScreen.QUIZ -> QuizListScreen(
                                            viewModel = dashboardViewModel,
                                            paddingValues = paddingValues,
                                            onOpenDrawer = onOpenDrawer,
                                            onNavigateToPlayQuiz = { quizId -> navController.navigate(Screen.QuizPlay.createRoute(quizId)) },
                                            onNavigateToAdminQuizzes = { navController.navigate(Screen.AdminQuizzes.route) },
                                            onBack = { currentTab = BottomBarScreen.HOME }
                                        )
                                        BottomBarScreen.ATTENDANCE -> {
                                            if (currentUser.isAdmin()) {
                                                AdminRecordsScreen(
                                                    viewModel = dashboardViewModel,
                                                    initialTab = 0,
                                                    outerPadding = paddingValues,
                                                    onBack = { currentTab = BottomBarScreen.HOME }
                                                )
                                            } else {
                                                AttendanceScreen(
                                                    viewModel = dashboardViewModel,
                                                    paddingValues = paddingValues,
                                                    onBack = { currentTab = BottomBarScreen.HOME }
                                                )
                                            }
                                        }
                                        BottomBarScreen.PROFILE -> ProfileScreen(
                                            viewModel = dashboardViewModel,
                                            paddingValues = paddingValues,
                                            themeMode = themeMode,
                                            onThemeModeChange = { updated ->
                                                themeMode = updated
                                                ThemeMode.saveToPrefs(prefs, updated)
                                            },
                                            onOpenDrawer = onOpenDrawer,
                                            onNavigateToLogin = {
                                                authViewModel.logout {
                                                    navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
                                                }
                                            },
                                            onNavigateToSignup = {
                                                authViewModel.logout {
                                                    navController.navigate(Screen.Signup.route) { popUpTo(0) { inclusive = true } }
                                                }
                                            },
                                            onPasswordChangedAndRequireLogin = {
                                                authViewModel.logout {
                                                    navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
                                                }
                                            },
                                            onDeleteAccount = {
                                                authViewModel.deleteAccount { res ->
                                                    res.onFailure { err ->
                                                        android.widget.Toast.makeText(
                                                            context,
                                                            "Account deletion failed: ${err.localizedMessage ?: "Please check internet connection"}",
                                                            android.widget.Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        composable(Screen.Fees.route) {
                            FeesScreen(
                                viewModel = dashboardViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Screen.Results.route) {
                            ResultsScreen(
                                viewModel = dashboardViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Screen.Attendance.route) {
                            AttendanceScreen(
                                viewModel = dashboardViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Screen.OnDemand.route) {
                            OnDemandScreen(
                                viewModel = dashboardViewModel,
                                onBack = { navController.popBackStack() },
                                onNavigateToLogin = {
                                    authViewModel.logout {
                                        navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
                                    }
                                },
                                onNavigateToSignup = {
                                    authViewModel.logout {
                                        navController.navigate(Screen.Signup.route) { popUpTo(0) { inclusive = true } }
                                    }
                                }
                            )
                        }

                        composable(Screen.AdminRecords.route) { backStackEntry ->
                            if (currentUser.isAdmin()) {
                                val tabIndex = backStackEntry.arguments?.getString("tabIndex")?.toIntOrNull() ?: 0
                                AdminRecordsScreen(
                                    viewModel = dashboardViewModel,
                                    initialTab = tabIndex,
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.Dashboard.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            }
                        }

                        composable(Screen.AdminStudents.route) {
                            if (currentUser.isAdmin()) {
                                AdminStudentsScreen(
                                    viewModel = dashboardViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.Dashboard.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            }
                        }

                        composable(Screen.AdminStudyMaterial.route) {
                            if (currentUser.isAdmin()) {
                                AdminStudyMaterialScreen(
                                    viewModel = dashboardViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.Dashboard.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            }
                        }
                        composable(Screen.AdminApprovals.route) {
                            if (currentUser.isAdmin()) {
                                AdminApprovalsScreen(
                                    viewModel = dashboardViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.Dashboard.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            }
                        }

                        composable(Screen.QuizList.route) {
                            if (currentUser.isStudent() || currentUser.isGuest()) {
                                QuizListScreen(
                                    viewModel = dashboardViewModel,
                                    onNavigateToPlayQuiz = { quizId ->
                                        navController.navigate(Screen.QuizPlay.createRoute(quizId))
                                    },
                                    onNavigateToAdminQuizzes = { navController.navigate(Screen.AdminQuizzes.route) },
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.AdminQuizzes.route) {
                                        popUpTo(Screen.Dashboard.route)
                                    }
                                }
                            }
                        }

                        composable(Screen.QuizPlay.route) { backStackEntry ->
                            if (currentUser.isStudent() || currentUser.isGuest()) {
                                val quizId = backStackEntry.arguments?.getString("quizId") ?: ""
                                QuizPlayScreen(
                                    viewModel = dashboardViewModel,
                                    quizId = quizId,
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.Dashboard.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            }
                        }

                        composable(Screen.PremiumMaterial.route) {
                            if (currentUser.isStudent() || currentUser.isGuest()) {
                                StudyMaterialScreen(
                                    viewModel = dashboardViewModel,
                                    paddingValues = PaddingValues(0.dp),
                                    onOpenDrawer = { navController.popBackStack() },
                                    onBack = { navController.popBackStack() },
                                    onNavigateToUpload = { navController.navigate(Screen.AdminStudyMaterial.route) },
                                    onNavigateToLogin = {
                                        authViewModel.logout {
                                            navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
                                        }
                                    },
                                    onNavigateToSignup = {
                                        authViewModel.logout {
                                            navController.navigate(Screen.Signup.route) { popUpTo(0) { inclusive = true } }
                                        }
                                    },
                                    isPremiumOnly = true
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.Dashboard.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            }
                        }

                        composable(Screen.AdminQuizzes.route) {
                            if (currentUser.isAdmin()) {
                                AdminQuizzesScreen(
                                    viewModel = dashboardViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.Dashboard.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            }
                        }

                        composable(Screen.AdminEnquiries.route) {
                            if (currentUser.isAdmin()) {
                                AdminEnquiriesScreen(
                                    viewModel = dashboardViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.Dashboard.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            }
                        }

                        composable(Screen.Homework.route) {
                            HomeworkScreen(
                                viewModel = dashboardViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToLogin = {
                                    authViewModel.logout {
                                        navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
                                    }
                                },
                                onNavigateToSignup = {
                                    authViewModel.logout {
                                        navController.navigate(Screen.Signup.route) { popUpTo(0) { inclusive = true } }
                                    }
                                },
                                onNavigateToAdminUpload = { navController.navigate(Screen.AdminHomework.route) }
                            )
                        }

                        composable(Screen.AdminHomework.route) {
                            if (currentUser.isAdmin()) {
                                AdminHomeworkScreen(
                                    viewModel = dashboardViewModel,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            } else {
                                LaunchedEffect(Unit) {
                                    navController.navigate(Screen.Dashboard.route) { popUpTo(0) { inclusive = true } }
                                }
                            }
                        }

                        composable(Screen.Notifications.route) {
                            NotificationCenterScreen(
                                viewModel = dashboardViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToRoute = { route ->
                                    when (val target = Screen.resolveNotificationTarget(route)) {
                                        is NotificationNavigationTarget.NavRoute -> {
                                            navController.navigate(target.route) {
                                                launchSingleTop = true
                                            }
                                        }
                                        is NotificationNavigationTarget.DashboardTab -> {
                                            currentTab = target.tab
                                            val returnedToDashboard = navController.popBackStack(
                                                Screen.Dashboard.route,
                                                inclusive = false
                                            )
                                            if (!returnedToDashboard) {
                                                navController.navigate(Screen.Dashboard.route) {
                                                    popUpTo(0) { inclusive = true }
                                                    launchSingleTop = true
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                        }

                        composable(Screen.Downloads.route) {
                            DownloadsScreen(
                                viewModel = dashboardViewModel,
                                onBack = { navController.popBackStack() },
                                onNavigateToStudyMaterial = {
                                    currentTab = BottomBarScreen.MATERIAL
                                    val returnedToDashboard = navController.popBackStack(
                                        Screen.Dashboard.route,
                                        inclusive = false
                                    )
                                    if (!returnedToDashboard) {
                                        navController.navigate(Screen.Dashboard.route) {
                                            popUpTo(0) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onNavigateToHomework = {
                                    navController.navigate(Screen.Homework.route)
                                },
                                onNavigateToLogin = {
                                    authViewModel.logout {
                                        navController.navigate(Screen.Login.route) { popUpTo(0) { inclusive = true } }
                                    }
                                }
                            )
                        }
                    }

                        AnimatedVisibility(
                            visible = showSplash,
                            enter = fadeIn(tween(120)),
                            exit = fadeOut(tween(280))
                        ) {
                            SparkingSplashScreen()
                        }
                }
            }
        }
    }
}
}




