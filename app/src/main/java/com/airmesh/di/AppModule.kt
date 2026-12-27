package com.airmesh.di

import android.util.Log
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    /** For work that has to outlive the screen it was started from. */
    @Provides
    @Singleton
    fun appScope(): CoroutineScope {
        val onError = CoroutineExceptionHandler { _, error -> Log.e("AirMesh", "Background work failed", error) }
        return CoroutineScope(SupervisorJob() + Dispatchers.Default + onError)
    }
}
