package io.github.falker47.socialviewer.provider.instagram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramUrlPolicyTest {
    @Test
    fun supportsPublicPostAndReelPaths() {
        assertTrue(
            InstagramUrlPolicy.supports(
                "https",
                "www.instagram.com",
                "/p/CODE_123/",
            ),
        )
        assertTrue(
            InstagramUrlPolicy.supports(
                "https",
                "instagram.com",
                "/reel/ABC-def/",
            ),
        )
    }

    @Test
    fun recognizesShareShortLinksThatNeedRedirectResolution() {
        // Real user report (1 Dec 2026): Instagram's Share action produced
        // /share/<token>, which 302-redirects to /reel/<shortcode>/.
        assertTrue(
            InstagramUrlPolicy.supports("https", "www.instagram.com", "/share/BAYSkYEUNg"),
        )
        assertNull(
            InstagramUrlPolicy.canonicalUrl("https", "www.instagram.com", "/share/BAYSkYEUNg"),
        )
        assertEquals(
            "https://www.instagram.com/share/BAYSkYEUNg/",
            InstagramUrlPolicy.shareUrl("https", "www.instagram.com", "/share/BAYSkYEUNg"),
        )
        assertEquals(
            "https://www.instagram.com/share/reel/BAYSkYEUNg/",
            InstagramUrlPolicy.shareUrl("https", "instagram.com", "/share/reel/BAYSkYEUNg/"),
        )
        assertEquals(
            "https://www.instagram.com/share/p/BAYSkYEUNg/",
            InstagramUrlPolicy.shareUrl("https", "instagram.com", "/share/p/BAYSkYEUNg/"),
        )

        assertNull(InstagramUrlPolicy.shareUrl("http", "www.instagram.com", "/share/BAYSkYEUNg"))
        assertNull(InstagramUrlPolicy.shareUrl("https", "evil.example", "/share/BAYSkYEUNg"))
        assertNull(InstagramUrlPolicy.shareUrl("https", "www.instagram.com", "/share/"))
        assertNull(InstagramUrlPolicy.shareUrl("https", "www.instagram.com", "/share/a%2Fb"))
        assertNull(
            InstagramUrlPolicy.shareUrl("https", "www.instagram.com", "/share/stories/BAYSkYEUNg"),
        )
        assertNull(
            InstagramUrlPolicy.shareUrl("https", "www.instagram.com", "/share/BAYSkYEUNg/extra"),
        )
    }

    @Test
    fun reelWebFallbackOnlyAcceptsCanonicalInstagramReels() {
        // A real user's public Reel plays after Instagram's "Continue on web" action,
        // which produces the same permalink with ?l=1.
        assertEquals(
            "https://www.instagram.com/reel/DfNMUcrBOxp/?l=1",
            InstagramUrlPolicy.mobileWebReelUrl(
                "https://www.instagram.com/reel/DfNMUcrBOxp/",
            ),
        )
        assertNull(
            InstagramUrlPolicy.mobileWebReelUrl(
                "https://www.instagram.com/p/DfNMUcrBOxp/",
            ),
        )
        assertNull(
            InstagramUrlPolicy.mobileWebReelUrl(
                "https://other.example/reel/DfNMUcrBOxp/",
            ),
        )
        assertNull(
            InstagramUrlPolicy.mobileWebReelUrl(
                "https://www.instagram.com/reel/DfNMUcrBOxp/?igsh=tracking",
            ),
        )
        assertNull(
            InstagramUrlPolicy.mobileWebReelUrl(
                "https://www.instagram.com/reel/DfNMUcrBOxp/#player",
            ),
        )
    }

    @Test
    fun firstPartyWebViewNavigationStaysOnTheSameReel() {
        val allowed = "https://www.instagram.com/reel/DfNMUcrBOxp/?l=1"

        assertTrue(InstagramUrlPolicy.allowsInAppReelNavigation(allowed, allowed))
        assertTrue(
            InstagramUrlPolicy.allowsInAppReelNavigation(
                allowed,
                "https://www.instagram.com/reel/DfNMUcrBOxp/",
            ),
        )
        assertFalse(
            InstagramUrlPolicy.allowsInAppReelNavigation(
                allowed,
                "https://www.instagram.com/reel/OtherReel/?l=1",
            ),
        )
        assertFalse(
            InstagramUrlPolicy.allowsInAppReelNavigation(
                allowed,
                "https://www.instagram.com/accounts/login/",
            ),
        )
        assertFalse(
            InstagramUrlPolicy.allowsInAppReelNavigation(
                allowed,
                "https://instagram.com/reel/DfNMUcrBOxp/?l=1",
            ),
        )
        assertFalse(
            InstagramUrlPolicy.allowsInAppReelNavigation(
                allowed,
                "https://www.instagram.com/reel/DfNMUcrBOxp/?l=1&other=true",
            ),
        )
        assertFalse(
            InstagramUrlPolicy.allowsInAppReelNavigation(
                allowed,
                "https://www.instagram.com/reel/DfNMUcrBOxp/?l=1#profile",
            ),
        )
        assertFalse(
            InstagramUrlPolicy.allowsInAppReelNavigation(
                allowed,
                "http://www.instagram.com/reel/DfNMUcrBOxp/?l=1",
            ),
        )
    }

    @Test
    fun rejectsProfilesStoriesAndLookalikeHosts() {
        assertFalse(InstagramUrlPolicy.supports("https", "www.instagram.com", "/alice/"))
        assertFalse(InstagramUrlPolicy.supports("https", "www.instagram.com", "/stories/alice/123/"))
        assertFalse(InstagramUrlPolicy.supports("https", "fakeinstagram.com", "/p/CODE/"))
        assertFalse(InstagramUrlPolicy.supports("http", "www.instagram.com", "/p/CODE/"))
    }

    @Test
    fun canonicalizesSupportedUrlsWithoutTrackingData() {
        assertEquals(
            "https://www.instagram.com/reel/ABC_123/",
            InstagramUrlPolicy.canonicalUrl(
                "https",
                "instagram.com",
                "/reel/ABC_123/",
            ),
        )
        assertNull(
            InstagramUrlPolicy.canonicalUrl(
                "https",
                "www.instagram.com",
                "/share/reel/ABC_123/",
            ),
        )
    }
}
