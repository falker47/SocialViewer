package io.github.falker47.socialviewer.provider.pinterest

import android.net.Uri
import io.github.falker47.socialviewer.domain.SocialContent
import io.github.falker47.socialviewer.domain.StageKind
import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import io.github.falker47.socialviewer.provider.SocialProvider
import org.json.JSONObject
import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private const val PINTEREST_DOCUMENT_BASE_URL = "https://www.pinterest.com/"
private const val PINTEREST_WIDGET_SCRIPT = "https://assets.pinterest.com/js/pinit.js"
private const val PINTEREST_OEMBED_ENDPOINT = "https://www.pinterest.com/oembed.json"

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
 * The official widget still renders the Pin; any failure only drops the caption.
 */
internal fun fetchPinterestMetadata(
    canonicalUrl: String,
    http: UrlConnectionHttpClient,
): PinterestMetadata? = runCatching {
    val encodedUrl = URLEncoder.encode(canonicalUrl, StandardCharsets.UTF_8.name())
    val response = http.get("$PINTEREST_OEMBED_ENDPOINT?url=$encodedUrl")
    if (response.statusCode !in 200..299) return null

    val responseHost = URI(response.finalUrl).host?.lowercase() ?: return null
    if (responseHost != "pinterest.com" && !responseHost.endsWith(".pinterest.com")) return null

    val json = JSONObject(response.body)
    PinterestMetadata(
        title = json.optString("title").trim().takeIf { it.isNotBlank() },
        authorName = json.optString("author_name").trim().takeIf { it.isNotBlank() },
    )
}.getOrNull()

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

internal fun pinterestDocument(canonicalUrl: String, title: String? = null): String {
    val caption = title?.let { "<p id=\"caption\">${escapeHtml(it)}</p>" }.orEmpty()
    return """
    <!doctype html>
    <html>
      <head>
        <meta charset="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1" />
        <style>
          * { box-sizing: border-box; }
          html, body {
            margin: 0;
            width: 100%;
            background: #000;
            color: #fff;
            font-family: sans-serif;
          }
          html { height: 100%; }
          body {
            display: flex;
            flex-direction: column;
            justify-content: center;
            align-items: center;
            min-height: 100%;
            padding: 16px 12px 24px;
            overflow-x: hidden;
          }
          #pin {
            width: 100%;
            max-width: 560px;
            margin: 0 auto;
          }
          #embed {
            width: 100%;
            display: flex;
            justify-content: center;
          }
          #embed > span {
            width: 100% !important;
            max-width: 100% !important;
            border-radius: 16px;
            overflow: hidden;
          }
          #caption {
            margin: 14px 4px 0;
            color: rgba(255, 255, 255, 0.86);
            font-size: 15px;
            line-height: 1.4;
            display: -webkit-box;
            -webkit-line-clamp: 4;
            -webkit-box-orient: vertical;
            overflow: hidden;
            visibility: hidden;
          }
          #caption.ready { visibility: visible; }
          #status {
            position: fixed;
            inset: 0;
            display: flex;
            align-items: center;
            justify-content: center;
            padding: 24px;
            text-align: center;
            background: #000;
            color: #fff;
            font-size: 16px;
            line-height: 1.4;
          }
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
              const status = document.getElementById('status');
              if (status) status.style.display = 'none';
              const caption = document.getElementById('caption');
              if (caption) caption.classList.add('ready');
            }
          }

          function socialViewerPinterestError() {
            if (pinterestResolved) return;
            pinterestResolved = true;
            const status = document.getElementById('status');
            if (status) {
              status.textContent = 'Questo Pin Pinterest non è disponibile.';
              status.style.display = 'flex';
            }
          }

          // Android WebView can keep the CSS viewport at 0px when the view is laid out
          // after the document; innerHeight is reliable, so center against it.
          function socialViewerFitViewport() {
            if (document.body && window.innerHeight > 0) {
              document.body.style.minHeight = window.innerHeight + 'px';
            }
          }
          window.addEventListener('resize', socialViewerFitViewport);

          window.addEventListener('DOMContentLoaded', function () {
            socialViewerFitViewport();
            const embed = document.getElementById('embed');
            if (embed) {
              new MutationObserver(socialViewerPinterestRendered).observe(
                embed,
                { childList: true, subtree: true }
              );
            }

            window.setTimeout(function () {
              socialViewerPinterestRendered();
              if (!pinterestResolved) socialViewerPinterestError();
            }, 10000);
          });
        </script>
      </head>
      <body>
        <div id="pin">
          <div id="embed">
            <a
              id="social-viewer-pin"
              href="$canonicalUrl"
              data-pin-do="embedPin"
              data-pin-width="large"
            ></a>
          </div>
          $caption
        </div>
        <div id="status">Caricamento Pin…</div>
        <script
          type="text/javascript"
          async
          defer
          data-pin-error="socialViewerPinterestError"
          src="$PINTEREST_WIDGET_SCRIPT"
        ></script>
      </body>
    </html>
    """.trimIndent()
}
