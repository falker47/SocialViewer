package io.github.falker47.socialviewer.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

private const val EMBED_REVEAL_DELAY_MS = 220L
internal const val EMBED_REVEAL_FALLBACK_MS = 13_000L
private const val COOKIE_POLL_INTERVAL_MS = 200L

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun EmbedWebView(
    html: String,
    baseUrl: String,
    reloadOnCookieName: String? = null,
    darkTheme: Boolean = false,
    transparentBackground: Boolean = false,
    awaitsReadySignal: Boolean = false,
    embedHosts: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
    onContentReady: () -> Unit = {},
    onEmbedFailed: (EmbedErrorCode) -> Unit = {},
    // A document (re)starts in this WebView: new content, a theme change or the cookie reload.
    onDocumentStarted: () -> Unit = {},
) {
    val context = LocalContext.current
    val webViewHolder = remember { arrayOfNulls<WebView>(1) }
    val currentOnContentReady = rememberUpdatedState(onContentReady)
    val currentOnEmbedFailed = rememberUpdatedState(onEmbedFailed)
    val currentOnDocumentStarted = rememberUpdatedState(onDocumentStarted)
    val currentAwaitsReadySignal = rememberUpdatedState(awaitsReadySignal)
    val currentEmbedHosts = rememberUpdatedState(embedHosts)
    val gate = remember { EmbedDocumentGate() }
    val currentReloadOnCookieName = rememberUpdatedState(reloadOnCookieName)
    val cookieWatcher = remember { arrayOfNulls<Runnable>(1) }
    val cookieReloadedDocumentKey = remember { intArrayOf(Int.MIN_VALUE) }

    fun revealIfCurrent(view: WebView, documentKey: Int) {
        if (view.tag != documentKey || view.alpha != 0f) return
        // A reported failure keeps the WebView hidden: the native error covers the stage.
        if (!gate.mayReveal(documentKey)) return

        view.alpha = 1f
        view.isEnabled = true
        gate.onRevealed(documentKey)
        currentOnContentReady.value.invoke()
    }

    fun dispatch(view: WebView, action: EmbedDocumentGate.Action?) {
        when (action) {
            EmbedDocumentGate.Action.Reveal -> revealIfCurrent(view, gate.currentKey)
            is EmbedDocumentGate.Action.Report -> currentOnEmbedFailed.value.invoke(action.code)
            null -> Unit
        }
    }

    val fullscreenController = remember(context) {
        EmbedFullscreenController(context) { view, signal ->
            // Titles carry no document id: the gate drops signals from an outgoing document.
            if (view.tag == gate.currentKey) dispatch(view, gate.onSignal(signal))
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            WebView(viewContext).apply {
                webViewHolder[0] = this
                webChromeClient = fullscreenController
                alpha = 0f
                isEnabled = false
                setBackgroundColor(
                    if (transparentBackground) android.graphics.Color.TRANSPARENT else android.graphics.Color.BLACK,
                )

                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.mediaPlaybackRequiresUserGesture = true
                settings.setSupportMultipleWindows(false)
                settings.cacheMode = WebSettings.LOAD_DEFAULT

                val currentWebView = this
                CookieManager.getInstance().apply {
                    // Provider consent choices are allowed to persist locally so the user is
                    // not asked again for every single shared item.
                    setAcceptCookie(true)
                    setAcceptThirdPartyCookies(currentWebView, false)
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        // Keep the embed as a player, not as a gateway into the social network.
                        return request.isForMainFrame
                    }

                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        if (view.tag == gate.currentKey) gate.commit()
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError,
                    ) {
                        super.onReceivedError(view, request, error)
                        // Offline, the provider script, iframe or player shows a Chromium or
                        // provider error page that would otherwise be revealed as the embed.
                        if (view.tag != gate.currentKey) return
                        if (!isEmbedLoadFailure(request.url.host, error.errorCode, currentEmbedHosts.value)) return
                        dispatch(view, gate.onLoadFailure())
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        super.onPageFinished(view, url)
                        val documentKey = view.tag as? Int ?: return
                        if (currentAwaitsReadySignal.value) return

                        // onPageFinished means the provider document completed, but oEmbed/widget
                        // scripts can still be committing their final transformed frame. Wait for a
                        // visual-state callback plus a short quiet window before exposing the WebView.
                        view.postVisualStateCallback(
                            documentKey.toLong(),
                            object : WebView.VisualStateCallback() {
                                override fun onComplete(requestId: Long) {
                                    view.postDelayed(
                                        { revealIfCurrent(view, documentKey) },
                                        EMBED_REVEAL_DELAY_MS,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        },
        update = { view ->
            val themedHtml = themedEmbedHtml(html, darkTheme)
            val documentKey = 31 * baseUrl.hashCode() + themedHtml.hashCode()
            if (view.tag != documentKey) {
                gate.begin(documentKey)
                currentOnDocumentStarted.value.invoke()
                fullscreenController.onHideCustomView()
                cookieWatcher[0]?.let(view::removeCallbacks)
                cookieWatcher[0] = null
                cookieReloadedDocumentKey[0] = Int.MIN_VALUE

                view.tag = documentKey
                view.alpha = 0f
                view.isEnabled = false
                view.loadDataWithBaseURL(
                    baseUrl,
                    themedHtml,
                    "text/html",
                    "UTF-8",
                    null,
                )

                val consentCookieName = currentReloadOnCookieName.value
                if (
                    !consentCookieName.isNullOrBlank() &&
                    !cookieHeaderContains(
                        CookieManager.getInstance().getCookie(baseUrl),
                        consentCookieName,
                    )
                ) {
                    val watcher = object : Runnable {
                        override fun run() {
                            if (view.tag != documentKey) return

                            val cookieNowPresent = cookieHeaderContains(
                                CookieManager.getInstance().getCookie(baseUrl),
                                consentCookieName,
                            )
                            if (cookieNowPresent) {
                                if (cookieReloadedDocumentKey[0] == documentKey) return

                                cookieReloadedDocumentKey[0] = documentKey
                                cookieWatcher[0] = null
                                CookieManager.getInstance().flush()

                                // TikTok's first player can remain stuck in PLAYBACK_ERROR 3001
                                // even after its own consent choice is saved. Rebuild the same
                                // document once, now with that first-party consent cookie present.
                                fullscreenController.onHideCustomView()
                                gate.begin(documentKey)
                                currentOnDocumentStarted.value.invoke()
                                view.alpha = 0f
                                view.isEnabled = false
                                view.loadDataWithBaseURL(
                                    baseUrl,
                                    themedHtml,
                                    "text/html",
                                    "UTF-8",
                                    null,
                                )
                                view.postDelayed(
                                    { revealIfCurrent(view, documentKey) },
                                    EMBED_REVEAL_FALLBACK_MS,
                                )
                                return
                            }

                            view.postDelayed(this, COOKIE_POLL_INTERVAL_MS)
                        }
                    }
                    cookieWatcher[0] = watcher
                    view.postDelayed(watcher, COOKIE_POLL_INTERVAL_MS)
                }

                // Safety fallback: when neither a signal nor onPageFinished arrives, reveal the
                // provider's own UI rather than leave the native loader stuck. X, Bluesky and
                // Pinterest decide at EMBED_DOCUMENT_TIMEOUT_MS, before this fires: ready when
                // their embed was produced, error:timeout when it was not (ruling R11).
                view.postDelayed(
                    { revealIfCurrent(view, documentKey) },
                    EMBED_REVEAL_FALLBACK_MS,
                )
            }
        },
    )

    DisposableEffect(fullscreenController) {
        onDispose {
            fullscreenController.close()
            val webView = webViewHolder[0]
            cookieWatcher[0]?.let { watcher ->
                webView?.removeCallbacks(watcher)
            }
            cookieWatcher[0] = null

            // Persist provider preferences (including cookie consent) but discard the
            // transient browsing surface itself. We intentionally do not clear cookies,
            // WebStorage, or cache here; clearing them caused TikTok's consent banner to
            // reappear on every item.
            CookieManager.getInstance().flush()
            webView?.apply {
                tag = null
                alpha = 0f
                isEnabled = false
                stopLoading()
                clearHistory()
                loadUrl("about:blank")
                removeAllViews()
                destroy()
            }
            webViewHolder[0] = null
        }
    }
}
