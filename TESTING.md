# SocialViewer — device smoke test

This checklist is the gate for changes that touch UI, intents, WebView behavior, direct-link handling, or providers.

Baseline note: TikTok playback plus the light Home/onboarding/Settings flow were verified during the 2026-09-23 MVP pass. Re-run the relevant sections after changes rather than assuming a previous pass covers new code.

## Instagram Reel #38 — official 0.1.10 release candidate

The canonical Reel playback path is the **same first-party WebView**
already verified on the owner's phone in Link QA on 3 November 2026.
The official Play release build (`io.github.falker47.socialviewer`) now
enables that renderer for canonical public Instagram Reel URLs only.
Ordinary Instagram posts and the seven other providers use their prior
routes; debug keeps Meta oEmbed for comparison.

**Do not ask for another full Reel playback QA** just to repeat an
already accepted behavior. After a signed AAB exists and has been installed
from Play, verify only the distribution-specific changes: updating the
existing app without losing data, launch, one quick accepted Reel smoke,
YouTube configuration against Play signing, and the external-browser CTA.
The earlier physical playback result is retained as evidence for the
renderer code path; it does not verify the signed Play binary.

CI produces the release AAB *unsigned*, checks package, version, SHA and
the build. Never upload that CI artifact to Google Play.
Remaining gates: current Play versionCode and track status, actual signing,
hosted privacy/Data Safety alignment, and provider/Play conditions.
Full-site WebView URL guards cannot prohibit same-URL content changes.

## Instagram Reel #38 — isolated Link QA boundary experiment (not Play)

PR #40 Link QA loads the first-party Instagram Reel page. Its previous APK
had user-confirmed video/audio playback for DfNMUcrBOxp. This does not
establish Meta permission or a guarantee against unrelated SPA content.

The QA history observer now fails closed if Android reports an off-Reel URL.
This includes some SPA visited-history changes. It is reactive and cannot
prevent same-URL page changes or guarantee no unintended content is drawn.

On a real phone with SocialViewer Link QA only (leave Play 0.1.9 intact):

1. Open https://www.instagram.com/reel/DfNMUcrBOxp/ and verify video/audio.
2. Open a second public Reel; test play, pause, fullscreen and rotation.
3. Tap a profile, another Reel, a feed entry, and any login prompt. None
   may become usable in Link QA. An off-Reel history change must close the
   QA viewer and show its localized safety warning.
4. Use Guarda sul web and confirm it opens the external browser.
5. Test an ordinary Instagram post and TikTok, Threads, YouTube, Reddit,
   Pinterest, X and Bluesky. CI builds omit the YouTube API key, so an
   unavailable YouTube video is not a production regression signal.
6. Report any feed/login or other Reel displayed without an URL change, or
   any loss of in-app playback. Either blocks production of this route.

No merge, Play upload, or release follows from a green CI or physical QA;
Meta authorization for the full Instagram page remains unverified.

## 1. Clone, open and sync

Clone `falker47/SocialViewer` and open the repository root (`SocialViewer`) in Android Studio, not the `app` subfolder.

Required toolchain:

- JDK 17 for Gradle
- Android SDK Platform 37
- Android SDK Build-Tools 36.0.0 or newer compatible tools
- Android SDK Platform-Tools

The project uses AGP 9.4.0 and the committed Gradle 9.6.0 wrapper.

Run **File > Sync Project with Gradle Files** if sync does not start automatically.

The legacy `bootstrap-gradle.*` scripts are not required for a normal clone because the wrapper is already committed.

## 2. Run automated checks

From Android Studio's Terminal on Windows:

`gradlew.bat testDebugUnitTest`

`gradlew.bat assembleDebug`

Expected result: `BUILD SUCCESSFUL`.

The same checks run in GitHub Actions for pushes and pull requests targeting `main`.

## 3. Launch on Android

Use either a physical phone or emulator. For provider/player verification, prefer a real device at least once before merging a provider or WebView change.

Expected Home:

- `SocialViewer`
- `Apri un contenuto`
- provider-generic URL field with trailing clipboard icon
- `Apri`
- `Apertura diretta`

## 4. Fresh-install onboarding

Clear app data before this test.

