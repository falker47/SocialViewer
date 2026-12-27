package io.github.falker47.socialviewer.ui.player

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.falker47.socialviewer.R
import io.github.falker47.socialviewer.ui.EmbedErrorCode

internal data class StageErrorCopy(@StringRes val titleRes: Int, @StringRes val bodyRes: Int)

internal fun stageErrorCopyFor(code: EmbedErrorCode): StageErrorCopy = when (code) {
    EmbedErrorCode.UNAVAILABLE ->
        StageErrorCopy(R.string.stage_error_unavailable_title, R.string.stage_error_unavailable_body)
    EmbedErrorCode.TIMEOUT, EmbedErrorCode.SCRIPT ->
        StageErrorCopy(R.string.stage_error_load_title, R.string.stage_error_load_body)
}

/** Replaces the stage content only; the top bar and action bar stay usable. */
@Composable
internal fun StageError(
    title: String,
    message: String,
    onRetry: () -> Unit,
    onOpenInBrowser: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            // Both buttons share the width of the wider label.
            Column(modifier = Modifier.width(IntrinsicSize.Max).widthIn(min = 200.dp)) {
                Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.retry))
                }
                if (onOpenInBrowser != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onOpenInBrowser, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.open_original))
                    }
                }
            }
        }
    }
}
