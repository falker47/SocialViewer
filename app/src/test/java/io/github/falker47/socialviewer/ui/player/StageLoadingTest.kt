package io.github.falker47.socialviewer.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StageLoadingTest {
    @Test
    fun compactPostStageDropsTheSkeletonMediaBlock() {
        // Landscape phone stage: about 230 dp between the top bar and the action bar.
        assertFalse(skeletonShowsMedia(230.dp))
        assertFalse(skeletonShowsMedia(339.dp))
        assertTrue(skeletonShowsMedia(340.dp))
        assertTrue(skeletonShowsMedia(600.dp))
    }

    @Test
    fun loadingLabelStaysReadableOverAWhiteThumbnail() {
        // The VIDEO stage is always dark: its label is the dark scheme's onSurfaceVariant.
        val label = Color(0xFFBEC9C6)
        val veiledWhite = Color.Black.copy(alpha = THUMBNAIL_VEIL_ALPHA).compositeOver(Color.White)
        val behindLabel = Color.Black.copy(alpha = LOADING_LABEL_SCRIM_ALPHA).compositeOver(veiledWhite)
        val contrast = (label.luminance() + 0.05f) / (behindLabel.luminance() + 0.05f)
        assertTrue("contrast $contrast", contrast >= 4.5f)
    }
}