1. Coach mark 1 highlights the manual-open controls.
2. Its card stays visibly above the Android navigation area in both gesture navigation and classic three-button navigation.
3. `Avanti` moves to step 2.
4. Coach mark 2 highlights `Apertura diretta` and explains generically that supported links can open directly in SocialViewer after Android configuration.
5. `Non ora` completes onboarding without blocking the app.
6. Relaunch: coach marks must not return.
7. Repeat with fresh app data and choose `Configura apertura diretta`; Android's **Open by default** screen must open.

## 5. Manual URL flows

With one known-public TikTok URL, then repeat with one known-public Instagram post/Reel URL:

- clipboard icon → paste + validate + open immediately;
- populated field + `Apri` → validate + open;
- empty field + clipboard populated + `Apri` → read clipboard + open.

Invalid clipboard/input must remain on Home and show inline feedback.

## 6. TikTok playback

Test at least:

- canonical `https://www.tiktok.com/@.../video/...`
- `https://vm.tiktok.com/...`
- `https://vt.tiktok.com/...`

Expected path:

1. short link resolves when necessary;
2. loading surface appears;
3. TikTok oEmbed confirms public availability/metadata;
4. the dedicated TikTok `/player/v1/{post_id}` player appears;
5. playback works after the user's play gesture;
6. no raw/intermediate TikTok layout flashes before the player is ready.

Do not use a private, removed, login-only, or age-gated item as the first smoke test.

## 7. Cookie/site-data behavior

1. Make a TikTok cookie/consent choice if prompted.
2. Open another TikTok: the same choice should not be requested again merely because the previous player was disposed.
3. Open Settings → **Cancella dati del sito**.
4. Confirm the warning.
5. Verify the snackbar `Dati dei provider cancellati`.
6. The next TikTok playback may legitimately ask for provider consent/preferences again.

## 8. Direct-link handling

Inside SocialViewer tap `Configura`.

On Android's **Open by default** screen enable supported-link handling and select the TikTok, Instagram, Reddit and Bluesky domains Android offers for the app.

After returning:

- SocialViewer reads the real Android domain state;
- Settings shows one compact **Apertura diretta** section with separate provider state, including Reddit and Bluesky;
- a provider may show **Parziale** when only some of its declared hosts are selected;
- `Apertura diretta attiva` appears on Home only when all declared provider hosts are approved;
- the first transition to fully active shows `Apertura diretta attivata`.

Then tap one supported TikTok link, one supported Instagram post/Reel link, one declared Reddit single-content link and one Bluesky post permalink from WhatsApp or a browser. For Reddit, also tap a normal subreddit and a user profile and confirm SocialViewer does not intercept them. For Bluesky, also tap a plain `https://bsky.app/profile/<handle>` URL and confirm SocialViewer does not intercept the profile.

Expected: when Android is associated with SocialViewer for that domain, SocialViewer opens directly and starts resolving/rendering without first flashing Home. If a first-party app/browser owns the domain instead, change the association in Android rather than treating SocialViewer as a silent default.

### Meta host-persistence regression gate

This gate specifically covers the user-reported Android settings regression where `www.instagram.com` and `www.threads.net` appeared enabled, then reverted after leaving the system screen.

1. Install this branch over the existing app without clearing app data.
2. Open SocialViewer → Settings → Direct link opening → Configure.
3. For Instagram, select both `instagram.com` and `*.instagram.com`.
4. For Threads, select `threads.com`, `*.threads.com`, `threads.net` and `*.threads.net`.
5. Leave the Android settings screen with Back, then immediately reopen it.
6. All selected Meta-domain entries must still be selected.
7. Tap a real `https://www.instagram.com/p/...` or `/reel/...` link from another app/browser. It must open SocialViewer directly.
8. Tap a real legacy `https://www.threads.net/t/...` link if available; otherwise verify a `www.threads.com/t/...` link. It must open SocialViewer directly.
9. If any selection still resets, capture `adb shell pm get-app-links --user cur io.github.falker47.socialviewer` immediately after the reset. Android documents that a manually selected domain can return to NONE when another app becomes selected or verified for that same domain; that output is required before further app-side changes.

## 9. Android back navigation

Use gesture navigation if the device is configured for it; repeat once with the classic navigation-bar Back action if convenient.

1. Home → Settings → Android Back gesture/action. Expected: return to Home, not exit SocialViewer.
2. Open one supported item → Android Back gesture/action. Expected: return to Home exactly like the in-app back arrow.
3. Trigger one Error screen with a supported-but-unavailable item → Android Back. Expected: return to Home.
4. If X consent is available for the smoke run, open an X item before consent → Android Back. Expected: return to Home.
5. From Home itself, Android Back remains system-owned and may exit/background the app normally.

