package com.sparkingpathshala.app.security

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import com.sparkingpathshala.app.ui.navigation.BottomBarScreen
import com.sparkingpathshala.app.ui.navigation.Screen

/**
 * Centralizes screen capture (`FLAG_SECURE`) and Android 14+ accessibility-scraping
 * (`View.ACCESSIBILITY_DATA_SENSITIVE_YES`) protection across sensitive routes and tabs.
 */
object ScreenSecurityPolicy {

    private val FLAG_SECURE_ROUTES = setOf(
        Screen.Fees.route,
        Screen.QuizPlay.route,
        Screen.AdminApprovals.route,
        Screen.AdminStudents.route,
        Screen.AdminRecords.route,
        Screen.AdminQuizzes.route,
        Screen.AdminStudyMaterial.route,
        Screen.AdminEnquiries.route,
        Screen.AdminHomework.route
    )

    private val AUTH_ROUTES = setOf(
        Screen.Login.route,
        Screen.Signup.route
    )

    fun requiresFlagSecure(
        route: String?,
        currentTab: BottomBarScreen,
        isAdmin: Boolean
    ): Boolean {
        if (route in FLAG_SECURE_ROUTES) return true
        if (route == Screen.Dashboard.route) {
            if (currentTab == BottomBarScreen.PROFILE) return true
            if (isAdmin && currentTab == BottomBarScreen.ATTENDANCE) return true
        }
        return false
    }

    fun requiresAccessibilityDataSensitive(
        route: String?,
        currentTab: BottomBarScreen,
        isAdmin: Boolean
    ): Boolean {
        return requiresFlagSecure(route, currentTab, isAdmin) || route in AUTH_ROUTES
    }

    fun applyToWindow(
        window: Window?,
        flagSecure: Boolean,
        accessibilitySensitive: Boolean
    ) {
        if (window == null) return
        if (flagSecure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val mode = if (accessibilitySensitive) {
                View.ACCESSIBILITY_DATA_SENSITIVE_YES
            } else {
                View.ACCESSIBILITY_DATA_SENSITIVE_AUTO
            }
            window.decorView.setAccessibilityDataSensitive(mode)
        }
    }
}

/**
 * Marks the host Compose view with `View.ACCESSIBILITY_DATA_SENSITIVE_YES` on Android 14+
 * while this sensitive composable (auth, fees, or graded/practice quiz play) is active.
 */
@Composable
fun SensitiveAccessibilityGuard(enabled: Boolean = true) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (enabled) {
                view.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_YES)
            } else {
                view.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_AUTO)
            }
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && enabled) {
                view.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_AUTO)
            }
        }
    }
}
