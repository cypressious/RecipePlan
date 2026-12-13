package de.rakhman.cooking.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.initialization.Settings
import org.gradle.api.initialization.resolve.RepositoriesMode

/**
 * Applied in `settings.gradle.kts`. Because it depends on all ecosystem plugins (see `build-logic/conventions/
 * build.gradle.kts`), applying it loads them once, in the class loader of the settings, which all projects share.
 */
abstract class SettingsConventionPlugin : Plugin<Settings> {
    @Suppress("UnstableApiUsage") // includeGroupAndSubgroups is incubating.
    override fun apply(target: Settings): Unit = with(target) {
        pluginManager.apply("org.gradle.toolchains.foojay-resolver-convention")

        dependencyResolutionManagement {
            repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
            repositories {
                // To try a Kotlin dev build, add maven("https://repo.sellmair.io") with
                // mavenContent { includeGroupAndSubgroups("org.jetbrains.kotlin") }, here, in the pluginManagement of
                // settings.gradle.kts and in build-logic/settings.gradle.kts.
                google {
                    mavenContent {
                        includeGroupAndSubgroups("androidx")
                        includeGroupAndSubgroups("com.android")
                        includeGroupAndSubgroups("com.google")
                    }
                }
                mavenCentral()
                mavenLocal()
            }
        }
    }
}
