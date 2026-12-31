import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import javax.inject.Inject

plugins {
    alias(libs.plugins.kotlin.jvm)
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

dependencies {
    api(project(":mesh-core"))

    testImplementation(testFixtures(project(":mesh-core")))
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// The models are computed by llama.cpp. Its sources are not part of this repository: they are fetched
// once, in exactly the version below, and built together with the bridge in src/main/cpp.
val llamaTag = "b13760"
val llamaCommit = "5f73971935fcf0c8a5fbd422d6423b9213c26948"

/** Sources that are somewhere else already, with `-Pairmesh.llama.dir=…`. They have to be that version. */
val ownLlama = providers.gradleProperty("airmesh.llama.dir")
val llamaDir: File = ownLlama.map { file(it) }.getOrElse(layout.projectDirectory.dir("llama.cpp").asFile)

abstract class FetchLlama @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:Input abstract val tag: Property<String>
    @get:Input abstract val commit: Property<String>
    @get:Internal abstract val target: DirectoryProperty

    @TaskAction
    fun fetch() {
        val dir = target.get().asFile
        dir.deleteRecursively()
        dir.mkdirs()
        fun git(vararg arguments: String) = exec.exec {
            workingDir = dir
            commandLine(listOf("git") + arguments)
        }
        git("init", "--quiet")
        git("fetch", "--quiet", "--depth", "1", "https://github.com/ggml-org/llama.cpp.git", "refs/tags/${tag.get()}")
        val fetched = dir.resolve(".git/FETCH_HEAD").readText().substringBefore('\t').trim()
        check(fetched == commit.get()) { "llama.cpp ${tag.get()} is $fetched and not ${commit.get()} any more" }
        git("checkout", "--quiet", "FETCH_HEAD")
        dir.resolve(MARK).writeText(commit.get())
    }

    companion object {
        const val MARK = ".airmesh-commit"
    }
}

val fetchLlama by tasks.registering(FetchLlama::class) {
    description = "Fetches the sources of llama.cpp in the version that the app is built with."
    tag = llamaTag
    commit = llamaCommit
    target = llamaDir
    val own = ownLlama.isPresent
    val mark = llamaDir.resolve(FetchLlama.MARK)
    val wanted = llamaCommit
    onlyIf("the sources are not there yet") { !own && !(mark.isFile && mark.readText().trim() == wanted) }
}

abstract class HostLibrary @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val bridge: DirectoryProperty
    @get:Input abstract val commit: Property<String>
    @get:Input abstract val plain: Property<Boolean>
    @get:Input abstract val step: Property<String>
    @get:Internal abstract val llama: DirectoryProperty
    @get:OutputDirectory abstract val into: DirectoryProperty

    @TaskAction
    fun build() {
        val out = into.get().asFile
        // What only some processors can do makes a model faster on this machine. A phone gets none of it.
        val extras = listOf("NATIVE", "AVX", "AVX2", "BMI2", "FMA", "F16C").map { "-DGGML_$it=${if (plain.get()) "OFF" else "ON"}" }
        exec.exec {
            commandLine(listOf("cmake", "-S", bridge.get().asFile.path, "-B", out.path, "-DLLAMA_DIR=${llama.get().asFile.path}", "-DAIRMESH_STEP=${step.get()}") + extras)
        }
        exec.exec {
            commandLine("cmake", "--build", out.path, "--target", "airmesh_llm", "--parallel", Runtime.getRuntime().availableProcessors().toString())
        }
    }
}

/**
 * The library for the machine that runs the tests, so that they compute with real models. With
 * `-Pairmesh.llm.plain=true` it is built the way the app is built for phones: without anything that
 * only the processor of this machine can do. With `-Pairmesh.llm.step=dot` or `mm` it is one of the
 * faster ones that the app has for newer phones, see src/main/cpp/CMakeLists.txt, and the machine has
 * to have an ARM processor that has got that far.
 */
val libraryStep = providers.gradleProperty("airmesh.llm.step").orElse("")
val plainLibrary = providers.gradleProperty("airmesh.llm.plain").map { it.toBoolean() }.orElse(false).zip(libraryStep) { plain, step -> plain || step.isNotEmpty() }
val hostLibrary by tasks.registering(HostLibrary::class) {
    description = "Builds llama.cpp and the bridge to it for this machine."
    dependsOn(fetchLlama)
    bridge = layout.projectDirectory.dir("src/main/cpp")
    commit = llamaCommit
    plain = plainLibrary
    step = libraryStep
    llama = llamaDir
    into = layout.buildDirectory.dir(plainLibrary.zip(libraryStep) { plain, step -> if (step.isNotEmpty()) "host-$step" else if (plain) "host-plain" else "host" })
}

abstract class FetchModel : DefaultTask() {
    @get:Input abstract val repository: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:OutputFile abstract val target: RegularFileProperty

