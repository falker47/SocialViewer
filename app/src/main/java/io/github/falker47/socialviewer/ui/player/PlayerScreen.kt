package io.github.falker47.socialviewer.ui.player

import androidx.compose.foundation.background
import android.app.Activity
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.falker47.socialviewer.BuildConfig
import io.github.falker47.socialviewer.domain.SocialContent
import io.github.falker47.socialviewer.domain.StageKind
import io.github.falker47.socialviewer.preview.RedditPagePreview
import io.github.falker47.socialviewer.provider.ProviderHint
import io.github.falker47.socialviewer.provider.instagram.InstagramUrlPolicy
import io.github.falker47.socialviewer.ui.EmbedErrorCode
import io.github.falker47.socialviewer.ui.EmbedWebView
import io.github.falker47.socialviewer.ui.InstagramReelQaWebView
import io.github.falker47.socialviewer.ui.SocialViewerTheme
import io.github.falker47.socialviewer.ui.ViewerState

/** The provider's hint names the stage before resolve; the resolved content decides after. */
internal fun playerStage(state: ViewerState, hint: ProviderHint?): StageKind? = when (state) {
    is ViewerState.Ready -> state.content.stage
    is ViewerState.Loading, is ViewerState.Error -> hint?.stage ?: StageKind.POST
    ViewerState.Home, is ViewerState.XConsent -> null
}

/** What covers the stage; null once the embed is ready. */
internal sealed interface StageOverlay {
    data object Loader : StageOverlay
    data class ResolveFailed(val title: String, val message: String) : StageOverlay
    data class EmbedFailed(val code: EmbedErrorCode) : StageOverlay
}

internal fun stageOverlay(state: ViewerState, embedReady: Boolean, stageError: EmbedErrorCode?): StageOverlay? =
    when {
        state is ViewerState.Error -> StageOverlay.ResolveFailed(state.title, state.message)
        // A failure wins over a later ready (Instagram's error page still "finishes").
        stageError != null -> StageOverlay.EmbedFailed(stageError)
        embedReady -> null
        else -> StageOverlay.Loader
    }

/** Landscape on a ready VIDEO stage hides every bar so the player fills the screen. */
internal fun isImmersive(landscape: Boolean, state: ViewerState, stage: StageKind?, stageFailed: Boolean): Boolean =
    landscape && stage == StageKind.VIDEO && state is ViewerState.Ready && !stageFailed

