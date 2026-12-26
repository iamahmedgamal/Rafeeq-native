package eg.rafeeq.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.Box
import eg.rafeeq.app.R
import androidx.compose.ui.graphics.luminance

/**
 * Arabic dots and hamzas sit above the letter body («الأقسام الرئيسية»,
 * «بطاقة», «الخزنة»). Material3's default text style drops font padding and
 * trims the line box, which clipped those marks on device — the home title
 * rendered «الامسام الرئيسيه». Keep the font's own padding and never trim.
 */
val RafeeqPlatformTextStyle = PlatformTextStyle(includeFontPadding = true)
val RafeeqLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

/**
 * The Activity hosting the composition. MainActivity provides its content with a locale-wrapped
 * `createConfigurationContext(...)` as LocalContext, and that context is not an Activity — so
 * `LocalContext.current as? Activity` was null everywhere and every system-bar assignment returned early
 * (the paper status strip over a night screen, measured 20 Dec). The host is provided explicitly instead.
 */
val LocalHostActivity = staticCompositionLocalOf<android.app.Activity?> { null }

val LocalRafeeq = staticCompositionLocalOf { RafeeqThemes.all.getValue("classic") }
val LocalIsDark = staticCompositionLocalOf { false }

/**
 * Three weights, as Muse fixed on 19 Dec: 400 / 600 / 800. Medium and SemiBold both resolve to the real 600 face, and
 * Bold and ExtraBold to the real 800 — so no call site can ask for a weight the platform draws by smearing a lighter
 * one, which is what clips Arabic. alexandria_ar_800.ttf is the ExtraBold instance cut from Google's Alexandria
 * variable font (OFL), so 800 is a drawn face and not a synthesised one.
 */
val Alexandria = FontFamily(
    Font(R.font.alexandria_ar_400, FontWeight.Normal),
    Font(R.font.alexandria_ar_600, FontWeight.Medium),
    Font(R.font.alexandria_ar_600, FontWeight.SemiBold),
    Font(R.font.alexandria_ar_800, FontWeight.Bold),
    Font(R.font.alexandria_ar_800, FontWeight.ExtraBold),
)

