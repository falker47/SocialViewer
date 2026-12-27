package io.github.falker47.socialviewer.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Static Android integration safeguards. These are not substitutes for
 * Android 15+ device QA of insets, the keyboard, or embedded WebViews.
 */
class EdgeToEdgeContractTest {
    @Test
    fun measuredOnboardingCardStaysInsideTheInsetViewport() {
        val card = IntSize(260, 270)
        val viewport = IntSize(440, 320)
        val target = Rect(50f, 200f, 160f, 250f)
        val below = coachMarkAlignment(target, below = true, gapPx = 54f, safeTopPx = 44)
        val above = coachMarkAlignment(target, below = false, gapPx = 54f, safeTopPx = 44)
        assertEquals(IntOffset(90, 50), below.align(card, viewport, LayoutDirection.Ltr))
        assertEquals(IntOffset(90, 0), above.align(card, viewport, LayoutDirection.Rtl))
        assertEquals(IntOffset(90, 260), below.align(card, IntSize(440, 800), LayoutDirection.Ltr))
    }

    @Test
    fun onboardingCardTallerThanTheViewportStartsAtTheSafeTop() {
        val target = Rect(50f, 40f, 160f, 90f)
        val alignment = coachMarkAlignment(target, below = true, gapPx = 54f, safeTopPx = 44)
        assertEquals(IntOffset(0, 0), alignment.align(IntSize(440, 400), IntSize(440, 320), LayoutDirection.Ltr))
    }

    @Test
    fun onboardingCardScrollsInsideTheSafeDrawingArea() {
        val source = mainSource("java/io/github/falker47/socialviewer/ui/SocialViewerApp.kt").readText()
        val overlay = source.substringAfter("private fun CoachMarkOverlay(").substringBefore("internal fun coachMarkAlignment(")
        assertTrue(overlay.contains("WindowInsets.safeDrawing.asPaddingValues()"))
        assertTrue(overlay.contains("Modifier.fillMaxSize().padding(safeArea).padding(margin)"))
        assertTrue(overlay.contains("contentAlignment = coachMarkAlignment("))
        assertTrue(overlay.contains("Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp))"))
        listOf("onNext", "onSkip", "onConfigure").forEach { action ->
            assertTrue(action, overlay.contains("onClick = $action"))
        }
    }

    @Test
    fun keyboardPaddingStaysOnHomeAndOffThePlayerChrome() {
        val source = mainSource("java/io/github/falker47/socialviewer/ui/SocialViewerApp.kt").readText()
        val player = source.substringAfter("is ViewerState.Loading, is ViewerState.Ready, is ViewerState.Error ->")
            .substringBefore("if (screen == AppScreen.Viewer && state == ViewerState.Home)")
        assertTrue(player.contains("modifier = Modifier.padding(chromePadding).consumeWindowInsets(chromePadding),"))
        assertFalse(player.contains("imePadding"))
        assertEquals(1, Regex("""\.imePadding\(\)""").findAll(source).count())
    }

    @Test
    fun homeConsumesScaffoldPaddingBeforeApplyingKeyboardInsets() {
        val source = mainSource("java/io/github/falker47/socialviewer/ui/SocialViewerApp.kt").readText()
        val home = source.substringAfter("ViewerState.Home -> HomeScreen(").substringBefore("is ViewerState.XConsent")
        assertTrue(home.contains("Modifier.padding(padding).consumeWindowInsets(padding).imePadding()"))
    }

    @Test
    fun homeKeepsASingleInputCompositionAcrossKeyboardHeightChanges() {
        val source = mainSource("java/io/github/falker47/socialviewer/ui/SocialViewerApp.kt").readText()
        val home = source.substringAfter("private fun HomeScreen(").substringBefore("private fun HomePrimaryContent(")
        assertEquals(1, Regex("""\bHomePrimaryContent\s*\(""").findAll(home).count())
    }

    @Test
    fun activityEnablesEdgeToEdgeAfterSuperAndBeforeCompose() {
        val source = mainSource("java/io/github/falker47/socialviewer/MainActivity.kt").readText()
        val create = source.indexOf("super.onCreate(savedInstanceState)")
        val edge = source.indexOf("enableEdgeToEdge()")
        val compose = source.indexOf("setContent {")

        assertTrue("Activity must call super.onCreate", create >= 0)
        assertTrue("Edge-to-edge must follow Activity creation", edge > create)
        assertTrue("Edge-to-edge must be configured before Compose content", compose > edge)
    }

    @Test
    fun appearanceUsesInsetsControllerAndNoLegacySystemUiFlagWrites() {
        val source = mainSource("java/io/github/falker47/socialviewer/ui/SocialViewerApp.kt").readText()

        assertTrue(source.contains("WindowCompat.getInsetsController(window, window.decorView)"))
        assertTrue(source.contains("isAppearanceLightStatusBars = !darkTheme"))
        assertTrue(source.contains("isAppearanceLightNavigationBars = !darkTheme"))
        assertFalse("Legacy status bar color mutation", source.contains("window.statusBarColor ="))
        assertFalse("Legacy navigation bar color mutation", source.contains("window.navigationBarColor ="))
        assertFalse("Legacy systemUiVisibility flags", source.contains("systemUiVisibility"))
    }

    @Test
    fun bothThemesAvoidDeprecatedBarColors() {
        listOf("values/themes.xml", "values-night/themes.xml").forEach { path ->
            val styles = parse(mainSource("res/" + path)).getElementsByTagName("style")
            val style = (0 until styles.length)
                .map { styles.item(it) as Element }
                .single { it.getAttribute("name") == "Theme.SocialViewer" }
            val items = style.getElementsByTagName("item")
            val names = (0 until items.length)
                .map { (items.item(it) as Element).getAttribute("name") }

            assertFalse(path + " still sets statusBarColor", "android:statusBarColor" in names)
            assertFalse(path + " still sets navigationBarColor", "android:navigationBarColor" in names)
        }
    }

    @Test
    fun fullscreenDialogKeepsSystemBarAndCutoutInsets() {
        val source = mainSource("java/io/github/falker47/socialviewer/ui/EmbedFullscreenController.kt").readText()

        assertTrue("Fullscreen must listen for window insets",
            source.contains("ViewCompat.setOnApplyWindowInsetsListener"))
        assertTrue("Fullscreen must account for system bars",
            source.contains("WindowInsetsCompat.Type.systemBars()"))
        assertTrue("Fullscreen must account for display cutouts",
            source.contains("WindowInsetsCompat.Type.displayCutout()"))
    }

    @Test
    fun mainActivityKeepsKeyboardResizeAndNavigationContracts() {
        val manifest = parse(mainSource("AndroidManifest.xml"))
        val activities = manifest.getElementsByTagName("activity")
        val mainActivity = (0 until activities.length)
            .map { activities.item(it) as Element }
            .single { it.getAttributeNS(ANDROID_NS, "name") == ".MainActivity" }

        assertEquals("adjustResize", mainActivity.getAttributeNS(ANDROID_NS, "windowSoftInputMode"))
        assertEquals("singleTop", mainActivity.getAttributeNS(ANDROID_NS, "launchMode"))
    }

    private fun parse(file: File) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
    }.newDocumentBuilder().parse(file)

    private fun mainSource(path: String): File = sequenceOf(
        File("src/main/" + path),
        File("app/src/main/" + path),
    ).firstOrNull(File::isFile)
        ?: error("Missing application source file: " + path)

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
