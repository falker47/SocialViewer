package io.github.falker47.socialviewer.provider.instagram

import org.junit.Assert.assertFalse
import io.github.falker47.socialviewer.domain.StageKind
import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import io.github.falker47.socialviewer.provider.ProviderContentUnavailableException
import io.github.falker47.socialviewer.provider.ProviderNotEmbeddableException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramProviderTest {
    @Test
    fun resolvesTokenlessOEmbedResponseIntoProviderContent() {
        val http = FakeHttpClient(
            UrlConnectionHttpClient.Response(
                statusCode = 200,
                finalUrl = "https://graph.facebook.com/v25.0/instagram_oembed",
                body = """{"html":"<blockquote class=\"instagram-media\"></blockquote><script async src=\"https://www.instagram.com/embed.js\"></script>","title":"Example","author_name":"alice","thumbnail_url":"https://example.com/thumb.jpg"}""",
            ),
        )

        val content = resolveCanonicalInstagram(
            canonicalUrl = "https://www.instagram.com/p/CODE_123/",
            http = http,
        )

        assertEquals("instagram", content.providerId)
        assertEquals("Instagram", content.providerName)
        assertEquals("https://www.instagram.com/p/CODE_123/", content.canonicalUrl)
        assertEquals("https://www.instagram.com/", content.documentBaseUrl)
        assertEquals("Example", content.title)
        assertEquals("alice", content.authorName)
        assertEquals(StageKind.POST, content.stage)
        assertEquals("https://example.com/thumb.jpg", content.thumbnailUrl)
        assertEquals(content.canonicalUrl, content.shareUrl)
        assertFalse(content.awaitsReadySignal)
        assertTrue(content.embedHtml.contains("instagram-media"))
        assertTrue(content.embedHtml.contains("https://www.instagram.com/embed.js"))
        assertEquals(setOf("www.instagram.com"), content.embedHosts)
        assertTrue(
            http.requestedUrl.orEmpty()
                .startsWith("https://graph.facebook.com/v25.0/instagram_oembed?url="),
        )
    }

    @Test
    fun reelResolvesToVideoStageWithoutThumbnailWhenOEmbedHasNone() {
        val content = resolveCanonicalInstagram(
            canonicalUrl = "https://www.instagram.com/reel/CODE_123/",
            http = FakeHttpClient(
                UrlConnectionHttpClient.Response(
                    statusCode = 200,
                    finalUrl = "https://graph.facebook.com/v25.0/instagram_oembed",
                    body = """{"html":"<blockquote class=\"instagram-media\"></blockquote>"}""",
                ),
            ),
        )

        assertEquals(StageKind.VIDEO, content.stage)
        assertNull(content.thumbnailUrl)
    }

    @Test
    fun shareShortLinkResolvesToCanonicalReelWithoutTrackingQuery() {
        val http = RedirectingHttpClient(
            "https://www.instagram.com/reel/DgAuBl0NQTj/?lqvp=MWIyNGdycGd1ajhoZw%3D%3D",
        )

        val canonical = canonicalInstagramUrlFor(
            scheme = "https",
            host = "www.instagram.com",
            path = "/share/BAYSkYEUNg",
            http = http,
        )

        assertEquals("https://www.instagram.com/reel/DgAuBl0NQTj/", canonical)
        assertEquals("https://www.instagram.com/share/BAYSkYEUNg/", http.resolvedUrl)
    }

    @Test
    fun directLinksDoNotNeedRedirectResolution() {
        val http = RedirectingHttpClient("https://example.com/should-not-be-used")

        val canonical = canonicalInstagramUrlFor(
            scheme = "https",
            host = "instagram.com",
            path = "/reel/ABC-def/",
            http = http,
        )

        assertEquals("https://www.instagram.com/reel/ABC-def/", canonical)
        assertNull(http.resolvedUrl)
    }

    @Test
    fun shareLinksLandingOutsidePublicPostsAreUnavailable() {
        listOf(
            "https://www.instagram.com/accounts/login/?next=%2Fshare%2FBAYSkYEUNg",
            "https://www.instagram.com/alice/",
            "https://evil.example/reel/DgAuBl0NQTj/",
        ).forEach { landing ->
            assertThrows(ProviderContentUnavailableException::class.java) {
                canonicalInstagramUrlFor(
                    scheme = "https",
                    host = "www.instagram.com",
                    path = "/share/BAYSkYEUNg",
                    http = RedirectingHttpClient(landing),
                )
            }
        }
    }

    @Test(expected = IllegalStateException::class)
    fun rejectsUnavailableOEmbedResponse() {
        resolveCanonicalInstagram(
            canonicalUrl = "https://www.instagram.com/reel/CODE_123/",
            http = FakeHttpClient(
                UrlConnectionHttpClient.Response(
                    statusCode = 400,
                    finalUrl = "https://graph.facebook.com/v25.0/instagram_oembed",
                    body = "{}",
                ),
            ),
        )
    }

    @Test
    fun publicReelThatCannotBeEmbeddedFallsBackToItsOwnPageWithoutMetadata() {
        val content = resolveCanonicalInstagram(
            canonicalUrl = "https://www.instagram.com/reel/CODE_123/",
            http = oEmbedError(400, NOT_EMBEDDABLE_BODY),
            reelPageEnabled = true,
        )

        assertEquals("instagram", content.providerId)
        assertEquals("https://www.instagram.com/reel/CODE_123/", content.canonicalUrl)
        assertEquals(content.canonicalUrl, content.shareUrl)
        assertEquals(StageKind.VIDEO, content.stage)
        assertNull(content.title)
        assertNull(content.authorName)
        assertNull(content.thumbnailUrl)
        assertEquals("", content.embedHtml)
    }

    @Test
    fun reelThatCannotBeEmbeddedIsReportedWhenTheReelPageIsDisabled() {
        assertThrows(ProviderNotEmbeddableException::class.java) {
            resolveCanonicalInstagram(
                canonicalUrl = "https://www.instagram.com/reel/CODE_123/",
                http = oEmbedError(400, NOT_EMBEDDABLE_BODY),
                reelPageEnabled = false,
            )
        }
    }

    @Test
    fun postThatCannotBeEmbeddedNeverFallsBackToAPage() {
        assertThrows(ProviderNotEmbeddableException::class.java) {
            resolveCanonicalInstagram(
                canonicalUrl = "https://www.instagram.com/p/CODE_123/",
                http = oEmbedError(400, NOT_EMBEDDABLE_BODY),
                reelPageEnabled = true,
            )
        }
    }

    @Test
    fun onlyTheNotEmbeddableErrorSkipsTheUnavailableState() {
        listOf(
            400 to MISSING_BODY,
            400 to """{"error":{"code":100,"error_subcode":2207047}}""",
            400 to "{}",
            400 to "",
            400 to "<html>Bad request</html>",
            404 to NOT_EMBEDDABLE_BODY,
        ).forEach { (status, body) ->
            assertThrows("HTTP $status $body", ProviderContentUnavailableException::class.java) {
                resolveCanonicalInstagram(
                    canonicalUrl = "https://www.instagram.com/reel/CODE_123/",
                    http = oEmbedError(status, body),
                    reelPageEnabled = true,
                )
            }
        }
    }

    private fun oEmbedError(statusCode: Int, body: String) = FakeHttpClient(
        UrlConnectionHttpClient.Response(
            statusCode = statusCode,
            finalUrl = "https://graph.facebook.com/v25.0/instagram_oembed",
            body = body,
        ),
    )

    private companion object {
        // Bodies observed on 2026-12-25. Meta says "private" for a public Reel, too.
        const val NOT_EMBEDDABLE_BODY =
            """{"error":{"message":"Permissions error","code":200,"type":"OAuthException","error_subcode":2207046,"is_transient":false,"error_user_msg":"The requested media is private. Only public media can be embedded.","error_user_title":"Private Media"}}"""
        const val MISSING_BODY =
            """{"error":{"message":"The requested resource does not exist","code":24,"type":"OAuthException","error_subcode":2207045,"is_transient":false,"error_user_title":"Media Not Found"}}"""
    }

    private class FakeHttpClient(
        private val response: UrlConnectionHttpClient.Response,
    ) : UrlConnectionHttpClient() {
        var requestedUrl: String? = null

        override fun get(url: String): UrlConnectionHttpClient.Response {
            requestedUrl = url
            return response
        }
    }

    private class RedirectingHttpClient(
        private val finalUrl: String,
    ) : UrlConnectionHttpClient() {
        var resolvedUrl: String? = null

        override fun resolveFinalUrl(url: String): String {
            resolvedUrl = url
            return finalUrl
        }
    }
}
