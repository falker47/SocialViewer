# Embed Stage ("palco") Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the black embed slab with a two-mode stage (VIDEO full-bleed, POST card on the app theme). The player gets a native top bar and a Share / Copy link / Open action bar. The stage shows one native loading visual and native in-stage errors.

**Architecture:** Compose owns chrome, loading and errors. Provider HTML only renders the embed and reports `sv:ready` / `sv:error:<code>` through `document.title`, read by `WebChromeClient.onReceivedTitle`. The theme reaches POST documents through a `__SV_THEME__` token substituted at render time. The player moves out of `SocialViewerApp.kt` into `ui/player/`.

**Tech Stack:** Kotlin, Jetpack Compose Material 3 (BOM 2026.09.00, material-icons-extended), Android WebView, JUnit 4 + Robolectric 4.17 (`@Config(sdk = [35])`).

**Spec:** `docs/superpowers/specs/2026-12-05-embed-stage-design.md` (approved 05/12/2026). Read it with this plan.

## Global Constraints

- minSdk 26, targetSdk 37. No new dependencies: no image library, no `androidx.webkit`. No `addJavascriptInterface`.
- AD-002 official embeds only. AD-006: never cover, restyle or script YouTube player surfaces. AD-008: the X consent gate stays as it is.
- All user-facing text lives in `values/strings.xml` and `values-it/strings.xml`. No UI literal is left in provider HTML.
- Share and Copy use `SocialContent.shareUrl`. The Instagram Reel continuation URL (`InstagramUrlPolicy.mobileWebReelUrl`) is used for Open only.
- `RedditPageWebView` internals stay unchanged: its own bar, warnings, consent overlay, covers and immediate ready. The Reddit oEmbed path stays untouched.
- TikTok's consent banner stays visible and tappable. The cookie-triggered reload in `EmbedWebView` stays.
- The 13 s safety reveal (`EMBED_REVEAL_FALLBACK_MS`) stays.
- POST card: max width 560 CSS px (= dp in WebView), 16 px side margin.
- Every action touch target is ≥ 48 dp. With animator duration scale 0, nothing pulses or animates.
- Existing tests are updated, never deleted.
- Work on branch `feature/embed-stage`, created from `b619ace`. Commits stay local; do not push.
- Gradle from Git Bash: `./gradlew`. Single test: `./gradlew testDebugUnitTest --tests "<fqcn>"`.

## Review Focus

1. **TikTok links pasted with tracking** (`?_r=1&_t=…`, `web_id`, short links that redirect with a query) must share and copy as `https://www.tiktok.com/@user/video|photo/<id>`. Test owned by Task 2.
2. **An unknown `sv:error:<code>`** (a future document typo) must show the generic load error, never leave the loader spinning until the 13 s reveal. Test owned by Task 3.
3. **A thumbnail with no `Content-Length`** (chunked) larger than 1.5 MB must be abandoned at the cap, not read whole. Test owned by Task 5.
4. **Landscape on a VIDEO stage that is still resolving or shows an error** must keep the chrome and the Retry/Open buttons reachable. Only a ready VIDEO goes immersive. Test owned by Task 8.
5. **Share and Copy before Ready, or on a resolve error,** must be disabled and must never send the raw pasted URL. Test owned by Task 6.

---

### Task 1: Stage model and provider hint

**Files:**
- Modify: `app/src/main/java/io/github/falker47/socialviewer/domain/SocialContent.kt`
- Modify: `app/src/main/java/io/github/falker47/socialviewer/provider/SocialProvider.kt`
- Modify: `app/src/main/java/io/github/falker47/socialviewer/provider/ProviderRegistry.kt`
- Test: `app/src/test/java/io/github/falker47/socialviewer/provider/ProviderRegistryTest.kt`

**Interfaces:**
- Produces:
  - `enum class StageKind { VIDEO, POST }` (in `SocialContent.kt`, package `domain`).
  - `SocialContent` gains, after `reloadOnCookieName`: `val stage: StageKind = StageKind.POST`, `val thumbnailUrl: String? = null`, `val shareUrl: String = canonicalUrl`, `val awaitsReadySignal: Boolean = false`.
  - `SocialProvider.expectedStage(uri: Uri): StageKind`, default `StageKind.POST`.
  - `data class ProviderHint(val providerId: String, val providerName: String, val stage: StageKind)` (package `provider`).
  - `ProviderRegistry.hintFor(rawUrl: String): ProviderHint?` returns the supporting provider's `id`, `displayName` and `expectedStage(uri)`, or `null`.

- [ ] **Step 0: Create the branch**

Run: `git switch -c feature/embed-stage b619ace`
Expected: `Switched to a new branch 'feature/embed-stage'`. Untracked files stay. Then `git add docs/superpowers/specs/2026-12-05-embed-stage-design.md docs/superpowers/plans/2026-12-05-embed-stage.md && git commit -m "docs: embed stage spec and plan"`.

- [ ] **Step 1: Write the failing tests** in `ProviderRegistryTest`

