package de.rakhman.cooking.photos

import kotlinx.coroutines.test.runTest
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

fun testPhoto(width: Int, height: Int, color: Int = 0xFFCC6633.toInt()): ByteArray {
    val surface = Surface.makeRasterN32Premul(width, height)
    surface.canvas.clear(color)
    return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
}

class RecipePhotosTest {
    private val directory: File = createTempDirectory().toFile()
    private val downloads = mutableListOf<String>()

    private fun photos(download: (String) -> ByteArray?) = RecipePhotos(directory) { downloads += it; download(it) }

    @AfterTest
    fun deletePhotos() {
        directory.deleteRecursively()
    }

    @Test
    fun keepsAScaledDownPhoto() = runTest {
        val photo = assertNotNull(photos { testPhoto(1600, 1200) }.load("https://example.com/a"))
        assertEquals(800 to 600, photo.width to photo.height)

        // Like after a restart.
        val restarted = photos { error("Already downloaded") }
        assertNotNull(restarted.load("https://example.com/a"))
        assertEquals(1, downloads.size)
    }

    @Test
    fun remembersThatThereIsNoPhoto() = runTest {
        assertNull(photos { null }.load("https://example.com/a"))
        assertNull(photos { testPhoto(400, 400) }.load("https://example.com/a"))
        assertEquals(1, downloads.size)
    }

    @Test
    fun ignoresIconsAndWhatIsNotAnImage() = runTest {
        assertNull(photos { testPhoto(100, 100) }.load("https://example.com/icon"))
        assertNull(photos { "<html>".toByteArray() }.load("https://example.com/html"))
    }

    @Test
    fun triesAgainAfterARestartIfTheDownloadFailed() = runTest {
        val offline = photos { throw IOException("offline") }
        assertNull(offline.load("https://example.com/a"))
        assertNull(offline.load("https://example.com/a"))
        assertEquals(1, downloads.size)

        assertNotNull(photos { testPhoto(400, 400) }.load("https://example.com/a"))
    }

    @Test
    fun stopsAskingASiteThatBlocks() = runTest {
        val photos = photos { if ("blocked" in it) throw SiteBlockedException("429") else testPhoto(400, 400) }
        assertNull(photos.load("https://blocked.example.com/a"))
        assertNull(photos.load("https://blocked.example.com/b"))
        assertNotNull(photos.load("https://example.com/c"))
        assertEquals(listOf("https://blocked.example.com/a", "https://example.com/c"), downloads)
    }

    @Test
    fun doesNotDownloadFromWhatIsNotAWebAddress() = runTest {
        val photos = photos { testPhoto(400, 400) }
        assertNull(photos.load("Kochbuch S. 12"))
        assertNull(photos.load("file:///etc/passwd"))
        assertEquals(emptyList(), downloads)
    }
}
