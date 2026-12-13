package de.rakhman.cooking.buildlogic

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/** A Kotlin Multiplatform library with Compose. Its Android target, if it has one, gets the common Android settings. */
abstract class KmpLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.multiplatform")
        pluginManager.apply("com.android.kotlin.multiplatform.library")
        applyCompose()
        configureKotlinLanguage()
        doNotCacheTests()

        extensions.configure<KotlinMultiplatformExtension> {
            targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
                compileSdk {
                    version = release(COMPILE_SDK) { minorApiLevel = COMPILE_SDK_MINOR }
                }
                minSdk = MIN_SDK
                compilerOptions.jvmTarget.set(ANDROID_JVM_TARGET)
            }
        }
    }
}
