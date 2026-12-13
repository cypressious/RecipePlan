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
private const val CHANNEL_TOLERANCE = 8

/** The share of pixels that may differ. */
private const val MAX_DIFFERING_PIXELS_RATIO = 0.001

/**
 * Compares the rendering of this node with the golden image `src/jvmTest/screenshots/[name].png`.
 *
 * Run `./gradlew :shared:jvmTest -PrecordScreenshots` to record or update the golden images. On a mismatch, the actual
 * image and a diff are written to `build/screenshot-failures`.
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
        fail("There is no golden image $golden. Record it with ./gradlew :shared:jvmTest -PrecordScreenshots")
    }
    val expected = ImageIO.read(golden)
    val failuresDir = File(systemProperty("screenshots.failures")).apply { mkdirs() }
    val actualFile = File(failuresDir, "$name.png")

    val problem = if (expected.width != actual.width || expected.height != actual.height) {
        "has the size ${actual.width}x${actual.height} instead of ${expected.width}x${expected.height}."
    } else {
        val differing = differingPixels(expected, actual)
        val allowed = (expected.width * expected.height * MAX_DIFFERING_PIXELS_RATIO).toInt()
        if (differing.size <= allowed) return
        val diffFile = File(failuresDir, "$name-diff.png")
        ImageIO.write(diffImage(expected, differing), "png", diffFile)
        "differs in ${differing.size} pixels, more than $allowed. The differing pixels are red in $diffFile."
    }

    ImageIO.write(actual, "png", actualFile)
    fail(
        "The screenshot $name $problem The actual image is $actualFile. If the change is intended, record the " +
                "golden images with ./gradlew :shared:jvmTest -PrecordScreenshots"
    )
}

private fun systemProperty(key: String): String =
    System.getProperty(key) ?: error("System property $key is not set. Run the tests with Gradle.")

private fun differingPixels(expected: BufferedImage, actual: BufferedImage): List<Pair<Int, Int>> = buildList {
    for (y in 0 until expected.height) {
        for (x in 0 until expected.width) {
            if (!similar(expected.getRGB(x, y), actual.getRGB(x, y))) add(x to y)
        }
    }
}

private fun similar(expected: Int, actual: Int): Boolean =
    (0 until 32 step 8).all { shift -> abs((expected shr shift and 0xFF) - (actual shr shift and 0xFF)) <= CHANNEL_TOLERANCE }

/** The expected image, faded, with the differing pixels in red. */
private fun diffImage(expected: BufferedImage, differing: List<Pair<Int, Int>>): BufferedImage {
    val diff = BufferedImage(expected.width, expected.height, BufferedImage.TYPE_INT_ARGB)
    for (y in 0 until expected.height) {
        for (x in 0 until expected.width) {
            diff.setRGB(x, y, expected.getRGB(x, y) and 0x00FFFFFF or 0x40000000)
        }
    }
    for ([x, y] in differing) diff.setRGB(x, y, 0xFFFF0000.toInt())
    return diff
}
