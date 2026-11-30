package io.github.falker47.socialviewer.provider.instagram

import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramProviderTest {
    @Test
    fun resolvesTokenlessOEmbedResponseIntoProviderContent() {
        val http = FakeHttpClient(
            UrlConnectionHttpClient.Response(
                statusCode = 200,
                finalUrl = "https://graph.facebook.com/v25.0/instagram_oembed",
                body = """{"html":"<blockquote class=\"instagram-media\"></blockquote><script async src=\"https://www.instagram.com/embed.js\"></script>","title":"Example","author_name":"alice"}""",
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
        assertTrue(content.embedHtml.contains("instagram-media"))
        assertTrue(content.embedHtml.contains("https://www.instagram.com/embed.js"))
        assertTrue(
            http.requestedUrl.orEmpty()
                .startsWith("https://graph.facebook.com/v25.0/instagram_oembed?url="),
        )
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
    fun resolvesAppShareLinkThroughRedirectToCanonicalReel() {
        val http = FakeHttpClient(
            finalUrl = "https://www.instagram.com/reel/DgAuBl0NQTj/?lqvp=MWIyNGdycGd1ajhoZw%3D%3D",
        )

        val canonical = canonicalInstagramUrlFor(
            scheme = "https",
            host = "www.instagram.com",
            path = "/share/BAYSkYEUNg",
            rawUrl = "https://www.instagram.com/share/BAYSkYEUNg",
            http = http,
        )

        assertEquals("https://www.instagram.com/reel/DgAuBl0NQTj/", canonical)
        assertEquals("https://www.instagram.com/share/BAYSkYEUNg", http.resolvedUrl)
    }

    @Test
    fun canonicalLinksDoNotTriggerRedirectResolution() {
        val http = FakeHttpClient()

        val canonical = canonicalInstagramUrlFor(
            scheme = "https",
            host = "instagram.com",
            path = "/p/CODE_123/",
            rawUrl = "https://instagram.com/p/CODE_123/",
            http = http,
        )

        assertEquals("https://www.instagram.com/p/CODE_123/", canonical)
        assertNull(http.resolvedUrl)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsShareLinkRedirectingOutsideSupportedContent() {
        canonicalInstagramUrlFor(
            scheme = "https",
            host = "www.instagram.com",
            path = "/share/BAYSkYEUNg",
            rawUrl = "https://www.instagram.com/share/BAYSkYEUNg",
            http = FakeHttpClient(finalUrl = "https://www.instagram.com/accounts/login/"),
        )
    }

    private class FakeHttpClient(
        private val response: UrlConnectionHttpClient.Response =
            UrlConnectionHttpClient.Response(
                statusCode = 200,
                finalUrl = "https://graph.facebook.com/v25.0/instagram_oembed",
                body = "{}",
            ),
        private val finalUrl: String? = null,
    ) : UrlConnectionHttpClient() {
        var requestedUrl: String? = null
        var resolvedUrl: String? = null

        override fun get(url: String): UrlConnectionHttpClient.Response {
            requestedUrl = url
            return response
        }

        override fun resolveFinalUrl(url: String): String {
            resolvedUrl = url
            return finalUrl ?: error("Nessun redirect configurato nel fake")
        }
    }
}
