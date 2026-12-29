import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.ByteArrayOutputStream
import javax.inject.Inject

plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-test-fixtures`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

tasks.test {
    // The tools against the internet as it is today, for LiveTest: only when somebody asks, with -Pairmesh.live.
    val live = providers.gradleProperty("airmesh.live").isPresent
    doFirst { if (live) systemProperty("airmesh.live", "true") }
    testLogging.showStandardStreams = live
    // What the internet says is read anew every time.
    outputs.upToDateWhen { !live }
    outputs.cacheIf { !live }
}

/**
 * What the tools of an agent do with what services once answered, as a text: see Rehearsal.kt. This
 * machine writes it, and gets a program that Android can run to write its own. The workflow compares.
 */
val rehearsalHere by tasks.registering(JavaExec::class) {
    description = "Writes what the tools of an agent do on this machine."
    classpath = sourceSets["testFixtures"].runtimeClasspath
    mainClass = "com.airmesh.tools.Rehearsal"
    val into = layout.buildDirectory.file("rehearsal/here.txt")
    outputs.file(into)
    doFirst { standardOutput = into.get().asFile.apply { parentFile.mkdirs() }.outputStream() }
}

abstract class ForAndroid @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:Classpath abstract val classes: ConfigurableFileCollection
    @get:Input abstract val sdk: Property<String>
    @get:OutputFile abstract val into: RegularFileProperty

    @TaskAction
    fun make() {
        val home = File(sdk.get())
        fun newest(inside: String, file: String): File = home.resolve(inside).listFiles().orEmpty().map { it.resolve(file) }.filter { it.isFile }
            .maxByOrNull { it.parentFile.name.filter(Char::isDigit).padEnd(8, '0').take(8).toLong() }
            ?: error("the Android tools at $home have no $inside with $file in them")
        // It warns about every class that a newer Kotlin has written than it knows, which changes nothing in what it makes.
        val said = ByteArrayOutputStream()
        val done = exec.exec {
            commandLine(
                listOf(newest("build-tools", "d8").path, "--release", "--min-api", "26", "--lib", newest("platforms", "android.jar").path, "--output", into.get().asFile.path) +
                    classes.files.filter { it.isFile }.map { it.path },
            )
            standardOutput = said
            errorOutput = said
            isIgnoreExitValue = true
        }
        if (done.exitValue != 0) error("the program for Android could not be made:\n$said")
    }
}

val rehearsalForAndroid by tasks.registering(ForAndroid::class) {
    description = "Makes the rehearsal of the tools into a program that Android runs."
    classes.from(tasks.jar, tasks.named("testFixturesJar"), configurations.runtimeClasspath)
    // Where the tools of Android are is said the way its own builds are told.
    sdk = providers.environmentVariable("ANDROID_HOME").orElse(providers.environmentVariable("ANDROID_SDK_ROOT")).orElse(
        providers.provider {
            rootProject.file("local.properties").takeIf { it.isFile }?.readLines()?.firstOrNull { it.startsWith("sdk.dir=") }?.substringAfter('=')?.trim()
        },
    )
    into = layout.buildDirectory.file("rehearsal/rehearsal.zip")
}

tasks.register("rehearsal") {
    description = "What the tools do here as a text, and the program that lets Android write the same."
    dependsOn(rehearsalHere, rehearsalForAndroid)
}

dependencies {
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
