package de.rakhman.cooking.photos

import com.sun.net.httpserver.HttpExchange
import de.rakhman.cooking.backend.GoogleServices
import de.rakhman.cooking.bytes
import de.rakhman.cooking.html
import de.rakhman.cooking.redirect
import de.rakhman.cooking.status
import de.rakhman.cooking.withServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.*

class PhotoDownloadTest {
    private fun photoUrl(vararg metaTags: String) =
        findPhotoUrl("<html><head>${metaTags.joinToString("")}</head></html>", "https://example.com/recipes/soup")

    @Test
    fun findsThePreviewImage() {
        assertEquals(
            "https://cdn.example.com/soup.jpg?w=1200&h=900",
            photoUrl("""<meta property="og:image" content="https://cdn.example.com/soup.jpg?w=1200&amp;h=900">"""),
        )
        assertEquals("https://example.com/a.jpg", photoUrl("""<meta name="twitter:image" content="/a.jpg">"""))
        assertEquals("https://example.com/a%20b.jpg", photoUrl("""<meta property="og:image" content="/a b.jpg">"""))
    }

    @Test
    fun ignoresLogos() {
        assertNull(photoUrl("""<meta property="og:image" content="https://a.com/1_Icon_App_KptnCook_640x640.png">"""))
        assertNull(photoUrl("""<meta property="og:image" content="https://a.com/logo.png">"""))
        val photo = "https://example.com/silicone-iconic.jpg"
        assertEquals(photo, photoUrl("""<meta property="og:image" content="$photo">"""))
    }

    @Test
    fun findsNothingWithoutAPreviewImage() {
        assertNull(photoUrl("<title>Soup</title>"))
        assertNull(photoUrl("""<meta property="og:image" content="">"""))
    }

    @Test
    fun hasNoPhotosForDocuments() {
        assertNull(downloadPhoto("https://docs.google.com/document/d/abc/edit"))
    }

    private val photo = byteArrayOf(1, 2, 3)

    /** Downloads the photo of a page whose preview image is `/photo.jpg`. */
    private fun withPage(respondToPhoto: (HttpExchange) -> Unit, block: (String) -> Unit) = withServer({ exchange ->
        when (exchange.requestURI.path) {
            "/old" -> exchange.redirect("/recipes/soup")
            "/recipes/soup" -> exchange.html("""<meta property="og:image" content="../photo.jpg">""")
            "/photo.jpg" -> respondToPhoto(exchange)
            else -> exchange.status(404)
        }
    }, block)

    @Test
    fun downloadsThePreviewImage() = withPage({ it.bytes(photo) }) { baseUrl ->
        assertContentEquals(photo, downloadPhoto(" $baseUrl/recipes/soup "))
        // The image's URL is relative to the page that was redirected to.
        assertContentEquals(photo, downloadPhoto("$baseUrl/old"))
    }

    @Test
    fun hasNoPhotoIfThePageOrImageDoesNotExist() = withPage({ it.status(410) }) { baseUrl ->
        assertNull(downloadPhoto("$baseUrl/missing"))
        assertNull(downloadPhoto("$baseUrl/recipes/soup"))
    }

    @Test
    fun recognizesThatASiteBlocks() {
        for (code in listOf(403, 429)) {
            withServer({ it.status(code) }) { baseUrl ->
                assertFailsWith<SiteBlockedException> { downloadPhoto("$baseUrl/recipes/soup") }
            }
        }
    }

    @Test
    fun failsTemporarilyIfTheServerFails() = withServer({ it.status(503) }) { baseUrl ->
        val e = assertFailsWith<IOException> { downloadPhoto("$baseUrl/recipes/soup") }
        assertIsNot<SiteBlockedException>(e)
    }

    @Test
    fun limitsTheSize() {
        val limit = 15 * 1024 * 1024
        withServer({ it.bytes(ByteArray(limit)) }) { baseUrl -> assertEquals(limit, downloadImage(baseUrl)?.size) }
        withServer({ exchange ->
            // The client stops reading.
            try {
                exchange.bytes(ByteArray(limit + 1))
            } catch (_: IOException) {
            }
        }) { baseUrl -> assertFailsWith<IOException> { downloadImage(baseUrl) } }
    }

    @Test
    fun failsTemporarilyForDocsWithoutSigningIn() = runTest {
        val docUrl = "https://docs.google.com/document/d/abc/edit"
        val neverSignedIn = PhotoDownloader(CompletableDeferred())
        assertFailsWith<IOException> { neverSignedIn.download(docUrl) }

        val failed = CompletableDeferred<GoogleServices>().apply { completeExceptionally(IllegalStateException()) }
        assertFailsWith<IOException> { PhotoDownloader(failed).download(docUrl) }
    }
}
