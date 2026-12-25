package de.rakhman.cooking.backend

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import de.rakhman.cooking.photos.findPhotoUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI

/** @property photoUrl The URL of the photo, which expires after a few days, or null if none was found. */
class InstagramPost(val caption: String, val canonicalUrl: String, val photoUrl: String?)

class InstagramCaptionNotFoundException(url: String, details: List<String>) :
    Exception("Could not find the description of $url (${details.joinToString("; ")})")

private val instagramUrlRegex =
    Regex("""^https?://(?:www\.|m\.)?instagram\.com/(?:[A-Za-z0-9._]+/)?(reels?|p|tv)/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)

/** The kind ("reel", "p", "tv") and shortcode of an Instagram post URL, or null if it isn't one. */
private fun parseInstagramUrl(url: String): Pair<String, String>? {
    // In share links like /share/reel/XYZ, XYZ isn't the post's shortcode.
    if (isInstagramShareUrl(url)) return null
    val match = instagramUrlRegex.find(url.trim()) ?: return null
    val kind = match.groupValues[1].lowercase().let { if (it == "reels") "reel" else it }
    return kind to match.groupValues[2]
}

fun instagramShortcode(url: String): String? = parseInstagramUrl(url)?.second

private val instagramShareUrlRegex =
    Regex("""^https?://(?:www\.|m\.)?instagram\.com/share/(?:(?:reels?|p|tv)/)?[A-Za-z0-9_-]+""", RegexOption.IGNORE_CASE)

/**
 * Whether [url] is a share link like `https://www.instagram.com/share/IirOl4Cm3`. Instagram redirects these to the
 * post, so its shortcode is only known after [resolveInstagramShareUrl].
 */
fun isInstagramShareUrl(url: String): Boolean = instagramShareUrlRegex.containsMatchIn(url.trim())

/** Whether [url] is the URL of an Instagram post or a share link to one. */
fun isInstagramUrl(url: String): Boolean = parseInstagramUrl(url) != null || isInstagramShareUrl(url)

/** The post URL without tracking parameters, e.g. `https://www.instagram.com/reel/ABC/`. */
fun canonicalInstagramUrl(url: String): String? =
    parseInstagramUrl(url)?.let { [kind, code] -> "https://www.instagram.com/$kind/$code/" }

// The exact User-Agent of Facebook's link preview crawler, so the http URL is intentional.
@Suppress("HttpUrlsUsage")
internal const val USER_AGENT_LINK_PREVIEW = "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
internal const val USER_AGENT_BROWSER =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
internal const val TIMEOUT_MILLIS = 15_000

/**
 * Fetches the description (caption) of an Instagram post.
 *
 * Instagram changes its markup frequently, so several pages are tried and each one is searched with several
 * independent strategies (see [extractCaption]). The first page yielding a caption wins.
 */
suspend fun fetchInstagramCaption(url: String): InstagramPost = withContext(Dispatchers.IO) {
    val postUrl = if (isInstagramShareUrl(url)) resolveInstagramShareUrl(url) else url
    val [kind, code] = parseInstagramUrl(postUrl) ?: throw IllegalArgumentException("Not an Instagram URL: $url")
    val canonicalUrl = "https://www.instagram.com/$kind/$code/"

    val attempts = listOf(
        canonicalUrl to USER_AGENT_LINK_PREVIEW,
        canonicalUrl to USER_AGENT_BROWSER,
        "https://www.instagram.com/p/$code/embed/captioned/" to USER_AGENT_BROWSER,
    )

    val failures = mutableListOf<String>()
    for ([pageUrl, userAgent] in attempts) {
        ensureActive()
        try {
            val html = httpGet(pageUrl, userAgent)
            val caption = extractCaption(html, shortcode = code)
            if (caption != null) return@withContext InstagramPost(caption, canonicalUrl, findPhotoUrl(html, pageUrl))
            failures += "no caption in $pageUrl"
        } catch (e: java.io.IOException) {
            failures += "$pageUrl: $e"
        }
    }
    throw InstagramCaptionNotFoundException(url, failures)
}

class InstagramShareUrlNotResolvedException(url: String, details: List<String>) :
    Exception("Could not find the post of $url (${details.joinToString("; ")})")

private const val MAX_REDIRECTS = 10

/**
 * Finds the post URL a share link like `https://www.instagram.com/share/IirOl4Cm3` leads to, by following its
 * redirects. Tries the same User-Agents as [fetchInstagramCaption], as Instagram answers clients differently.
 */
internal fun resolveInstagramShareUrl(url: String): String {
    val failures = mutableListOf<String>()
    for (userAgent in listOf(USER_AGENT_LINK_PREVIEW, USER_AGENT_BROWSER)) {
        try {
            resolveRedirectsToInstagramPost(url.trim(), userAgent)?.let { return it }
            failures += "no post found with User-Agent ${userAgent.substringBefore(' ')}"
        } catch (e: java.io.IOException) {
            failures += e.toString()
        }
    }
    throw InstagramShareUrlNotResolvedException(url, failures)
}

/**
 * Follows the redirects of [url] until one leads to an Instagram post, and returns that post's URL. Stops at the
 * first page that isn't a redirect, using its canonical URL if it is a post. Returns null if no post was found.
 */
internal fun resolveRedirectsToInstagramPost(url: String, userAgent: String): String? {
    var current = url
    repeat(MAX_REDIRECTS) {
        val connection = URI(current).toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml")
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            val code = connection.responseCode
            when (code) {
                in 300..399 -> {
                    val location = connection.getHeaderField("Location") ?: return null
                    current = URI(current).resolve(location.trim()).toString()
                    instagramPostUrlIn(current)?.let { return it }
                }

                in 200..299 -> {
                    val html = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                    val document = Ksoup.parse(html)
                    return document.select("meta[property=og:url], link[rel=canonical]")
                        .map { it.attr("content").ifBlank { it.attr("href") } }
                        .firstNotNullOfOrNull(::instagramPostUrlIn)
                }

                else -> throw java.io.IOException("HTTP $code for $current")
            }
        } finally {
            connection.disconnect()
        }
    }
    return null
}

