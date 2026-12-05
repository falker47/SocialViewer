package io.github.falker47.socialviewer.domain

enum class StageKind { VIDEO, POST }

data class SocialContent(
    val providerId: String,
    val providerName: String,
    val canonicalUrl: String,
    val title: String?,
    val authorName: String?,
    val documentBaseUrl: String,
    val embedHtml: String,
    val reloadOnCookieName: String? = null,
    val stage: StageKind = StageKind.POST,
    val thumbnailUrl: String? = null,
    val shareUrl: String = canonicalUrl,
    val awaitsReadySignal: Boolean = false,
    /** The embed's own script, iframe and player hosts: a connectivity error there fails the stage. */
    val embedHosts: Set<String> = emptySet(),
)
