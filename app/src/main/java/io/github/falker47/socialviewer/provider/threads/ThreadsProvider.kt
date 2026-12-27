package io.github.falker47.socialviewer.provider.threads

import android.net.Uri
import io.github.falker47.socialviewer.domain.SocialContent
import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import io.github.falker47.socialviewer.provider.ProviderContentUnavailableException
import io.github.falker47.socialviewer.provider.SocialProvider
import io.github.falker47.socialviewer.provider.postDocument
import org.json.JSONObject
import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private const val THREADS_OEMBED_ENDPOINT = "https://graph.threads.com/oembed"
private const val THREADS_DOCUMENT_BASE_URL = "https://www.threads.com/"

// embed.js and the post iframe it builds from the permalink.
private val THREADS_EMBED_HOSTS = setOf("www.threads.com", "www.threads.net")

class ThreadsProvider(
    private val http: UrlConnectionHttpClient = UrlConnectionHttpClient(),
) : SocialProvider {
    override val id: String = "threads"
    override val displayName: String = "Threads"

    override fun supports(uri: Uri): Boolean =
        ThreadsUrlPolicy.supports(uri.scheme, uri.host, uri.path)

    override fun resolve(uri: Uri): SocialContent {
        val canonical = canonicalThreadsUrlFor(
            scheme = uri.scheme,
            host = uri.host,
            path = uri.path,
            http = http,
        )

        return resolveCanonicalThreads(
            canonicalUrl = canonical,
            http = http,
        )
    }
}

internal fun canonicalThreadsUrlFor(
    scheme: String?,
    host: String?,
    path: String?,
    http: UrlConnectionHttpClient,
): String {
    ThreadsUrlPolicy.canonicalUrl(scheme, host, path)?.let { return it }

    val shareUrl = ThreadsUrlPolicy.shareUrl(scheme, host, path)
        ?: error("URL Threads non supportata")

    // Only the bare share path is sent (no query); the landing page must be a public
    // post, otherwise (unknown token, login wall, profile, foreign host) it is unavailable.
    val landing = runCatching { URI(http.resolveFinalUrl(shareUrl)) }
        .getOrElse { error -> if (error is URISyntaxException) null else throw error }

    return landing?.let { ThreadsUrlPolicy.canonicalUrl(it.scheme, it.host, it.path) }
        ?: throw ProviderContentUnavailableException(
            providerName = "Threads",
            technicalDetail = "Il link di condivisione Threads non porta a un post pubblico",
        )
}

internal fun resolveCanonicalThreads(
    canonicalUrl: String,
    http: UrlConnectionHttpClient,
): SocialContent {
    val encodedUrl = URLEncoder.encode(canonicalUrl, StandardCharsets.UTF_8.name())
    val response = http.get("$THREADS_OEMBED_ENDPOINT?url=$encodedUrl")

    if (response.statusCode == 400 || response.statusCode == 404) {
        throw ProviderContentUnavailableException(
            providerName = "Threads",
            technicalDetail = "Threads oEmbed ha risposto HTTP ${response.statusCode}",
        )
    }
    if (response.statusCode !in 200..299) {
        error("Threads oEmbed ha risposto HTTP ${response.statusCode}")
    }

    val responseHost = runCatching {
        URI(response.finalUrl).host?.lowercase()
    }.getOrNull()
    require(responseHost == "graph.threads.com") {
        "Threads oEmbed ha reindirizzato fuori da Meta"
    }

    val json = JSONObject(response.body)
    val providerHtml = json.optString("html").takeIf { it.isNotBlank() }
        ?: error("Threads oEmbed non ha restituito markup incorporabile")

    return SocialContent(
        providerId = "threads",
        providerName = "Threads",
        canonicalUrl = canonicalUrl,
        title = json.optString("title").takeIf { it.isNotBlank() },
        authorName = json.optString("author_name").takeIf { it.isNotBlank() },
        documentBaseUrl = THREADS_DOCUMENT_BASE_URL,
        embedHtml = threadsDocument(providerHtml),
        embedHosts = THREADS_EMBED_HOSTS,
    )
}

internal fun threadsDocument(providerHtml: String): String = postDocument(
    head = """
        <style>
          .text-post-media {
            min-width: 0 !important;
            width: 100% !important;
            max-width: 540px !important;
            margin: 0 auto !important;
          }
        </style>
    """.trimIndent(),
    body = """<div id="embed">$providerHtml</div>""",
)