```kotlin
@Test fun hintForVideoProvidersIsVideo() {
    val hint = registry.hintFor("https://www.youtube.com/watch?v=dQw4w9WgXcQ")!!
    assertEquals("youtube", hint.providerId)
    assertEquals(StageKind.VIDEO, hint.stage)
    assertEquals(StageKind.VIDEO, registry.hintFor("https://www.tiktok.com/@a/video/123")!!.stage)
    assertEquals(StageKind.VIDEO, registry.hintFor("https://www.instagram.com/reel/ABC123def/")!!.stage)
}
@Test fun hintForPostProvidersIsPost() {
    assertEquals(StageKind.POST, registry.hintFor("https://www.instagram.com/p/ABC123def/")!!.stage)
    assertEquals(StageKind.POST, registry.hintFor("https://x.com/a/status/1")!!.stage)
}
@Test fun hintForUnsupportedUrlIsNull() {
    assertNull(registry.hintFor("https://example.com/x"))
}
```

Reuse the registry fixture the file already builds. If a URL above does not pass that provider's policy, use the form its URL-policy test accepts.

- [ ] **Step 2: Run and confirm failure**

Run: `./gradlew testDebugUnitTest --tests "io.github.falker47.socialviewer.provider.ProviderRegistryTest"`
Expected: compilation FAIL, because `hintFor` and `StageKind` do not exist yet.

- [ ] **Step 3: Implement the model, `expectedStage` and `hintFor`**

Overrides:
- `TikTokProvider` and `YouTubeProvider` return `VIDEO`.
- `InstagramProvider` returns `VIDEO` when the first path segment is `reel` or `reels`, otherwise `POST`. A `/share/` link is `POST` until resolved, which is accepted.

- [ ] **Step 4: Run the tests, then the whole suite**

Run: `./gradlew testDebugUnitTest`
Expected: PASS. The new fields have defaults, so existing tests compile unchanged.

- [ ] **Step 5: Commit**: `feat(model): stage kind, share url and provider hint`

---

### Task 2: Providers fill stage, thumbnail, share URL and signal flag

**Files:**
- Modify: `provider/tiktok/TikTokProvider.kt`, `provider/youtube/YouTubeProvider.kt`, `provider/instagram/InstagramProvider.kt`, `provider/x/XProvider.kt`, `provider/bluesky/BlueskyProvider.kt`, `provider/pinterest/PinterestProvider.kt`. Threads and Reddit need no change: the defaults are right.
- Test: the matching `*ProviderTest.kt` / `TikTokPhotoResolutionTest.kt`

**Interfaces:**
- Consumes: Task 1 fields.
- Produces:
  - `internal fun tiktokShareUrl(canonical: String): String`: scheme + host + path, with no query and no fragment.
  - Provider values, per provider:

| Provider | stage | thumbnailUrl | shareUrl | awaitsReadySignal |
|---|---|---|---|---|
| TikTok | VIDEO | oEmbed `thumbnail_url` (null when metadata is null) | `tiktokShareUrl(canonical)` | true |
| YouTube | VIDEO | `snippet.thumbnails.high.url` | default | false |
| Instagram | VIDEO if `InstagramUrlPolicy.mobileWebReelUrl(canonicalUrl) != null`, else POST | oEmbed `thumbnail_url` if present | default | false |
| X, Bluesky, Pinterest | POST | null | default | true |

- [ ] **Step 1: Write the failing tests**

```kotlin
// TikTokPhotoResolutionTest
@Test fun shareUrlDropsTrackingQueryButCanonicalKeepsIt() {
    val content = TikTokProvider(FakeHttp(/* existing photo fixture */)).resolve(Uri.parse(photo))
    assertEquals(photo, content.canonicalUrl)   // unchanged behaviour
    assertEquals("https://www.tiktok.com/@carlocalendaofficial/photo/7690935067106905377", content.shareUrl)
    assertEquals(StageKind.VIDEO, content.stage)
    assertTrue(content.awaitsReadySignal)
}
// TikTokProviderTest
@Test fun tiktokShareUrlStripsQueryAndFragment() {
    assertEquals("https://www.tiktok.com/@a/video/1",
        tiktokShareUrl("https://www.tiktok.com/@a/video/1?_r=1&_t=x&web_id=9#c"))
}
```

Add one assertion per other provider to its existing successful-resolve test:
- YouTube: `stage == VIDEO`, `thumbnailUrl == <fixture high url>`; add `thumbnails.high.url` to the fixture if it is missing.
- Instagram: a Reel fixture gives `VIDEO`, a post fixture gives `POST`.
- X, Bluesky, Pinterest: `stage == POST` and `awaitsReadySignal`.
- Each: `shareUrl == canonicalUrl`.

- [ ] **Step 2: Run and confirm failure**: `./gradlew testDebugUnitTest --tests "io.github.falker47.socialviewer.provider.*"`. Expected: the new assertions FAIL.
- [ ] **Step 3: Set the fields in each provider's `SocialContent(...)` call per the table**
- [ ] **Step 4: Run the provider tests**. Expected: PASS, and no existing assertion changed.
- [ ] **Step 5: Commit**: `feat(providers): stage, thumbnail and clean share url per provider`

---

### Task 3: Ready/error signal, theme substitution and Reel load failure

