package com.sparkingpathshala.app.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.sparkingpathshala.app.data.repository.AppRepository
import com.sparkingpathshala.app.ui.auth.AuthViewModel
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel

/**
 * Type-safe ViewModel factory wiring [AppRepository] into ViewModels without reflection casts.
 */
class ViewModelFactory(private val repository: AppRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(AuthViewModel::class.java) ->
            requireNotNull(modelClass.cast(AuthViewModel(repository)))
        modelClass.isAssignableFrom(DashboardViewModel::class.java) ->
            requireNotNull(
                modelClass.cast(
                    DashboardViewModel(
                        repository = repository,
                        pollJitterMs = kotlin.random.Random.nextLong(0L, 20_000L)
                    )
                )
            )
        else ->
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
