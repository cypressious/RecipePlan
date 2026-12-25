package de.rakhman.cooking.photos

import com.fleeksoft.ksoup.Ksoup
import de.rakhman.cooking.backend.GoogleServices
import de.rakhman.cooking.backend.TIMEOUT_MILLIS
import de.rakhman.cooking.backend.USER_AGENT_BROWSER
import de.rakhman.cooking.backend.USER_AGENT_LINK_PREVIEW
import de.rakhman.cooking.backend.canonicalInstagramUrl
import de.rakhman.cooking.backend.isInstagramUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlin.time.Duration.Companion.seconds

/** The site doesn't want to be asked again for now. */
class SiteBlockedException(message: String) : IOException(message)

private const val MAX_DOWNLOAD_BYTES = 15 * 1024 * 1024

private val youTubeRegex =
    Regex("""^https?://(?:(?:www\.|m\.)?youtube\.com/(?:watch\?(?:.*&)?v=|shorts/)|youtu\.be/)([A-Za-z0-9_-]{11})""")

// These only have a generic preview image.
private val hostsWithoutPhotos = setOf("docs.google.com", "drive.google.com", "chatgpt.com")

// E.g. KptnCook's share links have the app's icon as the preview image.
private val logoRegex = Regex("""(?<![a-z])(?:logo|icon|favicon)(?![a-z])""", RegexOption.IGNORE_CASE)

private val SIGN_IN_TIMEOUT = 30.seconds

/** Downloads photos from web pages and, using [services], from Google Docs. */
class PhotoDownloader(private val services: Deferred<GoogleServices>) {
    /** Like [downloadPhoto], but also supports Google Docs. */
    suspend fun download(recipeUrl: String): ByteArray? {
        val docId = googleDocId(recipeUrl) ?: return downloadPhoto(recipeUrl)
        val source = findPhotoInDoc(awaitServices().drive, docId)
        if (source.photo != null) return source.photo
        val instagramUrl = source.instagramUrl ?: return null
        try {
            return downloadPhoto(instagramUrl)
        } catch (e: SiteBlockedException) {
            // It's Instagram that blocks, so other Docs may still be asked for.
            throw IOException(e)
        }
    }

    private suspend fun awaitServices(): GoogleServices = try {
        withTimeoutOrNull(SIGN_IN_TIMEOUT) { services.await() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw IOException(e)
    } ?: throw IOException("Not signed in")
}

/**
 * Downloads the photo of the recipe at [recipeUrl], or returns null if it has none. Throws an [IOException] if that
 * can't be told now, e.g. without a connection.
 */
internal fun downloadPhoto(recipeUrl: String): ByteArray? {
    val url = recipeUrl.trim()
    if (URI(url).host?.lowercase() in hostsWithoutPhotos) return null
    val photoUrl = youTubeRegex.find(url)?.let { "https://i.ytimg.com/vi/${it.groupValues[1]}/hqdefault.jpg" }
        ?: findPhotoUrlOnPage(url)
        ?: return null
    return downloadImage(photoUrl)
}

internal fun downloadImage(url: String): ByteArray? = httpGet(url, USER_AGENT_BROWSER, accept = "image/*")?.body

private fun findPhotoUrlOnPage(url: String): String? {
    val isInstagram = isInstagramUrl(url)
    val page = httpGet(
        url = canonicalInstagramUrl(url) ?: url,
        userAgent = if (isInstagram) USER_AGENT_LINK_PREVIEW else USER_AGENT_BROWSER,
        accept = "text/html,application/xhtml+xml",
    ) ?: return null
    if (isInstagram && "/accounts/login" in page.url) throw SiteBlockedException("Instagram requires a login")
    return findPhotoUrl(page.body.toString(Charsets.UTF_8), page.url)
}

/** The URL of the preview image in [html], unless it's a logo. */
internal fun findPhotoUrl(html: String, pageUrl: String): String? =
    Ksoup.parse(html)
        .select("meta[property=og:image], meta[name=og:image], meta[name=twitter:image], meta[property=twitter:image]")
        .map { it.attr("content").trim() }
        .firstOrNull { it.isNotEmpty() && !logoRegex.containsMatchIn(it.substringBefore('?').substringAfterLast('/')) }
        ?.let { URI(pageUrl).resolve(it.replace(" ", "%20")).toString() }

private class Response(val url: String, val body: ByteArray)

/** Returns null if the page doesn't exist. */
private fun httpGet(url: String, userAgent: String, accept: String): Response? {
    val connection = URI(url).toURL().openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.setRequestProperty("User-Agent", userAgent)
        connection.setRequestProperty("Accept", accept)
        when (val code = connection.responseCode) {
            in 200..299 -> Unit
            404, 410 -> return null
            403, 429 -> throw SiteBlockedException("HTTP $code for ${connection.url}")
            else -> throw IOException("HTTP $code for ${connection.url}")
        }
        val body = connection.inputStream.use { it.readUpTo(MAX_DOWNLOAD_BYTES) }
        return Response(connection.url.toString(), body)
    } finally {
        connection.disconnect()
    }
}

private fun java.io.InputStream.readUpTo(maxBytes: Int): ByteArray {
    val result = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) return result.toByteArray()
        if (result.size() + count > maxBytes) throw IOException("More than $maxBytes bytes")
        result.write(buffer, 0, count)
    }
}
