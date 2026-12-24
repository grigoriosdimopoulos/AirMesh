package com.airmesh.mesh

import java.text.Normalizer
import java.util.Locale

/** Rules for the user names people pick and type. */
object UserName {
    const val MAX_LENGTH = 24

    /** Longest UTF-8 form of a valid name: 24 characters of up to 4 bytes. */
    const val MAX_BYTES = MAX_LENGTH * 4

    private val combiningMarks = Regex("\\p{M}+")
    private val whitespace = Regex("\\s+")

    /** Trims, collapses whitespace and strips control characters. Null when nothing usable is left. */
    fun clean(raw: String): String? {
        val visible = raw.replace(whitespace, " ").filterNot { it.isISOControl() || it == '\uFFFD' }.trim()
        return visible.takeCodePoints(MAX_LENGTH).trim().ifEmpty { null }
    }

    /**
     * Form used to decide whether two names mean the same person: case and accents do not
     * matter, so somebody who types "νικος" reaches the phone that calls itself "Νίκος".
     */
    fun key(name: String): String =
        Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
            .replace(combiningMarks, "")
            .lowercase(Locale.ROOT)
            .replace('ς', 'σ')
            .replace(whitespace, " ")

    fun same(a: String, b: String): Boolean = key(a) == key(b)

    private fun String.takeCodePoints(max: Int): String {
        val count = codePointCount(0, length)
        return if (count <= max) this else substring(0, offsetByCodePoints(0, max))
    }
}
