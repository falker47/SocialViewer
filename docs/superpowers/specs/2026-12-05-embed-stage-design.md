# Embed stage redesign ("palco") — design

- Date: 2026-12-05
- Status: draft, awaiting Maurizio's approval
- Scope: round 1 of the player redesign (the stage only)
- Evidence: audit `.impeccable/audit/2026-12-04T19-23-46Z__project.md`; mockups in `.superpowers/brainstorm/20866-1796413915/content/palco-layout.html` and `palco-a-dettaglio.html`

## 1. Intent

Opening a shared item must look as good as the item itself, and the player must feel complete. Today every provider renders on a fixed black slab (`#000`) inside a grey frame, whatever the app theme. A text post on X shows as a white card floating in a black rectangle, in light and dark mode alike. Loading goes through three different visuals (native "Opening content…", white-on-black HTML text, TikTok spinner). Some HTML status strings are hard-coded Italian. The only action is "Watch on web", even for a Pin or a text post.

## 2. Goals

1. **Two stage kinds.**
   - `VIDEO`: TikTok (video and photo posts, both use the official player), YouTube, Instagram Reel. Full-bleed black.
   - `POST`: X, Bluesky, Threads, Reddit, Instagram post, Pinterest. Background follows the app theme (decided by Maurizio).
2. **Layout "A"** (decided by Maurizio): top bar → stage → (video only) info strip → bottom action bar. Same skeleton for every provider.
3. **Three actions**, always the same: Share link, Copy link, Open.
4. **One loading visual**, native, from tapping the link until the embed is ready.
5. **Native error state**, including failures that happen inside the embed document, with translated copy and Retry.
6. **Theme passed to providers** that support a dark embed.

## 3. Non-goals (round 2, separate branch)

Picture-in-Picture; new Settings rows (Automatic theme, "Open in…" target, link-cleaning toggle, always-visible X row, supported-links guide); smart paste chip on Home; opt-in recents; tablet-specific layouts beyond what falls out of this work; Reddit page inside the native loading and error states (and what dark mode would mean for a full reddit.com page).

## 4. Anti-goals (a failure even if it works)

- Covering, restyling or scripting provider player surfaces (AD-006). No overlay may sit on top of a YouTube or TikTok player, in portrait or landscape.
- Rendering posts natively from data, scraping, or adding provider APIs (AD-002, AD-004).
- Relaxing main-frame navigation blocking, enabling third-party cookies, or turning the player into a browser.
- A persistent image cache or anything else that creates viewing history (AD-003).
- New runtime dependencies (my call: the app is size-tracked with R8 and a size baseline; nothing here needs a library).
- Restyling provider card internals. We may size, center and frame the provider's card; we do not touch its contents.

## 5. Constraints

