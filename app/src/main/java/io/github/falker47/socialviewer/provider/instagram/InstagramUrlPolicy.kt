package io.github.falker47.socialviewer.provider.instagram

object InstagramUrlPolicy {
    private val allowedHosts = setOf(
        "instagram.com",
        "www.instagram.com",
    )

    private val supportedKinds = setOf("p", "reel")

    fun supports(
        scheme: String?,
        host: String?,
        path: String?,
    ): Boolean = canonicalUrl(scheme, host, path) != null || shareUrl(scheme, host, path) != null

    /**
     * Instagram "Share" short links (/share/<token> or /share/<p|reel>/<token>) redirect to
     * the real post/Reel. Returns a query-free URL to resolve, or null if it is not one.
     */
    fun shareUrl(
        scheme: String?,
        host: String?,
        path: String?,
    ): String? {
        if (!scheme.equals("https", ignoreCase = true)) return null
        if (host?.lowercase() !in allowedHosts) return null

        val segments = pathSegments(path)
        if (segments.firstOrNull()?.lowercase() != "share") return null

        val rest = when (segments.size) {
            2 -> listOf(segments[1])
            3 -> segments[1].lowercase().takeIf { it in supportedKinds }
                ?.let { kind -> listOf(kind, segments[2]) }
            else -> null
        } ?: return null
        if (!isValidShortcode(rest.last())) return null

        return "https://www.instagram.com/share/${rest.joinToString("/")}/"
    }

    fun canonicalUrl(
        scheme: String?,
        host: String?,
        path: String?,
    ): String? {
        if (!scheme.equals("https", ignoreCase = true)) return null

        val normalizedHost = host?.lowercase() ?: return null
        if (normalizedHost !in allowedHosts) return null

        val segments = pathSegments(path)

        if (segments.size != 2) return null

        val kind = segments[0].lowercase()
        val shortcode = segments[1]
        if (kind !in supportedKinds) return null
        if (!isValidShortcode(shortcode)) return null

        return "https://www.instagram.com/$kind/$shortcode/"
    }

    /**
     * First-party mobile web path observed after Instagram's "Continue on web" action.
     * This query flag is undocumented; use only for an explicit external-browser fallback.
     * Require a canonical Reel permalink to avoid leaking arbitrary input/query data.
     */
    fun mobileWebReelUrl(permalink: String): String? {
        val parsed = runCatching { java.net.URI(permalink) }.getOrNull() ?: return null
        if (parsed.rawQuery != null || parsed.rawFragment != null) return null

        val canonical = canonicalUrl(parsed.scheme, parsed.host, parsed.path) ?: return null
        if (permalink != canonical || !canonical.startsWith("https://www.instagram.com/reel/")) {
            return null
        }

        return "$canonical?l=1"
    }

    /**
     * QA-only boundary for the official first-party mobile Reel page.
     * Never allow following its links to profiles, feeds, login or other Reels.
     */
    fun allowsInAppReelNavigation(allowedWebUrl: String, destinationUrl: String): Boolean {
        val canonical = allowedWebUrl.removeSuffix("?l=1")
        if (mobileWebReelUrl(canonical) != allowedWebUrl) return false
        return destinationUrl == allowedWebUrl || destinationUrl == canonical
    }

    private fun pathSegments(path: String?): List<String> =
        path
            ?.trim('/')
            ?.split('/')
            ?.filter { it.isNotBlank() }
            .orEmpty()

    private fun isValidShortcode(value: String): Boolean =
        value.isNotBlank() &&
            value.all { char ->
                char.isLetterOrDigit() || char == '_' || char == '-'
            }
}
