plugins {
    `kotlin-dsl`
}

// The ecosystem plugins are dependencies here instead of being requested with a version in the build scripts. The
// settings plugin puts them all on the classpath of the settings, so they are loaded once, in a single class loader.
dependencies {
    implementation(libs.android.gradle.plugin)
    implementation(libs.kotlin.gradle.plugin)
    implementation(libs.kotlin.serialization.gradle.plugin)
    implementation(libs.compose.compiler.gradle.plugin)
    implementation(libs.compose.gradle.plugin)
    implementation(libs.compose.hot.reload.gradle.plugin)
    implementation(libs.sqldelight.gradle.plugin)
    implementation(libs.foojay.resolver)
}

gradlePlugin {
    plugins {
        register("settings") {
            id = "recipeplan.settings"
            implementationClass = "de.rakhman.cooking.buildlogic.SettingsConventionPlugin"
        }
        register("androidApp") {
            id = "recipeplan.android-app"
            implementationClass = "de.rakhman.cooking.buildlogic.AndroidAppConventionPlugin"
        }
        register("kmpLibrary") {
            id = "recipeplan.kmp-library"
            implementationClass = "de.rakhman.cooking.buildlogic.KmpLibraryConventionPlugin"
        }
        register("desktopApp") {
            id = "recipeplan.desktop-app"
            implementationClass = "de.rakhman.cooking.buildlogic.DesktopAppConventionPlugin"
        }
        register("screenshotTests") {
            id = "recipeplan.screenshot-tests"
            implementationClass = "de.rakhman.cooking.buildlogic.ScreenshotTestsConventionPlugin"
        }
    }
}