- minSdk 26, targetSdk 37, Compose Material 3, single `MainActivity` with `configChanges` covering orientation (WebView survives rotation). Orientation is not locked.
- Rendering paths that must all live inside the new stage:
  - `EmbedWebView` (all oEmbed/iframe providers);
  - `InstagramReelQaWebView` (release Reel path: Instagram's first-party mobile page; we can only frame it);
  - `RedditPageWebView` (every Reddit link: `RedditProvider.resolve` returns `redditPagePreviewContent` before the oEmbed path, so the Reddit oEmbed embed is effectively unused). It is the full reddit.com page with its own progress bar, localized warnings, consent overlay and covers for off-post navigation and crashed pages, and it reports ready immediately on purpose so a Reddit security, consent or error page is never hidden behind a loader.
- Links: every provider except TikTok builds `canonicalUrl` from the path only, so it carries no tracking parameters. TikTok keeps the query string of the pasted link or redirect target (`_r`, `_t`, `web_id`…), and `TikTokPhotoResolutionTest` asserts it. See 7.7 for how Share/Copy handle this. The Instagram Reel browser-continuation parameter (`InstagramUrlPolicy.mobileWebReelUrl`) is for Open only, never for Share/Copy.
- TikTok's first-run consent banner lives inside its player and must stay visible and tappable; the one-time cookie-triggered reload in `EmbedWebView` stays.
- All user-facing text in `values/strings.xml` and `values-it/strings.xml`. No literal UI text left in provider HTML.
- Project workflow (README): feature branch, PR, green CI, physical-device smoke test per touched provider before merge.
- Branch base (my call): `main` is at 0.1.9 while the shipped line is `release/soft-light-on-instagram-0.1.11` at 0.1.12 (`b619ace`, 31 commits ahead of `main`). Branch `feature/embed-stage` from `b619ace`, not from `main`.
- CI (my call): `.github/workflows/android-ci.yml` runs only for pushes and PRs on `main`, so a PR into the release line gets no CI. Before handing the branch over, the builder runs the workflow's own Gradle steps locally and reports the output: `testDebugUnitTest`, `lintRelease`, `assembleDebug`, `bundleRelease`, `assembleRelease`. Where the branch is merged (release line or `main`) is decided with Maurizio at the end; the workflow file is not changed in this round.

## 6. Approaches considered

1. **Native frame, content in WebView (chosen by Maurizio).** Compose owns top bar, action bar, loading and error; provider documents only render the embed and report ready/error. Native look, strings in resources, unit-testable. Touches all eight document builders and the player screen.
2. **Shared HTML shell.** One HTML page per stage kind with loader/error/theme in CSS/JS, native only for the two bars. Less native code, but translated text must be injected into HTML, the loader looks like a web page, two styling worlds to keep aligned, and error buttons would still need a channel to the app. Rejected.
3. **Native post rendering from data.** Would need APIs or scraping. Violates AD-002. Rejected.

## 7. Design

### 7.1 Model

`SocialContent` gains:

- `stage: StageKind` (`VIDEO`, `POST`), set by each provider.
- `thumbnailUrl: String?`, from fields the provider already receives: oEmbed `thumbnail_url` where present (TikTok; Pinterest and Instagram if their responses carry it), YouTube `snippet.thumbnails` (prefer `high`). Null is normal.
- `shareUrl: String`, defaulting to `canonicalUrl` (see 7.7).

Theme is applied at render time, not at resolve time, so switching theme while viewing re-renders without a new network resolve. My call for the mechanism: document builders emit a `__SV_THEME__` token (`light` / `dark`) that `EmbedWebView` substitutes before `loadDataWithBaseURL`; the document key includes the theme. The builder may choose another mechanism with the same property.

### 7.2 Screen structure (layout A)

Top to bottom, inside the existing Scaffold padding/insets:

1. **Top bar**: M3 small `TopAppBar`. Navigation: back. Title slot: provider mark (20dp, existing `ProviderMark`) + two lines: author (`titleMedium`, 1 line, ellipsis) and provider name (`bodySmall`). If author is unknown: provider name only.
2. **Stage** (weight 1f): see 7.3.
3. **Info strip** (`VIDEO` only, hidden when `title` is null): title (`titleSmall`, max 2 lines) and "author · provider" (`bodySmall`).
4. **Action bar**: a surface row of three equal buttons, icon above label, each ≥48dp touch target, bottom navigation-bar inset applied. Share is primary-colored. Not an M3 `NavigationBar` (these are actions, not destinations).

In `VIDEO`, bars 1, 3 and 4 use the dark color scheme even when the app is light, and system bar icons switch to light. On leaving the player, system bar appearance returns to the app theme.

### 7.3 Stage

**POST**
- Stage background = `colorScheme.background`. WebView background transparent; document `html, body { background: transparent }`.
- Provider card centered horizontally, max width 560dp, 16dp side margin. Vertically centered when shorter than the stage; otherwise top-aligned and scrolling.
- Light theme only: soft shadow on a wrapper sized to the card, radius matched to the provider's own card. Drop it for any provider where it doubles a visible border (builder verifies per provider).
- Dark theme: X receives `<meta name="twitter:widgets:theme" content="dark">` (documented by X; parameters on the oEmbed call override it, so do not also pass `theme=light`). Bluesky: the builder verifies on device whether its embed honors `data-bluesky-embed-color-mode`; if not, leave it light. Instagram, Threads, Pinterest stay light cards on the dark background (accepted).

**Reddit (my call)**
- Reddit opens the full reddit.com page, not a card, so the POST card rules (transparent background, 560dp card, shadow, dark attribute) do not apply. The page fills the stage between the new top bar and action bar; the chrome follows the app theme like any POST.
- `RedditPageWebView` stays as it is in this round: its own progress bar, warnings, consent overlay, covers and immediate ready. It is exempt from the single loading visual (7.4) and from the in-stage error screen (7.6), because its safety logic is deliberate. Folding it into the native loading and error states is round 2.
- The unused Reddit oEmbed path is left untouched.

**VIDEO**
- Black, edge to edge horizontally, no padding, no frame. Player sized by the provider document as today (TikTok fills, YouTube 16:9 centered).
- Landscape: when the device is in landscape on a `VIDEO` stage, hide top bar, info strip, action bar and system bars (immersive, swipe to reveal transiently); the stage fills the screen. Back from landscape-immersive exits the player as usual. Portrait restores the chrome. The provider's own fullscreen button keeps working through `EmbedFullscreenController`.
- Instagram Reel (`InstagramReelQaWebView`): `VIDEO` chrome around Instagram's page; nothing inside the page changes. My call: a main-frame load failure (today WebView's default error page) shows the in-stage "Can't load this content" error from 7.6 instead.

