package io.github.falker47.socialviewer.provider.bluesky

import android.net.Uri
import io.github.falker47.socialviewer.domain.SocialContent
import io.github.falker47.socialviewer.domain.StageKind
import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import io.github.falker47.socialviewer.provider.ProviderContentUnavailableException
import io.github.falker47.socialviewer.provider.SocialProvider
import io.github.falker47.socialviewer.provider.EMBED_THEME_TOKEN
import io.github.falker47.socialviewer.provider.embedTimeoutScript
import io.github.falker47.socialviewer.provider.postDocument
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private const val BLUESKY_OEMBED_ENDPOINT = "https://embed.bsky.app/oembed"
private const val BLUESKY_DOCUMENT_BASE_URL = "https://bsky.app/"
private val BLUESKY_OEMBED_HOSTS = setOf("embed.bsky.app")

// embed.js and the embed iframe, plus the public API the iframe reads the post from.
private val BLUESKY_EMBED_HOSTS = setOf("embed.bsky.app", "public.api.bsky.app")

// Ready after the embed iframe has loaded when its height message never arrives.
private const val BLUESKY_LOAD_FALLBACK_MS = 3_000

class BlueskyProvider(
    private val http: UrlConnectionHttpClient = UrlConnectionHttpClient(),
) : SocialProvider {
    override val id: String = "bluesky"
    override val displayName: String = "Bluesky"

    override fun supports(uri: Uri): Boolean =
        BlueskyUrlPolicy.supports(uri.scheme, uri.host, uri.path)

    override fun resolve(uri: Uri): SocialContent {
        val canonical = BlueskyUrlPolicy.canonicalPostUrl(
            scheme = uri.scheme,
            host = uri.host,
            path = uri.path,
        ) ?: throw IllegalArgumentException("URL Bluesky non supportata")

        return resolveCanonicalBluesky(
            canonicalUrl = canonical,
            http = http,
        )
    }
}

internal fun resolveCanonicalBluesky(
    canonicalUrl: String,
    http: UrlConnectionHttpClient,
): SocialContent {
    val encodedUrl = URLEncoder.encode(canonicalUrl, StandardCharsets.UTF_8.name())
    val response = http.get(
        "$BLUESKY_OEMBED_ENDPOINT?url=$encodedUrl&format=json&maxwidth=550",
    )

    if (response.statusCode in setOf(400, 403, 404, 410, 422)) {
        throw ProviderContentUnavailableException(
            providerName = "Bluesky",
            technicalDetail = "Bluesky oEmbed ha risposto HTTP ${response.statusCode}",
        )
    }
    if (response.statusCode !in 200..299) {
        error("Bluesky oEmbed ha risposto HTTP ${response.statusCode}")
    }

    val responseHost = runCatching {
        URI(response.finalUrl).host?.lowercase()
    }.getOrNull()
    require(responseHost in BLUESKY_OEMBED_HOSTS) {
        "Bluesky oEmbed ha reindirizzato fuori da embed.bsky.app"
    }

    val json = JSONObject(response.body)
    val returnedType = json.optString("type")
    require(returnedType.isBlank() || returnedType.equals("rich", ignoreCase = true)) {
        "Bluesky oEmbed ha restituito un tipo inatteso"
    }

    val returnedProvider = json.optString("provider_name")
    require(
        returnedProvider.isBlank() ||
            returnedProvider.equals("Bluesky Social", ignoreCase = true) ||
            returnedProvider.equals("Bluesky", ignoreCase = true),
    ) {
        "Bluesky oEmbed ha restituito un provider inatteso"
    }

    val providerHtml = json.optString("html").takeIf { it.isNotBlank() }
        ?: error("Bluesky oEmbed non ha restituito markup incorporabile")

    return SocialContent(
        providerId = "bluesky",
        providerName = "Bluesky",
        canonicalUrl = canonicalUrl,
        title = null,
        authorName = json.optString("author_name")
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) },
        documentBaseUrl = BLUESKY_DOCUMENT_BASE_URL,
        embedHtml = blueskyDocument(providerHtml),
        stage = StageKind.POST,
        awaitsReadySignal = true,
        embedHosts = BLUESKY_EMBED_HOSTS,
    )
}

internal fun blueskyDocument(providerHtml: String): String {
    val themed = providerHtml.replaceFirst(
        "<blockquote",
        "<blockquote data-bluesky-embed-color-mode=\"$EMBED_THEME_TOKEN\"",
    )
    return postDocument(
        head = """
            <script>
              // Bluesky's embed has no documented render event. Its iframe posts its height (the
              // message embed.js resizes it with) once the post has rendered, or its own "Post not
              // found" card when offline; the native check sees that connectivity error first.
              function socialViewerBlueskyReady() {
                if (navigator.onLine === false) { svSignal('error:timeout'); return; }
                svSignal('ready');
              }
              window.addEventListener('message', function (event) {
                if (event.origin === 'https://embed.bsky.app' && event.data && event.data.height) {
                  socialViewerBlueskyReady();
                }
              });
              window.addEventListener('offline', function () { svSignal('error:timeout'); });
              window.addEventListener('DOMContentLoaded', function () {
                if (navigator.onLine === false) svSignal('error:timeout');
              });
            </script>
            ${embedTimeoutScript()}
        """.trimIndent(),
        body = """
            <div id="embed">$themed</div>
            <script>
              // Late fallback after the iframe has loaded, in case the height message changes.
              (function () {
                const embed = document.getElementById('embed');
                let watched = false;
                function watch() {
                  const iframe = !watched && embed.querySelector('iframe');
                  if (!iframe) return;
                  watched = true;
                  iframe.addEventListener('load', function () {
                    window.setTimeout(socialViewerBlueskyReady, $BLUESKY_LOAD_FALLBACK_MS);
                  });
                }
                new MutationObserver(watch).observe(embed, { childList: true, subtree: true });
                watch();
              })();
            </script>
        """.trimIndent(),
        cardShadow = false,
    )
}
