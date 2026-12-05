package io.github.falker47.socialviewer.provider.tiktok

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class TikTokProviderTest {
    @Test
    fun supportsTikTokHosts() {
        assertTrue(TikTokUrlPolicy.supports("https", "www.tiktok.com"))
        assertTrue(TikTokUrlPolicy.supports("https", "vm.tiktok.com"))
        assertTrue(TikTokUrlPolicy.supports("https", "vt.tiktok.com"))
    }

    @Test
    fun tiktokShareUrlStripsQueryAndFragment() {
        assertEquals(
            "https://www.tiktok.com/@a/video/1",
            tiktokShareUrl("https://www.tiktok.com/@a/video/1?_r=1&_t=x&web_id=9#c"),
        )
    }

    @Test
    fun rejectsOtherHostsAndSchemes() {
        assertFalse(TikTokUrlPolicy.supports("https", "instagram.com"))
        assertFalse(TikTokUrlPolicy.supports("http", "www.tiktok.com"))
        assertFalse(TikTokUrlPolicy.supports("https", "faketiktok.com"))
    }

    @Test
    fun identifiesShortLinks() {
        assertTrue(TikTokUrlPolicy.isShortLink("vm.tiktok.com", "/ZM123/"))
        assertTrue(TikTokUrlPolicy.isShortLink("www.tiktok.com", "/t/ZM123/"))
        assertFalse(TikTokUrlPolicy.isShortLink("www.tiktok.com", "/@foo/video/123"))
    }

    @Test
    fun playerHtmlKeepsOfficialErrorDiagnosticWithoutCoveringProviderUi() {
        val html = TikTokProvider().playerHtml("1234567890")

        assertTrue(html.contains("data.type === 'onPlayerError'"))
        assertTrue(html.contains("value.errorCode"))
        assertTrue(html.contains("value.errorType"))
        assertTrue(html.contains("console.warn"))
        assertFalse(html.contains("player-error"))
    }
}