**Files:**
- Create: `app/src/main/java/io/github/falker47/socialviewer/ui/EmbedSignal.kt`. Plan decision: it lives in `ui` next to `EmbedWebView`, not in `ui/player/`, so `ui` does not depend on `ui.player`.
- Modify: `ui/EmbedFullscreenController.kt`, `ui/EmbedWebView.kt`, `ui/InstagramReelQaWebView.kt`
- Test: create `app/src/test/java/io/github/falker47/socialviewer/ui/EmbedSignalTest.kt`. Modify `EmbedFullscreenControllerTest.kt` and `InstagramReelQaBoundaryTest.kt`.

**Interfaces:**
- Consumes: `EMBED_THEME_TOKEN` from Task 4. Define it in this task in `provider/EmbedDocumentKit.kt` as `internal const val EMBED_THEME_TOKEN = "__SV_THEME__"`; Task 4 adds the rest of that file.
- Produces:
  - `internal enum class EmbedErrorCode { UNAVAILABLE, TIMEOUT, SCRIPT }`
  - `internal sealed interface EmbedSignal { data object Ready : EmbedSignal; data class Failed(val code: EmbedErrorCode) : EmbedSignal }`
  - `internal fun parseEmbedSignal(title: String?): EmbedSignal?`
  - `internal fun themedEmbedHtml(html: String, darkTheme: Boolean): String` replaces every token with `dark` / `light`.
  - `EmbedFullscreenController(context: Context, onSignal: (WebView, EmbedSignal) -> Unit = { _, _ -> })` overrides `onReceivedTitle`.
  - `EmbedWebView(html, baseUrl, reloadOnCookieName = null, darkTheme: Boolean = false, transparentBackground: Boolean = false, awaitsReadySignal: Boolean = false, modifier = Modifier, onContentReady = {}, onEmbedFailed: (EmbedErrorCode) -> Unit = {})`
  - `InstagramReelQaWebView(reelWebUrl, modifier = Modifier, onContentReady = {}, onLoadFailed: () -> Unit = {})`

- [ ] **Step 1: Write the failing tests**

```kotlin
class EmbedSignalTest {
    @Test fun parsesReadyAndKnownErrors() {
        assertEquals(EmbedSignal.Ready, parseEmbedSignal("sv:ready"))
        assertEquals(EmbedSignal.Failed(EmbedErrorCode.UNAVAILABLE), parseEmbedSignal("sv:error:unavailable"))
        assertEquals(EmbedSignal.Failed(EmbedErrorCode.TIMEOUT), parseEmbedSignal("sv:error:timeout"))
        assertEquals(EmbedSignal.Failed(EmbedErrorCode.SCRIPT), parseEmbedSignal("sv:error:script"))
    }
    @Test fun unknownErrorCodeIsGenericFailure() {           // Review Focus 2
        assertEquals(EmbedSignal.Failed(EmbedErrorCode.SCRIPT), parseEmbedSignal("sv:error:bogus"))
        assertEquals(EmbedSignal.Failed(EmbedErrorCode.SCRIPT), parseEmbedSignal("sv:error:"))
    }
    @Test fun nonSignalTitlesAreIgnored() {
        listOf(null, "", "X", "about:blank", "https://x.com/", "sv:", "sv:readyish", " sv:ready")
            .forEach { assertNull(it, parseEmbedSignal(it)) }
    }
    @Test fun themeTokenIsReplacedAndKeyDiffersByTheme() {
        val doc = "<html data-sv-theme=\"__SV_THEME__\"><meta content=\"__SV_THEME__\">"
        assertEquals("<html data-sv-theme=\"dark\"><meta content=\"dark\">", themedEmbedHtml(doc, true))
        assertNotEquals(themedEmbedHtml(doc, true).hashCode(), themedEmbedHtml(doc, false).hashCode())
    }
}
// EmbedFullscreenControllerTest
@Test fun titleSignalsReachTheCallbackAndOthersDoNot() {
    val seen = mutableListOf<EmbedSignal>()
    val chrome = EmbedFullscreenController(activity) { _, s -> seen += s }
    val view = WebView(activity)
    chrome.onReceivedTitle(view, "Some page"); chrome.onReceivedTitle(view, "sv:ready")
    assertEquals(listOf<EmbedSignal>(EmbedSignal.Ready), seen)
}
// InstagramReelQaBoundaryTest: add to firstPartyReelPageIsRestrictedToCanonicalInstagramReels
assertTrue(page.contains("override fun onReceivedError("))
assertTrue(page.contains("onLoadFailed"))
```

- [ ] **Step 2: Run and confirm failure**: `./gradlew testDebugUnitTest --tests "io.github.falker47.socialviewer.ui.*"`. Expected: compilation FAIL.
- [ ] **Step 3: Implement**
  - `parseEmbedSignal`: exact `sv:ready`; prefix `sv:error:` maps the suffix to a code, and an unknown or empty suffix gives `SCRIPT`; anything else gives `null`.
  - `EmbedWebView`:
    - Load `themedEmbedHtml(html, darkTheme)`. The document key is computed from the substituted HTML, so it already includes the theme.
    - Background: `Color.TRANSPARENT` when `transparentBackground`, else `BLACK`.
    - When `awaitsReadySignal`, `onPageFinished` does not reveal.
    - On `Ready` for the current document (`view.tag == documentKey`), call `revealIfCurrent`.
    - On `Failed`, keep the view hidden and call `onEmbedFailed(code)` once per document key.
    - The fallback reveal and the cookie reload are unchanged.
  - `InstagramReelQaWebView`: `onReceivedError` with `request.isForMainFrame` calls `onLoadFailed()` once.
