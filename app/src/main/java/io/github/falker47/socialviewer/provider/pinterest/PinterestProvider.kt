package io.github.falker47.socialviewer.provider.pinterest

import android.net.Uri
import io.github.falker47.socialviewer.domain.SocialContent
import io.github.falker47.socialviewer.domain.StageKind
import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import io.github.falker47.socialviewer.provider.SocialProvider
import io.github.falker47.socialviewer.provider.embedTimeoutScript
import io.github.falker47.socialviewer.provider.postDocument
import org.json.JSONObject
import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private const val PINTEREST_DOCUMENT_BASE_URL = "https://www.pinterest.com/"
private const val PINTEREST_WIDGET_SCRIPT = "https://assets.pinterest.com/js/pinit.js"
private const val PINTEREST_OEMBED_ENDPOINT = "https://www.pinterest.com/oembed.json"

// pinit.js / pinit_main.js and the widget data API. Not log.pinterest.com (widget logging).
private val PINTEREST_EMBED_HOSTS = setOf("assets.pinterest.com", "widgets.pinterest.com")

class PinterestProvider(
    private val http: UrlConnectionHttpClient = UrlConnectionHttpClient(),
) : SocialProvider {
    override val id: String = "pinterest"
    override val displayName: String = "Pinterest"

    override fun supports(uri: Uri): Boolean =
        PinterestUrlPolicy.supports(uri.scheme, uri.host, uri.path)

    override fun unsupportedUrlError(uri: Uri): Exception? =
        if (PinterestUrlPolicy.recognizesService(uri.scheme, uri.host) && !supports(uri)) {
            PinterestPinRequiredException()
        } else {
            null
        }

    override fun resolve(uri: Uri): SocialContent {
        val canonical = canonicalPinterestUrlFor(
            scheme = uri.scheme,
            host = uri.host,
            path = uri.path,
            rawUrl = uri.toString(),
            http = http,
        )

        return resolveCanonicalPinterest(
            canonicalUrl = canonical,
            metadata = fetchPinterestMetadata(canonical, http),
        )
    }
}

internal fun canonicalPinterestUrlFor(
    scheme: String?,
    host: String?,
    path: String?,
    rawUrl: String,
    http: UrlConnectionHttpClient,
): String {
    PinterestUrlPolicy.canonicalPinUrl(scheme, host, path)?.let { return it }

    require(PinterestUrlPolicy.requiresRedirectResolution(scheme, host, path)) {
        "URL Pinterest non supportata"
    }

    val finalUrl = http.resolveFinalUrl(rawUrl)
    val finalUri = try {
        URI(finalUrl)
    } catch (_: URISyntaxException) {
        throw PinterestPinRequiredException()
    }

    return PinterestUrlPolicy.canonicalPinUrl(
        scheme = finalUri.scheme,
        host = finalUri.host,
        path = finalUri.path,
    ) ?: throw PinterestPinRequiredException()
}

internal data class PinterestMetadata(
    val title: String?,
    val authorName: String?,
)

/**
 * Best-effort title/author from Pinterest's public oEmbed endpoint.
 * The official widget still renders the Pin; any failure only drops the caption, except
 * Pinterest's own "Url was not found" answer, which means the Pin is unavailable: pinit.js
 * leaves such a Pin unrendered without calling its data-pin-error hook.
 */
internal fun fetchPinterestMetadata(
    canonicalUrl: String,
    http: UrlConnectionHttpClient,
): PinterestMetadata? {
    val response = runCatching {
        val encodedUrl = URLEncoder.encode(canonicalUrl, StandardCharsets.UTF_8.name())
        http.get("$PINTEREST_OEMBED_ENDPOINT?url=$encodedUrl")
    }.getOrNull() ?: return null

    val responseHost = runCatching { URI(response.finalUrl).host?.lowercase() }.getOrNull() ?: return null
    if (responseHost != "pinterest.com" && !responseHost.endsWith(".pinterest.com")) return null

    val json = runCatching { JSONObject(response.body) }.getOrNull()
    if (response.statusCode in setOf(400, 404) &&
        json?.optString("error")?.startsWith("Url was not found") == true
    ) {
        throw PinterestPinUnavailableException()
    }
    if (response.statusCode !in 200..299 || json == null) return null

    return PinterestMetadata(
        title = json.optString("title").trim().takeIf { it.isNotBlank() },
        authorName = json.optString("author_name").trim().takeIf { it.isNotBlank() },
    )
}

