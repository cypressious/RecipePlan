package de.rakhman.cooking.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

/** An Android app with Compose. AGP 9 compiles Kotlin itself, so the Kotlin Android plugin isn't applied. */
abstract class AndroidAppConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        pluginManager.apply("com.android.application")
        applyCompose()
        configureKotlinLanguage()
        doNotCacheTests()

        extensions.configure<ApplicationExtension> {
            compileSdk {
                version = release(COMPILE_SDK) { minorApiLevel = COMPILE_SDK_MINOR }
            }
            defaultConfig {
                minSdk = MIN_SDK
                targetSdk = TARGET_SDK
            }
            buildFeatures {
                compose = true
            }
            compileOptions {
                sourceCompatibility = ANDROID_JAVA_VERSION
                targetCompatibility = ANDROID_JAVA_VERSION
            }
        }
        extensions.configure<KotlinAndroidProjectExtension> {
            compilerOptions.jvmTarget.set(ANDROID_JVM_TARGET)
        }
    }
}
