package io.github.falker47.socialviewer.provider.pinterest

import io.github.falker47.socialviewer.domain.StageKind
import io.github.falker47.socialviewer.network.LinkResolutionHttpException
import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class PinterestProviderTest {
    @Test
    fun buildsOfficialPinWidgetWithoutApiDependencyAndWithBoundedErrorFallback() {
        val content = resolveCanonicalPinterest(
            canonicalUrl = "https://www.pinterest.com/pin/617415430169271912/",
        )

        assertEquals("pinterest", content.providerId)
        assertEquals("Pinterest", content.providerName)
        assertEquals(
            "https://www.pinterest.com/pin/617415430169271912/",
            content.canonicalUrl,
        )
        assertEquals("https://www.pinterest.com/", content.documentBaseUrl)
        assertNull(content.title)
        assertNull(content.authorName)
        assertEquals(StageKind.POST, content.stage)
        assertNull(content.thumbnailUrl)
        assertEquals(content.canonicalUrl, content.shareUrl)
        assertTrue(content.awaitsReadySignal)
        assertTrue(content.embedHtml.contains("data-pin-do"))
        assertTrue(content.embedHtml.contains("embedPin"))
        assertTrue(
            content.embedHtml.contains(
                "https://www.pinterest.com/pin/617415430169271912/",
            ),
        )
        assertTrue(
            content.embedHtml.contains("https://assets.pinterest.com/js/pinit.js"),
        )
        assertTrue(content.embedHtml.contains("data-pin-error"))
        assertTrue(content.embedHtml.contains("socialViewerPinterestError"))
        assertTrue(content.embedHtml.contains("svSignal('error:unavailable')"))
        assertTrue(content.embedHtml.contains("10000"))
        assertTrue(content.embedHtml.contains("data-pin-width=\"large\""))
        assertEquals(setOf("assets.pinterest.com", "widgets.pinterest.com"), content.embedHosts)
        assertFalse(content.embedHtml.contains("id=\"caption\""))
    }

    @Test
    fun oEmbedMetadataAddsAuthorAndEscapedCaption() {
        val http = object : UrlConnectionHttpClient() {
            var requestedUrl: String? = null

            override fun get(url: String): Response {
                requestedUrl = url
                return Response(
                    statusCode = 200,
                    finalUrl = url,
                    body = """{"title":"Tips <b>&</b> \"tricks\"","author_name":" Kent Brewster "}""",
                )
            }
        }

        val metadata = fetchPinterestMetadata(
            "https://www.pinterest.com/pin/617415430169271912/",
            http,
        )
        val content = resolveCanonicalPinterest(
            canonicalUrl = "https://www.pinterest.com/pin/617415430169271912/",
            metadata = metadata,
        )

        assertEquals(
            "https://www.pinterest.com/oembed.json?url=" +
                "https%3A%2F%2Fwww.pinterest.com%2Fpin%2F617415430169271912%2F",
            http.requestedUrl,
        )
        assertEquals("Kent Brewster", content.authorName)
        assertEquals("Tips <b>&</b> \"tricks\"", content.title)
        assertTrue(
            content.embedHtml.contains(
                "<p id=\"caption\">Tips &lt;b&gt;&amp;&lt;/b&gt; &quot;tricks&quot;</p>",
            ),
        )
        assertFalse(content.embedHtml.contains("<b>&</b>"))
    }

    @Test
    fun oEmbedFailuresOrForeignRedirectsOnlyDropMetadata() {
        fun clientReturning(statusCode: Int, finalUrl: String, body: String) =
            object : UrlConnectionHttpClient() {
                override fun get(url: String): Response = Response(statusCode, finalUrl, body)
            }
        val pin = "https://www.pinterest.com/pin/617415430169271912/"

        assertNull(fetchPinterestMetadata(pin, clientReturning(404, pin, "{}")))
        assertNull(
            fetchPinterestMetadata(
                pin,
                clientReturning(200, "https://evil.example/oembed.json", """{"title":"x"}"""),
            ),
        )
        assertNull(fetchPinterestMetadata(pin, clientReturning(200, pin, "not json")))
        assertNull(
            fetchPinterestMetadata(
                pin,
                object : UrlConnectionHttpClient() {
                    override fun get(url: String): Response = throw SocketTimeoutException()
                },
            ),
        )
    }

    @Test
    fun oEmbedNotFoundAnswerMeansThePinIsUnavailable() {
        fun clientReturning(statusCode: Int, finalUrl: String, body: String) =
            object : UrlConnectionHttpClient() {
                override fun get(url: String): Response = Response(statusCode, finalUrl, body)
            }
        val pin = "https://www.pinterest.com/pin/1/"
        val oEmbed = "https://www.pinterest.com/oembed.json?url=x"
        // What Pinterest answers today for /pin/1/, /pin/999999999999999999/ and /pin/1234567890123/.
        val notFound = """{"error":"Url was not found: https://www.pinterest.com/pin/1/"}"""

        for (status in listOf(400, 404)) {
            val error = assertThrows(PinterestPinUnavailableException::class.java) {
                fetchPinterestMetadata(pin, clientReturning(status, oEmbed, notFound))
            }
            assertNull(error.cause)
        }

        // Anything else still only drops the caption.
        assertNull(fetchPinterestMetadata(pin, clientReturning(400, oEmbed, "Bad Request")))
        assertNull(fetchPinterestMetadata(pin, clientReturning(500, oEmbed, notFound)))
        assertNull(fetchPinterestMetadata(pin, clientReturning(400, "https://evil.example/oembed.json", notFound)))
    }

    @Test
    fun directPinCanonicalizationDoesNotNeedRedirectResolution() {
        val http = FakeHttpClient(finalUrl = "https://example.com/should-not-be-used")

        val canonical = canonicalPinterestUrlFor(
            scheme = "https",
            host = "pinterest.com",
            path = "/pin/617415430169271912/",
            rawUrl = "https://pinterest.com/pin/617415430169271912/?utm_source=test",
            http = http,
        )

        assertEquals(
            "https://www.pinterest.com/pin/617415430169271912/",
            canonical,
        )
        assertNull(http.resolvedUrl)
    }

    @Test
    fun resolvesPinItAliasWhenFinalTargetUsesPinterestSentSharePath() {
        val http = FakeHttpClient(
            finalUrl =
                "https://www.pinterest.com/pin/266556871689003952/sent/" +
                    "?invite_code=example&sender=123&sfo=1",
        )

        val canonical = canonicalPinterestUrlFor(
            scheme = "https",
            host = "pin.it",
            path = "/AbC123_xYz/",
            rawUrl = "https://pin.it/AbC123_xYz",
            http = http,
        )

        assertEquals(
            "https://www.pinterest.com/pin/266556871689003952/",
            canonical,
        )
        assertEquals("https://pin.it/AbC123_xYz", http.resolvedUrl)
    }

    @Test(expected = PinterestPinRequiredException::class)
    fun rejectsPinItAliasRedirectOutsidePinterest() {
        canonicalPinterestUrlFor(
            scheme = "https",
            host = "pin.it",
            path = "/AbC123/",
            rawUrl = "https://pin.it/AbC123",
            http = FakeHttpClient(finalUrl = "https://example.com/content"),
        )
    }

    @Test(expected = PinterestPinRequiredException::class)
    fun rejectsPinItAliasRedirectToPinterestBoard() {
        canonicalPinterestUrlFor(
            scheme = "https",
            host = "pin.it",
            path = "/AbC123/",
            rawUrl = "https://pin.it/AbC123",
            http = FakeHttpClient(finalUrl = "https://www.pinterest.com/example/board/"),
        )
    }

    @Test
    fun profileAndMalformedDestinationsExplainPinRequirementWithoutKeepingSharedUrl() {
        for (target in listOf(
            "https://www.pinterest.com/ansasketching/?token=private-link-token",
            "https://www.pinterest.com/pin/123/?token=private-link-token with spaces",
        )) {
            val error = assertThrows(PinterestPinRequiredException::class.java) {
                canonicalPinterestUrlFor(
                    scheme = "https",
                    host = "pin.it",
                    path = "/1pTjG6L",
                    rawUrl = "https://pin.it/1pTjG6L",
                    http = FakeHttpClient(finalUrl = target),
                )
            }
            assertNull(error.cause)
            assertFalse(error.message.orEmpty().contains("private-link-token"))
            assertFalse(error.message.orEmpty().contains("ansasketching"))
        }
    }

    @Test
    fun redirectTransportFailuresAreNotClassifiedAsUnsupportedPins() {
        for (failure in listOf(
            SocketTimeoutException("private-link-token"),
            UnknownHostException("private-link-token"),
            LinkResolutionHttpException(503),
        )) {
            val http = object : UrlConnectionHttpClient() {
                override fun resolveFinalUrl(url: String): String = throw failure
            }

            val error = assertThrows(Exception::class.java) {
                canonicalPinterestUrlFor(
                    scheme = "https",
                    host = "pin.it",
                    path = "/AbC123/",
                    rawUrl = "https://pin.it/AbC123",
                    http = http,
                )
            }

            assertSame(failure, error)
        }
    }

    private class FakeHttpClient(
        private val finalUrl: String,
    ) : UrlConnectionHttpClient() {
        var resolvedUrl: String? = null

        override fun resolveFinalUrl(url: String): String {
            resolvedUrl = url
            return finalUrl
        }
    }
}
