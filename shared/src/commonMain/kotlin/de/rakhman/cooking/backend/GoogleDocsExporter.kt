package de.rakhman.cooking.backend

import com.google.api.client.googleapis.json.GoogleJsonResponseException
import com.google.api.client.http.ByteArrayContent
import com.google.api.services.drive.Drive
import com.google.api.services.drive.model.File
import com.google.api.services.drive.model.Permission
import kotlin.io.encoding.Base64

private const val MIME_TYPE_GOOGLE_DOC = "application/vnd.google-apps.document"

/** The file property with the URL the Doc was created from. It's readable for everybody the Doc is shared with. */
internal const val PROPERTY_SOURCE_URL = "sourceUrl"
private const val MAX_PROPERTY_BYTES = 124

private const val MAX_PHOTO_WIDTH = 320
private const val MAX_PHOTO_HEIGHT = 400

/** @property jpeg A photo of the size [width] x [height] pixels. */
class DocPhoto(val jpeg: ByteArray, val width: Int, val height: Int)

class CreatedDoc(val id: String, val url: String)

/**
 * Creates a Google Doc containing a link to [sourceUrl], followed by [photo] and [text].
 * The content is uploaded as HTML and converted to a Google Doc by Drive.
 */
fun createGoogleDoc(drive: Drive, title: String, text: String, sourceUrl: String, photo: DocPhoto?): CreatedDoc {
    val html = docHtml(title, text, sourceUrl, photo)

    val metadata = File().apply {
        name = title
        mimeType = MIME_TYPE_GOOGLE_DOC
        // Drive rejects longer properties.
        if ((PROPERTY_SOURCE_URL + sourceUrl).encodeToByteArray().size <= MAX_PROPERTY_BYTES) {
            properties = mapOf(PROPERTY_SOURCE_URL to sourceUrl)
        }
    }
    val created = drive.files()
        .create(metadata, ByteArrayContent("text/html", html.encodeToByteArray()))
        .setFields("id,webViewLink")
        .execute()
    return CreatedDoc(
        id = created.id,
        url = created.webViewLink ?: "https://docs.google.com/document/d/${created.id}/edit",
    )
}

internal fun docHtml(title: String, text: String, sourceUrl: String, photo: DocPhoto?): String =
    buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>")
        append(escapeHtml(title))
        append("</title></head><body>")
        append("<p><a href=\"").append(escapeHtml(sourceUrl)).append("\">")
        append(escapeHtml(sourceUrl)).append("</a></p>")
        if (photo != null) {
            val scale = minOf(
                1f,
                MAX_PHOTO_WIDTH.toFloat() / photo.width,
                MAX_PHOTO_HEIGHT.toFloat() / photo.height,
            )
            append("<p><img src=\"data:image/jpeg;base64,").append(Base64.encode(photo.jpeg))
            append("\" width=\"").append((photo.width * scale).toInt())
            append("\" height=\"").append((photo.height * scale).toInt()).append("\"></p>")
        }
        for (paragraph in text.split(Regex("""\n\s*\n"""))) {
            append("<p>")
            append(paragraph.lines().joinToString("<br>") { escapeHtml(it) })
            append("</p>")
        }
        append("</body></html>")
    }

/**
 * Result of [copyPermissions].
 *
 * @property listError Why the permissions of the source file couldn't be read, or null if they could. If not null,
 *   the file was only shared with the owners of the source file.
 * @property copied How many permissions were created.
 * @property failures The errors of the permissions that couldn't be created.
 */
class SharingResult(val listError: Exception?, val copied: Int, val failures: List<Exception>)

/**
 * Shares [toFileId] with everybody [fromFileId] is shared with, using the same roles.
 * Ownership can't be transferred, so owners become writers. The current user is skipped as they own the new file.
 *
 * Only users who may share [fromFileId] can read its permissions. For others (viewers, commenters, editors if the
 * owner disabled sharing by editors), [toFileId] is only shared with the owners of [fromFileId], as writers.
 */
fun copyPermissions(drive: Drive, fromFileId: String, toFileId: String): SharingResult {
    val ownEmail = drive.about().get().setFields("user(emailAddress)").execute().user?.emailAddress

    var listError: GoogleJsonResponseException? = null
    val permissions = try {
        listPermissions(drive, fromFileId)
    } catch (e: GoogleJsonResponseException) {
        listError = e
        ownerPermissions(drive, fromFileId)
    }

    var copied = 0
    val failures = mutableListOf<Exception>()
    for (permission in permissions) {
        if (permission.deleted == true) continue
        if (ownEmail != null && permission.emailAddress.equals(ownEmail, ignoreCase = true)) continue

        val isUserOrGroup = permission.type == "user" || permission.type == "group"
        val newPermission = Permission().apply {
            type = permission.type
            role = when (permission.role) {
                "owner", "organizer", "fileOrganizer" -> "writer"
                else -> permission.role
            }
            if (isUserOrGroup) emailAddress = permission.emailAddress
            if (permission.type == "domain") domain = permission.domain
            if (permission.type == "domain" || permission.type == "anyone") {
                allowFileDiscovery = permission.allowFileDiscovery
            }
        }

        try {
            drive.permissions().create(toFileId, newPermission)
                .setSupportsAllDrives(true)
                .apply { if (isUserOrGroup) sendNotificationEmail = false }
                .execute()
            copied++
        } catch (e: Exception) {
            failures += e
        }
    }
    return SharingResult(listError, copied, failures)
}

private fun listPermissions(drive: Drive, fileId: String): List<Permission> = buildList {
    var pageToken: String? = null
    do {
        val response = drive.permissions().list(fileId)
            .setSupportsAllDrives(true)
            .setFields("nextPageToken,permissions(type,role,emailAddress,domain,allowFileDiscovery,deleted)")
            .setPageToken(pageToken)
            .execute()
        addAll(response.permissions.orEmpty())
        pageToken = response.nextPageToken
    } while (pageToken != null)
}

/** The owners of [fileId] as permissions. Unlike the full permissions, the owners are visible to everybody with access. */
private fun ownerPermissions(drive: Drive, fileId: String): List<Permission> =
    drive.files().get(fileId)
        .setSupportsAllDrives(true)
        .setFields("owners(emailAddress)")
        .execute()
        .owners.orEmpty()
        .mapNotNull { owner ->
            owner.emailAddress?.let { Permission().setType("user").setRole("owner").setEmailAddress(it) }
        }

private fun escapeHtml(text: String): String = buildString(text.length) {
    for (c in text) {
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            else -> append(c)
        }
    }
}
