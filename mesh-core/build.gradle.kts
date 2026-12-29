import org.jetbrains.kotlin.gradle.dsl.JvmTarget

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

dependencies {
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
