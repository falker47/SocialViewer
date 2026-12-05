package io.github.falker47.socialviewer.provider

import io.github.falker47.socialviewer.provider.bluesky.blueskyDocument
import io.github.falker47.socialviewer.provider.instagram.instagramDocument
import io.github.falker47.socialviewer.provider.pinterest.pinterestDocument
import io.github.falker47.socialviewer.provider.threads.threadsDocument
import io.github.falker47.socialviewer.provider.tiktok.TikTokProvider
import io.github.falker47.socialviewer.provider.x.xDocument
import io.github.falker47.socialviewer.provider.youtube.youtubeDocument
import io.github.falker47.socialviewer.ui.EMBED_REVEAL_FALLBACK_MS
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbedDocumentsTest {
    private val post = mapOf(
        "x" to xDocument("<blockquote class=\"twitter-tweet\"></blockquote>"),
        "bluesky" to blueskyDocument("<blockquote class=\"bluesky-embed\"></blockquote>"),
        "pinterest" to pinterestDocument("https://www.pinterest.com/pin/1/", "t"),
        "threads" to threadsDocument("<blockquote></blockquote>"),
        "instagram" to instagramDocument("<blockquote></blockquote>"),
    )
    private val all = post + ("tiktok" to TikTokProvider().playerHtml("1"))

    @Test
    fun postDocumentsAreThemedAndTransparent() = post.forEach { (id, html) ->
        assertTrue(id, html.contains(EMBED_THEME_TOKEN))
        assertTrue(id, html.contains("background: transparent"))
        assertFalse(id, html.contains("background: #000"))
        assertTrue(id, html.contains("max-width: 560px"))
        assertTrue(id, html.contains("--sv-text"))
    }

    @Test
    fun noUiLiteralsLeftInDocuments() = all.forEach { (id, html) ->
        listOf("Caricamento", "non è disponibile", "Loading", "id=\"status\"", "id=\"loader\"")
            .forEach { assertFalse("$id contains $it", html.contains(it)) }
    }

    @Test
    fun signallingDocumentsEmitTheirCodes() {
        assertTrue(post.getValue("x").contains("svSignal('error:script')"))
        assertTrue(post.getValue("x").contains("svSignal('error:timeout')"))
        assertTrue(post.getValue("bluesky").contains("svSignal('error:timeout')"))
        assertTrue(post.getValue("pinterest").contains("svSignal('error:unavailable')"))
        assertTrue(post.getValue("pinterest").contains("svSignal('error:timeout')"))
        listOf("x", "bluesky", "pinterest").forEach {
            assertTrue(it, post.getValue(it).contains("svSignal('ready')"))
        }
        assertTrue(all.getValue("tiktok").contains("svSignal('ready')"))
        listOf("threads", "instagram").forEach {
            assertFalse(it, post.getValue(it).contains("svSignal('"))
        }
    }

    @Test
    fun xIsReadyOnlyWhenWidgetsJsReportsTheTweetRendered() {
        val html = post.getValue("x")
        // X's documented ready queue, filled before widgets.js loads.
        assertTrue(html.contains("t._e.push(f)"))
        assertTrue(html.contains("twttr.ready(function (t) {"))
        assertTrue(html.contains("t.events.bind('rendered', function () { svSignal('ready'); });"))
        assertTrue(html.contains("onerror=\"svSignal('error:script')\""))
        assertFalse("an iframe can exist before it renders", html.contains("querySelector('iframe')"))
        assertFalse(html.contains("onload="))
    }

    @Test
    fun blueskyTreatsAnOfflineDeviceAsALoadFailureBeforeReady() {
        val html = post.getValue("bluesky")
        assertTrue(html.contains("window.addEventListener('offline', function () { svSignal('error:timeout'); });"))
        assertTrue(html.contains("if (navigator.onLine === false) { svSignal('error:timeout'); return; }"))
        // Ready waits for the iframe's rendered-height message, not for the iframe to exist.
        assertTrue(html.contains("event.origin === 'https://embed.bsky.app' && event.data && event.data.height"))
        // A late fallback after the iframe load keeps a good embed from timing out.
        assertTrue(html.contains("window.setTimeout(socialViewerBlueskyReady, 3000);"))
        assertFalse("ready on iframe presence", html.contains("socialViewerBlueskyRendered"))
    }

    @Test
    fun signallingDocumentsGiveUpWellBeforeTheNativeFallbackReveal() {
        assertTrue(EMBED_REVEAL_FALLBACK_MS - EMBED_DOCUMENT_TIMEOUT_MS >= 3_000)
        listOf("x", "bluesky", "pinterest").forEach { id ->
            val html = post.getValue(id)
            assertTrue(id, html.contains("svSignal('error:timeout'); }, $EMBED_DOCUMENT_TIMEOUT_MS);"))
            assertFalse(id, html.contains("12000"))
        }
    }

    @Test
    fun signalScriptGuardsTitleAssignmentWithOnceFlag() {
        val script = embedSignalScript()
        assertTrue(script.contains("window.svSignal"))
        val flag = script.indexOf("var signalled = false;")
        val guard = script.indexOf("if (signalled) return;")
        val mark = script.indexOf("signalled = true;")
        val title = script.indexOf("document.title = 'sv:' + state")
        assertTrue(flag in 0 until guard)
        assertTrue(guard in 0 until mark)
        assertTrue(mark in 0 until title)
    }

    @Test
    fun pinterestShadowHugsPinOnlyNotCaption() {
        val html = post.getValue("pinterest")
        assertFalse(html.contains("class=\"sv-shadow\""))
        assertTrue(Regex("""html\[data-sv-theme="light"] #embed > span \{\s+box-shadow""").containsMatchIn(html))
    }

    @Test
    fun xAndBlueskyDropTheCardShadowTheirOwnBorderIsEnough() {
        assertFalse(post.getValue("x").contains("class=\"sv-shadow\""))
        assertFalse(post.getValue("bluesky").contains("class=\"sv-shadow\""))
        listOf("x", "bluesky", "threads", "instagram").forEach {
            assertFalse(it, post.getValue(it).contains("box-shadow"))
        }
    }

    @Test
    fun postShellHasNoSharedCardShadow() {
        // No provider uses it, and a default-on shadow would double the next provider's border.
        val shell = postDocument(head = "", body = "")
        assertFalse(shell.contains("sv-shadow"))
        assertFalse(shell.contains("box-shadow"))
        assertTrue(shell.contains("<div id=\"sv-card\">"))
    }

    @Test
    fun providerThemeHooks() {
        assertTrue(post.getValue("x").contains("name=\"twitter:widgets:theme\" content=\"__SV_THEME__\""))
        assertTrue(post.getValue("x").contains("name=\"twitter:dnt\" content=\"on\""))
        assertTrue(post.getValue("bluesky").contains("data-bluesky-embed-color-mode=\"__SV_THEME__\""))
    }

    @Test
    fun tiktokKeepsBrandOnlyTitleAndBlackDocument() {
        val html = all.getValue("tiktok")
        assertTrue(html.contains("title=\"TikTok\""))
        assertFalse(html.contains("TikTok player\""))
        assertTrue(html.contains("background: #000"))
    }

    @Test
    fun youtubeDocumentIsUntouched() {
        val html = youtubeDocument("dQw4w9WgXcQ")
        assertFalse(html.contains("svSignal"))
        // AD-006: no script on the YouTube document, and the player URL and parameters stay.
        assertFalse(html.contains("<script"))
        assertTrue(
            html.contains(
                "src=\"https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ?autoplay=0&controls=1&playsinline=1&rel=0\"",
            ),
        )
    }

    @Test
    fun youtubePlayerIsTheLargestCentredSixteenByNineBox() {
        val html = youtubeDocument("dQw4w9WgXcQ")
        // Ruling R8: CSS on our own wrapper only, in units of the stage box (not vw/vh, which
        // WebView can keep at 0). Full size first for engines without container units.
        assertTrue(html.contains("container-type: size;"))
        assertTrue(html.contains("width: 100%;\n        height: 100%;\n        width: min(100cqw, calc(100cqh * 16 / 9));"))
        assertTrue(html.contains("height: min(100cqh, calc(100cqw * 9 / 16));"))
        assertFalse(html.contains("calc(100vh"))
        assertTrue(html.contains("align-items: center;"))
        assertTrue(html.contains("justify-content: center;"))
    }
}
