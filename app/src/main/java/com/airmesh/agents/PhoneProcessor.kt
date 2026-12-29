package com.airmesh.agents

import android.content.Context
import android.os.Build
import com.airmesh.llm.Library
import com.airmesh.llm.Processor
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Knows which build of llama.cpp the processor of this phone is good for: see [Library].
 *
 * What a phone says about its processor is taken at its word once. Should the app ever end on an
 * instruction that the processor did not know after all, it computes with the build for every phone
 * from then on.
 */
@Singleton
class PhoneProcessor(
    context: Context,
    /** The kind of processor, as Java calls it. */
    private val arch: String,
    /** What the phone calls its chip and its board. */
    private val names: List<String>,
    /** What the phone says about its cores. */
    private val cpuinfo: () -> String,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        context,
        System.getProperty("os.arch").orEmpty(),
        listOfNotNull(Build.HARDWARE, Build.BOARD, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else null),
        { File("/proc/cpuinfo").readText() },
    )

    /** Is there once the processor has not kept its word. */
    private val wary = File(context.noBackupFilesDir, "plain")

    private val best: Library by lazy {
        // A phone that does not say anything about its processor gets what all of them can run.
        runCatching { Processor.library(arch, cpuinfo(), names) }.getOrDefault(Library.PLAIN)
    }

    /** What models are computed with here. One that is in the memory stays with what it was read by. */
    fun library(): Library = if (wary.exists()) Library.PLAIN else best

    /** From now on only what every processor knows. */
    fun distrust() {
        wary.createNewFile()
    }
}