@Composable
internal fun PlayerScreen(
    state: ViewerState,
    hint: ProviderHint?,
    darkTheme: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenOriginal: (() -> Unit)?,
    onLinkCopied: () -> Unit,
    modifier: Modifier = Modifier,
    onSystemBarsShown: () -> Unit = {},
) {
    val stage = playerStage(state, hint) ?: return
    val context = LocalContext.current
    val content = (state as? ViewerState.Ready)?.content
    var embedReady by remember(content) { mutableStateOf(false) }
    var stageError by remember(content) { mutableStateOf<EmbedErrorCode?>(null) }
    val thumbnail = rememberStageThumbnail(content?.thumbnailUrl?.takeIf { stage == StageKind.VIDEO })
    val providerName = content?.providerName ?: hint?.providerName
    val shareUrl = shareableUrl(state)
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val immersive = isImmersive(landscape, state, stage, stageFailed = stageError != null)

    DisposableEffect(immersive) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (immersive && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (immersive) {
                controller?.show(WindowInsetsCompat.Type.systemBars())
                // The system may reset the icon appearance: the app re-applies its theme.
                onSystemBarsShown()
            }
        }
    }
    // The VIDEO stage is black in both themes, so its chrome and overlays read in the dark scheme.
    SocialViewerTheme(darkTheme = darkTheme || stage == StageKind.VIDEO) {
        // Behind the system bars and the strips too: they sit outside the app Scaffold's theme.
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Column(modifier = modifier.fillMaxSize()) {
                if (!immersive) {
                    PlayerTopBar(
                        providerId = content?.providerId ?: hint?.providerId,
                        providerName = providerName,
                        authorName = content?.authorName,
                        onBack = onBack,
                    )
                }
                val stageColor = if (stage == StageKind.VIDEO) Color.Black else MaterialTheme.colorScheme.background
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clipToBounds()
                        .background(stageColor),
                ) {
                    if (content != null) {
                        // EmbedWebView fixes its background when created: new content never reuses a view.
                        key(content) {
                            StageRenderer(
                                content = content,
                                darkTheme = darkTheme,
                                onReady = { embedReady = true },
                                onFailed = { stageError = it },
                                // A reload in place (theme change, TikTok's consent reload) shows the
                                // loader again and drops a failure from the previous load.
                                onDocumentStarted = {
                                    embedReady = false
                                    stageError = null
                                },
                            )
                        }
                    }
                    val overlay = stageOverlay(state, embedReady, stageError)
                    if (overlay != null) {
                        // Opaque, so nothing under the overlay shows through or takes touches.
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = stageColor,
                            contentColor = MaterialTheme.colorScheme.onBackground,
                        ) {
                            when (overlay) {
                                is StageOverlay.ResolveFailed -> StageError(
                                    title = overlay.title,
                                    message = overlay.message,
                                    onRetry = onRetry,
                                    onOpenInBrowser = onOpenOriginal,
                                    modifier = Modifier.fillMaxSize(),
                                )

                                is StageOverlay.EmbedFailed -> {
                                    val errorCopy = stageErrorCopyFor(overlay.code)
                                    StageError(
                                        title = stringResource(errorCopy.titleRes),
                                        message = stringResource(errorCopy.bodyRes),
                                        onRetry = onRetry,
                                        onOpenInBrowser = onOpenOriginal,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                                StageOverlay.Loader -> StageLoading(
                                    stage = stage,
                                    providerName = providerName,
                                    thumbnail = thumbnail,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
                if (!immersive && stage == StageKind.VIDEO && content?.title != null) {
                    PlayerInfoStrip(
                        title = content.title,
                        authorName = content.authorName,
                        providerName = content.providerName,
                    )
                }
                if (!immersive) {
                    PlayerActionBar(
                        shareUrl = shareUrl,
                        onShare = { shareUrl?.let { shareLink(context, it) } },
                        onCopy = {
                            shareUrl?.let {
                                copyLink(context, it)
                                onLinkCopied()
                            }
                        },
                        onOpen = playerOpenAction(state, onOpenOriginal),
                    )
                }
            }
        }
    }
}

@Composable
private fun StageRenderer(
    content: SocialContent,
    darkTheme: Boolean,
    onReady: () -> Unit,
    onFailed: (EmbedErrorCode) -> Unit,
    onDocumentStarted: () -> Unit,
) {
    // The same Reel renderer is used in release and both QA variants.
    // Ordinary debug retains oEmbed for differential verification.
    val firstPartyReelUrl = if (
        BuildConfig.INSTAGRAM_REEL_FIRST_PARTY_ENABLED &&
        content.providerId == "instagram"
    ) {
        InstagramUrlPolicy.mobileWebReelUrl(content.canonicalUrl)
    } else {
        null
    }

    if (firstPartyReelUrl != null) {
        InstagramReelQaWebView(
            reelWebUrl = firstPartyReelUrl,
            modifier = Modifier.fillMaxSize(),
            onContentReady = onReady,
            onLoadFailed = { onFailed(EmbedErrorCode.TIMEOUT) },
        )
    } else if (!RedditPagePreview(content.embedHtml, content.documentBaseUrl, Modifier.fillMaxSize(), onReady)) {
        EmbedWebView(
            html = content.embedHtml,
            baseUrl = content.documentBaseUrl,
            reloadOnCookieName = content.reloadOnCookieName,
            darkTheme = darkTheme,
            transparentBackground = content.stage == StageKind.POST,
            awaitsReadySignal = content.awaitsReadySignal,
            embedHosts = content.embedHosts,
            modifier = Modifier.fillMaxSize(),
            onContentReady = onReady,
            onEmbedFailed = onFailed,
            // Only EmbedWebView restarts documents; the Reel and Reddit paths never re-signal.
            onDocumentStarted = onDocumentStarted,
        )
    }
}
