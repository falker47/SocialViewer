package io.github.falker47.socialviewer

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.falker47.socialviewer.network.UrlConnectionHttpClient
import io.github.falker47.socialviewer.provider.ProviderRegistry
import io.github.falker47.socialviewer.provider.bluesky.BlueskyProvider
import io.github.falker47.socialviewer.provider.instagram.InstagramProvider
import io.github.falker47.socialviewer.provider.pinterest.PinterestProvider
import io.github.falker47.socialviewer.provider.reddit.RedditProvider
import io.github.falker47.socialviewer.provider.threads.ThreadsProvider
import io.github.falker47.socialviewer.provider.tiktok.TikTokProvider
import io.github.falker47.socialviewer.provider.x.XProvider
import io.github.falker47.socialviewer.provider.youtube.YouTubeProvider
import io.github.falker47.socialviewer.ui.SocialViewerApp
import io.github.falker47.socialviewer.ui.initializeAppLanguage
import io.github.falker47.socialviewer.util.UrlExtractor
import io.github.falker47.socialviewer.util.googleAndroidApiClientHeaders

class MainActivity : AppCompatActivity() {
    private var incomingUrl by mutableStateOf<String?>(null)
    private var resumeToken by mutableStateOf(0)

    private val registry by lazy {
        ProviderRegistry(
            providers = listOf(
                TikTokProvider(UrlConnectionHttpClient()),
                InstagramProvider(
                    http = UrlConnectionHttpClient(),
                    reelPageEnabled = BuildConfig.INSTAGRAM_REEL_FIRST_PARTY_ENABLED,
                ),
                ThreadsProvider(UrlConnectionHttpClient()),
                RedditProvider(UrlConnectionHttpClient()),
                PinterestProvider(UrlConnectionHttpClient()),
                XProvider(UrlConnectionHttpClient()),
                BlueskyProvider(UrlConnectionHttpClient()),
                YouTubeProvider(
                    http = UrlConnectionHttpClient(),
                    apiKey = BuildConfig.YOUTUBE_API_KEY,
                    apiClientHeaders = googleAndroidApiClientHeaders(this),
                ),
            ),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        initializeAppLanguage(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingUrl = extractUrl(intent)

        setContent {
            SocialViewerApp(
                context = this,
                incomingUrl = incomingUrl,
                registry = registry,
                resumeToken = resumeToken,
                onIncomingConsumed = { incomingUrl = null },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        resumeToken += 1
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingUrl = extractUrl(intent)
    }

    private fun extractUrl(intent: Intent): String? = when (intent.action) {
        Intent.ACTION_VIEW -> intent.dataString
        Intent.ACTION_SEND -> UrlExtractor.firstHttpUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
        else -> null
    }
}
