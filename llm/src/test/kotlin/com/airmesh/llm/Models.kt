package com.airmesh.llm

import java.io.File

/** The model that the tests compute with, see `testModel` in build.gradle.kts. */
internal object Models {
    val file: File = File(checkNotNull(System.getProperty("airmesh.llm.model")) { "run the tests with Gradle, which fetches a model" })
    val threads: Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)

    fun load() = NativeModel.load(System.getProperty("airmesh.llm.library"))

    fun open(file: File = this.file, contextTokens: Int = 2_048): NativeModel {
        load()
        return NativeModel.open(file.path, contextTokens, threads)
    }
}