/**
 * The post URL if [url] is one, or if it is a login page leading to one afterward, like
 * `https://www.instagram.com/accounts/login/?next=%2Freel%2FABC%2F`.
 */
private fun instagramPostUrlIn(url: String): String? {
    if (parseInstagramUrl(url) != null) return url
    val uri = try {
        URI(url)
    } catch (_: java.net.URISyntaxException) {
        return null
    }
    if (uri.host?.lowercase()?.endsWith("instagram.com") != true) return null
    val next = uri.rawQuery?.split('&')
        ?.map { it.split('=', limit = 2) }
        ?.firstOrNull { it.size == 2 && it[0] == "next" }
        ?.let { java.net.URLDecoder.decode(it[1], Charsets.UTF_8) }
        ?: return null
    val nextUrl = uri.resolve(next).toString()
    return nextUrl.takeIf { parseInstagramUrl(it) != null }
}

private fun httpGet(url: String, userAgent: String): String {
    val connection = URI(url).toURL().openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = true
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.setRequestProperty("User-Agent", userAgent)
        connection.setRequestProperty("Accept", "text/html,application/xhtml+xml")
        connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        val code = connection.responseCode
        if (code !in 200..299) throw java.io.IOException("HTTP $code")
        return connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
    } finally {
        connection.disconnect()
    }
}

/**
 * Extracts the caption of the post with the given [shortcode] from an Instagram HTML page, or null if none was found.
 *
 * Candidates are collected from meta tags, JSON-LD, JSON embedded in scripts and the DOM of the embed page, in this
 * order. Earlier sources are more reliably about the requested post: pages also embed other posts of the same author.
 * Each candidate is cleaned from Instagram's boilerplate. Within the first source yielding a caption, the longest
 * candidate wins, as some fields are truncated.
 */
internal fun extractCaption(html: String, shortcode: String? = null): String? {
    val document = Ksoup.parse(html)
    val sources = sequenceOf(
        { metaCandidates(document) },
        { jsonLdCandidates(document) },
        { embeddedJsonCandidates(html, shortcode) },
        { domCandidates(document) },
    )
    return sources.firstNotNullOfOrNull { source ->
        source()
            .map(::cleanCaption)
            .filter { it.isNotBlank() }
            .maxByOrNull { it.length }
    }
}

