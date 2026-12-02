package com.sparkingpathshala.app

import android.app.Application
import androidx.core.content.pm.PackageInfoCompat
import com.sparkingpathshala.app.core.AppCrashHandler
import com.sparkingpathshala.app.core.AppForegroundMonitor
import com.sparkingpathshala.app.core.AppMemoryManager
import com.sparkingpathshala.app.data.local.AppDatabase
import com.sparkingpathshala.app.data.remote.NetworkClientFactory
import com.sparkingpathshala.app.data.repository.AppRepository
import com.sparkingpathshala.app.data.repository.AppRepositoryImpl
import com.sparkingpathshala.app.security.PlayIntegrityManager
import com.sparkingpathshala.app.security.SecurePreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application bootstrap initializing crash reporting, lifecycle monitoring, encrypted database,
 * hardened HTTP client, and session store migration.
 */
class SparkingPathshalaApplication : Application() {
    lateinit var repository: AppRepository
    lateinit var database: AppDatabase
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        AppCrashHandler.install(this)
        AppForegroundMonitor.init(this)
        PlayIntegrityManager.warmUp(this)

        database = AppDatabase.getDatabase(this)

        val okHttpClient = NetworkClientFactory.createOkHttpClient(this, database, applicationScope)
        AppMemoryManager.init(this, okHttpClient)

        val apiService = NetworkClientFactory.createApiService(okHttpClient)
        repository = AppRepositoryImpl(database, apiService, okHttpClient, this)

        val currentVersion = try {
            val pInfo = packageManager.getPackageInfo(packageName, 0)
            PackageInfoCompat.getLongVersionCode(pInfo).toInt()
        } catch (_: Exception) {
            BuildConfig.VERSION_CODE
        }

        applicationScope.launch {
            try {
                val secureStore = SecurePreferencesStore.getInstance(this@SparkingPathshalaApplication)
                SecurePreferencesStore.deleteLegacyEncryptedPrefsIfPresent(this@SparkingPathshalaApplication)
                val lastVersion = secureStore.getInt("version_code", -1)
                if (lastVersion != currentVersion) {
                    secureStore.putInt("version_code", currentVersion)
                }
            } catch (_: Exception) {}
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        AppMemoryManager.onTrimMemory(level)
    }
}