### 7.4 Loading (single visual)

The player chrome appears as soon as the viewer leaves Home, so loading lives inside the stage instead of a separate full-screen state:

- Before resolve: provider mark + provider name in the top bar (from `ProviderRegistry.providerFor`), actions disabled (the raw URL may carry tracking parameters; we only share `canonicalUrl`).
- After resolve: author, title and info strip fill in; actions enable; the stage keeps the loader until the embed is ready.
- `VIDEO` with thumbnail: thumbnail decoded at ~32px wide and scaled up with filtering (a natural blur on every API level, no `RenderEffect`), 40% black veil, the FocusFrame mark animated, label "Opening from {provider}…", thin indeterminate progress line at the top of the stage.
- `VIDEO` without thumbnail: same on plain black.
- `POST`: a static skeleton card on the theme background + same label.
- "Remove animations" (animator duration scale 0): no pulse, no progress animation.
- Thumbnail fetch: HTTPS only, in-memory only, size cap (1.5 MB), same timeouts as the HTTP client; failure falls back silently. It contacts the same provider CDN the embed contacts anyway; the builder checks whether PRIVACY.md wording needs a line.
- Remove the visible HTML loaders and status texts (`#status` in X/Bluesky/Pinterest, `#loader` in TikTok). Keep their timeouts, now reporting through the signal in 7.5.
- Keep the existing safety reveal: if no signal arrives within the current fallback window, reveal the WebView (the provider may be showing its own UI, e.g. TikTok consent).

### 7.5 Ready / error signal (document → app)

My call: the document sets its own `document.title` to `sv:ready` or `sv:error:<code>` (`unavailable`, `timeout`, `script`). `EmbedWebView` reads it through `WebChromeClient.onReceivedTitle` (extend `EmbedFullscreenController`, which is already the chrome client). Only the main document's title fires this callback, so provider iframes cannot fake a signal. No `addJavascriptInterface`, no new library.

- Providers without an explicit signal today (Instagram, Threads, YouTube) keep the current `onPageFinished` + `VisualStateCallback` reveal as "ready". Reddit keeps its own `onContentReady` (see 7.3).
- X, Bluesky, Pinterest, TikTok emit explicit signals from their existing ready/error logic.
- TikTok `onPlayerError` keeps revealing (consent banner), it does not map to an error state.

