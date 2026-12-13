package de.rakhman.cooking.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.gradle.process.CommandLineArgumentProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.targets.jvm.KotlinJvmTarget

/**
 * Screenshot tests for the `jvm` target of a Kotlin Multiplatform project. They are the test classes named
 * `*ScreenshotTest`, and compare with the golden images in `src/jvmTest/screenshots`.
 *
 * Text renders differently on every OS and even Linux distribution, so they only run in the Docker image in
 * `docker/screenshot-tests`, locally as well as on CI. The task `screenshotTest` runs them there, see
 * [DockerScreenshotTest]; `jvmTest` skips them. `-PrecordScreenshots` records the golden images instead of comparing
 * with them.
 */
abstract class ScreenshotTestsConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        val inContainer = providers.environmentVariable("RECIPEPLAN_SCREENSHOT_CONTAINER").isPresent
        val goldens = layout.projectDirectory.dir("src/jvmTest/screenshots")
        val failures = layout.buildDirectory.dir("screenshot-failures")
        val record = providers.gradleProperty("recordScreenshots").map { it != "false" }.orElse(false)
        val screenshotTestPath = "$path:screenshotTest"

        pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            extensions.configure<KotlinMultiplatformExtension> {
                // Adds the task jvmScreenshotTest.
                targets.withType<KotlinJvmTarget>().configureEach { testRuns.create("screenshot") }
            }
        }

        val jvmTests = tasks.withType<Test>()
        jvmTests.named { it == "jvmTest" }.configureEach {
            // Explicitly JUnit 4: with the screenshot test run, kotlin-test can no longer infer the framework.
            useJUnit()
            filter.excludeTestsMatching(SCREENSHOT_TEST_CLASSES)
        }
        jvmTests.named { it == "jvmScreenshotTest" }.configureEach {
            description = "Runs the screenshot tests. Only runs in the screenshot test container, use screenshotTest."
            useJUnit()
            filter.includeTestsMatching(SCREENSHOT_TEST_CLASSES)
            onlyIf("it runs only in the screenshot test container, use $screenshotTestPath") { inContainer }
            testLogging {
                events("failed")
                exceptionFormat = TestExceptionFormat.FULL
            }
            inputs.files(goldens).withPropertyName("screenshotGoldens").withPathSensitivity(PathSensitivity.RELATIVE)
            inputs.property("recordScreenshots", record)
            jvmArgumentProviders.add(CommandLineArgumentProvider {
                listOf(
                    "-Dscreenshots.goldens=${goldens.asFile.absolutePath}",
                    "-Dscreenshots.failures=${failures.get().asFile.absolutePath}",
                    "-Dscreenshots.record=${record.get()}",
                )
            })
        }

        if (inContainer) {
            tasks.register("screenshotTest") {
                group = "verification"
                description = "Runs the screenshot tests."
                dependsOn("jvmScreenshotTest")
            }
        } else {
            tasks.register<DockerScreenshotTest>("screenshotTest") {
                group = "verification"
                description = "Runs the screenshot tests in Docker. -PrecordScreenshots records the golden images instead."
                repositoryDir.set(layout.settingsDirectory)
                goldensDir.set(goldens)
                failuresDir.set(failures)
                this.record.set(record)
            }
        }
    }

    private companion object {
        const val SCREENSHOT_TEST_CLASSES = "*ScreenshotTest"
    }
}