Record PASS only if Android Back and the visible in-app back controls have equivalent navigation semantics inside SocialViewer.

## 10. One web escape for all providers

With direct-link handling enabled for at least one supported provider:

1. Tap a supported provider link from another app so SocialViewer opens it directly.
2. In the player, tap the single **Guarda sul web** / **Watch on web** button; no redundant Instagram-specific action is present.
3. Android must open the URL in a browser context, bypassing SocialViewer's direct-link ownership.
4. If a browser choice is required because no default browser is configured, choose one of the available browsers.
5. Confirm the destination opens outside SocialViewer and does not loop back into the current item.
6. Repeat once from an unavailable/error state that exposes **Originale**.
7. Repeat the X privacy-notice **Apri originale** path if X is available for the smoke run.

Record PASS only if every native web escape opens in a browser outside SocialViewer while generic external links such as Privacy, source code and portfolio still use their normal external-link behavior.

### Instagram Reel web continuation (issue #38; physical-device gate)

1. Open `https://www.instagram.com/reel/DfNMUcrBOxp/` in SocialViewer. The official oEmbed remains visible and there is **one** native web action, `Guarda sul web` / `Watch on web`.
2. Tap that action. It must open the same Reel in the external browser with `?l=1`, without looping back into SocialViewer. Confirm that this Reel plays without installing Instagram.
3. Open a normal Instagram post and a previously working Instagram Reel. Each has one native web action; posts preserve their canonical link, while Reels use `?l=1`. Existing playable embeds must remain playable.
4. Open TikTok and Threads content and verify that their single web action opens the canonical URL, with no Instagram-specific query flag and no link routing loop.
5. Recheck the X consent and unavailable-content escape paths. Their external-action labels must also read `Guarda sul web` or `Watch on web`.
6. Inspect locale changes and a narrow-screen device to catch button overflow or truncation.

Instagram `l=1` is an observed first-party browser behaviour, **not** a documented stable Meta API. The web action does **not** prove in-app Instagram playback. Do not relax embedded WebView navigation or cookies without a separately verified bounded playback path.

### Public Instagram Reel that cannot be embedded (physical-device gate)

Meta's oEmbed answers HTTP 400 with `error_subcode` 2207046 ("The requested media is private") for some public Reels too. Release, Link QA and Play QA then load the first-party Reel page without oEmbed metadata.

1. In Play QA open `https://www.instagram.com/reel/Dg01PSKRB2R/`. The Reel must load and play inside the app, with no title, author or thumbnail from oEmbed.
2. Open a Reel from an account that is really private. Its video must **not** appear; record what Instagram shows instead.
3. Open a Reel link with a made-up code. The app must show **Contenuto non disponibile** / **Content unavailable**.
4. Open `https://www.instagram.com/reel/DfNMUcrBOxp/`. Title, author and playback must be unchanged.

### QA-only first-party Instagram Reel playback feasibility (spike PR #40)

This is an experiment on the separately installed `Link QA` package only. Play / debug / release keep the existing Instagram official oEmbed. The QA variant loads the original first-party Instagram Reel webpage at `?l=1` inside its WebView, without modifying the provider page's DOM, cookies policy or media files.

1. In the `Link QA` app, paste `https://www.instagram.com/reel/DfNMUcrBOxp/`. Confirm that Instagram's full mobile Reel page opens **inside SocialViewer Link QA**, not in Chrome.
2. Tap Play: record whether the video and audio actually play inside the WebView without Instagram app installation or login. An image alone, a loading spinner or a prompt to install Instagram is **not PASS**.
3. Try to open another Reel, profile, home/feed or login inside this QA WebView. Navigations to other pages must be blocked. Do **not** enter credentials or sign in.
4. Tap the **single** `Guarda sul web` / `Watch on web` action. Confirm it still opens `?l=1` in the external browser without looping into SocialViewer.
5. In Link QA test an Instagram post plus a TikTok item: these must still use the normal oEmbed/shared WebView path; no first-party Instagram mode for other content.
6. Compare the same Reel in the standard Play version, where the official oEmbed intentionally remains unchanged. Report layout/feed/login prompts, stuck loading, playback errors and audio/fullscreen behaviour.

