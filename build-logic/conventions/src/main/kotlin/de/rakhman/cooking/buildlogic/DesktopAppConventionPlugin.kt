package de.rakhman.cooking.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project

/** A Kotlin/JVM desktop app with Compose. */
abstract class DesktopAppConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.jvm")
        applyCompose()
        configureKotlinLanguage()
        doNotCacheTests()
    }
}
