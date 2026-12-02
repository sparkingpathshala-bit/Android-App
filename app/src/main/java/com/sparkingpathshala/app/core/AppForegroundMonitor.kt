package com.sparkingpathshala.app.core

import android.app.Activity
import android.app.Application
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tracks whether any app Activity is currently started/visible in the foreground.
 * Prevents background notification polling or network wakeups when the app is closed or backgrounded.
 */
object AppForegroundMonitor : Application.ActivityLifecycleCallbacks {

    private val startedActivities = AtomicInteger(0)
    private val _isForeground = MutableStateFlow(false)
    val isForeground: StateFlow<Boolean> = _isForeground.asStateFlow()

    @Volatile
    private var registered = false

    fun init(application: Application) {
        if (registered) return
        registered = true
        application.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) {
        val count = startedActivities.incrementAndGet()
        if (count > 0) {
            _isForeground.value = true
        }
    }

    override fun onActivityStopped(activity: Activity) {
        val remaining = startedActivities.decrementAndGet().coerceAtLeast(0)
        startedActivities.set(remaining)
        if (remaining == 0) {
            _isForeground.value = false
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
