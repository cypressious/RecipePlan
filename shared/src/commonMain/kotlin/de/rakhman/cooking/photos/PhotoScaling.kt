package de.rakhman.cooking.photos

/**
 * Scales [image] down so that no side is longer than [maxSize], and encodes it as JPEG. Returns null if it can't be
 * decoded or a side is shorter than [minSize].
 */
internal expect fun scalePhoto(image: ByteArray, minSize: Int, maxSize: Int): ByteArray?
