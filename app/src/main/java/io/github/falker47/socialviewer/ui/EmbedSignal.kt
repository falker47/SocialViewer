package io.github.falker47.socialviewer.ui

import io.github.falker47.socialviewer.provider.EMBED_THEME_TOKEN

internal enum class EmbedErrorCode { UNAVAILABLE, TIMEOUT, SCRIPT }

internal sealed interface EmbedSignal {
    data object Ready : EmbedSignal
    data class Failed(val code: EmbedErrorCode) : EmbedSignal
}

private const val SIGNAL_READY = "sv:ready"
private const val SIGNAL_ERROR_PREFIX = "sv:error:"

/** Provider documents report their state through document.title. */
internal fun parseEmbedSignal(title: String?): EmbedSignal? = when {
    title == SIGNAL_READY -> EmbedSignal.Ready
    title != null && title.startsWith(SIGNAL_ERROR_PREFIX) ->
        EmbedSignal.Failed(
            when (title.removePrefix(SIGNAL_ERROR_PREFIX)) {
                "unavailable" -> EmbedErrorCode.UNAVAILABLE
                "timeout" -> EmbedErrorCode.TIMEOUT
                else -> EmbedErrorCode.SCRIPT
            },
        )
    else -> null
}

internal fun themedEmbedHtml(html: String, darkTheme: Boolean): String =
    html.replace(EMBED_THEME_TOKEN, if (darkTheme) "dark" else "light")
