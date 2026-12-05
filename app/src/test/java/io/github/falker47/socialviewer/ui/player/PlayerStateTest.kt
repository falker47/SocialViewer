package io.github.falker47.socialviewer.ui.player

import io.github.falker47.socialviewer.domain.StageKind
import io.github.falker47.socialviewer.provider.ProviderHint
import io.github.falker47.socialviewer.ui.ViewerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerStateTest {
    private val hint = ProviderHint("youtube", "YouTube", StageKind.VIDEO)

    @Test fun stageComesFromHintBeforeResolveAndFromContentAfter() {
        assertEquals(StageKind.VIDEO, playerStage(ViewerState.Loading("u"), hint))
        assertEquals(StageKind.POST, playerStage(ViewerState.Loading("u"), null))
        assertNull(playerStage(ViewerState.Home, hint))
        assertNull(playerStage(ViewerState.XConsent("u"), hint))
    }
}
