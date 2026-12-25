package de.rakhman.cooking.photos

import com.fleeksoft.ksoup.Ksoup
import com.google.api.client.googleapis.json.GoogleJsonResponseException
import com.google.api.services.drive.Drive
import de.rakhman.cooking.backend.PROPERTY_SOURCE_URL
import de.rakhman.cooking.backend.isInstagramUrl
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.URLDecoder
import java.util.zip.ZipInputStream

private val googleDocRegex = Regex("""^https?://docs\.google\.com/document/(?:u/\d+/)?d/([A-Za-z0-9_-]+)""")

/** The ID of the Google Doc at [url], or null if it isn't one. */
internal fun googleDocId(url: String): String? = googleDocRegex.find(url.trim())?.groupValues?.get(1)

internal class DocPhotoSource(val photo: ByteArray?, val instagramUrl: String?)

/**
 * Finds the first photo in a Google Doc. If there is none, or the Doc can't be read, returns the Instagram post it was
 * created from.
 *
 * With the scope `drive.file`, the app can only read the Docs it created for the current user, not those that others
 * created and shared. The properties of those are readable, though, as they are metadata.
 */
internal fun findPhotoInDoc(drive: Drive, docId: String): DocPhotoSource {
    val zip = try {
        drive.files().export(docId, "application/zip").executeMediaAsInputStream().use { it.readBytes() }
    } catch (e: GoogleJsonResponseException) {
        if (!e.isAccessDenied()) throw e
        return DocPhotoSource(photo = null, instagramUrl = sourceUrlProperty(drive, docId))
    }
    return parseExportedDoc(zip)
}

private fun GoogleJsonResponseException.isAccessDenied(): Boolean =
    statusCode == 404 || statusCode == 403 && details?.errors.orEmpty().any {
        it.reason in setOf("appNotAuthorizedToFile", "insufficientFilePermissions", "cannotExportFile", "forbidden")
    }

private fun sourceUrlProperty(drive: Drive, docId: String): String? = try {
    drive.files().get(docId).setSupportsAllDrives(true).setFields("properties").execute()
        .properties?.get(PROPERTY_SOURCE_URL)
} catch (e: GoogleJsonResponseException) {
    if (e.isAccessDenied()) null else throw e
}

/** Parses the [zip] with the HTML page and the images of a Google Doc. */
internal fun parseExportedDoc(zip: ByteArray): DocPhotoSource {
    val files = buildMap {
        ZipInputStream(ByteArrayInputStream(zip)).use { input ->
            generateSequence { input.nextEntry }.forEach { put(it.name, input.readBytes()) }
        }
    }
    val html = files.entries.firstOrNull { it.key.endsWith(".html") }?.value
        ?: throw IOException("No HTML page in the exported Doc")
    val document = Ksoup.parse(html.toString(Charsets.UTF_8))
    return DocPhotoSource(
        photo = document.select("img[src]").firstNotNullOfOrNull { files[it.attr("src")] },
        instagramUrl = document.select("a[href]").map { targetOfGoogleRedirect(it.attr("href")) }.firstOrNull(::isInstagramUrl),
    )
}

/** Google replaces links in exported Docs with `https://www.google.com/url?q=<link>&…`. */
private fun targetOfGoogleRedirect(url: String): String =
    Regex("""^https://www\.google\.com/url\?(?:.*&)?q=([^&]+)""").find(url)
        ?.let { URLDecoder.decode(it.groupValues[1], Charsets.UTF_8.name()) }
        ?: url
