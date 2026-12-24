package com.airmesh.ui.hermes

import android.icu.lang.UCharacter
import android.icu.util.ULocale
import java.text.BreakIterator

/** What the eye takes for one character each, also where the computer needs several. */
fun String.letters(): List<String> {
    val breaks = BreakIterator.getCharacterInstance()
    breaks.setText(this)
    return buildList {
        var start = breaks.first()
        var end = breaks.next()
        while (end != BreakIterator.DONE) {
            add(this@letters.substring(start, end))
            start = end
            end = breaks.next()
        }
    }
}

/** Capital letters. Greek ones lose their accents, as they do in print. */
fun String.capitals(): String = UCharacter.toUpperCase(ULocale("el"), this)

/** The letter on somebody's coin. Empty without a name. */
fun initialOf(name: String): String = name.trim().letters().firstOrNull()?.capitals().orEmpty()
