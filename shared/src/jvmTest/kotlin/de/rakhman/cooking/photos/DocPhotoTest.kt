package de.rakhman.cooking.photos

import com.google.api.client.http.LowLevelHttpRequest
import com.google.api.client.http.LowLevelHttpResponse
import com.google.api.client.json.Json
import com.google.api.client.json.gson.GsonFactory
import com.google.api.client.testing.http.MockHttpTransport
import com.google.api.client.testing.http.MockLowLevelHttpRequest
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.api.services.drive.Drive
import de.rakhman.cooking.backend.DocPhoto
import de.rakhman.cooking.backend.docHtml
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.encoding.Base64
import kotlin.test.*

class DocPhotoTest {
    private val instagramUrl = "https://www.instagram.com/reel/ABC/"
    private val instagramLink =
        """<a href="https://www.google.com/url?q=https://www.instagram.com/reel/ABC/&amp;sa=D&amp;ust=1">Link</a>"""

    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ([name, content] in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
            }
        }
        return bytes.toByteArray()
    }

    private fun fakeDrive(respond: (path: String) -> Pair<Int, ByteArray>): Drive {
        val transport = object : MockHttpTransport() {
            override fun buildRequest(method: String, url: String): LowLevelHttpRequest =
                object : MockLowLevelHttpRequest(url) {
                    override fun execute(): LowLevelHttpResponse {
                        val [status, content] = respond(URI(url).path)
                        return MockLowLevelHttpResponse()
                            .setStatusCode(status)
                            .setContentType(if (status == 200 && url.contains("export")) "application/zip" else Json.MEDIA_TYPE)
                            .setContent(content)
                    }
                }
        }
        return Drive.Builder(transport, GsonFactory.getDefaultInstance(), null).setApplicationName("test").build()
    }

    private fun error(code: Int, reason: String) =
        code to """{"error":{"code":$code,"message":"Error","errors":[{"reason":"$reason"}]}}""".toByteArray()

    @Test
    fun recognizesDocs() {
        assertEquals("a-B_1", googleDocId("https://docs.google.com/document/d/a-B_1/edit?usp=drivesdk"))
        assertEquals("a", googleDocId("https://docs.google.com/document/u/0/d/a"))
        assertNull(googleDocId("https://docs.google.com/spreadsheets/d/a/edit"))
    }

    @Test
    fun findsThePhotoAndTheInstagramLink() {
        val photo = byteArrayOf(1, 2, 3)
        val html = """<p>$instagramLink</p><img src="images/image2.jpg"><img src="images/image1.jpg">"""
        val export = zip("images/image1.jpg" to byteArrayOf(9), "images/image2.jpg" to photo, "Doc.html" to html.toByteArray())

        val source = findPhotoInDoc(fakeDrive { 200 to export }, "DOC")

        assertContentEquals(photo, source.photo)
        assertEquals(instagramUrl, source.instagramUrl)
    }

    @Test
    fun findsTheInstagramLinkInADocWithoutPhoto() {
        val source = parseExportedDoc(zip("Doc.html" to "<p>$instagramLink</p>".toByteArray()))
        assertNull(source.photo)
        assertEquals(instagramUrl, source.instagramUrl)
    }

    @Test
    fun usesThePropertyOfADocCreatedBySomeoneElse() {
        val drive = fakeDrive { path ->
            if (path.endsWith("/export")) {
                error(403, "appNotAuthorizedToFile")
            } else {
                200 to """{"properties":{"sourceUrl":"$instagramUrl"}}""".toByteArray()
            }
        }
        val source = findPhotoInDoc(drive, "DOC")
        assertNull(source.photo)
        assertEquals(instagramUrl, source.instagramUrl)
    }

    @Test
    fun findsNothingInADeletedDoc() {
        val source = findPhotoInDoc(fakeDrive { error(404, "notFound") }, "DOC")
        assertNull(source.photo)
        assertNull(source.instagramUrl)
    }

    @Test
    fun failsIfDriveIsTemporarilyUnavailable() {
        assertFailsWith<IOException> { findPhotoInDoc(fakeDrive { error(403, "userRateLimitExceeded") }, "DOC") }
    }

    @Test
    fun embedsThePhotoInCreatedDocs() {
        val html = docHtml("Soup", "Caption", instagramUrl, DocPhoto(byteArrayOf(1, 2, 3), width = 640, height = 640))
        val image = """<img src="data:image/jpeg;base64,${Base64.encode(byteArrayOf(1, 2, 3))}" width="320" height="320">"""
        assertContains(html, image)
        assertFalse("<img" in docHtml("Soup", "Caption", instagramUrl, photo = null))
    }
}
