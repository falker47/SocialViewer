package io.github.falker47.socialviewer.provider.threads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadsUrlPolicyTest {
    @Test
    fun supportsPublicPermalinkAndShorthandAcrossCurrentAndLegacyDomains() {
        assertTrue(
            ThreadsUrlPolicy.supports(
                "https",
                "www.threads.com",
                "/@threads/post/DWjTI0cgH5O/",
            ),
        )
        assertTrue(
            ThreadsUrlPolicy.supports(
                "https",
                "threads.com",
                "/t/DWjTI0cgH5O/",
            ),
        )
        assertTrue(
            ThreadsUrlPolicy.supports(
                "https",
                "www.threads.net",
                "/@threads/post/DWjTI0cgH5O/",
            ),
        )
    }

    @Test
    fun canonicalizesLegacyUrlsToThreadsCom() {
        assertEquals(
            "https://www.threads.com/@alice.name/post/ABC_123-def/",
            ThreadsUrlPolicy.canonicalUrl(
                "https",
                "threads.net",
                "/@alice.name/post/ABC_123-def/",
            ),
        )
        assertEquals(
            "https://www.threads.com/t/ABC_123-def/",
            ThreadsUrlPolicy.canonicalUrl(
                "https",
                "www.threads.net",
                "/t/ABC_123-def/",
            ),
        )
    }

    @Test
    fun recognizesShareShortLinksThatNeedRedirectResolution() {
        // Real user report (27 Dec 2026): Threads' Share action produced
        // /share/<token>, which 302-redirects to /@<user>/post/<shortcode>.
        assertTrue(
            ThreadsUrlPolicy.supports("https", "www.threads.com", "/share/GhDc3AVQg"),
        )
        assertNull(
            ThreadsUrlPolicy.canonicalUrl("https", "www.threads.com", "/share/GhDc3AVQg"),
        )
        listOf("www.threads.com", "threads.com", "www.threads.net", "threads.net").forEach { host ->
            assertEquals(
                "https://www.threads.com/share/GhDc3AVQg/",
                ThreadsUrlPolicy.shareUrl("https", host, "/share/GhDc3AVQg/"),
            )
        }

        assertNull(ThreadsUrlPolicy.shareUrl("http", "www.threads.com", "/share/GhDc3AVQg"))
        assertNull(ThreadsUrlPolicy.shareUrl("https", "threads.example.com", "/share/GhDc3AVQg"))
        assertNull(ThreadsUrlPolicy.shareUrl("https", "www.threads.com", "/share/"))
        assertNull(ThreadsUrlPolicy.shareUrl("https", "www.threads.com", "/share/a%2Fb"))
        assertNull(ThreadsUrlPolicy.shareUrl("https", "www.threads.com", "/share/GhDc3AVQg/extra"))
        assertNull(ThreadsUrlPolicy.shareUrl("https", "www.threads.com", "/t/GhDc3AVQg/"))
    }

    @Test
    fun rejectsProfilesUnsupportedRoutesHttpAndLookalikeHosts() {
        assertFalse(ThreadsUrlPolicy.supports("https", "www.threads.com", "/@alice/"))
        assertFalse(ThreadsUrlPolicy.supports("https", "www.threads.com", "/@alice/replies/ABC/"))
        assertFalse(ThreadsUrlPolicy.supports("http", "www.threads.com", "/t/ABC/"))
        assertFalse(ThreadsUrlPolicy.supports("https", "threads.example.com", "/t/ABC/"))
        assertNull(
            ThreadsUrlPolicy.canonicalUrl(
                "https",
                "www.threads.com",
                "/@alice/post/",
            ),
        )
    }
}
