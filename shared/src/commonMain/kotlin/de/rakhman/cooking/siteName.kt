package de.rakhman.cooking

private val hostRegex = Regex("""^https?://(?:[^/?#@]*@)?(?:www\.)?([^/:?#]+)""", RegexOption.IGNORE_CASE)

/** The host of [url] without "www.", e.g. "example.com", or [url] itself if it isn't a web address. */
fun siteName(url: String): String =
    hostRegex.find(url.trim())?.groupValues?.get(1)?.lowercase() ?: url
