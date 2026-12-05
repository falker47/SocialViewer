package io.github.falker47.socialviewer.ui

/**
 * Per-document state for [EmbedWebView]. Provider titles carry no document id, so a signal is
 * trusted only after the current document has started loading; anything earlier belongs to the
 * outgoing document and is dropped.
 */
internal class EmbedDocumentGate {
    sealed interface Action {
        data object Reveal : Action
        data class Report(val code: EmbedErrorCode) : Action
    }

    var currentKey: Int = Int.MIN_VALUE
        private set
    private var committedKey = Int.MIN_VALUE
    private var failedKey = Int.MIN_VALUE
    private var revealedKey = Int.MIN_VALUE

    /** A new document, or a reload of the same one, is about to be loaded. */
    fun begin(key: Int) {
        currentKey = key
        committedKey = Int.MIN_VALUE
        failedKey = Int.MIN_VALUE
        revealedKey = Int.MIN_VALUE
    }

    /** The current document has started loading (onPageStarted). */
    fun commit() {
        committedKey = currentKey
    }

    fun onSignal(signal: EmbedSignal): Action? {
        if (currentKey == Int.MIN_VALUE || committedKey != currentKey) return null
        return when (signal) {
            EmbedSignal.Ready -> Action.Reveal.takeIf { failedKey != currentKey }
            is EmbedSignal.Failed -> if (failedKey == currentKey) {
                null
            } else {
                failedKey = currentKey
                Action.Report(signal.code)
            }
        }
    }

    /**
     * One of the embed's own loads failed for lack of connectivity (onReceivedError). It counts
     * only until the embed is revealed: after that the provider's own UI owns the surface.
     */
    fun onLoadFailure(): Action? =
        if (revealedKey == currentKey) null else onSignal(EmbedSignal.Failed(EmbedErrorCode.TIMEOUT))

    /** Whether a reveal (fallback, page finished or Ready) is allowed for [key]. */
    fun mayReveal(key: Int): Boolean = key == currentKey && failedKey != key

    /** The WebView for [key] is now visible. */
    fun onRevealed(key: Int) {
        if (key == currentKey) revealedKey = key
    }
}
