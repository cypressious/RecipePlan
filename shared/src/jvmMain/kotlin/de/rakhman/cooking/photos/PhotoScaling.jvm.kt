package de.rakhman.cooking.photos

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

internal actual fun scalePhoto(image: ByteArray, minSize: Int, maxSize: Int): ByteArray? {
    val original = try {
        Image.makeFromEncoded(image)
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (minOf(original.width, original.height) < minSize) return null
    val scale = minOf(1f, maxSize.toFloat() / maxOf(original.width, original.height))
    val width = (original.width * scale).toInt().coerceAtLeast(1)
    val height = (original.height * scale).toInt().coerceAtLeast(1)
    val surface = Surface.makeRasterN32Premul(width, height)
    surface.canvas.drawImageRect(
        image = original,
        src = Rect.makeWH(original.width.toFloat(), original.height.toFloat()),
        dst = Rect.makeWH(width.toFloat(), height.toFloat()),
        samplingMode = SamplingMode.MITCHELL,
        paint = null,
        strict = true,
    )
    return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 85)?.bytes
}
