import java.util.Properties
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

// The key for releases is not part of the repository. Without it the debug key takes its place.
val signing = rootProject.file("signing.properties").takeIf { it.exists() }
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }

// The models are computed by llama.cpp, whose sources the module llm fetches. See llm/build.gradle.kts.
val llamaDir: String = providers.gradleProperty("airmesh.llama.dir").orNull ?: project(":llm").projectDir.resolve("llama.cpp").path

val cmakeVersion = "3.22.1"

/** The kinds of processors the app is built for. Fewer make a build for one kind of phone faster. */
val abis: List<String> = providers.gradleProperty("airmesh.abis").orNull?.split(',')?.map { it.trim() }
    ?: listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

/**
 * Whether the app is built with the two tools that read text messages and notifications. A phone may refuse
 * to install an app from outside its store that says it reads either, so there is a copy without them:
 * -Pairmesh.reach=plain. Everything else is the same in both.
 */
val reach: String = providers.gradleProperty("airmesh.reach").orNull ?: "full"
require(reach == "full" || reach == "plain") { "airmesh.reach is full or plain, not $reach" }

android {
    namespace = "com.airmesh"
    compileSdk = 34
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "com.airmesh"
        minSdk = 26
        targetSdk = 34
        versionCode = 12
        versionName = "3.4"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += abis
        }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DLLAMA_DIR=$llamaDir", "-DANDROID_STL=c++_static")
                targets += "airmesh_llm"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("../llm/src/main/cpp/CMakeLists.txt")
            version = cmakeVersion
        }
    }

    signingConfigs {
        if (signing != null) create("release") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("password")
            keyAlias = signing.getProperty("alias")
            keyPassword = signing.getProperty("password")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (signing != null) "release" else "debug")
        }
    }

    // What only the full copy says of itself to Android is laid over the manifest of each kind of build.
    if (reach == "full") sourceSets.configureEach {
        if (name == "debug" || name == "release") manifest.srcFile("src/full/AndroidManifest.xml")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    // A store that only delivers the language of the phone would leave out the others.
    bundle {
        language.enableSplit = false
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin", "**/*.kotlin_builtins")
        // Packed, the part that computes is half as large in the file that people pass on to each other.
        jniLibs.useLegacyPackaging = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Several classes at the same time. Every one of them runs a small Android of its own.
            it.maxParallelForks = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 3)
            it.maxHeapSize = "1500m"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// The Androids that the tests run on. Robolectric would download them in the middle of the tests and
// give up at the first hiccup of the network, while Gradle tries again and keeps them. The versions
// belong to the one of Robolectric.
val androidsForTests by tasks.registering(Sync::class) {
    for (version in listOf("14-robolectric-10818077-i7", "15-robolectric-12650502-i7")) {
        from(configurations.detachedConfiguration(dependencies.create("org.robolectric:android-all-instrumented:$version")))
    }
    into(layout.buildDirectory.dir("androids-for-tests"))
}

// The sources of llama.cpp have to be there before anything is made of them.
tasks.matching { it.name.startsWith("configureCMake") }.configureEach {
    dependsOn(":llm:fetchLlama")
}

/**
 * What the app computes with on phones, as programs: the library for every phone with 64 bits, the ones
 * for newer processors and the one for phones with 32 bits, each put together with
 * llm/src/main/cpp/airmesh_try.cpp out of the very files that the libraries of the app were made of.
 * They run where there is a processor like the ones in phones and no Android, and that is where they
 * are tried: see .github/workflows/build.yml.
 */
abstract class TrialPrograms @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:Internal abstract val built: DirectoryProperty
    @get:Internal abstract val cmake: Property<String>
    @get:OutputDirectory abstract val into: DirectoryProperty

    @TaskAction
    fun make() {
        // Where the libraries were made the last time.
        val made = built.get().asFile.listFiles().orEmpty()
            .filter { it.resolve("arm64-v8a/.ninja_log").isFile }.maxByOrNull { it.resolve("arm64-v8a/.ninja_log").lastModified() }
            ?: error("the app has to be built for arm64-v8a first")
        val out = into.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        fun program(dir: File, ending: String = "") {
            exec.exec { commandLine(cmake.get(), "--build", dir.path, "--target", "airmesh_try") }
            dir.listFiles().orEmpty().filter { it.isFile && it.name.startsWith("airmesh_try") }.forEach { it.copyTo(out.resolve(it.name + ending)) }
        }
        val home = made.resolve("arm64-v8a")
        program(home)
        // The faster ones are made in places of their own inside.
        home.listFiles().orEmpty().filter { it.resolve("build.ninja").isFile }.sorted().forEach { program(it) }
        made.resolve("armeabi-v7a").takeIf { it.resolve("build.ninja").isFile }?.let { program(it, "_32") }
    }
}

val trialPrograms by tasks.registering(TrialPrograms::class) {
    description = "Makes programs out of the libraries for phones, to try them without Android."
    dependsOn("externalNativeBuildRelease")
    // What there is to do is known where the libraries are made.
    outputs.upToDateWhen { false }
    built = layout.projectDirectory.dir(".cxx/RelWithDebInfo")
    cmake = android.sdkDirectory.resolve("cmake/$cmakeVersion/bin/cmake").path
    into = layout.buildDirectory.dir("try")
}

tasks.withType<Test>().configureEach {
    inputs.files(androidsForTests)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", androidsForTests.get().destinationDir.path)

    // One test lets the app think with a real model. It gets what the tests of the module llm compute
    // with: llama.cpp built for this machine and a small model, see llm/build.gradle.kts.
    val llm = project(":llm")
    val plain = providers.gradleProperty("airmesh.llm.plain").map { it.toBoolean() }.getOrElse(false)
    val library = llm.layout.buildDirectory.file((if (plain) "host-plain/" else "host/") + System.mapLibraryName("airmesh_llm")).map { it.asFile.path }
    val ownModel = providers.gradleProperty("airmesh.llm.model")
    val model = ownModel.orElse(llm.layout.projectDirectory.file("models/smollm2-135m-q4_k_m.gguf").asFile.path)
    dependsOn(":llm:hostLibrary")
    if (!ownModel.isPresent) dependsOn(":llm:testModel")
    inputs.property("llmModel", model)
    doFirst {
        systemProperty("airmesh.llm.library", library.get())
        systemProperty("airmesh.llm.model", model.get())
    }
}

dependencies {
    implementation(project(":mesh-core"))
    implementation(project(":llm"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(testFixtures(project(":mesh-core")))
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
