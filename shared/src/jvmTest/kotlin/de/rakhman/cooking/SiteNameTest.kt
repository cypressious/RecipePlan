package de.rakhman.cooking

import kotlin.test.Test
import kotlin.test.assertEquals

class SiteNameTest {
    @Test
    fun showsTheHostWithoutWww() {
        assertEquals("example.com", siteName("https://www.example.com/recipes/pasta?id=1"))
        assertEquals("docs.google.com", siteName("https://docs.google.com/document/d/abc"))
        assertEquals("example.com", siteName("HTTP://WWW.Example.com:8080"))
        assertEquals("example.com", siteName("https://example.com?q=a/b"))
        assertEquals("example.com", siteName("https://user@example.com/"))
        assertEquals("rezepte-für-zwei.de", siteName("https://rezepte-für-zwei.de/suppe"))
    }

    @Test
    fun keepsWhatIsNotAWebAddress() {
        assertEquals("Kochbuch S. 12", siteName("Kochbuch S. 12"))
    }
}
