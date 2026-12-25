package io.github.falker47.socialviewer.provider

import android.net.Uri
import io.github.falker47.socialviewer.domain.SocialContent
import io.github.falker47.socialviewer.domain.StageKind

interface SocialProvider {
    val id: String
    val displayName: String

    fun supports(uri: Uri): Boolean

    /**
     * Explain a recognized but unsupported destination using local URL checks only.
     * This diagnostic does not make the URL eligible for resolution.
     */
    fun unsupportedUrlError(uri: Uri): Exception? = null

    /** Best-effort stage shape for a supported URL, known before resolution. */
    fun expectedStage(uri: Uri): StageKind = StageKind.POST

    /**
     * Resolve a public social URL into renderable content.
     *
     * Implementations must use official/public embedding mechanisms where available.
     * They must not bypass authentication, access controls, or private-content gates.
     */
    fun resolve(uri: Uri): SocialContent
}

class ProviderContentUnavailableException(
    val providerName: String,
    val technicalDetail: String,
) : IllegalStateException(technicalDetail)

/** The content exists, but the provider does not allow it to be embedded. */
class ProviderNotEmbeddableException(
    val providerName: String,
    val technicalDetail: String,
) : IllegalStateException(technicalDetail)

class ProviderPolicyBlockedException(
    val providerName: String,
    val userMessage: String,
    val technicalDetail: String,
) : IllegalStateException(technicalDetail)

class ProviderConfigurationException(
    val providerName: String,
    val userMessage: String,
    val technicalDetail: String,
) : IllegalStateException(technicalDetail)