Fail the experimental feasibility gate if the provider's first-party mobile page refuses Android WebView, needs login, shows unsafe navigable feed, or requires unapproved manipulation. Never publish this proof-of-concept in Play.

## 11. Share-sheet fallback

Share a public TikTok URL as text from another app and choose **SocialViewer**.

Expected: the app starts resolving the URL. This path is supported but intentionally not promoted in the primary UI.

## 12. Appearance / dark mode

Open Settings → **Aspetto** and verify:

1. On a fresh install, **Sistema** is selected by default.
2. With **Sistema**, switch Android between light and dark theme; SocialViewer must follow the system theme.
3. Select **Chiaro** while Android is dark; the SocialViewer chrome must remain light.
4. Select **Scuro** while Android is light; the SocialViewer chrome must remain dark.
5. Fully close and relaunch the app; the selected mode must persist.
6. In dark mode inspect Home, top bar, URL input, direct-link card, Settings, the clear-site-data dialog, snackbar, Loading, Error, and the chrome above the player. No SocialViewer surface should remain accidentally light.
7. Verify both coach marks remain readable against the scrim in dark mode. A fresh app-data run with Android dark + default **Sistema** is sufficient.
8. Open a TikTok and confirm the remote player itself is not recolored; its black player background remains unchanged.
9. Re-run clipboard paste/open and direct-link configuration to confirm no regression in those flows.

## 13. Negative tests

Confirm clean failure for:

- `http://www.tiktok.com/...`
- `https://example.com/...`
- malformed text with no URL
- a TikTok URL without a supported post/photo ID
- a short TikTok URL that redirects outside TikTok, when a safe fixture is available

## 14. What to capture if something fails

Send:

- screenshot of the app/error;
- the exact public test URL when relevant;
- Android version and phone/emulator model;
- Android Studio **Build** error text for build/sync failures;
- Logcat filtered by package `io.github.falker47.socialviewer` for runtime crashes.

Do not include unrelated device/account logs.

## Multi-provider UI + direct-link smoke test

Run this only after CI is green on `feature/multi-provider-ui`.

1. Sync the branch:
   ```powershell
   .\sync-test-branch.ps1 feature/multi-provider-ui
   ```
2. Run the app from Android Studio on an emulator or physical device.
3. Home: confirm the field says `Incolla un link` and shared copy no longer assumes TikTok is the only provider.
4. Manual playback: open one known-public TikTok item, one public Instagram post and one public Instagram Reel. All must render as before.
5. Instagram unavailable/private: confirm the user-facing error is `Questo contenuto Instagram non è disponibile.` and does not expose the expected HTTP 400 detail. Unexpected provider failures must still use the generic error title rather than being mislabeled as normal unavailability.
6. Direct-link settings: open **Impostazioni → Apertura diretta → Configura**. Confirm Android's real **Open by default** screen opens.
7. Select/approve TikTok and Instagram domains where Android allows it. Return to SocialViewer and confirm the provider breakdown reflects the real state (**Attiva / Parziale / Da configurare**) rather than a fake toggle.
8. Direct TikTok: tap a supported TikTok link from another app/browser and confirm SocialViewer resolves it directly when Android is associated with SocialViewer for that domain.
9. Direct Instagram: tap a supported `/p/` or `/reel/` link from another app/browser and confirm SocialViewer resolves it directly when Android is associated with SocialViewer for that domain.
10. Fallbacks: manual paste still works for both providers; Android Share-to-Social-Viewer still resolves a supported shared link.
11. Fresh-install onboarding: both coach marks remain the same two-step flow; their copy mentions TikTok + Instagram and the second CTA opens Android's real direct-link settings.
12. Appearance regression: exercise **Sistema / Chiaro / Scuro** and inspect Home, Settings, onboarding, loading/error chrome and player surroundings.
13. Site-data regression: **Cancella dati del sito** remains provider-generic and may cause either provider to ask for its preferences again.
14. Re-run at least one TikTok video after Instagram/direct-link testing and one Instagram item after TikTok/direct-link testing to catch cross-provider regressions.

Record PASS only if the branch builds, both providers retain playback, the direct-link states match Android's actual settings, and the Instagram unavailable path is clean.


## Threads provider smoke test

Run this only after CI is green on `feature/threads-provider`.

