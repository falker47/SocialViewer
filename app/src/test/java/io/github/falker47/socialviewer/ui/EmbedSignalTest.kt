package io.github.falker47.socialviewer.ui

import android.webkit.WebViewClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbedSignalTest {
    @Test fun parsesReadyAndKnownErrors() {
        assertEquals(EmbedSignal.Ready, parseEmbedSignal("sv:ready"))
        assertEquals(EmbedSignal.Failed(EmbedErrorCode.UNAVAILABLE), parseEmbedSignal("sv:error:unavailable"))
        assertEquals(EmbedSignal.Failed(EmbedErrorCode.TIMEOUT), parseEmbedSignal("sv:error:timeout"))
        assertEquals(EmbedSignal.Failed(EmbedErrorCode.SCRIPT), parseEmbedSignal("sv:error:script"))
    }

    @Test fun unknownErrorCodeIsGenericFailure() {
        assertEquals(EmbedSignal.Failed(EmbedErrorCode.SCRIPT), parseEmbedSignal("sv:error:bogus"))
        assertEquals(EmbedSignal.Failed(EmbedErrorCode.SCRIPT), parseEmbedSignal("sv:error:"))
    }

    @Test fun nonSignalTitlesAreIgnored() {
        listOf(null, "", "X", "about:blank", "https://x.com/", "sv:", "sv:readyish", " sv:ready")
            .forEach { assertNull(it, parseEmbedSignal(it)) }
    }

    @Test fun connectivityErrorOnAnEmbedHostIsALoadFailure() {
        val hosts = setOf("platform.x.com", "platform.twitter.com")
        listOf(WebViewClient.ERROR_HOST_LOOKUP, WebViewClient.ERROR_CONNECT, WebViewClient.ERROR_TIMEOUT)
            .forEach { assertTrue("code $it", isEmbedLoadFailure("platform.x.com", it, hosts)) }
        assertTrue("host case is ignored", isEmbedLoadFailure("Platform.Twitter.com", WebViewClient.ERROR_CONNECT, hosts))
    }

    @Test fun otherHostsAndOtherErrorsAreNotLoadFailures() {
        val hosts = setOf("platform.x.com")
        // A tracker blocked by an ad-blocking Private DNS must not fail a good embed.
        assertFalse(isEmbedLoadFailure("syndication.twitter.com", WebViewClient.ERROR_HOST_LOOKUP, hosts))
        assertFalse(isEmbedLoadFailure("x.platform.x.com.evil.example", WebViewClient.ERROR_CONNECT, hosts))
        assertFalse(isEmbedLoadFailure(null, WebViewClient.ERROR_HOST_LOOKUP, hosts))
        assertFalse(isEmbedLoadFailure("platform.x.com", WebViewClient.ERROR_HOST_LOOKUP, emptySet()))
        listOf(
            WebViewClient.ERROR_UNKNOWN,
            WebViewClient.ERROR_IO,
            WebViewClient.ERROR_BAD_URL,
            WebViewClient.ERROR_UNSUPPORTED_SCHEME,
            WebViewClient.ERROR_FAILED_SSL_HANDSHAKE,
        ).forEach { assertFalse("code $it", isEmbedLoadFailure("platform.x.com", it, hosts)) }
    }

    @Test fun themeTokenIsReplacedAndKeyDiffersByTheme() {
        val doc = "<html data-sv-theme=\"__SV_THEME__\"><meta content=\"__SV_THEME__\">"
        assertEquals("<html data-sv-theme=\"dark\"><meta content=\"dark\">", themedEmbedHtml(doc, true))
        assertNotEquals(themedEmbedHtml(doc, true).hashCode(), themedEmbedHtml(doc, false).hashCode())
    }
}
