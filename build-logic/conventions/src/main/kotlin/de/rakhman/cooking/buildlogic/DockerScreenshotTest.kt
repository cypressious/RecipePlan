package de.rakhman.cooking.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import java.io.OutputStream
import javax.inject.Inject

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
