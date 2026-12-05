package io.github.falker47.socialviewer.ui.player

import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StageThumbnailTest {
    @Test
    fun sampleSizeTargetsAboutThirtyTwoPixels() {
        assertEquals(1, thumbnailSampleSize(32))
        assertEquals(1, thumbnailSampleSize(20))
        assertEquals(16, thumbnailSampleSize(640))
        assertEquals(32, thumbnailSampleSize(1280))
    }

    @Test
    fun nonHttpsThumbnailIsNeverFetched() {
        val http = object : UrlConnectionHttpClient() {
            override fun getBytes(url: String, maxBytes: Int): ByteArray? = error("must not fetch")
        }
        assertNull(loadStageThumbnail("http://i.ytimg.com/vi/x/hqdefault.jpg", http))
        assertNull(loadStageThumbnail("null", http))
    }

    @Test
    fun decodeIsSampledByTheLongerSide() {
        assertEquals(32, thumbnailDecodeSampleSize(1280, 720))
        assertEquals(32, thumbnailDecodeSampleSize(720, 1280))
        // A very tall image would otherwise decode at full height (32 x 100000 pixels).
        assertEquals(2048, thumbnailDecodeSampleSize(32, 100_000))
        assertEquals(1, thumbnailDecodeSampleSize(20, 30))
    }

    @Test
    fun outOfMemoryFallsBackSilently() {
        val http = object : UrlConnectionHttpClient() {
            override fun getBytes(url: String, maxBytes: Int): ByteArray? = throw OutOfMemoryError("test")
        }
        assertNull(loadStageThumbnail("https://i.ytimg.com/vi/x/hqdefault.jpg", http))
    }
}
