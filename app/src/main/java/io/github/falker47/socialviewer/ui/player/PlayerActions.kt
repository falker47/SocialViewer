package io.github.falker47.socialviewer.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import io.github.falker47.socialviewer.ui.ViewerState

internal fun buildShareIntent(url: String): Intent {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    return Intent.createChooser(send, null)
}

internal fun shareLink(context: Context, url: String) {
    context.startActivity(buildShareIntent(url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

internal fun copyLink(context: Context, url: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("Link", url))
}

/** Android 13+ shows its own clipboard confirmation. */
internal fun shouldConfirmCopy(sdkInt: Int): Boolean = sdkInt < 33

internal fun shareableUrl(state: ViewerState): String? =
    (state as? ViewerState.Ready)?.content?.shareUrl

/** Before resolve every action is disabled, Open included. */
internal fun playerOpenAction(state: ViewerState, onOpenOriginal: (() -> Unit)?): (() -> Unit)? =
    if (state is ViewerState.Loading) null else onOpenOriginal