- [ ] **Step 4: Run the `ui.*` tests, then the full suite**. Expected: PASS. `sharedWebViewWiresAndDisposesTheFullscreenController` still passes.
- [ ] **Step 5: Commit**: `feat(embed): title signal, theme token and reel load failure`

---

### Task 4: Provider documents on the stage

**Files:**
- Modify: `provider/EmbedDocumentKit.kt` (created in Task 3)
- Modify the document builders: `xDocument` (X), `blueskyDocument`, `pinterestDocument`, `threadsDocument`, `instagramDocument`, `TikTokProvider.playerHtml`. Do not touch `youtubeDocument` (AD-006) or `redditDocument`.
- Test: create `app/src/test/java/io/github/falker47/socialviewer/provider/EmbedDocumentsTest.kt`, and update the existing document assertions in the provider tests.

**Interfaces:**
- Produces:
  - `internal fun embedSignalScript(): String`: an inline `<script>` that defines `window.svSignal(state)`. It sets `document.title = 'sv:' + state` once per document; later calls are ignored.
  - `internal fun postDocument(head: String, body: String, cardShadow: Boolean = true): String`:
    - `<html data-sv-theme="__SV_THEME__">`;
    - `html, body { background: transparent }`;
    - body is a flex column, centred horizontally;
    - `#sv-card { width: 100%; max-width: 560px }` with 16 px side padding;
    - vertically centred when shorter than the viewport, using the `innerHeight` fit from today's Pinterest document, moved here;
    - CSS variable `--sv-text` set from `colorScheme.onBackground` of the matching scheme in `Branding.kt`;
    - shadow only under `html[data-sv-theme="light"] #sv-card.sv-shadow`, `border-radius: 12px` by default;
    - includes `embedSignalScript()`.
  - Signal mapping (decided):

| Document | ready | errors |
|---|---|---|
| X | iframe rendered → `ready` | script `onerror` → `error:script`; 12 s without iframe → `error:timeout` |
| Bluesky | iframe rendered → `ready` | 12 s → `error:timeout` |
| Pinterest | rendered → `ready` | `data-pin-error` → `error:unavailable`; 10 s → `error:timeout` |
| TikTok | existing `reveal()` → `ready` (includes `onPlayerError` and the 6 s fallback) | none |
| Threads, Instagram | none (page-finished reveal) | none |

  - X head adds `<meta name="twitter:widgets:theme" content="__SV_THEME__">` and keeps `twitter:dnt`.
  - Bluesky adds `data-bluesky-embed-color-mode="__SV_THEME__"` to the provider `<blockquote`, as one first-occurrence replace.
  - Pinterest's `#caption` uses `var(--sv-text)`.
  - TikTok removes the `#loader` element and its CSS; the document stays black.

- [ ] **Step 1: Write the failing tests**

```kotlin
class EmbedDocumentsTest {
    private val post = mapOf(
        "x" to xDocument("<blockquote class=\"twitter-tweet\"></blockquote>"),
        "bluesky" to blueskyDocument("<blockquote class=\"bluesky-embed\"></blockquote>"),
        "pinterest" to pinterestDocument("https://www.pinterest.com/pin/1/", "t"),
        "threads" to threadsDocument("<blockquote></blockquote>"),
        "instagram" to instagramDocument("<blockquote></blockquote>"),
    )
    private val all = post + ("tiktok" to TikTokProvider().playerHtml("1"))

    @Test fun postDocumentsAreThemedAndTransparent() = post.forEach { (id, html) ->
        assertTrue(id, html.contains(EMBED_THEME_TOKEN))
        assertTrue(id, html.contains("background: transparent"))
        assertFalse(id, html.contains("background: #000"))
    }
    @Test fun noUiLiteralsLeftInDocuments() = all.forEach { (id, html) ->
        listOf("Caricamento", "non è disponibile", "Loading", "id=\"status\"", "id=\"loader\"")
            .forEach { assertFalse("$id contains $it", html.contains(it)) }
    }
    @Test fun signallingDocumentsEmitTheirCodes() {
        assertTrue(post.getValue("x").contains("svSignal('error:script')"))
        assertTrue(post.getValue("x").contains("svSignal('error:timeout')"))
        assertTrue(post.getValue("bluesky").contains("svSignal('error:timeout')"))
        assertTrue(post.getValue("pinterest").contains("svSignal('error:unavailable')"))
        listOf("x", "bluesky", "pinterest").forEach { assertTrue(it, post.getValue(it).contains("svSignal('ready')")) }
        assertTrue(all.getValue("tiktok").contains("svSignal('ready')"))
    }
    @Test fun providerThemeHooks() {
        assertTrue(post.getValue("x").contains("name=\"twitter:widgets:theme\" content=\"__SV_THEME__\""))
        assertTrue(post.getValue("bluesky").contains("data-bluesky-embed-color-mode=\"__SV_THEME__\""))
    }
    @Test fun youtubeDocumentIsUntouched() {
        assertFalse(youtubeDocument("dQw4w9WgXcQ").contains("svSignal"))
    }
}
```

