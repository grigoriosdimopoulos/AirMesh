package com.airmesh

import android.app.Application
import android.util.Log
import com.airmesh.language.Speech
import com.airmesh.mesh.Sessions
import com.airmesh.notification.Channels
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class AirMeshApp : Application() {

    @Inject lateinit var sessions: Sessions
    @Inject lateinit var speech: Speech
    @Inject lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Whatever goes wrong later, this tells a phone that is short of memory from a mistake of the app.
        Log.i("AirMesh", "Up to ${Runtime.getRuntime().maxMemory() shr 20} MB of memory")
        OldAndroid.forgiveClosedWindows()
        // The service needs them right away.
        Channels.create(speech.context)
        scope.launch { sessions.run() }
        scope.launch { speech.chosen.drop(1).collect { Channels.create(speech.context) } }
    }
}
