package io.github.falker47.socialviewer.ui

import android.os.Looper
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import io.github.falker47.socialviewer.provider.EMBED_THEME_TOKEN
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** PlayerScreen resets its stage flags on every document start, so each one must be reported. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmbedWebViewDocumentStartTest {
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()

    @After fun tearDown() {
        CookieManager.getInstance().removeAllCookies(null)
        activity.pause().stop().destroy()
    }

    private fun idle(millis: Long = 100) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    @Test
    fun newDocumentThemeReloadAndCookieReloadEachStartADocument() {
        val baseUrl = "https://www.tiktok.com/"
        val dark = mutableStateOf(false)
        var starts = 0
        activity.get().setContent {
            EmbedWebView(
                html = "<html data-sv-theme=\"$EMBED_THEME_TOKEN\"></html>",
                baseUrl = baseUrl,
                reloadOnCookieName = "cookie-consent",
                darkTheme = dark.value,
                onDocumentStarted = { starts++ },
            )
        }
        idle()
        assertEquals("first document", 1, starts)

        dark.value = true
        idle()
        assertEquals("theme change reloads the document in place", 2, starts)

        CookieManager.getInstance().setCookie(baseUrl, "cookie-consent=1")
        idle(1_000)
        assertEquals("consent cookie reloads the same document once", 3, starts)

        idle(1_000)
        assertEquals(3, starts)
    }
}