1. Sync the branch:
   ```powershell
   .\sync-test-branch.ps1 feature/threads-provider
   ```
2. Build/run on the physical phone used for the existing provider gates.
3. Public permalink: open one known-public `https://www.threads.com/@<username>/post/<shortcode>/`. It must render a single Threads post without requiring a SocialViewer account or a Threads login.
4. Shorthand: open one real public `https://www.threads.com/t/<shortcode>/`. It must render through the same provider path. Then paste one link copied from the Threads app Share action (`https://www.threads.com/share/<token>`): it must render the same post.
5. Legacy compatibility: if you have a real `threads.net` post or `/t/` URL, open it and confirm it normalizes to the current Threads integration rather than being rejected as an unsupported provider.
6. Unavailable/private/removed: test one known unavailable item. Expected user-facing result is `Questo contenuto Threads non è disponibile.`; no raw expected HTTP 400/404 detail should be shown.
7. Cookie/login surface: note whether the official embed shows any provider-controlled consent or login UI. Do not sign in. Rendering of the public test post must not depend on a Threads account.
8. Repeated viewing/site data: open two public Threads posts in sequence, return Home, then reopen one. Confirm there is no SocialViewer history/feed surface and no unnecessary repeated consent caused by WebView disposal.
9. Clear site data: Settings → **Cancella dati del sito** → confirm. Reopen Threads; provider preferences may legitimately be requested again.
10. Direct link: in Android **Open by default**, associate SocialViewer with Threads domains where Android allows it. Tap a real Threads shorthand `/t/` link and a `/share/<token>` link from another app/browser. Both should open directly in SocialViewer. Canonical `/@user/post/...` is intentionally paste/Share-only on this Android baseline.
11. Settings: TikTok, Instagram and Threads are the active/configurable provider rows. Facebook is shown separately as **In pausa** and is not included in the active-provider count.
12. Main-frame boundary: tap author/profile or other navigational links inside the Threads embed. SocialViewer must not become a Threads browser; main-frame navigation must stay blocked.
13. Appearance: exercise **Sistema / Chiaro / Scuro** with a Threads item loaded and inspect Home, Settings, loading/error chrome and player surroundings.
14. TikTok regression: open one canonical public TikTok video and one vm/vt short link if convenient; playback must remain unchanged.
15. Instagram regression: open one public Instagram post and one public Reel; both must remain unchanged.
16. Record PASS only if Threads permalink + shorthand work, unavailable/privacy/navigation behavior matches the boundary, and TikTok + Instagram regressions pass.


## YouTube provider smoke test

Run this only after CI is green on `feature/youtube-provider`.

1. Configure a local YouTube Data API v3 key. Preferred local setup: add `YOUTUBE_API_KEY=<key>` to gitignored `local.properties`. Restrict the key to YouTube Data API v3; for Android restrictions use package `io.github.falker47.socialviewer` and the signing SHA-1.
2. Sync the branch:
   ```powershell
   .\sync-test-branch.ps1 feature/youtube-provider
   ```
3. Build/run on a physical Android phone.
4. Public watch URL: open one known-public `https://www.youtube.com/watch?v=<videoId>`. Expected: Data API preflight succeeds, then the privacy-enhanced player appears and playback starts only after user interaction.
5. Short URL: test `https://youtu.be/<videoId>`; it must normalize to the same canonical watch URL.
6. Shorts: test `https://www.youtube.com/shorts/<videoId>`; it must render as one video, never a Shorts feed.
7. Mobile URL: test `https://m.youtube.com/watch?v=<videoId>`.
8. Optional live alias: test one public `/live/<videoId>` if available. No live chat or browsing surface should be added.
9. Tracking parameters: repeat a shared URL containing `si`, `utm_*`, or other harmless query parameters. Video-ID extraction must remain stable.
10. Made For Kids gate: use a known MFK video. Expected: **Contenuto non supportato** with copy explaining that videos intended for children are not opened in SocialViewer; the YouTube IFrame must not be loaded. **Apri originale** remains available.
11. Unavailable/private/non-embeddable: confirm clean **Contenuto non disponibile** handling where the Data API exposes the restriction. Do not attempt to bypass login, age, region, Content ID, or uploader embedding restrictions.
12. Player surface: controls remain native; autoplay is off; provider-native related-video/advertising surfaces are accepted. SocialViewer must not overlay, hide, restyle, or intercept them.
13. Privacy-enhanced host: confirm player network/rendering uses `youtube-nocookie.com`. Note whether playback works with SocialViewer's existing third-party-cookie block; do not relax the cookie policy unless this fails repeatably.
14. Referrer/client identity: if the player reports error 153, capture Logcat and the exact URL. The WebView document base URL must provide a Referer; do not work around 153 by disabling identity requirements.
15. Routing baseline: this provider milestone originally kept YouTube manual paste / Android Share only. The later `feature/direct-link-cleanup` gate adds bounded direct opening for watch, `youtu.be`, Shorts and `/live/` routes.
16. Navigation boundary: YouTube logo/channel/related actions must not turn the app shell into an unrestricted YouTube browser. Provider-native behavior inside the official player is allowed.
17. Appearance: check Light / Dark around the player; the player itself must not be recolored.
18. Regression: re-run one TikTok canonical item, one Instagram post + Reel, and one Threads permalink or /t/ item. Their provider code and behavior must remain unchanged.
19. Record PASS only if the Data API preflight, public watch/short/Shorts playback, MFK fail-closed behavior, privacy-enhanced player, and existing-provider regressions all pass.


