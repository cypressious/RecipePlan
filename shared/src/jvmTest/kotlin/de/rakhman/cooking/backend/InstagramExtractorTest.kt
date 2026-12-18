package de.rakhman.cooking.backend

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.*
import kotlin.time.Duration.Companion.minutes

/** Tests against the real Instagram website. These need network access and break when Instagram changes. */
class InstagramExtractorNetworkTest {
    private fun assertCaptionFetched(url: String, shortcode: String, expectedSubstring: String) =
        runTest(timeout = 2.minutes) {
            val post = fetchInstagramCaption(url)
            println("$url:\n${post.caption}\n")

            assertEquals("https://www.instagram.com/reel/$shortcode/", post.canonicalUrl)
            assertTrue(post.caption.length > 50, "Caption too short: ${post.caption}")
            assertFalse(
                Regex("""^[\d.,]+[KkMm]?\s+likes""").containsMatchIn(post.caption),
                "Caption still contains boilerplate: ${post.caption}"
            )
            assertFalse(post.caption.endsWith("\""), "Caption still ends with a quote: ${post.caption}")
            assertContains(post.caption, expectedSubstring, ignoreCase = true)
        }

    @Test
    fun shareLink() = assertCaptionFetched(
        "https://www.instagram.com/share/IirOl4Cm3",
        "DgYIfKOziBw",
        "Cheeseburger",
    )

    @Test
    fun onePotDal() = assertCaptionFetched(
        "https://www.instagram.com/reel/DFOIm9cCMmk/?igsh=MTMyMDNuYXo0aHV0Mw==",
        "DFOIm9cCMmk",
        "One Pot Dal",
    )

    @Test
    fun brokkoliFetaPasta() = assertCaptionFetched(
        "https://www.instagram.com/reel/C5WR6QooUZS/?igsh=OGpma2szcTl1djgx)",
        "C5WR6QooUZS",
        "Brokkoli Feta Pasta",
    )

    @Test
    fun nudelsalat() = assertCaptionFetched(
        "https://www.instagram.com/reel/C5-swt9CX5h/?igsh=cTlleHE4MGpwemNx)",
        "C5-swt9CX5h",
        "Nudelsalat",
    )
}

class InstagramExtractorTest {
    @Test
    @Suppress("HttpUrlsUsage") // http links must be recognized too
    fun shortcodes() {
        assertEquals("DFOIm9cCMmk", instagramShortcode("https://www.instagram.com/reel/DFOIm9cCMmk/?igsh=MTMy=="))
        assertEquals("C5-swt9CX5h", instagramShortcode("https://www.instagram.com/reel/C5-swt9CX5h/?igsh=cTll)"))
        assertEquals("C5-swt9CX5h", instagramShortcode("https://instagram.com/reels/C5-swt9CX5h"))
        assertEquals("Ab_c1", instagramShortcode("http://www.instagram.com/p/Ab_c1/"))
        assertEquals("Ab_c1", instagramShortcode("https://www.instagram.com/some.user/reel/Ab_c1/"))
        assertEquals("Ab_c1", instagramShortcode("https://m.instagram.com/tv/Ab_c1"))
        assertNull(instagramShortcode("https://www.instagram.com/some.user/"))
        assertNull(instagramShortcode("https://www.example.com/reel/Ab_c1/"))
        assertNull(instagramShortcode("https://docs.google.com/document/d/abc/edit"))
    }

    @Test
    fun shareLinks() {
        assertTrue(isInstagramUrl("https://www.instagram.com/share/IirOl4Cm3"))
        assertTrue(isInstagramShareUrl("https://instagram.com/share/reel/BAabc_1-2/"))
        assertTrue(isInstagramShareUrl("https://www.instagram.com/share/p/BAabc"))
        // The code of a share link isn't the post's shortcode.
        assertNull(instagramShortcode("https://www.instagram.com/share/reel/BAabc/"))
        assertFalse(isInstagramShareUrl("https://www.instagram.com/reel/DFOIm9cCMmk/"))
        assertFalse(isInstagramShareUrl("https://www.example.com/share/IirOl4Cm3"))
    }

