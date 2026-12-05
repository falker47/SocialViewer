package io.github.falker47.socialviewer.ui.player

import io.github.falker47.socialviewer.R
import io.github.falker47.socialviewer.domain.SocialContent
import io.github.falker47.socialviewer.domain.StageKind
import io.github.falker47.socialviewer.provider.ProviderHint
import io.github.falker47.socialviewer.ui.EmbedErrorCode
import io.github.falker47.socialviewer.ui.ViewerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerStateTest {
    private val hint = ProviderHint("youtube", "YouTube", StageKind.VIDEO)
    private val reel = ViewerState.Ready(
        SocialContent(
            "instagram", "Instagram", "https://www.instagram.com/reel/A1/", null, null,
            "https://www.instagram.com/", "", stage = StageKind.VIDEO,
        ),
    )

    @Test fun stageComesFromHintBeforeResolveAndFromContentAfter() {
        assertEquals(StageKind.VIDEO, playerStage(ViewerState.Loading("u"), hint))
        assertEquals(StageKind.POST, playerStage(ViewerState.Loading("u"), null))
        assertNull(playerStage(ViewerState.Home, hint))
        assertNull(playerStage(ViewerState.XConsent("u"), hint))
    }

    @Test fun reelMainFrameFailureShowsTheInStageError() {
        // The Reel renderer reports a main-frame failure as TIMEOUT.
        val overlay = stageOverlay(reel, embedReady = false, stageError = EmbedErrorCode.TIMEOUT)
        assertEquals(StageOverlay.EmbedFailed(EmbedErrorCode.TIMEOUT), overlay)
        assertEquals(R.string.stage_error_load_title, stageErrorCopyFor(EmbedErrorCode.TIMEOUT).titleRes)
    }

    @Test fun failureWinsOverALaterReady() {
        assertEquals(
            StageOverlay.EmbedFailed(EmbedErrorCode.TIMEOUT),
            stageOverlay(reel, embedReady = true, stageError = EmbedErrorCode.TIMEOUT),
        )
    }

    @Test fun loaderUntilReadyThenNothing() {
        assertEquals(StageOverlay.Loader, stageOverlay(ViewerState.Loading("u"), embedReady = false, stageError = null))
        assertEquals(StageOverlay.Loader, stageOverlay(reel, embedReady = false, stageError = null))
        assertNull(stageOverlay(reel, embedReady = true, stageError = null))
    }

    @Test fun resolveErrorShowsItsOwnCopy() {
        assertEquals(
            StageOverlay.ResolveFailed("t", "m"),
            stageOverlay(ViewerState.Error("t", "m", "u"), embedReady = false, stageError = null),
        )
    }

    @Test fun onlyReadyVideoInLandscapeIsImmersive() {
        val ready = ViewerState.Ready(SocialContent("youtube", "YouTube", "u", null, null, "b", "", stage = StageKind.VIDEO))
        assertTrue(isImmersive(true, ready, StageKind.VIDEO, stageFailed = false))
        assertFalse(isImmersive(false, ready, StageKind.VIDEO, false))
        assertFalse(isImmersive(true, ready, StageKind.VIDEO, stageFailed = true))
        assertFalse(isImmersive(true, ViewerState.Loading("u"), StageKind.VIDEO, false))
        assertFalse(isImmersive(true, ViewerState.Error("t", "m", "u"), StageKind.VIDEO, false))
        assertFalse(isImmersive(true, ready, StageKind.POST, false))
    }
}