    @TaskAction
    fun fetch() {
        val client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build()
        fun get(url: String, token: String? = null): HttpResponse<java.io.InputStream> {
            val request = HttpRequest.newBuilder(URI(url)).apply { if (token != null) header("Authorization", "Bearer $token") }.build()
            return client.send(request, HttpResponse.BodyHandlers.ofInputStream())
        }
        val name = repository.get()
        val grant = get("https://auth.docker.io/token?service=registry.docker.io&scope=repository:$name:pull").body().use { String(it.readBytes()) }
        val token = Regex("\"token\"\\s*:\\s*\"([^\"]+)\"").find(grant)?.groupValues?.get(1) ?: error("Docker Hub gave no token")
        var answer = get("https://registry-1.docker.io/v2/$name/blobs/sha256:${sha256.get()}", token)
        // The file itself is somewhere else, where the token must not be sent along.
        var hops = 0
        while (answer.statusCode() in 301..308 && hops++ < 5) {
            answer.body().close()
            answer = get(answer.headers().firstValue("Location").orElseThrow())
        }
        check(answer.statusCode() == 200) { "Docker Hub answered ${answer.statusCode()} for $name" }

        val file = target.get().asFile
        val part = File(file.path + ".part")
        val digest = MessageDigest.getInstance("SHA-256")
        answer.body().use { input ->
            part.outputStream().use { output ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
            }
        }
        val found = digest.digest().joinToString("") { "%02x".format(it) }
        check(found == sha256.get()) { "the model that arrived is $found and not ${sha256.get()}" }
        Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

/**
 * A model that is small enough to be fetched for every test run: SmolLM2 135M (Apache 2.0), as Docker Hub
 * publishes it. It answers fast and not well, which is enough to see that everything around it works.
 */
val testModel by tasks.registering(FetchModel::class) {
    description = "Fetches the small model that the tests compute with."
    repository = "ai/smollm2"
    sha256 = "ed5fa30c487b282ec156c29062f1222e5c20875a944ac98289dbd242e947f747"
    target = layout.projectDirectory.file("models/smollm2-135m-q4_k_m.gguf")
}

tasks.test {
    val library = hostLibrary.flatMap { it.into }.zip(libraryStep) { into, step ->
        into.file(System.mapLibraryName(if (step.isEmpty()) "airmesh_llm" else "airmesh_llm_$step")).asFile.path
    }
    // Another model for the tests, with `-Pairmesh.llm.model=…`.
    val own = providers.gradleProperty("airmesh.llm.model")
    if (!own.isPresent) dependsOn(testModel)
    val model = own.orElse(testModel.flatMap { it.target }.map { it.asFile.path })
    dependsOn(hostLibrary)
    inputs.property("model", model)
    val step = libraryStep
    inputs.property("step", step)
    // What the library is made of: a change to the bridge alone has to run the tests again as well.
    inputs.dir(layout.projectDirectory.dir("src/main/cpp")).withPropertyName("bridge").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.property("llama", llamaCommit)
    inputs.property("plain", plainLibrary)
    // A model that is good enough to judge its answers, for the trials in Lab.kt.
    val lab = providers.gradleProperty("airmesh.llm.lab")
    val labOnly = providers.gradleProperty("airmesh.llm.lab.only")
    val labRaw = providers.gradleProperty("airmesh.llm.lab.raw")
    val labTools = providers.gradleProperty("airmesh.llm.lab.tools")
    val labTimes = providers.gradleProperty("airmesh.llm.lab.times")
    val labHands = providers.gradleProperty("airmesh.llm.lab.hands")
    val labShut = providers.gradleProperty("airmesh.llm.lab.shut")
    val labRoutine = providers.gradleProperty("airmesh.llm.lab.routine")
    doFirst {
        systemProperty("airmesh.llm.library", library.get())
        systemProperty("airmesh.llm.model", model.get())
        systemProperty("airmesh.llm.step", step.get())
        lab.orNull?.let { systemProperty("airmesh.llm.lab", it) }
        labOnly.orNull?.let { systemProperty("airmesh.llm.lab.only", it) }
        labRaw.orNull?.let { systemProperty("airmesh.llm.lab.raw", it) }
        labTools.orNull?.let { systemProperty("airmesh.llm.lab.tools", it) }
        labTimes.orNull?.let { systemProperty("airmesh.llm.lab.times", it) }
        labHands.orNull?.let { systemProperty("airmesh.llm.lab.hands", it) }
        labShut.orNull?.let { systemProperty("airmesh.llm.lab.shut", it) }
        labRoutine.orNull?.let { systemProperty("airmesh.llm.lab.routine", it) }
    }
    maxHeapSize = "1g"
    testLogging.showStandardStreams = lab.isPresent
    // Trials are run to read what the model says, which no earlier run can tell.
    val trying = lab.isPresent
    outputs.upToDateWhen { !trying }
    outputs.cacheIf { !trying }
}
