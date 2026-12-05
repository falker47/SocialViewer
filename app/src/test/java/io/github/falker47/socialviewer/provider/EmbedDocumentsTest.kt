package io.github.falker47.socialviewer.provider

import io.github.falker47.socialviewer.provider.bluesky.blueskyDocument
import io.github.falker47.socialviewer.provider.instagram.instagramDocument
import io.github.falker47.socialviewer.provider.pinterest.pinterestDocument
import io.github.falker47.socialviewer.provider.threads.threadsDocument
import io.github.falker47.socialviewer.provider.tiktok.TikTokProvider
import io.github.falker47.socialviewer.provider.x.xDocument
import io.github.falker47.socialviewer.provider.youtube.youtubeDocument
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
        assertFalse(youtubeDocument("dQw4w9WgXcQ").contains("svSignal"))
    }
}
