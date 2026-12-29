import java.util.Properties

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

/** The kinds of processors the app is built for. Fewer make a build for one kind of phone faster. */
val abis: List<String> = providers.gradleProperty("airmesh.abis").orNull?.split(',')?.map { it.trim() }
    ?: listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

android {
    namespace = "com.airmesh"
    compileSdk = 34
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "com.airmesh"
        minSdk = 26
        targetSdk = 34
        versionCode = 7
        versionName = "3.1"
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
            version = "3.22.1"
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