private val metaNames = listOf("og:description", "description", "twitter:description", "og:title", "twitter:title")

private fun metaCandidates(document: Document): List<String> =
    document.select("meta[content]")
        .filter { meta ->
            val name = meta.attr("property").ifBlank { meta.attr("name") }.lowercase()
            name in metaNames
        }
        .map { it.attr("content") }
        .filter { boilerplateRegex.containsMatchIn(it) || !looksLikeGenericMetaText(it) }

/**
 * Without a caption, Instagram's meta tags contain generic text like "Name (@user) • Instagram reel",
 * "62K likes, 443 comments - user on January 24, 2025" or "Instagram". Such text must not be taken as caption.
 */
private val genericMetaTextRegexes = listOf(
    Regex("""•\s*Instagram\b.{0,40}$"""),
    Regex("""^[\d.,]+[KkMm]?\s+\w+,\s*[\d.,]+[KkMm]?\s+\w+\s+-\s+"""),
    Regex("""^\s*Instagram\s*$"""),
)

private fun looksLikeGenericMetaText(text: String): Boolean =
    genericMetaTextRegexes.any { it.containsMatchIn(text) }

private val jsonLdKeys = setOf("articleBody", "caption", "description", "text")

private fun jsonLdCandidates(document: Document): List<String> {
    fun collect(element: JsonElement?, out: MutableList<String>) {
        when (element) {
            is JsonObject -> for ([key, value] in element.entrySet()) {
                if (key in jsonLdKeys && value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                    out += value.asString
                } else {
                    collect(value, out)
                }
            }

            is JsonArray -> element.forEach { collect(it, out) }
            else -> {}
        }
    }

    return buildList {
        for (script in document.select("script[type=application/ld+json]")) {
            try {
                collect(JsonParser.parseString(script.data()), this)
            } catch (_: Exception) {
                // Malformed JSON-LD, ignore.
            }
        }
    }
}

private const val JSON_STRING = """"((?:[^"\\]|\\.)*)""""
private val embeddedJsonRegexes = listOf(
    Regex(""""caption"\s*:\s*\{[^{}]*?"text"\s*:\s*$JSON_STRING"""),
    Regex(""""edge_media_to_caption"\s*:\s*\{\s*"edges"\s*:\s*\[\s*\{\s*"node"\s*:\s*\{[^{}]*?"text"\s*:\s*$JSON_STRING"""),
)

/**
 * Captions found in JSON embedded anywhere in the page. If [shortcode] is given, only captions of objects with that
 * shortcode are returned, i.e. the shortcode must appear after the caption but before the next caption.
 */
private fun embeddedJsonCandidates(html: String, shortcode: String?): List<String> =
    embeddedJsonRegexes.flatMap { regex ->
        val matches = regex.findAll(html).toList()
        matches.mapIndexedNotNull { i, match ->
            if (shortcode != null) {
                val windowEnd = matches.getOrNull(i + 1)?.range?.first ?: minOf(html.length, match.range.last + 5_000)
                if (!html.substring(match.range.last + 1, windowEnd).contains("\"$shortcode\"")) {
                    return@mapIndexedNotNull null
                }
            }
            try {
                JsonParser.parseString("\"${match.groupValues[1]}\"").asString
            } catch (_: Exception) {
                null
            }
        }
    }

private fun domCandidates(document: Document): List<String> =
    document.select(".Caption").map { element ->
        // The embed page puts the username before the caption.
        element.select(".CaptionUsername").remove()
        element.select(".CaptionComments").remove()
        element.wholeText()
    }

/**
 * Matches the boilerplate Instagram puts around captions in meta tags, e.g.
 * `62K likes, 443 comments - user on January 24, 2025: "caption".` or `Name on Instagram: "caption"`.
 * The prefix is a single line, ends with a colon and is followed by the quoted caption.
 */
private val boilerplateRegex = Regex("""^[^\n]{0,300}?:\s*["“]([\s\S]*?)["”]\s*\.?\s*$""")

internal fun cleanCaption(raw: String): String {
    val text = raw.replace("\r\n", "\n").trim()
    val caption = boilerplateRegex.find(text)?.groupValues?.get(1) ?: text
    return caption.trim()
}
