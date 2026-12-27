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
    fun blueskyReadyComesFromTheEmbedNotFromAnInertOfflineCheck() {
        val html = post.getValue("bluesky")
        // Without ACCESS_NETWORK_STATE, WebView keeps navigator.onLine true and never fires
        // 'offline'; lost connectivity is reported natively (onReceivedError on embed hosts).
        assertFalse(html.contains("navigator.onLine"))
        assertFalse(html.contains("'offline'"))
        // Ready waits for the iframe's rendered-height message, not for the iframe to exist.
        assertTrue(html.contains("event.origin === 'https://embed.bsky.app' && event.data && event.data.height"))
        // A late fallback after the iframe load keeps a good embed from timing out.
        assertTrue(html.contains("window.setTimeout(function () { svSignal('ready'); }, 3000);"))
        assertFalse("ready on iframe presence", html.contains("socialViewerBlueskyRendered"))
    }

    @Test
    fun signallingDocumentsGiveUpWellBeforeTheNativeFallbackReveal() {
        assertTrue(EMBED_REVEAL_FALLBACK_MS - EMBED_DOCUMENT_TIMEOUT_MS >= 3_000)
        listOf("x", "bluesky", "pinterest").forEach { id ->
            val html = post.getValue(id)
            assertTrue(id, html.contains("else { svSignal('error:timeout'); }"))
            assertTrue(id, html.contains("}, $EMBED_DOCUMENT_TIMEOUT_MS);"))
            assertFalse(id, html.contains("12000"))
        }
    }

    @Test
    fun timeoutRevealsAProducedEmbedAndFailsOnlyWithoutOne() {
        // Ruling R11: a slow but good post is revealed at the timeout. error:timeout means no
        // embed at all. For X only the Tweet iframe counts: widgets.js can load and still leave
        // the raw blockquote when the Tweet itself fails, and that must show the native error.
        assertTrue(
            post.getValue("x").contains(
                "if (document.querySelector('#embed iframe')) " +
                    "{ svSignal('ready'); } else { svSignal('error:timeout'); }",
            ),
        )
        assertFalse(post.getValue("x").contains("window.twttr.widgets)"))
        assertTrue(
            post.getValue("bluesky").contains(
                "if (document.querySelector('#embed iframe') || window.bluesky) " +
                    "{ svSignal('ready'); } else { svSignal('error:timeout'); }",
            ),
        )
        // Pinterest renders no iframe and a Pin it cannot show renders nothing: only the rendered
        // Pin counts, so a missing Pin is never revealed as a blank stage.
        assertTrue(
            post.getValue("pinterest").contains(
                "if (document.querySelector('#embed > span')) { svSignal('ready'); } else { svSignal('error:timeout'); }",
            ),
        )
        // Only the providers' own scripts define these globals (widgets.js, embed.js).
        assertFalse(post.getValue("x").contains("widgets ="))
        assertFalse(post.getValue("bluesky").contains("window.bluesky ="))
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
