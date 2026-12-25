package de.rakhman.cooking.photos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
}
