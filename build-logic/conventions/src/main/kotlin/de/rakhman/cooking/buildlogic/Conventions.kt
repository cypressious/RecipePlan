package de.rakhman.cooking.buildlogic

import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.HasConfigurableKotlinCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

internal const val COMPILE_SDK = 37
internal const val COMPILE_SDK_MINOR = 1
internal const val MIN_SDK = 24
internal const val TARGET_SDK = 37
internal val ANDROID_JAVA_VERSION = JavaVersion.VERSION_11
internal val ANDROID_JVM_TARGET = JvmTarget.JVM_11

/** The Kotlin language settings that all modules are written for, see AGENTS.md. Call after applying Kotlin. */
internal fun Project.configureKotlinLanguage() {
    val kotlin = extensions.getByName("kotlin") as HasConfigurableKotlinCompilerOptions<*>
    kotlin.compilerOptions.apply {
        freeCompilerArgs.addAll(
            "-Xrender-internal-diagnostic-names",
            "-Xcontext-sensitive-resolution",
            "-Xname-based-destructuring=complete",
            "-Xexpect-actual-classes",
            "-Xcompanion-blocks",
        )
        progressiveMode.set(true)
    }
}

/** Keeps test results out of the build cache, so that tests run after a clean or on another branch. */
internal fun Project.doNotCacheTests() {
    tasks.withType<Test>().configureEach {
        outputs.doNotCacheIf("tests should run instead of coming from the build cache") { true }
    }
}

/** Applies Compose Multiplatform and the Compose compiler. */
internal fun Project.applyCompose() {
    pluginManager.apply("org.jetbrains.compose")
    pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
}