If a builder takes different arguments, use the fixture its provider test already uses. Keep `playerHtmlKeepsOfficialErrorDiagnosticWithoutCoveringProviderUi` passing: the `onPlayerError` diagnostics stay.

- [ ] **Step 2: Run and confirm failure**: `./gradlew testDebugUnitTest --tests "io.github.falker47.socialviewer.provider.*"`
- [ ] **Step 3: Implement the kit and rebuild the five POST builders on `postDocument`; edit the TikTok document**
- [ ] **Step 4: Run the provider tests**. Expected: PASS.
- [ ] **Step 5: Commit**: `feat(documents): themed transparent post cards and ready/error signals`

---

### Task 5: Stage thumbnail fetch

**Files:**
- Modify: `network/UrlConnectionHttpClient.kt`
- Create: `app/src/main/java/io/github/falker47/socialviewer/ui/player/StageThumbnail.kt`
- Test: `UrlConnectionHttpClientTest.kt`; create `app/src/test/java/io/github/falker47/socialviewer/ui/player/StageThumbnailTest.kt`
- Check: `PRIVACY.md`

**Interfaces:**
- Produces:
  - `open fun getBytes(url: String, maxBytes: Int): ByteArray?`: same timeouts and headers as `get`. It returns `null` for a non-2xx response, for a `Content-Length` > `maxBytes`, or as soon as the streamed bytes exceed `maxBytes`.
  - `internal const val THUMBNAIL_MAX_BYTES = 1_500_000`
  - `internal fun thumbnailSampleSize(sourceWidth: Int, targetWidth: Int = 32): Int`: the largest power of two `s` with `sourceWidth / s >= targetWidth`; `1` when `sourceWidth <= targetWidth`.
  - `internal fun loadStageThumbnail(url: String, http: UrlConnectionHttpClient): ImageBitmap?`: `null` unless the scheme is `https`; decodes bounds first, then decodes with `inSampleSize`; any failure gives `null`.
  - `@Composable internal fun rememberStageThumbnail(url: String?): ImageBitmap?`: `produceState` keyed on `url`, loads on `Dispatchers.IO`, memory only.

- [ ] **Step 1: Write the failing tests**

```kotlin
// UrlConnectionHttpClientTest: add server routes "/small" (10 bytes, Content-Length),
// "/big" (Content-Length 2000) and "/chunked" (chunked, 2000 bytes, no Content-Length)
@Test fun getBytesReturnsBodyUnderCap() = withServer { b -> assertEquals(10, UrlConnectionHttpClient().getBytes("$b/small", 1000)!!.size) }
@Test fun getBytesRejectsDeclaredOversize() = withServer { b -> assertNull(UrlConnectionHttpClient().getBytes("$b/big", 1000)) }
@Test fun getBytesStopsChunkedBodyAtCap() = withServer { b -> assertNull(UrlConnectionHttpClient().getBytes("$b/chunked", 1000)) }  // Review Focus 3
@Test fun getBytesReturnsNullOnHttpError() = withServer { b -> assertNull(UrlConnectionHttpClient().getBytes("$b/error", 1000)) }

// StageThumbnailTest (Robolectric)
@Test fun sampleSizeTargetsAboutThirtyTwoPixels() {
    assertEquals(1, thumbnailSampleSize(32)); assertEquals(1, thumbnailSampleSize(20))
    assertEquals(16, thumbnailSampleSize(640)); assertEquals(32, thumbnailSampleSize(1280))
}
@Test fun nonHttpsThumbnailIsNeverFetched() {
    val http = object : UrlConnectionHttpClient() {
        override fun getBytes(url: String, maxBytes: Int): ByteArray? = error("must not fetch")
    }
    assertNull(loadStageThumbnail("http://i.ytimg.com/vi/x/hqdefault.jpg", http))
}
```

- [ ] **Step 2: Run and confirm failure**
- [ ] **Step 3: Implement `getBytes`, the sample size, the loader and the composable**
- [ ] **Step 4: Run the `network.*` and `ui.player.*` tests**. Expected: PASS.
- [ ] **Step 5: PRIVACY.md.** If it lists the hosts or requests the app makes, add one line in the same style (EN, and IT if present): the player fetches a preview image from the provider's own image host (YouTube, TikTok, Instagram), keeps it in memory only, and does not store it. Otherwise make no change.
- [ ] **Step 6: Commit**: `feat(player): bounded in-memory stage thumbnail`

---

### Task 6: Player actions, error copy and strings

**Files:**
- Create: `app/src/main/java/io/github/falker47/socialviewer/ui/player/PlayerActions.kt`, `ui/player/StageError.kt` (copy mapping only in this task)
- Modify: `res/values/strings.xml`, `res/values-it/strings.xml`
- Test: create `app/src/test/java/io/github/falker47/socialviewer/ui/player/PlayerActionsTest.kt`

