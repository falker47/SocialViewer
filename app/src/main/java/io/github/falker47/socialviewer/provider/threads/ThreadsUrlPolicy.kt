package io.github.falker47.socialviewer.provider.threads

object ThreadsUrlPolicy {
    private val allowedHosts = setOf(
        "threads.com",
        "www.threads.com",
        "threads.net",
        "www.threads.net",
    )

    fun supports(
        scheme: String?,
        host: String?,
        path: String?,
    ): Boolean = canonicalUrl(scheme, host, path) != null || shareUrl(scheme, host, path) != null

    /**
     * Threads "Share" short links (/share/<token>) redirect to the real post.
     * Returns a query-free URL to resolve, or null if it is not one.
     */
    fun shareUrl(
        scheme: String?,
        host: String?,
        path: String?,
    ): String? {
        if (!scheme.equals("https", ignoreCase = true)) return null
        if (host?.lowercase() !in allowedHosts) return null

        val segments = pathSegments(path)
        if (segments.size != 2 || !segments[0].equals("share", ignoreCase = true)) return null

        val token = segments[1]
        if (!isValidShortcode(token)) return null

        return "https://www.threads.com/share/$token/"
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

        return when {
            segments.size == 3 &&
                segments[0].startsWith("@") &&
                segments[1].equals("post", ignoreCase = true) -> {
                val username = segments[0].drop(1)
                val shortcode = segments[2]
                if (!isValidUsername(username) || !isValidShortcode(shortcode)) return null
                "https://www.threads.com/@$username/post/$shortcode/"
            }

            segments.size == 2 && segments[0].equals("t", ignoreCase = true) -> {
                val shortcode = segments[1]
                if (!isValidShortcode(shortcode)) return null
                "https://www.threads.com/t/$shortcode/"
            }

            else -> null
        }
    }

    private fun pathSegments(path: String?): List<String> =
        path
            ?.trim('/')
            ?.split('/')
            ?.filter { it.isNotBlank() }
            .orEmpty()

    private fun isValidUsername(value: String): Boolean =
        value.isNotBlank() &&
            value.all { char ->
                char.isLetterOrDigit() || char == '_' || char == '.'
            }

    private fun isValidShortcode(value: String): Boolean =
        value.isNotBlank() &&
            value.all { char ->
                char.isLetterOrDigit() || char == '_' || char == '-'
            }
}