### 7.6 Error state

Errors replace the stage content only; top bar and action bar stay, so a broken embed can still be shared or opened.

| Cause | Title | Body | Buttons |
|---|---|---|---|
| `sv:error:unavailable` | Post not available | It may have been deleted or made private. | Retry, Open in browser |
| `sv:error:timeout` / `script`, network | Can't load this content | Check your connection and try again. | Retry, Open in browser |
| Resolve errors (existing `ViewerErrorCopy`) | existing copy | existing copy | Retry, Open in browser |

Resolve errors happen before `canonicalUrl` exists: show the same in-stage error with Share/Copy disabled.

### 7.7 Actions

- **Share**: `ACTION_SEND` `text/plain` with `shareUrl`, via chooser.
- **Copy link**: clipboard, label "Link", `shareUrl`.
- `shareUrl` (my call): equals `canonicalUrl` for every provider except TikTok, where it is `canonicalUrl` without the query string (`https://www.tiktok.com/@user/video/<id>` or `/photo/<id>`). TikTok's resolve, its metadata request, Open and the existing TikTok tests stay unchanged. The user-facing link-cleaning setting remains round 2. Snackbar "Link copied" only below API 33 (Android 13+ shows its own confirmation).
- **Open**: existing `openOriginalExternal` (browser selector, Instagram Reel continuation preserved).

### 7.8 Copy (new and changed strings, EN / IT)

Share / Condividi · Copy link / Copia link · Open / Apri · Link copied / Link copiato · Opening from %1$s… / Apertura da %1$s… · Post not available / Post non disponibile · It may have been deleted or made private. / Potrebbe essere stato eliminato o reso privato. · Can't load this content / Non riesco a caricare il contenuto · Check your connection and try again. / Controlla la connessione e riprova. · Open in browser / Apri nel browser.

"Watch on web" disappears from the player and error screen. The X consent screen secondary button becomes "Open in browser" (its "dnt=true" wording is round 2).

### 7.9 Code organization (my call)

`SocialViewerApp.kt` is 1,849 lines. Move the player into `ui/player/`: `PlayerScreen.kt` (structure and state), `PlayerChrome.kt` (top bar, info strip, action bar), `StageLoading.kt`, `StageError.kt`, `EmbedSignal.kt` (title parsing). `ViewerState.Loading` renders the player chrome instead of the standalone `LoadingScreen`.

## 8. Verification

**Unit (JUnit/Robolectric, existing setup)**
- Title signal parsing (valid, unknown code, non-`sv:` titles ignored).
- Each provider sets the expected `StageKind`, and `thumbnailUrl` when its fixture has one.
- Every document builder contains the theme token and no Italian or English UI literals.
- Share and Copy use `shareUrl`, never the raw or continuation URL; TikTok `shareUrl` has no query string for video, photo and short-link fixtures.
- Instagram Reel main-frame failure maps to the in-stage error.
- Thumbnail fetch rejects non-HTTPS and oversized bodies.
- Existing provider and regression tests updated, not deleted.

**Device (playQa build, physical phone before merge; emulator for breadth)**
- 8 providers × light/dark; video providers also landscape.
- Unavailable post (X, Bluesky, Pinterest), airplane mode mid-load, slow network.
- TikTok first run with consent banner; Instagram Reel release path (incl. airplane mode); Reddit page inside the new chrome, with its own bar, warnings and consent overlay still working.
- TalkBack pass on the action bar and top bar; font scale 1.3.

## 9. Left to the builder

- The exact theme-injection mechanism (property in 7.1 must hold).
- Per-provider shadow decision and skeleton visuals.
- Whether the Bluesky dark attribute works (verify, then keep or drop).
- Animation curves and durations within Material motion defaults.
- Commit slicing inside the feature branch.
