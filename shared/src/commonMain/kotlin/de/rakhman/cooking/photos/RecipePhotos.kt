package de.rakhman.cooking.photos

import androidx.compose.ui.graphics.ImageBitmap
import de.rakhman.cooking.backend.isInstagramUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val RETRY_WITHOUT_PHOTO_AFTER = 30.days
private val RETRY_FAILED_AFTER = 5.minutes
private val RETRY_BLOCKED_SITE_AFTER = 1.hours
private val DELAY_BEFORE_DOWNLOAD = 300.milliseconds
private val DELAY_BETWEEN_INSTAGRAM_REQUESTS = 2.seconds

/**
 * @property maxSize The length of the longer side in pixels.
 * @property maxInMemory How many photos of this size are kept in memory.
 */
enum class PhotoSize(internal val maxSize: Int, internal val fileSuffix: String, internal val maxInMemory: Int) {
    /** For lists. Decoding larger photos while scrolling would make it stutter. */
    Thumbnail(maxSize = 320, fileSuffix = ".thumbnail.jpg", maxInMemory = 100),
    Large(maxSize = 800, fileSuffix = ".jpg", maxInMemory = 6),
}

/**
 * Loads the photos of recipes from their web pages or Google Docs when they are shown, and keeps scaled-down copies in [directory].
 *
 * The URLs of the photos aren't stored in the Sheet, because those of Instagram expire after a few days.
 */
class RecipePhotos(
    private val directory: File,
    private val download: suspend (recipeUrl: String) -> ByteArray?,
) {
    private class Site {
        val mutex = Mutex()
        var blockedUntil: TimeMark? = null
    }

    private val sites = ConcurrentHashMap<String, Site>()

    /** When to try again to download the photos of recipes for which it failed, e.g. without a connection. */
    private val failedUntil = ConcurrentHashMap<String, TimeMark>()

    private class MemoryCache(private val maxSize: Int) : LinkedHashMap<String, ImageBitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > maxSize
    }

    private val inMemory = PhotoSize.entries.associateWith { MemoryCache(it.maxInMemory) }

    private val hashes = ConcurrentHashMap<String, String>()

    /** The names of the downloaded photos, so that the UI doesn't have to access the disk while scrolling. */
    private val downloaded: MutableSet<String> = ConcurrentHashMap.newKeySet<String>().apply {
        directory.list().orEmpty().filterTo(this) { it.endsWith(".jpg") }
    }

    fun getFromMemory(recipeUrl: String, size: PhotoSize): ImageBitmap? {
        val cache = inMemory.getValue(size)
        return synchronized(cache) { cache[recipeUrl] }
    }

    /** Whether the photo has already been downloaded, so that the UI can reserve space for it. */
    fun isDownloaded(recipeUrl: String): Boolean = photoFile(recipeUrl, Large).name in downloaded

    /** Returns the photo of the recipe at [recipeUrl], or null if there is none or it can't be loaded now. */
    suspend fun load(recipeUrl: String, size: PhotoSize): ImageBitmap? {
        getFromMemory(recipeUrl, size)?.let { return it }
        return withContext(Dispatchers.IO) {
            val original = photoFile(recipeUrl, Large)
            if (!original.exists()) downloadTo(original, recipeUrl)
            if (!original.exists()) return@withContext null
            val file = photoFile(recipeUrl, size)
            if (!file.exists() && !createSmallerCopy(original, file, size)) return@withContext null
            val photo = decode(file) ?: return@withContext null
            // Uploads it to the GPU now instead of when it's first drawn.
            photo.prepareToDraw()
            val cache = inMemory.getValue(size)
            synchronized(cache) { cache[recipeUrl] = photo }
            photo
        }
    }

    private fun createSmallerCopy(original: File, file: File, size: PhotoSize): Boolean = try {
        val copy = scalePhoto(original.readBytes(), minSize = 1, maxSize = size.maxSize)
        copy?.let { file.writeAtomically(it) }
        copy != null
    } catch (e: IOException) {
        println("Could not create $file: $e")
        false
    }

    private suspend fun downloadTo(file: File, recipeUrl: String) {
        val host = try {
            URI(recipeUrl.trim()).takeIf { it.scheme?.lowercase() in setOf("http", "https") }?.host ?: return
        } catch (_: java.net.URISyntaxException) {
            return
        }
        if (isKnownToHaveNoPhoto(recipeUrl) || hasFailed(recipeUrl)) return
        // Skips recipes that are only scrolled past.
        delay(DELAY_BEFORE_DOWNLOAD)

        val site = sites.getOrPut(host.lowercase()) { Site() }
        // One request at a time per site, as Instagram blocks clients that send too many.
        site.mutex.withLock {
            if (file.exists() || hasFailed(recipeUrl) || site.blockedUntil?.hasPassedNow() == false) return
            // Finishes a download that has started even if the recipe is scrolled away.
            withContext(NonCancellable) {
                try {
                    val photo = download(recipeUrl)?.let { scalePhoto(it) }
                    directory.mkdirs()
                    if (photo != null) {
                        file.writeAtomically(photo)
                        downloaded += file.name
                    } else {
                        noPhotoFile(recipeUrl).writeBytes(ByteArray(0))
                    }
                } catch (e: SiteBlockedException) {
                    println("Photo of $recipeUrl: $e")
                    site.blockedUntil = TimeSource.Monotonic.markNow() + RETRY_BLOCKED_SITE_AFTER
                } catch (e: IOException) {
                    println("Photo of $recipeUrl: $e")
                    failedUntil[recipeUrl] = TimeSource.Monotonic.markNow() + RETRY_FAILED_AFTER
                } catch (e: IllegalArgumentException) {
                    // An invalid URL on the page.
                    println("Photo of $recipeUrl: $e")
                    failedUntil[recipeUrl] = TimeSource.Monotonic.markNow() + RETRY_FAILED_AFTER
                }
            }
            // The photo of a Doc may come from Instagram, too.
            if (isInstagramUrl(recipeUrl) || googleDocId(recipeUrl) != null) delay(DELAY_BETWEEN_INSTAGRAM_REQUESTS)
        }
    }

    private fun hasFailed(recipeUrl: String) = failedUntil[recipeUrl]?.hasPassedNow() == false

    private fun isKnownToHaveNoPhoto(recipeUrl: String): Boolean {
        val lastModified = noPhotoFile(recipeUrl).lastModified()
        return System.currentTimeMillis() - lastModified < RETRY_WITHOUT_PHOTO_AFTER.inWholeMilliseconds
    }

    private fun decode(file: File): ImageBitmap? = try {
        file.readBytes().decodeToImageBitmap()
    } catch (e: Exception) {
        println("Deleting unreadable photo $file: $e")
        file.delete()
        downloaded -= file.name
        null
    }

    /** So that the file is never incomplete, even if the app is killed. */
    private fun File.writeAtomically(bytes: ByteArray) {
        val temporary = File(path + ".tmp")
        temporary.writeBytes(bytes)
        if (!temporary.renameTo(this)) throw IOException("Could not write $this")
    }

    private fun photoFile(recipeUrl: String, size: PhotoSize) = File(directory, hash(recipeUrl) + size.fileSuffix)
    private fun noPhotoFile(recipeUrl: String) = File(directory, "${hash(recipeUrl)}.nophoto")

    private fun hash(recipeUrl: String): String = hashes.getOrPut(recipeUrl) {
        MessageDigest.getInstance("SHA-256").digest(recipeUrl.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