## Reddit provider smoke test

Physical-device gate completed successfully on 2026-09-25 for `feature/reddit-provider`.

Verified:

1. Public Reddit post permalink renders as one Reddit item through the official oEmbed/Embeds path.
2. A public single-comment permalink renders as that explicitly linked comment; SocialViewer does not open a comment tree.
3. A real Reddit `/s/` share alias resolves to a supported canonical HTTPS Reddit permalink and then renders normally.
4. Removed/unavailable behavior remains bounded and does not turn SocialViewer into an unrestricted Reddit browser.
5. Light / Dark rendering is acceptable around the Reddit embed.
6. TikTok, Instagram, Threads and YouTube regressions pass.
7. The original Reddit provider gate did not include Android direct opening; the direct-link extension below is a separate gate.
8. Settings copy distinguishes the number of providers with direct-link handling from the total number of supported providers.

### Reddit direct-link extension gate

Run this after CI is green on `feature/reddit-direct-links`. The provider/rendering path itself is unchanged.

1. Configure Android **Open by default** for SocialViewer. The later direct-link cleanup represents Reddit as `reddit.com` plus `*.reddit.com`, so legacy subdomains are covered by the same bounded route patterns.
2. Tap a canonical public post permalink from another app/browser. It must open SocialViewer directly and render the post.
3. Tap a direct single-comment permalink. It must open SocialViewer directly and render the explicitly linked comment.
4. Tap a real root `/s/{token}` share URL. It must open SocialViewer directly, resolve through the existing safe redirect gate and render normally.
5. If available, tap a real contextual `/r/{context}/s/{token}` share URL. It must open directly and resolve through the existing provider redirect gate.
6. Settings must reflect Android's real Reddit state: **Attivo** when both declared hosts are selected, **Parziale** when only one is selected, and **Da configurare** when neither is selected or global link handling is disabled.
7. Tap a normal subreddit URL such as `https://www.reddit.com/r/android/` and a user/profile URL such as `https://www.reddit.com/user/example/`. Neither may open SocialViewer. Home, search, `r/all`, `r/popular`, wiki, mod tools, messages and settings are likewise out of scope.
8. Tap a real `https://redd.it/{id}` short permalink. SocialViewer must **not claim the initial redd.it URL directly**. A browser may visibly open first, follow Reddit's redirect to a declared `reddit.com` permalink, and then hand that redirected URL to SocialViewer; this opportunistic browser-mediated handoff is acceptable but is not counted as first-class redd.it direct-link support and may vary by browser/device.
9. Verify one already-active direct-link provider still opens normally (for example TikTok, Instagram, Pinterest or Bluesky).
10. Verify Reddit manual paste and Android Share still work for the supported permalink and `/s/` families, including a legacy subdomain such as `old.reddit.com`. Under the later direct-link cleanup, that legacy host should also open directly through the wildcard declaration.
11. If the first-party Reddit app or browser owns a declared domain, treat that as Android association competition: change **Open by default** ownership for the test rather than changing SocialViewer routing.

Record PASS only if useful Reddit content opens directly, out-of-scope Reddit navigation stays unclaimed, Settings matches Android's actual host selection, and the existing Reddit provider plus one other direct-link provider regress cleanly.