**Interfaces:**
- Produces:
  - `internal fun buildShareIntent(url: String): Intent`: `ACTION_SEND`, `text/plain`, `EXTRA_TEXT = url`, wrapped by `Intent.createChooser(…, null)`.
  - `internal fun shareLink(context: Context, url: String)` and `internal fun copyLink(context: Context, url: String)`. The clip label is `"Link"`.
  - `internal fun shouldConfirmCopy(sdkInt: Int): Boolean = sdkInt < 33`
  - `internal fun shareableUrl(state: ViewerState): String?`: `content.shareUrl` for `Ready`, otherwise `null`.
  - `internal data class StageErrorCopy(@StringRes val titleRes: Int, @StringRes val bodyRes: Int)` and `internal fun stageErrorCopyFor(code: EmbedErrorCode): StageErrorCopy`
  - String resources, EN / IT, exactly as in spec 7.8:

| name | EN | IT |
|---|---|---|
| `action_share` | Share | Condividi |
| `action_copy_link` | Copy link | Copia link |
| `action_open` | Open | Apri |
| `snackbar_link_copied` | Link copied | Link copiato |
| `loading_from_provider` | Opening from %1$s… | Apertura da %1$s… |
| `stage_error_unavailable_title` | Post not available | Post non disponibile |
| `stage_error_unavailable_body` | It may have been deleted or made private. | Potrebbe essere stato eliminato o reso privato. |
| `stage_error_load_title` | Can't load this content | Non riesco a caricare il contenuto |
| `stage_error_load_body` | Check your connection and try again. | Controlla la connessione e riprova. |
| `open_original` (value changes) | Open in browser | Apri nel browser |

  - `loading_content` stays, for when no provider is known. `original` and `back_to_home` are deleted in Task 7, once their last uses go away.

- [ ] **Step 1: Write the failing tests** (Robolectric, `@Config(sdk = [35])`)

```kotlin
@Test fun shareIntentCarriesOnlyTheLink() {
    val inner = buildShareIntent("https://x.com/a/status/1").getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
    assertEquals(Intent.ACTION_SEND, inner.action); assertEquals("text/plain", inner.type)
    assertEquals("https://x.com/a/status/1", inner.getStringExtra(Intent.EXTRA_TEXT))
}
@Test fun copyPutsLinkOnClipboard() {
    copyLink(context, "https://bsky.app/profile/a/post/1")
    val clip = context.getSystemService(ClipboardManager::class.java).primaryClip!!
    assertEquals("https://bsky.app/profile/a/post/1", clip.getItemAt(0).text.toString())
}
@Test fun copyConfirmationOnlyBelowAndroid13() { assertTrue(shouldConfirmCopy(32)); assertFalse(shouldConfirmCopy(33)) }
@Test fun nothingIsShareableBeforeReady() {                                  // Review Focus 5
    assertNull(shareableUrl(ViewerState.Loading("https://vm.tiktok.com/ZM1/?_t=raw")))
    assertNull(shareableUrl(ViewerState.Error("t", "m", "https://vm.tiktok.com/ZM1/?_t=raw")))
    val content = SocialContent("tiktok", "TikTok", "https://www.tiktok.com/@a/video/1?_t=x", null, null,
        "https://www.tiktok.com/", "", shareUrl = "https://www.tiktok.com/@a/video/1")
    assertEquals("https://www.tiktok.com/@a/video/1", shareableUrl(ViewerState.Ready(content)))
}
@Test fun errorCopyMapping() {
    assertEquals(R.string.stage_error_unavailable_title, stageErrorCopyFor(EmbedErrorCode.UNAVAILABLE).titleRes)
    assertEquals(R.string.stage_error_load_title, stageErrorCopyFor(EmbedErrorCode.TIMEOUT).titleRes)
    assertEquals(R.string.stage_error_load_body, stageErrorCopyFor(EmbedErrorCode.SCRIPT).bodyRes)
}
```

- [ ] **Step 2: Run and confirm failure**
- [ ] **Step 3: Implement the functions and add the strings in both files**
- [ ] **Step 4: Run `./gradlew testDebugUnitTest --tests "io.github.falker47.socialviewer.ui.player.*"`**. Expected: PASS.
- [ ] **Step 5: Commit**: `feat(player): share, copy and stage error copy`

---

### Task 7: Player screen, chrome, loading and in-stage errors

**Files:**
- Create in `app/src/main/java/io/github/falker47/socialviewer/ui/player/`: `PlayerScreen.kt`, `PlayerChrome.kt`, `StageLoading.kt`. Extend `StageError.kt` with its composable.
- Modify: `ui/SocialViewerApp.kt`: delete `LoadingScreen`, `PlayerScreen` and `ErrorScreen`; wire the new screen. Delete the strings `original` and `back_to_home` in EN and IT.
- Test: modify `InstagramReelQaBoundaryTest.kt`, `OpenOriginalIntentRegressionTest.kt`; create `ui/player/PlayerStateTest.kt`.

