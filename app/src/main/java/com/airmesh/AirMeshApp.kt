package com.airmesh

import android.app.Application
import com.airmesh.mesh.Messenger
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class AirMeshApp : Application() {

    @Inject lateinit var messenger: Messenger
    @Inject lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        scope.launch { messenger.run() }
    }
}
