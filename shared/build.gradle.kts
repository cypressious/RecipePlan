plugins {
    id("recipeplan.kmp-library")
    id("recipeplan.screenshot-tests")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("app.cash.sqldelight")
}

kotlin {
    android {
        namespace = "de.rakhman.cooking"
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
            // Explicitly JUnit 4: with the screenshot test run, kotlin-test can no longer infer the framework.
            implementation(kotlin("test-junit"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.compose.ui.test)
        }
    }
}

tasks.named<Test>("jvmTest") {
    // Test classes named *NetworkTest use real websites. CI skips them with -PskipNetworkTests.
    if (providers.gradleProperty("skipNetworkTests").isPresent) filter.excludeTestsMatching("*NetworkTest")
}

sqldelight {
    databases {
        create("Database") {
            packageName.set("de.rakhman.cooking")
        }
    }
}
