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

    /** The build of the library that the tests were given: see `airmesh.llm.step` in build.gradle.kts. */
    val library: Library = System.getProperty("airmesh.llm.step").orEmpty().let { step ->
        if (step.isEmpty()) Library.PLAIN else Library.entries.first { it.file.endsWith("_$step") }
    }

    /** What the processor of this machine is good for. */
    val able: Library = Processor.library(
        System.getProperty("os.arch").orEmpty(),
        runCatching { File("/proc/cpuinfo").readText() }.getOrDefault(""),
    )

    fun load() {
        // A processor that has not got as far as the library needs would end the tests without a word.
        check(library <= able) { "the processor of this machine is good for $able and not for $library" }
        NativeModel.load(System.getProperty("airmesh.llm.library"), library)
    }

    fun open(file: File = this.file, contextTokens: Int = 2_048, threads: Int = THREADS): NativeModel {
        load()
        return NativeModel.open(file.path, contextTokens, threads)
    }
}