**Interfaces:**
- Consumes: Tasks 1–6.
- Produces:
  - `internal fun playerStage(state: ViewerState, hint: ProviderHint?): StageKind?`: `content.stage` for `Ready`; `hint?.stage ?: POST` for `Loading` and `Error`; `null` for `Home` and `XConsent`.
  - `@Composable internal fun PlayerScreen(state: ViewerState, hint: ProviderHint?, darkTheme: Boolean, onBack: () -> Unit, onRetry: () -> Unit, onOpenOriginal: (() -> Unit)?, onLinkCopied: () -> Unit, modifier: Modifier = Modifier)`
  - `PlayerChrome.kt`:
    - `PlayerTopBar(providerId: String?, providerName: String?, authorName: String?, onBack: () -> Unit)`: M3 `TopAppBar`; `ProviderMark` 20 dp; author `titleMedium` on one line, provider `bodySmall`. With no author, the provider name only; with no provider, `app_name`.
    - `PlayerInfoStrip(title: String, authorName: String?, providerName: String)`: VIDEO only, when `title != null`; `titleSmall` max 2 lines, then "author · provider" in `bodySmall`.
    - `PlayerActionBar(shareUrl: String?, onShare: () -> Unit, onCopy: () -> Unit, onOpen: (() -> Unit)?)`: three equal buttons, icon above label (`Icons.Outlined.Share`, `ContentCopy`, `OpenInNew`). Share is primary-coloured. Each target is ≥ 48 dp. Share and Copy are disabled while `shareUrl == null`. It applies `WindowInsets.navigationBars` padding. It is not a `NavigationBar`.
  - `StageLoading(stage: StageKind, providerName: String?, thumbnail: ImageBitmap?, modifier: Modifier)`, per spec 7.4:
    - VIDEO: black; the thumbnail drawn `ContentScale.Crop` with `FilterQuality.Low` (the upscale is the blur), a 40 % black veil, `FocusFrameMark` 72 dp pulsing as today's loader, the label `loading_from_provider` (or `loading_content`), and a 2 dp `LinearProgressIndicator` at the top.
    - POST: a static skeleton card (max 560 dp, `surfaceVariant`) on `background`, with the same label.
    - With `Settings.Global.ANIMATOR_DURATION_SCALE == 0f`: no pulse and no progress line.
  - `StageError(title: String, message: String, onRetry: () -> Unit, onOpenInBrowser: (() -> Unit)?, modifier: Modifier)`: `ErrorOutline` icon, then title, body, `Button` Retry and `OutlinedButton` `open_original`.

Behaviour:
- `SocialViewerApp` keeps a single branch, `is ViewerState.Loading, is ViewerState.Ready, is ViewerState.Error -> PlayerScreen(...)`, so the chrome survives Loading → Ready.
  - `hint = remember(url) { registry.hintFor(url) }`, where `url` is the Loading/Error URL or the Ready content's `canonicalUrl`.
  - `onRetry` sets `ViewerState.Loading(url)`.
  - `onOpenOriginal = { openOriginalExternal(context, <Ready canonicalUrl or Loading/Error url>) }`, built once.
  - `onLinkCopied` shows `snackbar_link_copied` when `shouldConfirmCopy(Build.VERSION.SDK_INT)`.
  - X consent keeps its own `openOriginalExternal` call, which now reads "Open in browser".
- Stage: VIDEO uses a black `Box`, full width with no padding. POST uses `colorScheme.background`. The renderer order is unchanged: the first-party Reel when `BuildConfig.INSTAGRAM_REEL_FIRST_PARTY_ENABLED && content.providerId == "instagram"` and `InstagramUrlPolicy.mobileWebReelUrl(content.canonicalUrl)` is non-null; then `RedditPagePreview`; then `EmbedWebView(darkTheme, transparentBackground = stage == POST, awaitsReadySignal = content.awaitsReadySignal, onEmbedFailed = { stageError = it })`.
- Overlays: `StageLoading` while resolving, or while Ready and not yet `embedReady`. `StageError`:
  - for `ViewerState.Error`: its own title and message;
  - for a `stageError` or a Reel `onLoadFailed`: `stageErrorCopyFor(code)`, where Reel failure = `TIMEOUT`.
- `stageError` is `remember(content)` state.

- [ ] **Step 1: Write the failing tests**

```kotlin
class PlayerStateTest {
    private val hint = ProviderHint("youtube", "YouTube", StageKind.VIDEO)
    @Test fun stageComesFromHintBeforeResolveAndFromContentAfter() {
        assertEquals(StageKind.VIDEO, playerStage(ViewerState.Loading("u"), hint))
        assertEquals(StageKind.POST, playerStage(ViewerState.Loading("u"), null))
        assertNull(playerStage(ViewerState.Home, hint))
        assertNull(playerStage(ViewerState.XConsent("u"), hint))
    }
}
```

Update the source-contract tests so they read the files where the code now lives:
- `InstagramReelQaBoundaryTest.firstPartyReelPageIsRestrictedToCanonicalInstagramReels`: `shell` reads `ui/player/PlayerScreen.kt`. The four assertions stay.
- `OpenOriginalIntentRegressionTest`: the helper assertions stay on `SocialViewerApp.kt`. Both count assertions become `2` (X consent, player), and the message changes to "Every web action uses the shared browser-only helper".

