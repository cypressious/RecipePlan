import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.OutputStream
import javax.inject.Inject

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
        // The task jvmScreenshotTest, see screenshotTest below.
        testRuns.create("screenshot")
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

// Screenshot tests (test classes named *ScreenshotTest) compare with golden images. Text renders differently on every
// OS and even Linux distribution, so they only run in the Docker image in docker/screenshot-tests, locally as well as
// on CI. :shared:screenshotTest runs them there; jvmTest skips them.
val screenshotTestClasses = "*ScreenshotTest"
val inScreenshotContainer = providers.environmentVariable("RECIPEPLAN_SCREENSHOT_CONTAINER").isPresent
val screenshotGoldensDir = layout.projectDirectory.dir("src/jvmTest/screenshots")
val screenshotFailuresDir = layout.buildDirectory.dir("screenshot-failures")
val recordScreenshots = providers.gradleProperty("recordScreenshots").map { it != "false" }.orElse(false)

tasks.named<Test>("jvmTest") {
    useJUnit()
    filter.excludeTestsMatching(screenshotTestClasses)
    // Test classes named *NetworkTest use real websites. CI skips them with -PskipNetworkTests.
    if (providers.gradleProperty("skipNetworkTests").isPresent) filter.excludeTestsMatching("*NetworkTest")
}

val jvmScreenshotTest = tasks.named<Test>("jvmScreenshotTest") {
    description = "Runs the screenshot tests. Only runs in the screenshot test container, use screenshotTest."
    useJUnit()
    filter.includeTestsMatching(screenshotTestClasses)
    // Locals, because the configuration cache can't serialize lambdas that reference the build script's properties.
    val inContainer = inScreenshotContainer
    val goldens = screenshotGoldensDir
    val failures = screenshotFailuresDir
    val record = recordScreenshots
    onlyIf("it runs only in the screenshot test container, use :shared:screenshotTest") { inContainer }
    testLogging {
        events("failed")
        exceptionFormat = TestExceptionFormat.FULL
    }
    // -PrecordScreenshots records the golden images instead of comparing with them.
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

if (inScreenshotContainer) {
    tasks.register("screenshotTest") {
        group = "verification"
        description = "Runs the screenshot tests."
        dependsOn(jvmScreenshotTest)
    }
} else {
    tasks.register<DockerScreenshotTest>("screenshotTest") {
        group = "verification"
        description = "Runs the screenshot tests in Docker. -PrecordScreenshots records the golden images instead."
        repositoryDir.set(layout.settingsDirectory)
        goldensDir.set(screenshotGoldensDir)
        failuresDir.set(screenshotFailuresDir)
        record.set(recordScreenshots)
    }
}

/**
 * Runs `:shared:screenshotTest` in the Docker image in `docker/screenshot-tests`, on a copy of the repository. The
 * golden images and the failures directory are mounted, so that recorded and comparison images end up here.
 * Fails if Docker isn't available.
 */
abstract class DockerScreenshotTest : DefaultTask() {
    @get:Inject
    abstract val exec: ExecOperations

    @get:Internal
    abstract val repositoryDir: DirectoryProperty

    @get:Internal
    abstract val goldensDir: DirectoryProperty

    @get:Internal
    abstract val failuresDir: DirectoryProperty

    @get:Input
    abstract val record: Property<Boolean>

    @TaskAction
    fun run() {
        checkDockerAvailable()
        val repository = repositoryDir.get().asFile
        val goldens = goldensDir.get().asFile.apply { mkdirs() }
        val failures = failuresDir.get().asFile.apply {
            deleteRecursively()
            mkdirs()
        }
        fun containerPath(file: File) = "/work/" + file.relativeTo(repository).invariantSeparatorsPath

        exec.exec { commandLine("docker", "build", "--quiet", "--tag", IMAGE, "$repository/docker/screenshot-tests") }
        val result = exec.exec {
            commandLine(
                listOf(
                    "docker", "run", "--rm",
                    "--mount", "type=bind,source=$repository,target=/src,readonly",
                    "--mount", "type=bind,source=$goldens,target=${containerPath(goldens)}",
                    "--mount", "type=bind,source=$failures,target=${containerPath(failures)}",
                    "--mount", "type=volume,source=$GRADLE_CACHE_VOLUME,target=/root/.gradle",
                    IMAGE, "bash", "/src/docker/screenshot-tests/run-in-container.sh",
                ) + listOfNotNull("-PrecordScreenshots".takeIf { record.get() })
            )
            isIgnoreExitValue = true
        }
        if (result.exitValue != 0) {
            throw GradleException("The screenshot tests failed. The actual and comparison images are in $failures")
        }
    }

    private fun checkDockerAvailable() {
        val available = try {
            exec.exec {
                commandLine("docker", "info")
                isIgnoreExitValue = true
                standardOutput = OutputStream.nullOutputStream()
                errorOutput = OutputStream.nullOutputStream()
            }.exitValue == 0
        } catch (_: Exception) {
            // Docker isn't installed.
            false
        }
        if (!available) {
            throw GradleException(
                "The screenshot tests run in Docker, so that text renders the same everywhere, but Docker isn't " +
                        "available. Start Docker, e.g. Rancher Desktop, and run them again."
            )
        }
    }

    private companion object {
        const val IMAGE = "recipeplan-screenshot-tests"
        const val GRADLE_CACHE_VOLUME = "recipeplan-screenshot-tests-gradle"
    }
}

sqldelight {
    databases {
        create("Database") {
            packageName.set("de.rakhman.cooking")
        }
    }
}
