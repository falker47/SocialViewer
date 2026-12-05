package io.github.falker47.socialviewer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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

    @Test fun themeTokenIsReplacedAndKeyDiffersByTheme() {
        val doc = "<html data-sv-theme=\"__SV_THEME__\"><meta content=\"__SV_THEME__\">"
        assertEquals("<html data-sv-theme=\"dark\"><meta content=\"dark\">", themedEmbedHtml(doc, true))
        assertNotEquals(themedEmbedHtml(doc, true).hashCode(), themedEmbedHtml(doc, false).hashCode())
    }
}
