package de.rakhman.cooking.photos

/**
 * Scales [image] down so that no side is longer than [maxSize], and encodes it as JPEG. Returns null if it can't be
 * decoded or a side is shorter than [minSize].
 */
internal expect fun scalePhoto(image: ByteArray, minSize: Int, maxSize: Int): ByteArray?

/** Scales [image] to the size in which photos are saved, or returns null if it isn't a photo, but e.g. an icon. */
internal fun scalePhoto(image: ByteArray): ByteArray? = scalePhoto(image, minSize = 200, maxSize = PhotoSize.Large.maxSize)
