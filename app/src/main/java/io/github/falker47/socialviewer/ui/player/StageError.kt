package io.github.falker47.socialviewer.ui.player

import androidx.annotation.StringRes
import io.github.falker47.socialviewer.R
import io.github.falker47.socialviewer.ui.EmbedErrorCode

internal data class StageErrorCopy(@StringRes val titleRes: Int, @StringRes val bodyRes: Int)

internal fun stageErrorCopyFor(code: EmbedErrorCode): StageErrorCopy = when (code) {
    EmbedErrorCode.UNAVAILABLE ->
        StageErrorCopy(R.string.stage_error_unavailable_title, R.string.stage_error_unavailable_body)
    EmbedErrorCode.TIMEOUT, EmbedErrorCode.SCRIPT ->
        StageErrorCopy(R.string.stage_error_load_title, R.string.stage_error_load_body)
}
