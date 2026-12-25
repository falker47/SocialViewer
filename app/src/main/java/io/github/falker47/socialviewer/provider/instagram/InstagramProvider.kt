package io.github.falker47.socialviewer.provider.instagram

import android.net.Uri
import io.github.falker47.socialviewer.domain.SocialContent
import io.github.falker47.socialviewer.domain.StageKind
import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import io.github.falker47.socialviewer.provider.ProviderContentUnavailableException
import io.github.falker47.socialviewer.provider.ProviderNotEmbeddableException
import io.github.falker47.socialviewer.provider.SocialProvider
import io.github.falker47.socialviewer.provider.postDocument
import org.json.JSONException
import org.json.JSONObject
import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private const val INSTAGRAM_OEMBED_ENDPOINT =
    "https://graph.facebook.com/v25.0/instagram_oembed"
private const val INSTAGRAM_DOCUMENT_BASE_URL = "https://www.instagram.com/"

// Meta words this error as "The requested media is private", but it also returns it for
// public media that cannot be embedded. Missing media has its own subcode (2207045).
private const val OEMBED_NOT_EMBEDDABLE_SUBCODE = 2207046

// embed.js and the post iframe it builds from the permalink.
private val INSTAGRAM_EMBED_HOSTS = setOf("www.instagram.com")

class InstagramProvider(
    private val http: UrlConnectionHttpClient = UrlConnectionHttpClient(),
    /** True when this build renders Reels with Instagram's own page instead of the oEmbed markup. */
    private val reelPageEnabled: Boolean = false,
) : SocialProvider {
    override val id: String = "instagram"
    override val displayName: String = "Instagram"

    override fun supports(uri: Uri): Boolean =
        InstagramUrlPolicy.supports(uri.scheme, uri.host, uri.path)

    override fun expectedStage(uri: Uri): StageKind =
        if (uri.pathSegments.firstOrNull() in setOf("reel", "reels")) StageKind.VIDEO else StageKind.POST

    override fun resolve(uri: Uri): SocialContent {
        val canonical = canonicalInstagramUrlFor(
            scheme = uri.scheme,
            host = uri.host,
            path = uri.path,
            http = http,
        )

        return resolveCanonicalInstagram(
            canonicalUrl = canonical,
            http = http,
            reelPageEnabled = reelPageEnabled,
        )
    }
}

internal fun canonicalInstagramUrlFor(
    scheme: String?,
    host: String?,
    path: String?,
    http: UrlConnectionHttpClient,
): String {
    InstagramUrlPolicy.canonicalUrl(scheme, host, path)?.let { return it }

    val shareUrl = InstagramUrlPolicy.shareUrl(scheme, host, path)
        ?: error("URL Instagram non supportata")

    // Only the bare share path is sent (no query); the landing page must be a public
    // post/Reel, otherwise (login wall, profile, foreign host) it is treated as unavailable.
    val landing = runCatching { URI(http.resolveFinalUrl(shareUrl)) }
        .getOrElse { error -> if (error is URISyntaxException) null else throw error }

    return landing?.let { InstagramUrlPolicy.canonicalUrl(it.scheme, it.host, it.path) }
        ?: throw ProviderContentUnavailableException(
            providerName = "Instagram",
            technicalDetail = "Il link di condivisione Instagram non porta a un post o Reel pubblico",
        )
}

internal fun resolveCanonicalInstagram(
    canonicalUrl: String,
    http: UrlConnectionHttpClient,
    reelPageEnabled: Boolean = false,
): SocialContent {
    val isReel = InstagramUrlPolicy.mobileWebReelUrl(canonicalUrl) != null
    val encodedUrl = URLEncoder.encode(canonicalUrl, StandardCharsets.UTF_8.name())
    val response = http.get("$INSTAGRAM_OEMBED_ENDPOINT?url=$encodedUrl")

    if (response.statusCode == 400 && isNotEmbeddableError(response.body)) {
        // The Reel page does not need oEmbed, and Instagram still enforces its own access
        // rules there for a signed-out visitor. Posts have only the embed, so they stop here.
        if (isReel && reelPageEnabled) return reelPageContent(canonicalUrl)
        throw ProviderNotEmbeddableException(
            providerName = "Instagram",
            technicalDetail = "Instagram oEmbed non consente di incorporare il contenuto",
        )
    }
    if (response.statusCode == 400 || response.statusCode == 404) {
        throw ProviderContentUnavailableException(
            providerName = "Instagram",
            technicalDetail = "Instagram oEmbed ha risposto HTTP ${response.statusCode}",
        )
    }
    if (response.statusCode !in 200..299) {
        error("Instagram oEmbed ha risposto HTTP ${response.statusCode}")
    }

    val responseHost = runCatching {
        URI(response.finalUrl).host?.lowercase()
    }.getOrNull()
    require(responseHost == "graph.facebook.com") {
        "Instagram oEmbed ha reindirizzato fuori da Meta"
    }

    val json = JSONObject(response.body)
    val providerHtml = json.optString("html").takeIf { it.isNotBlank() }
        ?: error("Instagram oEmbed non ha restituito markup incorporabile")

    return SocialContent(
        providerId = "instagram",
        providerName = "Instagram",
        canonicalUrl = canonicalUrl,
        title = json.optString("title").takeIf { it.isNotBlank() },
        authorName = json.optString("author_name").takeIf { it.isNotBlank() },
        documentBaseUrl = INSTAGRAM_DOCUMENT_BASE_URL,
        embedHtml = instagramDocument(providerHtml),
        stage = if (isReel) StageKind.VIDEO else StageKind.POST,
        thumbnailUrl = json.optString("thumbnail_url").takeIf { it.isNotBlank() },
        embedHosts = INSTAGRAM_EMBED_HOSTS,
    )
}

private fun isNotEmbeddableError(body: String): Boolean = try {
    JSONObject(body).optJSONObject("error")?.optInt("error_subcode") == OEMBED_NOT_EMBEDDABLE_SUBCODE
} catch (_: JSONException) {
    false
}

/** A Reel without oEmbed metadata or markup: only the first-party Reel page can render it. */
private fun reelPageContent(canonicalUrl: String) = SocialContent(
    providerId = "instagram",
    providerName = "Instagram",
    canonicalUrl = canonicalUrl,
    title = null,
    authorName = null,
    documentBaseUrl = INSTAGRAM_DOCUMENT_BASE_URL,
    embedHtml = "",
    stage = StageKind.VIDEO,
    embedHosts = INSTAGRAM_EMBED_HOSTS,
)

internal fun instagramDocument(providerHtml: String): String = postDocument(
    head = """
        <style>
          .instagram-media {
            min-width: 0 !important;
            width: 100% !important;
            max-width: 540px !important;
            margin: 0 auto !important;
          }
        </style>
    """.trimIndent(),
    body = """<div id="embed">$providerHtml</div>""",
)
