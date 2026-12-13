package de.rakhman.cooking.ui

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.fail

/** How much a color channel (0–255) may differ before the pixel counts as different, e.g. for anti-aliasing. */
internal const val CHANNEL_TOLERANCE = 8

/** The share of pixels that may differ. */
private const val MAX_DIFFERING_PIXELS_RATIO = 0.001

/**
 * Compares the rendering of this node with the golden image `src/jvmTest/screenshots/[name].png`.
 *
 * Run `./gradlew :shared:screenshotTest -PrecordScreenshots` to record or update the golden images. On a mismatch,
 * the actual image and a comparison image (see [comparisonImage]) are written to `build/screenshot-failures`.
 */
fun SemanticsNodeInteraction.assertMatchesGolden(name: String) {
    val actual = captureToImage().toAwtImage()
    val golden = File(systemProperty("screenshots.goldens"), "$name.png")

    if (systemProperty("screenshots.record").toBoolean()) {
        golden.parentFile.mkdirs()
        ImageIO.write(actual, "png", golden)
        return
    }

    if (!golden.exists()) {
        fail("There is no golden image $name.png. Record it with ./gradlew :shared:screenshotTest -PrecordScreenshots")
    }
    val expected = ImageIO.read(golden)

    val difference: PixelDifference?
    val problem = if (expected.width != actual.width || expected.height != actual.height) {
        difference = null
        "has the size ${actual.width}x${actual.height} instead of ${expected.width}x${expected.height}"
    } else {
        difference = PixelDifference(expected, actual)
        val allowed = (expected.width * expected.height * MAX_DIFFERING_PIXELS_RATIO).toInt()
        if (difference.count <= allowed) return
        "differs in ${difference.count} pixels, more than $allowed"
    }

    val failuresDir = File(systemProperty("screenshots.failures")).apply { mkdirs() }
    val actualFile = File(failuresDir, "$name.png")
    val comparisonFile = File(failuresDir, "$name-comparison.png")
    ImageIO.write(actual, "png", actualFile)
    ImageIO.write(comparisonImage(name, expected, actual, difference), "png", comparisonFile)
    // Relative to the module directory, the test's working directory: the absolute path is inside the container.
    val comparisonPath = comparisonFile.relativeTo(File("").absoluteFile).invariantSeparatorsPath
    fail(
        "The screenshot $name $problem. Compare them in shared/$comparisonPath. If the change is intended, record " +
                "the golden images with ./gradlew :shared:screenshotTest -PrecordScreenshots"
    )
}

private fun systemProperty(key: String): String =
    System.getProperty(key) ?: error("System property $key is not set. Run the tests with Gradle.")

/** The difference between two images of the same size: per pixel, the largest difference of a color channel. */
internal class PixelDifference(expected: BufferedImage, actual: BufferedImage) {
    val width = expected.width
    val height = expected.height
    private val magnitudes = IntArray(width * height) { i ->
        val x = i % width
        val y = i / width
        channelDifference(expected.getRGB(x, y), actual.getRGB(x, y))
    }

    /** The number of pixels that differ by more than [CHANNEL_TOLERANCE]. */
    val count = magnitudes.count { it > CHANNEL_TOLERANCE }

    /** The largest difference of a color channel, 0–255. */
    val maxMagnitude = magnitudes.max()

    fun magnitude(x: Int, y: Int) = magnitudes[y * width + x]

    fun differs(x: Int, y: Int) = magnitude(x, y) > CHANNEL_TOLERANCE

    private fun channelDifference(expected: Int, actual: Int): Int =
        (0 until 32 step 8).maxOf { shift -> abs((expected shr shift and 0xFF) - (actual shr shift and 0xFF)) }
}

