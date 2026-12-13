import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xrender-internal-diagnostic-names")
        freeCompilerArgs.add("-Xcontext-sensitive-resolution")
        freeCompilerArgs.add("-Xname-based-destructuring=complete")
        freeCompilerArgs.add("-Xexpect-actual-classes")
        freeCompilerArgs.add("-Xcompanion-blocks")
        progressiveMode = true
    }
    android {
        namespace = "de.rakhman.cooking"
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }

        androidResources { enable = true }
    }

    jvm {
        compilerOptions.freeCompilerArgs.add("-Xindy-allow-annotated-lambdas=true")
    }

    sourceSets {
        androidMain.dependencies {
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.sqldelight.android.driver)
            implementation(libs.play.services.auth)
            implementation(libs.google.api.client.android)
            implementation(libs.androidx.glance.appwidget)
            implementation(libs.androidx.glance.material3)
            implementation(libs.androidx.work.runtime.ktx)
        }
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.material.icons.core)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.evas)
            implementation(libs.evas.compose)
            implementation(libs.google.api.services.sheets)
            implementation(libs.google.api.services.drive)
            implementation(libs.google.api.client)
            implementation(libs.ksoup)
            implementation(libs.ksoup.network)
            implementation(libs.sqldelight.coroutines.extensions)
            implementation(libs.navigation3.ui)
        }
        jvmMain.dependencies {
            implementation(libs.compose.desktop)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.sqldelight.sqlite.driver)
            implementation(libs.google.oauth.client.jetty)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.compose.ui.test)
        }
    }
}

tasks.named<Test>("jvmTest") {
    // Golden images of the screenshot tests (assertMatchesGolden). -PrecordScreenshots records them instead.
    val goldensDir = layout.projectDirectory.dir("src/jvmTest/screenshots")
    val failuresDir = layout.buildDirectory.dir("screenshot-failures")
    val recordScreenshots = providers.gradleProperty("recordScreenshots").map { it != "false" }.orElse(false)
    inputs.files(goldensDir).withPropertyName("screenshotGoldens").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.property("recordScreenshots", recordScreenshots)
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "-Dscreenshots.goldens=${goldensDir.asFile.absolutePath}",
            "-Dscreenshots.failures=${failuresDir.get().asFile.absolutePath}",
            "-Dscreenshots.record=${recordScreenshots.get()}",
        )
    })
}

sqldelight {
    databases {
        create("Database") {
            packageName.set("de.rakhman.cooking")
        }
    }
}