- [ ] **Step 2: Run and confirm failure**: `./gradlew testDebugUnitTest`
- [ ] **Step 3: Implement the composables and the wiring; delete the old screens and the unused strings**
- [ ] **Step 4: Run `./gradlew testDebugUnitTest lintRelease`**. Expected: PASS, with no `UnusedResources` / `MissingTranslation` errors.
- [ ] **Step 5: Emulator check** (`./gradlew assemblePlayQa`, install `app/build/outputs/apk/playQa/app-playQa.apk`), light and dark:
  - X, Bluesky, Pinterest, Threads and Instagram post show a card on the theme background, with no black slab;
  - YouTube and TikTok are black full width, with the info strip when there is a title;
  - the loader shows the thumbnail blur for YouTube;
  - airplane mode on an X link gives the in-stage error with Retry, and Retry works after reconnecting;
  - Share opens the chooser, Copy fills the clipboard;
  - Reddit shows its own page with its bar between the new bars.

  Screenshot each with `adb exec-out screencap -p`.
- [ ] **Step 6: Commit**: `feat(player): native stage chrome, loading and in-stage errors`

---

### Task 8: Dark chrome for VIDEO and immersive landscape

**Files:**
- Modify: `ui/player/PlayerScreen.kt`, `ui/SocialViewerApp.kt` (one argument of `ApplySystemBars`)
- Test: `ui/player/PlayerStateTest.kt`

**Interfaces:**
- Produces: `internal fun isImmersive(landscape: Boolean, state: ViewerState, stage: StageKind?, stageFailed: Boolean): Boolean`, true only for `landscape && stage == VIDEO && state is Ready && !stageFailed`.

Behaviour:
- When `playerStage(...) == VIDEO`, the top bar, info strip and action bar sit inside `SocialViewerTheme(darkTheme = true)`.
- `SocialViewerApp` calls `ApplySystemBars(context, darkTheme = darkTheme || (screen == AppScreen.Viewer && playerStage(state, hint) == StageKind.VIDEO))`. The `ApplySystemBars` body is unchanged, so `EdgeToEdgeContractTest` keeps passing.
- When `isImmersive`, the three bars are not composed and a `DisposableEffect` uses `WindowCompat.getInsetsController(window, window.decorView)`:
  - `systemBarsBehavior = BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`;
  - `hide(WindowInsetsCompat.Type.systemBars())`;
  - `show(...)` on dispose.
  - No `systemUiVisibility`.
- Back still returns to Home.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun onlyReadyVideoInLandscapeIsImmersive() {                            // Review Focus 4
    val ready = ViewerState.Ready(SocialContent("youtube", "YouTube", "u", null, null, "b", "", stage = StageKind.VIDEO))
    assertTrue(isImmersive(true, ready, StageKind.VIDEO, stageFailed = false))
    assertFalse(isImmersive(false, ready, StageKind.VIDEO, false))
    assertFalse(isImmersive(true, ready, StageKind.VIDEO, stageFailed = true))
    assertFalse(isImmersive(true, ViewerState.Loading("u"), StageKind.VIDEO, false))
    assertFalse(isImmersive(true, ViewerState.Error("t", "m", "u"), StageKind.VIDEO, false))
    assertFalse(isImmersive(true, ready, StageKind.POST, false))
}
```

- [ ] **Step 2: Run and confirm failure**
- [ ] **Step 3: Implement**
- [ ] **Step 4: Run `./gradlew testDebugUnitTest`**. Expected: PASS, including `EdgeToEdgeContractTest`.
- [ ] **Step 5: Emulator check:**
  - YouTube in light theme: dark bars, light status icons;
  - rotate to landscape: bars and system bars hide, and a swipe reveals them briefly;
  - rotate back: the chrome returns;
  - the provider fullscreen button still works;
  - back from Home: the status icons follow the light theme again;
  - an X post in landscape keeps its chrome.
- [ ] **Step 6: Commit**: `feat(player): dark video chrome and immersive landscape`

---

### Task 9: Branch verification

**Files:** none (report only)

- [ ] **Step 1: Run the CI's own Gradle steps locally**: `./gradlew --no-daemon testDebugUnitTest lintRelease assembleDebug bundleRelease assembleRelease`. Expected: `BUILD SUCCESSFUL`. Paste the summary lines into the hand-over.
- [ ] **Step 2: Emulator matrix (playQa)**, per spec section 8:
  - 8 providers × light/dark; video providers also in landscape;
  - unavailable Pinterest Pin → "Post not available";
  - airplane mode mid-load on X, Bluesky and an Instagram Reel → "Can't load this content";
  - TikTok first run with the consent banner: tappable, reloads once, then plays;
  - Reddit inside the new chrome, with its bar, warnings and consent overlay working;
  - TalkBack on the top bar and action bar (labels read, disabled state announced);
  - font scale 1.3.

  Note each failure with its screenshot.
- [ ] **Step 3: Bluesky dark attribute.** If the Bluesky card stays light in the dark theme, remove the attribute injection and its test assertion, and say so in the hand-over (spec 7.3).
- [ ] **Step 4: Per-provider shadow.** Where the light shadow doubles a visible border, set `cardShadow = false` for that provider (spec 7.3) and commit `fix(documents): drop doubled card shadows`.
- [ ] **Step 5: Hand-over.** Give Maurizio:
  - the test and build output;
  - the screenshots;
  - the providers left light in dark mode;
  - the physical-phone smoke test still to run before merge (README rule).

  Where the branch merges (release line or `main`) is decided with him then. Do not push.
