package com.airmesh.language

import android.content.Context
import android.content.res.Configuration
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** The languages of the app. */
enum class Language(val tag: String, /** What it is called by those who read it. */ val ownName: String) {
    GREEK("el", "Ελληνικά"),
    ENGLISH("en", "English"),
    ANCIENT("grc", "Ἀρχαία");

    companion object {
        fun of(tag: String?): Language? = entries.firstOrNull { it.tag == tag }
    }
}

/**
 * What the app speaks. That is the language of the phone until the user picks one, because hardly any
 * phone can be set to ancient Greek.
 */
@Singleton
class Speech @Inject constructor(@ApplicationContext private val base: Context) {
    // Unlike everything else this is needed before the first frame and the first notification.
    private val preferences = base.getSharedPreferences("language", Context.MODE_PRIVATE)

    private val _chosen = MutableStateFlow(Language.of(preferences.getString(TAG, null)))

    /** Null as long as the app follows the phone. */
    val chosen: StateFlow<Language?> = _chosen.asStateFlow()

    /** For texts outside of the screens. */
    val context: Context get() = base.speaking(chosen.value)

    fun choose(language: Language) {
        preferences.edit().putString(TAG, language.tag).apply()
        _chosen.value = language
    }

    private companion object {
        const val TAG = "tag"
    }
}

/** This context with the texts of [language], or as it is when there is none. */
fun Context.speaking(language: Language?): Context {
    if (language == null) return this
    val configuration = Configuration(resources.configuration)
    val phone = configuration.locales[0]
    // The country of the phone decides how dates are written, as long as the language fits.
    configuration.setLocale(if (phone.language == language.tag) phone else Locale.forLanguageTag(language.tag))
    return createConfigurationContext(configuration)
}

/** The language in which [Configuration] finds the texts of the app. Everything else falls back to English. */
val Configuration.language: Language get() = Language.of(locales[0].language) ?: Language.ENGLISH

/** For dates and numbers, so that they match the texts around them. */
val Configuration.textLocale: Locale get() = locales[0].takeIf { Language.of(it.language) != null } ?: Locale.ENGLISH