/** theme = "auto" follows the phone (Ahmed's default); otherwise a named palette. Min text size 12sp (his rule). */
@Composable
fun RafeeqTheme(theme: String = "auto", forceDark: Boolean = false, amoled: Boolean = false, followSystem: Boolean = false, mode: String? = null, lang: String = "ar", content: @Composable () -> Unit) {
    // Item 16: one resolver. When the caller passes the stored mode, the mode decides and nothing else can contradict
    // it - «غامق» stays dark on a light phone, and «تلقائي» is the phone's own answer. The three flags stay for the
    // screenshot lane, which paints a known theme without a store.
    val systemDark = isSystemInDarkTheme()
    val dark = if (mode != null) NightModes.isDark(mode, systemDark) else forceDark || amoled || ((theme == "auto" || followSystem) && systemDark)
    val amoledOn = if (mode != null) NightModes.isAmoled(mode) else amoled
    val base0 = RafeeqThemes.all[if (theme == "auto") "classic" else theme] ?: RafeeqThemes.all.getValue("classic")
    // html.amoled: --c-night 0 0 0, --c-night-2 10 10 10, --c-night-line 38 38 38
    val surface0 = if (amoledOn) base0.copy(night = androidx.compose.ui.graphics.Color.Black, night2 = androidx.compose.ui.graphics.Color(0xFF0A0A0A), nightLine = androidx.compose.ui.graphics.Color(0xFF262626)) else base0
    // dark surfaces get the dark text tokens, so every screen reads p.danger / p.warning and is right on both.
    // Light takes the one-step-darker card border (Roles.kt cardBorder: 1.18:1 -> 1.40:1 classic);
    // applied here, the single place the palette is provided, so every p.line border follows.
    val p = if (dark) surface0.forDark().withDarkWash() else surface0.withDarkerCardBorder()
    // Material pickers, dialogs, input states and switches also use Rafeeq's roles.
    // Never leave the library's purple/grey defaults in the theme.
    val ground = if (dark) p.night else p.paper
    val surface = if (dark) p.night2 else p.paper
    val ink = if (dark) p.paper else p.ink
    val edge = if (dark) p.nightLine else p.line
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = if (dark) p.brandLight else p.brand,
        onPrimary = if (dark) p.night else p.paper,
        primaryContainer = p.selectedFill, onPrimaryContainer = p.selectedText,
        inversePrimary = if (dark) p.brand else p.brandLight,
        secondary = p.brandText, onSecondary = if (dark) p.night else p.paper,
        secondaryContainer = p.selectedFill, onSecondaryContainer = p.selectedText,
        tertiary = p.goldText, onTertiary = if (dark) p.night else p.paper,
        tertiaryContainer = p.goldSurface, onTertiaryContainer = p.goldText,
        background = ground, onBackground = ink,
        surface = surface, onSurface = ink,
        surfaceVariant = p.surfaceMuted, onSurfaceVariant = p.mutedText,
        surfaceTint = if (dark) p.brandLight else p.brand,
        inverseSurface = if (dark) p.paper else p.night,
        inverseOnSurface = if (dark) p.ink else p.paper,
        error = p.failure, onError = if (dark) p.night else p.paper,
        errorContainer = p.failureWash, onErrorContainer = p.failureDeep,
        outline = edge, outlineVariant = edge,
        scrim = androidx.compose.ui.graphics.Color.Black,
        surfaceBright = surface, surfaceDim = ground,
        surfaceContainerLowest = ground, surfaceContainerLow = surface,
        surfaceContainer = surface, surfaceContainerHigh = p.surfaceMuted,
        surfaceContainerHighest = p.selectedFill,
    )
    val base = Typography()
    fun TextStyle.f() = copy(
        fontFamily = Alexandria,
        platformStyle = RafeeqPlatformTextStyle,
        lineHeightStyle = RafeeqLineHeightStyle,
        // Muse, 19 Dec: letter spacing is 0 in both languages. Spacing between Arabic letters breaks their joins.
        letterSpacing = 0.sp,
    )
    // One type scale (RafeeqType: 12/14/16/20/28) with Arabic line height
    // 1.5x throughout, so Alexandria never collides with itself. A bare
    // Text() (bodyLarge) is 16sp/24sp; small print (bodySmall/labelSmall)
    // is 12sp/18sp — never below Ahmed's 12sp minimum.
    val typo = Typography(
        displayLarge = base.displayLarge.f().copy(fontSize = RafeeqType.display, lineHeight = RafeeqType.lineHeight(RafeeqType.display)),
        displayMedium = base.displayMedium.f().copy(fontSize = RafeeqType.display, lineHeight = RafeeqType.lineHeight(RafeeqType.display)),
        displaySmall = base.displaySmall.f().copy(fontSize = RafeeqType.display, lineHeight = RafeeqType.lineHeight(RafeeqType.display)),
        headlineLarge = base.headlineLarge.f().copy(fontSize = RafeeqType.display, lineHeight = RafeeqType.lineHeight(RafeeqType.display)),
        headlineSmall = base.headlineSmall.f().copy(fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading)),
        headlineMedium = base.headlineMedium.f().copy(fontSize = RafeeqType.display, lineHeight = RafeeqType.lineHeight(RafeeqType.display)),
        titleLarge = base.titleLarge.f().copy(fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading)),
        titleMedium = base.titleMedium.f().copy(fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title)),
        titleSmall = base.titleSmall.f().copy(fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)),
        bodyLarge = base.bodyLarge.f().copy(fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title)),
        bodyMedium = base.bodyMedium.f().copy(fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)),
        bodySmall = base.bodySmall.f().copy(fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption)),
        labelLarge = base.labelLarge.f().copy(fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body)),
        labelMedium = base.labelMedium.f().copy(fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption)),
        labelSmall = base.labelSmall.f().copy(fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
    )
    // Every screen's openUri goes through this: the platform handler throws
    // on a blank/malformed data-driven URL and on a device with no browser,
    // and a dozen call sites pass booking/source/portal URLs straight from
    // data. One safe handler here covers them all; the person is told, the
    // app does not die. Only web URLs are handed over, as in UrlOpener.
    val platformUriHandler = LocalUriHandler.current
    val uriContext = LocalContext.current
    val safeUriHandler = remember(platformUriHandler, uriContext) {
        object : UriHandler {
            override fun openUri(uri: String) {
                val trimmed = uri.trim()
                val ok = (trimmed.startsWith("http://") || trimmed.startsWith("https://")) &&
                    runCatching { platformUriHandler.openUri(trimmed) }.isSuccess
                if (!ok) android.widget.Toast.makeText(
                    uriContext, "الرابط ما فتحش على الجهاز ده.", android.widget.Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
    // Ahmed (2026-12-17): a dark app with white system bars read as broken. The two bars take the
    // screen's own background — night in dark, paper in light — and their icons flip with it, so a
    // dark screen never sits under a white strip. One place, so every screen follows.
    SystemBars(dark = dark, background = if (dark) p.night else p.paper)
    // The studio assets and custom avatars ride two document packs; they are read once here so every avatar
    // on every screen can draw them, and a device that never received a publish gets the empty catalog.
    val profileCatalog = remember(uriContext) { eg.rafeeq.app.profile.ProfileCatalog.load(uriContext) }
    val reducedMotion = eg.rafeeq.app.ui.kit.rememberSystemReducedMotion()
    CompositionLocalProvider(
        LocalLayoutDirection provides if (lang == "en") LayoutDirection.Ltr else LayoutDirection.Rtl,
        LocalUriHandler provides safeUriHandler,
        eg.rafeeq.app.ui.kit.LocalRafeeqReducedMotion provides reducedMotion,
    ) {
        CompositionLocalProvider(
            LocalRafeeq provides p, LocalIsDark provides dark,
            eg.rafeeq.app.profile.LocalProfileCatalog provides profileCatalog,
        ) { MaterialTheme(colorScheme = scheme, typography = typo, shapes = rafeeqShapes, content = content) }
    }
}

/**
 * Ahmed (2026-12-17): the status and navigation bars follow the app's mode instead of the phone's
 * system theme. Dark mode gets the night colour with light icons; light mode gets paper with dark
 * icons. Without this a dark app sat between two white strips on a light phone.
 */
@Suppress("DEPRECATION")
@androidx.compose.runtime.Composable
private fun SystemBars(dark: Boolean, background: androidx.compose.ui.graphics.Color) {
    val view = LocalView.current
    val activity = LocalHostActivity.current ?: (LocalContext.current as? android.app.Activity)
    SideEffect {
        val window = activity?.window ?: return@SideEffect
        window.statusBarColor = background.toArgb()
        window.navigationBarColor = background.toArgb()
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
        // The icons follow the colour actually painted, not a boolean that can go stale (main, 22 Dec, list item 7):
        // on «خلّص ورقك» the strip came out very light with white clock and icons under it, which is exactly what a
        // `dark` flag disagreeing with the painted background looks like. Luminance cannot disagree with itself, so
        // whatever a screen paints, the bars read against it.
        val lightBars = background.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
        // Android 15+ ignores the two colours above: `setStatusBarColor` and `android:statusBarColor`
        // are deprecated and have no effect for an app targeting 35 or higher (the app targets 36), and
        // the window is forced edge-to-edge. The strip then shows whatever is behind the inset content —
        // the decor background, which the XML theme sets from the SYSTEM night mode, not the app's own.
        // So a person on a light phone who sets the app to dark got a paper strip with dark icons over a
        // night screen. Measured on the emulator, 20 Dec: the top 135 px of every night shot was
        // #F4F7F6 with dark status icons above #091D20 content. Painting the decor with the screen's own
        // background puts the strip back under the app's mode without moving a single view.
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            window.decorView.setBackgroundColor(background.toArgb())
        }
    }
}

/**
 * Material's shape slots, filled from the app's own radii (main, 22 Dec).
 *
 * 68 text fields and every button, chip and card that lets Material pick a shape drew Material's 4dp default while the
 * rest of the app used 12dp — two corner languages on one screen. This object puts them all on [RafeeqRadius]; a screen
 * that wants another shape still passes one explicitly, which is how the sheets keep their 24dp top corners.
 */
