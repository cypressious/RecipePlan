// includeGroupAndSubgroups is incubating.
@file:Suppress("UnstableApiUsage")

pluginManagement {
    // The convention plugins. They also bring the ecosystem plugins (AGP, Kotlin, Compose…), see build-logic.
    includeBuild("build-logic")
    // Resolve the dependencies of the convention plugins, i.e. the ecosystem plugins.
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    // Repositories, toolchains, and the class loader that all ecosystem plugins are loaded in.
    id("recipeplan.settings")
}

rootProject.name = "RecipePlan"

include(":shared")
include(":androidApp")
include(":desktopApp")