Full Reddit comment-thread browsing is intentionally outside this gate. If implemented later, test it as a separate Data API feature with explicit OAuth/policy/rate-limit coverage rather than as an extension of the oEmbed smoke test.


## Pinterest provider smoke test

Physical-device gate completed successfully on 2026-09-25 for `feature/pinterest-provider`.

Verified:

1. Standard public numeric Pin renders through Pinterest's official Pin Widget.
2. Pinterest SEO and regional `*.pinterest.com` Pin URLs normalize to the canonical numeric `www.pinterest.com/pin/{id}/` form.
3. A real `pin.it` share alias that resolves through Pinterest's `/sent/` share path normalizes to the same single Pin and renders correctly.
4. A nonexistent Pin exits the loading state and shows `Questo Pin Pinterest non è disponibile.` rather than leaving an indefinite black surface.
5. Canonical Pinterest `/pin/` direct-link handling works through Android Open by default.
6. Light / Dark sanity passed around the Pinterest embed.
7. TikTok, Instagram, Threads, YouTube and Reddit regressions all passed after the Pinterest changes.
8. Board, profile, feed and arbitrary Pinterest navigation remain outside the provider boundary.
9. Regional Pinterest hosts remain manual-paste / Android-Share-only. The later direct-link cleanup adds first-class direct opening for `pin.it` share aliases while retaining provider redirect validation.
10. The implementation has no Pinterest API key, OAuth, backend or paid/billing dependency.

### Shared embed loading-transition gate

The shared loading-overlay polish must be verified on a physical device before merge.

1. Open a public Reddit post that previously exposed brief pre-widget text. The branded SocialViewer loading surface must remain visible until the final Reddit card is ready; no raw blockquote/text fragment should flash.
2. Repeat with one Instagram post/Reel and one Threads post. Provider oEmbed markup must not become visible before the transformed embed.
3. Open one TikTok and one YouTube video. Their existing official players must still appear normally and remain interactive after the native overlay clears.
4. Open Pinterest, X and Bluesky once each. Their provider-specific loading/error behavior must remain reachable; the native overlay must not remain stuck indefinitely.
5. Exercise one unavailable/failed provider case. After the bounded WebView fallback, any provider-owned status/error surface must be allowed to appear rather than leaving a permanent loading overlay.
6. Rotate or resize once while loading and once after reveal. The current item must remain active and must not return to Home.
7. Re-run Light / Dark around the loading transition. The overlay must use the SocialViewer theme and must not expose an accidental white/unstyled frame.

Record PASS only if the transition is visually atomic across the representative providers and there is no playback, navigation, consent, or rotation regression.


## X provider smoke test

Physical-device gate completed successfully on 2026-09-25 for `feature/x-provider`.

Verified:

1. A public canonical `x.com/{user}/status/{id}` permalink renders as one X post through the official X for Websites path.
2. A legacy `twitter.com/{user}/status/{id}` permalink normalizes to the same canonical X post and renders correctly.
3. Tracking/query parameters do not alter post identity after canonicalization.
4. A syntactically valid unavailable post exits loading cleanly; no indefinite black surface occurs.
5. No X login, OAuth, developer key, backend, paid API read or billing-dependent X API is required.
6. The first X load shows the privacy notice before any X network/embed load. After approval, the choice is stored locally and subsequent X links open directly without repeating the prompt.
7. Settings → Privacy and site data → **Revoca autorizzazione** clears the local X embed-consent decision; the next X load shows the notice again.
8. Third-party cookies remain blocked; `dnt=true`, `hide_thread=true` and `omit_script=true` are requested from X oEmbed.
9. X remains manual-paste / Android-Share-only in this slice; no X ACTION_VIEW filters are declared because the supported status route cannot be constrained safely enough on the minSdk-26 manifest matcher.
10. Light / Dark sanity passed.
11. TikTok, Instagram, Threads, YouTube, Reddit and Pinterest regressions all passed after the X changes.
12. Facebook PR #4 and the Reddit loading-transition polish item were not modified.


## Bluesky provider smoke test

Physical-device gate completed successfully on 2026-09-25 for `feature/bluesky-provider`.

Verified:

1. A public handle permalink `https://bsky.app/profile/{handle}/post/{rkey}` renders as one Bluesky post through the official `embed.bsky.app/oembed` path.
2. The equivalent DID permalink renders the same single post through the same provider path.
3. Harmless tracking query parameters do not alter post identity after canonicalization.
4. A syntactically valid unavailable post exits loading cleanly rather than leaving an indefinite black surface.
5. No Bluesky login, OAuth, API key, backend, scraping, remote browser or billing-dependent service is required.
6. Strict URL policy rejects profiles, feeds, extra path segments, HTTP URLs, lookalike domains, invalid handles/DIDs and invalid record keys.
7. User-managed Android direct-link handling is enabled for `bsky.app` single-post paths through `/profile/.*/post/.*`.
8. On a physical device, a real Bluesky post permalink opens directly in SocialViewer after enabling `bsky.app` under Open by default.
9. A plain Bluesky profile URL `https://bsky.app/profile/{handle}` is not intercepted by SocialViewer.
10. Third-party cookies remain blocked and main-frame navigation remains blocked.
11. TikTok, Instagram, Threads, YouTube, Reddit, Pinterest and X regressions all passed before the final direct-link patch; the direct-link patch is isolated to Bluesky manifest/state handling and passed CI plus the final physical direct-link/profile-non-interception check.
12. Facebook PR #4 and the Reddit loading-transition polish item were not modified.


## Google Play release-plumbing gate

This gate applies to `feature/play-release-plumbing`.

CI must pass all of:

```text
testDebugUnitTest
lintRelease
assembleDebug
bundleRelease
```

The CI `bundleRelease` artifact is only a release-variant packaging check. CI intentionally does not contain the upload keystore or the production YouTube API key and therefore does not establish a publishable Play build.

After Play App Signing and the local upload key exist, the later signed-RC gate must use:

```text
gradlew.bat playReleaseBundle
```

That task must fail if the YouTube key, any upload-signing value, or the configured keystore file is missing.

Do not perform the full provider/device regression merely for this plumbing branch unless the changes extend beyond Gradle/CI/docs. The signed release-candidate smoke belongs to the later RC milestone after the real Play signing identities are available.


## Direct-link cleanup gate

Run this after CI is green on `feature/direct-link-cleanup`.

1. Sync the branch and install the debug build on the physical Android test phone.
2. Open **Settings → Direct link opening → Configure** and confirm Android's real **Open by default** screen opens. SocialViewer must not claim that it can programmatically select domains for the user.
3. Development shortcut only: with ADB available, `pm set-app-links-user-selection --user cur --package io.github.falker47.socialviewer true all` may be used to select every declared domain on the test phone. This is not a production-app capability.
4. Run `pm get-app-links --user cur io.github.falker47.socialviewer` and confirm the declared-host state includes TikTok as `tiktok.com` + `*.tiktok.com`, Reddit as `reddit.com` + `*.reddit.com`, Pinterest including `pin.it`, and the existing Instagram / Threads / Bluesky hosts. YouTube must not appear in SocialViewer's direct-link host state.
5. TikTok: tap a canonical `www.tiktok.com` item and one short-link host such as `vm.tiktok.com`. Both must open SocialViewer directly. This confirms wildcard-host user selection works on the physical device.
6. YouTube: verify a normal YouTube web tap is still handled by the platform/official app as configured; SocialViewer remains manual paste / Android Share only for YouTube.
7. Pinterest: tap the current known-good real test alias `https://pin.it/2J18qJxfQ`. It must open SocialViewer directly, resolve to a supported single Pin, and render normally. `https://pin.it/` must remain unclaimed. Do not use the historical `https://pin.it/1pTjG6L` as a fixed gate: current runtime evidence shows Pinterest resolves that token to a non-Pin page.
8. Reddit: tap one canonical `www.reddit.com` post and one supported legacy-host post such as `old.reddit.com` or `m.reddit.com`. Both must open directly. A subreddit/profile URL on those same hosts must remain unclaimed.
9. Existing Instagram, Threads shorthand and Bluesky direct opening must still work.
10. X and canonical Threads `/@user/post/...` remain manual paste / Android Share only; do not broaden them in this gate.
11. Return to SocialViewer Settings and confirm provider states/counts match Android's actual domain selection. YouTube must remain excluded from the direct-link provider count.
12. Record PASS only if the bounded positive routes open directly, negative navigation routes remain outside SocialViewer, wildcard host state is represented correctly, and no provider regression is observed.
