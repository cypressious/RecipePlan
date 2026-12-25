package de.rakhman.cooking.photos

import kotlin.test.Test
import kotlin.test.assertNotNull

/** Uses the real websites. If it fails, they may have changed their pages. */
class PhotoDownloadNetworkTest {
    @Test
    fun kitchenStories() = assertHasPhoto("https://www.kitchenstories.com/de/rezepte/dal-suppe")

    @Test
    fun youTube() = assertHasPhoto("https://www.youtube.com/watch?v=AK0dcuydkiM")

    private fun assertHasPhoto(url: String) {
        assertNotNull(scalePhoto(assertNotNull(downloadPhoto(url)), minSize = 200, maxSize = 800))
    }
}
