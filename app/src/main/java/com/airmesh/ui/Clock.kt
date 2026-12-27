package com.airmesh.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.airmesh.language.Dates
import kotlinx.coroutines.delay

/** The current time for texts such as "now" or "yesterday". */
val LocalNow = compositionLocalOf { System.currentTimeMillis() }

@Composable
fun rememberNow(): State<Long> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(System.currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = System.currentTimeMillis()
                delay(20_000)
            }
        }
    }
}

/** Dates and times in the language of the app, with 12 or 24 hours like the rest of the phone. */
@Composable
fun rememberDates(): Dates {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) { Dates(configuration, DateFormat.is24HourFormat(context)) }
}
