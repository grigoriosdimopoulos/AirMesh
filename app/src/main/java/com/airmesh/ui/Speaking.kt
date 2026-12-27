package com.airmesh.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.airmesh.language.Language
import com.airmesh.language.speaking

/** The language the user has picked, or null while the app follows the phone. */
private val LocalChoice = staticCompositionLocalOf<Language?> { null }

/** Everything in [content] speaks [language]. Without one it is that of the phone. */
@Composable
fun Speaking(language: Language?, content: @Composable () -> Unit) {
    val outer = LocalContext.current
    val configuration = LocalConfiguration.current
    val context = remember(outer, configuration, language) { SpeakingContext(outer, outer.speaking(language)) }
    CompositionLocalProvider(
        LocalChoice provides language,
        LocalContext provides context,
        LocalConfiguration provides context.resources.configuration,
        content = content,
    )
}

/** For windows of their own, such as dialogs, which start again with the language of the phone. */
@Composable
fun SpeakingOn(content: @Composable () -> Unit) = Speaking(LocalChoice.current, content)

/** Still leads to the activity, but takes the texts from [words]. */
private class SpeakingContext(base: Context, private val words: Context) : ContextWrapper(base) {
    override fun getResources(): Resources = words.resources
    override fun getAssets(): AssetManager = words.assets
}
