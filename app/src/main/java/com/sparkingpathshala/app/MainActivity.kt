package com.sparkingpathshala.app

import android.os.Build
import android.view.WindowManager
import androidx.core.content.edit
import androidx.core.graphics.drawable.toDrawable
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.sparkingpathshala.app.ui.theme.BrandPrimary
import com.sparkingpathshala.app.ui.theme.LocalThemeIsDark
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
            window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        // Hand off OS splash immediately on frame 1 to display the Compose animated splash screen
        splashScreen.setKeepOnScreenCondition { false }

        if (com.sparkingpathshala.app.security.SecurityUtils.detectSecurityThreats(this)) {
            android.util.Log.e("SecurityCheck", "Active debugger or debug build tampering detected. Closing application.")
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
                    (if (darkTheme) 0xFF090D16.toInt() else android.graphics.Color.WHITE).toDrawable()
                )
            }

            SparkingPathshalaTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val initialHasUser = remember { prefs.getBoolean("is_logged_in", false) }

                    var showSplash by remember { mutableStateOf(true) }
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(1200L)
                        showSplash = false
                    }
                    
                    val authViewModel: AuthViewModel = viewModel(factory = factory)
                    val dashboardViewModel: DashboardViewModel = viewModel(factory = factory)
                    val currentUser by authViewModel.currentUser.collectAsState()
                    var currentTab by remember { mutableStateOf(BottomBarScreen.HOME) }
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val activeRoute = navBackStackEntry?.destination?.route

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

                    AnimatedVisibility(
                        visible = showSplash,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(300))
                    ) {
                        SparkingSplashScreen()
                    }

                    if (!showSplash) {
                        NavHost(
                            navController = navController,
                            startDestination = if (initialHasUser) Screen.Dashboard.route else Screen.Login.route,
                            enterTransition = { fadeIn(animationSpec = tween(120, easing = LinearOutSlowInEasing)) },
                            exitTransition = { fadeOut(animationSpec = tween(90, easing = FastOutLinearInEasing)) },
                            popEnterTransition = { fadeIn(animationSpec = tween(120, easing = LinearOutSlowInEasing)) },
                            popExitTransition = { fadeOut(animationSpec = tween(90, easing = FastOutLinearInEasing)) }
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
                                onNavigateToAdminEnquiries = { navController.navigate(Screen.AdminEnquiries.route) }
                            ) { paddingValues, onOpenDrawer ->
                                AnimatedContent(
                                    targetState = currentTab,
                                    transitionSpec = {
                                        fadeIn(animationSpec = tween(140, easing = LinearOutSlowInEasing))
                                            .togetherWith(fadeOut(animationSpec = tween(90, easing = FastOutLinearInEasing)))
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
                                    navController.popBackStack()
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
                }
            }
        }
    }
}
}

@Composable
fun SparkingSplashScreen(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "SplashHalo")
    val haloPulse by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "HaloScale"
    )
    val haloAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "HaloAlpha"
    )

    var startAnimation by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        startAnimation = true
    }

    val logoScale by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0.6f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "LogoScale"
    )
    val logoAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 400),
        label = "LogoAlpha"
    )

    val contentAlpha by animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 500, delayMillis = 150),
        label = "ContentAlpha"
    )

    val isDark = LocalThemeIsDark.current
    val backgroundBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF090D16),
                Color(0xFF0F172A),
                Color(0xFF111827)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFFFFF),
                Color(0xFFF8FAFC),
                Color(0xFFF1F5F9)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(160.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .graphicsLayer {
                            scaleX = haloPulse
                            scaleY = haloPulse
                            alpha = haloAlpha
                        }
                        .background(
                            Brush.radialGradient(
                                colors = listOf(BrandPrimary.copy(alpha = 0.40f), Color.Transparent)
                            ),
                            shape = CircleShape
                        )
                )

                Surface(
                    modifier = Modifier
                        .size(108.dp)
                        .graphicsLayer {
                            scaleX = logoScale
                            scaleY = logoScale
                            alpha = logoAlpha
                        },
                    shape = RoundedCornerShape(26.dp),
                    color = Color.White,
                    shadowElevation = 8.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        1.5.dp,
                        Brush.linearGradient(
                            listOf(
                                BrandPrimary.copy(alpha = 0.35f),
                                Color(0xFFF59E0B).copy(alpha = 0.30f)
                            )
                        )
                    )
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.brand_logo),
                            contentDescription = "Sparking Pathshala Logo",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer { alpha = contentAlpha }
            ) {
                Text(
                    text = "Sparking Pathshala",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    letterSpacing = 0.3.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BrandPrimary.copy(alpha = 0.08f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.15f))
                ) {
                    Text(
                        text = "Igniting Minds • Empowering Future",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(40.dp))

                Box(
                    modifier = Modifier
                        .width(112.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outline)
                ) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        Text(
            text = "Excellence in Learning",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
        )
    }
}



