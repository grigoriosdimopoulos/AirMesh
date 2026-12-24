package com.airmesh.di

import android.content.Context
import android.util.Log
import androidx.room.Room
import com.airmesh.data.AirMeshDatabase
import com.airmesh.data.PacketDao
import com.airmesh.mesh.MeshStore
import com.airmesh.mesh.RoomMeshStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    abstract fun meshStore(store: RoomMeshStore): MeshStore

    companion object {
        /** For work that has to outlive the screen it was started from. */
        @Provides
        @Singleton
        fun appScope(): CoroutineScope {
            val onError = CoroutineExceptionHandler { _, error -> Log.e("AirMesh", "Background work failed", error) }
            return CoroutineScope(SupervisorJob() + Dispatchers.Default + onError)
        }

        @Provides
        @Singleton
        fun database(@ApplicationContext context: Context): AirMeshDatabase =
            Room.databaseBuilder(context, AirMeshDatabase::class.java, "airmesh.db")
                // Version 1 could not deliver messages, so there is nothing in it worth keeping.
                .fallbackToDestructiveMigrationFrom(1)
                .build()

        @Provides
        fun packets(database: AirMeshDatabase): PacketDao = database.packets()
    }
}
