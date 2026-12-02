package com.sparkingpathshala.app.core

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import okhttp3.OkHttpClient
import java.lang.ref.WeakReference

/**
 * Unified application memory manager implementing ComponentCallbacks2.
 * Uses modern Android 14+ (API 34+) trim signals and evicts caches cleanly
 * without invoking blocking System.gc() pauses.
 */
object AppMemoryManager : ComponentCallbacks2 {

    private var okHttpClientRef: WeakReference<OkHttpClient>? = null

    fun init(application: Application, okHttpClient: OkHttpClient) {
        okHttpClientRef = WeakReference(okHttpClient)
        application.registerComponentCallbacks(this)
    }

    override fun onTrimMemory(level: Int) {
        when {
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                purgeNonVisibleMemory()
            }
        }
    }

    @Deprecated("Deprecated in Java", ReplaceWith("onTrimMemory(level)"))
    override fun onLowMemory() {
        purgeNonVisibleMemory()
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    /**
     * Purges all bitmap memory and idle socket buffers when transitioning to non-visible states.
     */
    private fun purgeNonVisibleMemory() {
        BitmapMemoryCache.evictAll()
        try {
            okHttpClientRef?.get()?.connectionPool?.evictAll()
        } catch (_: Exception) {
            // Ignore pool eviction exceptions
        }
    }
}
