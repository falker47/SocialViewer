package io.github.falker47.socialviewer.ui.player

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import io.github.falker47.socialviewer.R
import io.github.falker47.socialviewer.domain.SocialContent
import io.github.falker47.socialviewer.ui.EmbedErrorCode
import io.github.falker47.socialviewer.ui.ViewerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayerActionsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun shareIntentCarriesOnlyTheLink() {
        val inner = buildShareIntent("https://x.com/a/status/1")
            .getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(Intent.ACTION_SEND, inner.action)
        assertEquals("text/plain", inner.type)
        assertEquals("https://x.com/a/status/1", inner.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun copyPutsLinkOnClipboard() {
        copyLink(context, "https://bsky.app/profile/a/post/1")
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip!!
        assertEquals("https://bsky.app/profile/a/post/1", clip.getItemAt(0).text.toString())
    }

    @Test
    fun copyConfirmationOnlyBelowAndroid13() {
        assertTrue(shouldConfirmCopy(32))
        assertFalse(shouldConfirmCopy(33))
    }

    @Test
    fun nothingIsShareableBeforeReady() {
        assertNull(shareableUrl(ViewerState.Loading("https://vm.tiktok.com/ZM1/?_t=raw")))
        assertNull(shareableUrl(ViewerState.Error("t", "m", "https://vm.tiktok.com/ZM1/?_t=raw")))
        val content = SocialContent(
            "tiktok", "TikTok", "https://www.tiktok.com/@a/video/1?_t=x", null, null,
            "https://www.tiktok.com/", "", shareUrl = "https://www.tiktok.com/@a/video/1",
        )
        assertEquals("https://www.tiktok.com/@a/video/1", shareableUrl(ViewerState.Ready(content)))
    }

    @Test
    fun openIsDisabledOnlyBeforeResolve() {
        val open = {}
        assertNull(playerOpenAction(ViewerState.Loading("https://x.com/a/status/1"), open))
        assertEquals(open, playerOpenAction(ViewerState.Error("t", "m", "https://x.com/a/status/1"), open))
        assertNull(playerOpenAction(ViewerState.Error("t", "m", null), null))
        val content = SocialContent(
            "x", "X", "https://x.com/a/status/1", null, null, "https://platform.twitter.com/", "",
        )
        assertEquals(open, playerOpenAction(ViewerState.Ready(content), open))
    }

    @Test
    fun errorCopyMapping() {
        assertEquals(R.string.stage_error_unavailable_title, stageErrorCopyFor(EmbedErrorCode.UNAVAILABLE).titleRes)
        assertEquals(R.string.stage_error_load_title, stageErrorCopyFor(EmbedErrorCode.TIMEOUT).titleRes)
        assertEquals(R.string.stage_error_load_body, stageErrorCopyFor(EmbedErrorCode.SCRIPT).bodyRes)
    }

    @Test
    fun reelBlockedCopyPointsToTheOpenActionInEnglish() {
        val copy = context.getString(R.string.instagram_reel_qa_navigation_blocked)
        assertTrue(copy, copy.contains(context.getString(R.string.action_open)))
        assertFalse(copy, copy.contains("Watch on web"))
    }

    @Test
    @Config(qualifiers = "it")
    fun reelBlockedCopyPointsToTheOpenActionInItalian() {
        val copy = context.getString(R.string.instagram_reel_qa_navigation_blocked)
        assertTrue(copy, copy.contains(context.getString(R.string.action_open)))
        assertFalse(copy, copy.contains("Guarda sul web"))
    }

    @Test
    fun stageLoadErrorTitleUsesTheTypographicApostrophe() {
        // The rest of values/strings.xml uses the typographic apostrophe.
        assertEquals("Can’t load this content", context.getString(R.string.stage_error_load_title))
    }
}
