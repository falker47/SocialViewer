package io.github.falker47.socialviewer.provider

internal const val EMBED_THEME_TOKEN = "__SV_THEME__"

// onBackground of the light and dark schemes in ui/Branding.kt (both set explicitly there).
private const val SV_TEXT_LIGHT = "#181C1B"
private const val SV_TEXT_DARK = "#DDE5E2"

/**
 * Inline script defining `window.svSignal(state)`. The native side reads `document.title`,
 * so the first call wins and later calls are ignored.
 */
internal fun embedSignalScript(): String = """
    <script>
      (function () {
        var signalled = false;
        window.svSignal = function (state) {
          if (signalled) return;
          signalled = true;
          document.title = 'sv:' + state;
        };
      })();
    </script>
""".trimIndent()

/**
 * How long a signalling document waits for its embed, from DOMContentLoaded. It stays well
 * below EmbedWebView's 13 s fallback reveal, so the failure is reported before that reveal.
 */
internal const val EMBED_DOCUMENT_TIMEOUT_MS = 10_000

/**
 * Reports `error:timeout` when the document has not signalled in time. svSignal keeps the
 * first call, so this is a no-op after `ready` or another error.
 */
internal fun embedTimeoutScript(): String = """
    <script>
      window.addEventListener('DOMContentLoaded', function () {
        window.setTimeout(function () { svSignal('error:timeout'); }, $EMBED_DOCUMENT_TIMEOUT_MS);
      });
    </script>
""".trimIndent()

/**
 * Shared themed, transparent shell for POST providers. Loading, errors and the background
 * are native; the document only renders the embed centred in a card.
 */
internal fun postDocument(head: String, body: String, cardShadow: Boolean = true): String {
    val cardClass = if (cardShadow) " class=\"sv-shadow\"" else ""
    return """
    <!doctype html>
    <html data-sv-theme="$EMBED_THEME_TOKEN">
      <head>
        <meta charset="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1" />
        <style>
          * { box-sizing: border-box; }
          html[data-sv-theme="light"] { --sv-text: $SV_TEXT_LIGHT; }
          html[data-sv-theme="dark"] { --sv-text: $SV_TEXT_DARK; }
          html, body {
            margin: 0;
            width: 100%;
            background: transparent;
            color: var(--sv-text);
            font-family: sans-serif;
          }
          html { height: 100%; }
          body {
            display: flex;
            flex-direction: column;
            justify-content: center;
            align-items: center;
            min-height: 100%;
            padding: 16px 16px 24px;
            overflow-x: hidden;
          }
          #sv-card {
            width: 100%;
            max-width: 560px;
            border-radius: 12px;
          }
          html[data-sv-theme="light"] #sv-card.sv-shadow {
            box-shadow: 0 1px 3px rgba(0, 0, 0, 0.12), 0 4px 14px rgba(0, 0, 0, 0.08);
          }
          #embed {
            width: 100%;
            display: flex;
            justify-content: center;
          }
        </style>
        $head
        ${embedSignalScript()}
        <script>
          // Android WebView can keep the CSS viewport at 0px when the view is laid out
          // after the document; innerHeight is reliable, so center against it.
          function socialViewerFitViewport() {
            if (document.body && window.innerHeight > 0) {
              document.body.style.minHeight = window.innerHeight + 'px';
            }
          }
          window.addEventListener('resize', socialViewerFitViewport);
          window.addEventListener('DOMContentLoaded', socialViewerFitViewport);
        </script>
      </head>
      <body>
        <div id="sv-card"$cardClass>
          $body
        </div>
      </body>
    </html>
    """.trimIndent()
}
