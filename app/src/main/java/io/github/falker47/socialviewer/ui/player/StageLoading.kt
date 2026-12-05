package io.github.falker47.socialviewer.ui.player

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.falker47.socialviewer.R
import io.github.falker47.socialviewer.domain.StageKind
import io.github.falker47.socialviewer.ui.FocusFrameMark

internal const val THUMBNAIL_VEIL_ALPHA = 0.4f

/** Pill behind the label over a thumbnail: at least 4.5:1 even over a white image. */
internal const val LOADING_LABEL_SCRIM_ALPHA = 0.55f

/** The full skeleton card plus the label is about 310 dp tall; below this it would be clipped. */
private val SKELETON_MEDIA_MIN_HEIGHT = 340.dp

internal fun skeletonShowsMedia(maxHeight: Dp): Boolean = maxHeight >= SKELETON_MEDIA_MIN_HEIGHT

/** The single loading visual inside the stage, before resolve and until the embed is ready. */
@Composable
internal fun StageLoading(
    stage: StageKind,
    providerName: String?,
    thumbnail: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val animate = remember(context) { animationsEnabled(context) }
    val label = if (providerName != null) {
        stringResource(R.string.loading_from_provider, providerName)
    } else {
        stringResource(R.string.loading_content)
    }
    when (stage) {
        StageKind.VIDEO -> Box(
            modifier = modifier.background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnail != null) {
                // The tiny decoded thumbnail upscaled with filtering is the blur.
                Image(
                    bitmap = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Low,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = THUMBNAIL_VEIL_ALPHA)))
            }
            if (animate) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopCenter),
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LoadingMark(animate)
                Spacer(Modifier.height(20.dp))
                LoadingLabel(label, onImage = thumbnail != null)
            }
        }

        StageKind.POST -> BoxWithConstraints(
            modifier = modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val showMedia = skeletonShowsMedia(maxHeight)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SkeletonCard(
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    showMedia = showMedia,
                )
                Spacer(Modifier.height(20.dp))
                LoadingLabel(label)
            }
        }
    }
}

@Composable
private fun LoadingMark(animate: Boolean) {
    val pulse: State<Float>? = if (animate) {
        rememberInfiniteTransition(label = "focus-frame").animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "focus-frame-alpha",
        )
    } else {
        null
    }
    FocusFrameMark(
        modifier = Modifier.size(72.dp).graphicsLayer { alpha = pulse?.value ?: 1f },
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun LoadingLabel(text: String, onImage: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = if (onImage) {
            Modifier
                .background(Color.Black.copy(alpha = LOADING_LABEL_SCRIM_ALPHA), RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        } else {
            Modifier
        },
    )
}

@Composable
private fun SkeletonCard(modifier: Modifier = Modifier, showMedia: Boolean = true) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBlock(Modifier.size(40.dp), CircleShape)
                Spacer(Modifier.width(12.dp))
                Column {
                    SkeletonBlock(Modifier.width(120.dp).height(12.dp))
                    Spacer(Modifier.height(8.dp))
                    SkeletonBlock(Modifier.width(80.dp).height(10.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            SkeletonLine(1f)
            SkeletonLine(0.92f)
            SkeletonLine(0.6f)
            if (showMedia) {
                Spacer(Modifier.height(4.dp))
                SkeletonBlock(Modifier.fillMaxWidth().height(120.dp), RoundedCornerShape(8.dp))
            }
        }
    }
}

@Composable
private fun SkeletonLine(fraction: Float) {
    SkeletonBlock(Modifier.fillMaxWidth(fraction).height(10.dp))
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SkeletonBlock(
    modifier: Modifier,
    shape: Shape = RoundedCornerShape(4.dp),
) {
    Box(modifier.background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f), shape))
}

/** "Remove animations" sets the animator duration scale to 0: nothing pulses or moves. */
private fun animationsEnabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
