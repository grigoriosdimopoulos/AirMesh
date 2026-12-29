package com.airmesh.llm

import java.io.File

/** The model that the tests compute with, see `testModel` in build.gradle.kts. */
internal object Models {
    val file: File = File(checkNotNull(System.getProperty("airmesh.llm.model")) { "run the tests with Gradle, which fetches a model" })
    /**
     * One, although the machine has more: the threads of llama.cpp wait for each other without ever
     * giving up their processor. On a machine that is busy with something else, like the rest of a
     * build, each of them waits for one that is not running, and a test took fifty times as long.
     */
    const val THREADS = 1

    fun load() = NativeModel.load(System.getProperty("airmesh.llm.library"))

    fun open(file: File = this.file, contextTokens: Int = 2_048, threads: Int = THREADS): NativeModel {
        load()
        return NativeModel.open(file.path, contextTokens, threads)
    }
}