    /** Serves [handler] on a local server and returns its base URL to [block]. */
    private fun withServer(handler: (HttpExchange) -> Unit, block: (String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { exchange -> exchange.use(handler) }
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }

    private fun HttpExchange.redirect(location: String) {
        responseHeaders.add("Location", location)
        sendResponseHeaders(302, -1)
    }

    private fun HttpExchange.html(html: String) {
        val bytes = html.toByteArray()
        sendResponseHeaders(200, bytes.size.toLong())
        responseBody.write(bytes)
    }

    @Test
    fun shareLinkRedirectsToPost() = withServer({ exchange ->
        when (exchange.requestURI.path) {
            "/share/IirOl4Cm3" -> exchange.redirect("/intermediate")
            "/intermediate" -> exchange.redirect("https://www.instagram.com/reel/DFOIm9cCMmk/?igsh=abc")
            else -> exchange.sendResponseHeaders(404, -1)
        }
    }) { base ->
        assertEquals(
            "https://www.instagram.com/reel/DFOIm9cCMmk/?igsh=abc",
            resolveRedirectsToInstagramPost("$base/share/IirOl4Cm3", "test"),
        )
    }

    @Test
    fun shareLinkRedirectsToLogin() = withServer({ exchange ->
        exchange.redirect("https://www.instagram.com/accounts/login/?next=%2Freel%2FDFOIm9cCMmk%2F%3Figsh%3Dabc")
    }) { base ->
        assertEquals(
            "https://www.instagram.com/reel/DFOIm9cCMmk/?igsh=abc",
            resolveRedirectsToInstagramPost("$base/share/IirOl4Cm3", "test"),
        )
    }

    @Test
    fun shareLinkPageWithCanonicalUrl() = withServer({ exchange ->
        exchange.html("""<html><head><meta property="og:url" content="https://www.instagram.com/p/Ab_c1/"></head></html>""")
    }) { base ->
        assertEquals("https://www.instagram.com/p/Ab_c1/", resolveRedirectsToInstagramPost("$base/share/x", "test"))
    }

    @Test
    fun shareLinkWithoutPost() = withServer({ exchange ->
        exchange.html("<html><head><title>Instagram</title></head></html>")
    }) { base ->
        assertNull(resolveRedirectsToInstagramPost("$base/share/x", "test"))
    }

    @Test
    fun canonicalUrl() {
        assertEquals(
            "https://www.instagram.com/reel/C5-swt9CX5h/",
            canonicalInstagramUrl("https://www.instagram.com/reels/C5-swt9CX5h/?igsh=cTll)")
        )
        assertEquals("https://www.instagram.com/p/Ab_c1/", canonicalInstagramUrl("https://instagram.com/p/Ab_c1"))
    }

    @Test
    fun metaDescriptionWithBoilerplate() {
        val html = """
            <html><head>
            <meta property="og:description" content="62K likes, 443 comments - someone on January 24, 2025: &quot;One Pot Dal &#x1f35b;
            -200g red lentils
            -300ml water&quot;. " />
            </head><body></body></html>
        """.trimIndent()
        assertEquals("One Pot Dal 🍛\n-200g red lentils\n-300ml water", extractCaption(html)?.normalizeIndent())
    }

    @Test
    fun ogTitleWithCurlyQuotes() {
        val html = """<meta property="og:title" content="Chef on Instagram: “Best pasta: cook it al dente”">"""
        assertEquals("Best pasta: cook it al dente", extractCaption(html))
    }

    @Test
    fun genericMetaTextIsIgnored() {
        val html = """
            <title>Instagram</title>
            <meta name="twitter:title" content="Maya (&#064;someone) &#x2022; Instagram reel" />
            <meta property="og:description" content="62K likes, 443 comments - someone on January 24, 2025" />
        """.trimIndent()
        assertNull(extractCaption(html))
    }

    @Test
    fun jsonLd() {
        val html = """
            <script type="application/ld+json">
            {"@context":"https://schema.org","@type":"VideoObject","author":{"name":"x"},"caption":"Lentil soup\nwith lemon"}
            </script>
        """.trimIndent()
        assertEquals("Lentil soup\nwith lemon", extractCaption(html))
    }

    @Test
    fun embeddedJson() {
        val html = """
            <script>window.__data = {"items":[{"code":"abc","caption":{"pk":"1","text":"Quick curry \"easy\"\nüber lecker 🍛"}}]};</script>
        """.trimIndent()
        assertEquals("Quick curry \"easy\"\nüber lecker 🍛", extractCaption(html))
    }

    @Test
    fun embeddedJsonOfOtherPostsIsIgnored() {
        val html = """
            <script>{"items":[
            {"caption":{"text":"A much longer caption of another post by the same author"},"code":"OTHER1"},
            {"caption":{"text":"Wanted caption"},"code":"WANTED"},
            {"caption":{"text":"Yet another long caption of yet another post by the same author"},"code":"OTHER2"}
            ]}</script>
        """.trimIndent()
        assertEquals("Wanted caption", extractCaption(html, shortcode = "WANTED"))
        assertNull(extractCaption(html, shortcode = "MISSING"))
    }

    @Test
    fun metaTagsBeatEmbeddedJson() {
        val html = """
            <meta property="og:description" content="1 like, 2 comments - someone on May 1, 2025: &quot;Meta caption&quot;.">
            <script>{"caption":{"text":"A much longer caption of a related post that must not win"},"code":"OTHER"}</script>
        """.trimIndent()
        assertEquals("Meta caption", extractCaption(html))
    }

    @Test
    fun embeddedGraphQlJson() {
        val html = """
            <script>{"edge_media_to_caption":{"edges":[{"node":{"text":"Pancakes\nflour, milk, eggs"}}]}}</script>
        """.trimIndent()
        assertEquals("Pancakes\nflour, milk, eggs", extractCaption(html))
    }

    @Test
    fun embedPageDom() {
        val html = """
            <div class="Caption"><a class="CaptionUsername" href="#">someone</a><br>Banana bread recipe with walnuts<div class="CaptionComments">12 comments</div></div>
        """.trimIndent()
        assertEquals("Banana bread recipe with walnuts", extractCaption(html))
    }

    @Test
    fun longestCandidateWins() {
        val html = """
            <meta name="description" content="Short &quot;truncated…&quot;">
            <meta property="og:description" content="1 like, 2 comments - someone on May 1, 2025: &quot;The full caption which is longer&quot;.">
        """.trimIndent()
        assertEquals("The full caption which is longer", extractCaption(html))
    }

    @Test
    fun nothingFound() {
        assertNull(extractCaption("<html><head><title>Instagram</title></head><body><div id=root></div></body></html>"))
    }

    private fun String.normalizeIndent() = lines().joinToString("\n") { it.trim() }
}