internal fun resolveCanonicalPinterest(
    canonicalUrl: String,
    metadata: PinterestMetadata? = null,
): SocialContent =
    SocialContent(
        providerId = "pinterest",
        providerName = "Pinterest",
        canonicalUrl = canonicalUrl,
        title = metadata?.title,
        authorName = metadata?.authorName,
        documentBaseUrl = PINTEREST_DOCUMENT_BASE_URL,
        embedHtml = pinterestDocument(canonicalUrl, metadata?.title),
        stage = StageKind.POST,
        awaitsReadySignal = true,
        embedHosts = PINTEREST_EMBED_HOSTS,
    )

private fun escapeHtml(value: String): String =
    buildString(value.length) {
        value.forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(char)
            }
        }
    }

// Only a rendered Pin counts: Pinterest uses no iframe, and for a Pin it cannot show pinit.js
// runs but renders nothing, which must not be revealed as a blank stage.
private const val PINTEREST_EMBED_PRODUCED = "document.querySelector('#embed > span')"

internal fun pinterestDocument(canonicalUrl: String, title: String? = null): String {
    val caption = title?.let { "<p id=\"caption\">${escapeHtml(it)}</p>" }.orEmpty()
    return postDocument(
        head = """
        <style>
          #embed > span {
            width: 100% !important;
            max-width: 100% !important;
            border-radius: 16px;
            overflow: hidden;
          }
          html[data-sv-theme="light"] #embed > span {
            box-shadow: 0 1px 3px rgba(0, 0, 0, 0.12), 0 4px 14px rgba(0, 0, 0, 0.08);
          }
          #caption {
            margin: 14px 4px 0;
            color: var(--sv-text);
            font-size: 15px;
            line-height: 1.4;
            display: -webkit-box;
            -webkit-line-clamp: 4;
            -webkit-box-orient: vertical;
            overflow: hidden;
            visibility: hidden;
          }
          #caption.ready { visibility: visible; }
        </style>
        <script>
          let pinterestResolved = false;

          function socialViewerPinterestRendered() {
            if (pinterestResolved) return;
            const pin = document.getElementById('social-viewer-pin');
            const embed = document.getElementById('embed');
            if (!pin || (embed && embed.children.length > 1)) {
              pinterestResolved = true;
              socialViewerFitViewport();
              const caption = document.getElementById('caption');
              if (caption) caption.classList.add('ready');
              svSignal('ready');
            }
          }

          function socialViewerPinterestError() {
            if (pinterestResolved) return;
            pinterestResolved = true;
            svSignal('error:unavailable');
          }

          window.addEventListener('DOMContentLoaded', function () {
            const embed = document.getElementById('embed');
            if (embed) {
              new MutationObserver(socialViewerPinterestRendered).observe(
                embed,
                { childList: true, subtree: true }
              );
            }
            socialViewerPinterestRendered();
          });
        </script>
        ${embedTimeoutScript(PINTEREST_EMBED_PRODUCED)}
        """.trimIndent(),
        body = """
        <div id="embed">
          <a
            id="social-viewer-pin"
            href="$canonicalUrl"
            data-pin-do="embedPin"
            data-pin-width="large"
          ></a>
        </div>
        $caption
        <script
          type="text/javascript"
          async
          defer
          data-pin-error="socialViewerPinterestError"
          src="$PINTEREST_WIDGET_SCRIPT"
        ></script>
        """.trimIndent(),
    )
}
