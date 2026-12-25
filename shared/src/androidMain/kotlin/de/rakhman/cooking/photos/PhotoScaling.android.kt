package de.rakhman.cooking.photos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

internal actual fun scalePhoto(image: ByteArray, minSize: Int, maxSize: Int): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(image, 0, image.size, bounds)
    if (minOf(bounds.outWidth, bounds.outHeight) < minSize) return null

    val longestSide = maxOf(bounds.outWidth, bounds.outHeight)
    // Decodes large photos at a fraction of their size, so that they don't use too much memory.
    val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(maxOf(1, longestSide / maxSize)) }
    val decoded = BitmapFactory.decodeByteArray(image, 0, image.size, options) ?: return null
    val scale = minOf(1f, maxSize.toFloat() / maxOf(decoded.width, decoded.height))
    val scaled = Bitmap.createScaledBitmap(
        decoded,
        (decoded.width * scale).toInt().coerceAtLeast(1),
        (decoded.height * scale).toInt().coerceAtLeast(1),
        true,
    )
    return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}
