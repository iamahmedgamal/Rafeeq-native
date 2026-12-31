@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.profile

import eg.rafeeq.app.ui.kit.HorizonPhoto
import eg.rafeeq.app.ui.kit.HorizonScrim
import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.community.ui.AvatarView
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.fusion.FusionLineRow
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.rafeeqCard
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.action
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.premium
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** Seams the Profile page talks to. The live Firebase auth, share sheet and clipboard come later; defaults do nothing. */
interface ProfileActions {
    fun signInWithGoogle() {}
    fun signOut() {}
    /** The second press, after [signOutWarning] said what would be lost. */
    fun signOutAnyway() { signOut() }
    /** True when the last sign-out attempt found unsynced changes: the screen shows the second button. */
    val signOutWarning: Boolean get() = false
    fun copy(text: String) {}
    fun share(text: String, url: String) {}
    fun openUrl(url: String) {}
    fun refreshReferral() {}
    suspend fun claimReferral(code: String): String? = HomeProfileChrome.tr("تعذر تأكيد كود الدعوة. جرّب تاني.")
}
object NoProfileActions : ProfileActions

val HAPTIC_LEVELS get() = listOf("off" to HomeProfileChrome.tr("إيقاف"), "light" to HomeProfileChrome.tr("خفيف"), "medium" to HomeProfileChrome.tr("متوسط"), "heavy" to HomeProfileChrome.tr("قوي"))

/**
 * Port of function Profile (App.jsx 405-765), main page only so far. Built for the Play build (IS_PLAY_BUILD, HEALTH_FEATURES off,
 * showPush on): no update-check row, no support-by-payment block. Sheets (edit, notif, themes, sources, official, privacy, widgets)
 * and NotificationHealth are NOT built yet; their rows call [onOpenSheet].
 */
@Composable
fun ProfileScreen(
    user: ProfileUser?, themeMode: String, onThemeMode: (String) -> Unit, hapticLevel: String, onHaptic: (String) -> Unit,
    themeName: String, prayersOn: Int, silentAdhan: Boolean, versionName: String, buildNo: String,
    unreadSupport: Int = 0, onOpenSupport: (() -> Unit)? = null, onOpenPermissions: () -> Unit = {}, onOpenSheet: (String) -> Unit = {}, onOpenFamily: () -> Unit = {},
    actions: ProfileActions = NoProfileActions, shareMessage: String? = null, shareUrl: String = if (eg.rafeeq.app.BuildConfig.PLAY_BUILD) eg.rafeeq.app.pro.SubscriptionLogic.PLAY_STORE_URL else SITE_ORIGIN, socials: List<Pair<String, String>> = emptyList(),
    referralInvitee: Int = 5, referralInviter: Int = 15, tierPoints: Int = user?.points ?: 0,
    gBusy: Boolean = false, signInError: String = "", message: String = "", accountTools: (@Composable () -> Unit)? = null, onDeleteAccount: () -> Unit = {}, onOpenPackages: () -> Unit = {},
    modifier: Modifier = Modifier, scrollable: Boolean = true, rewardsLive: Boolean = false,
    /** The host's Nav. Null (the default, and what today's callers pass) keeps the old scrolling column with
     * no header of its own; a non-null Nav puts the screen in the shared [ScreenScaffold] frame — title
     * «حسابي», home logo, back when it can go back — like every other screen. */
    nav: Nav? = null, lang: String = "ar", onLang: (String) -> Unit = {},
    /** The Pro entitlement, so the header avatar draws the frame its owner actually has (build review, 25 Dec). */
    isPro: Boolean = false,
) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    // The body is one lambda so both frames render exactly the same content.
    val body: @Composable ColumnScope.() -> Unit = {
        // pf-account
        Box(Modifier.padding(bottom = 20.dp)) {
            if (user != null) SignedInCard(user, tierPoints, referralInvitee, referralInviter, shareMessage, shareUrl, actions, message, rewardsLive, isPro = isPro, onEdit = { onOpenSheet("edit") })
            else SignedOutCard(actions, gBusy, signInError, message)
        }
        // Packages entry near the top of the account, reachable without
        // scrolling to the account tools at the page end.
        PfGroup(null) {
            PfRow(R.drawable.rf_account_wallet, HomeProfileChrome.tr("باقات Pro"), onOpenPackages, hint = HomeProfileChrome.tr("الاشتراك والمزايا"), last = true)
        }
        // pf-notif — the group now says what it is (plan 4.1): the prayer alerts and the permissions behind them.
        PfGroup(HomeProfileChrome.tr("التنبيهات والأذونات")) {
            // Alarm clock, not a second bell (P3 item 17): the notifications permission row
            // under it wears rf_bell_ring, and two bell glyphs in one group read as the same
            // door twice. Prayer alerts are times, so the clock says what this row opens.
            PfRow(R.drawable.rf_alarm_clock, HomeProfileChrome.tr("تنبيهات الصلاة"), { onOpenSheet("notif") }, hint = HomeProfileChrome.tr("{prayersOn} من 5 صلوات · {mode}", mapOf("prayersOn" to prayersOn, "mode" to HomeProfileChrome.tr(if (silentAdhan) "صامت" else "تنبيه صوتي باسم الصلاة"))))
            // One row per permission, in the locked order (location, then
            // notifications, then battery), each switch stating the real
            // system answer and re-read on return from settings — the old
            // single combined switch claimed «شغّالة» from the notification
            // answer alone while location or battery could still be off.
            // Android owns every one of these answers, so a flip opens the
            // permissions screen, which asks again or sends a permanently
            // refused permission to the system settings; the button under
            // the rows is that system door directly, never a dead switch.
            val permCtx = androidx.compose.ui.platform.LocalContext.current
            fun readPerms(): Triple<Boolean, Boolean, Boolean> {
                val loc = permCtx.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
                    permCtx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                val notif = runCatching { androidx.core.app.NotificationManagerCompat.from(permCtx).areNotificationsEnabled() }.getOrDefault(false)
                val pm = permCtx.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                val battery = runCatching { pm?.isIgnoringBatteryOptimizations(permCtx.packageName) == true }.getOrDefault(false)
                return Triple(loc, notif, battery)
            }
            var perms by remember { mutableStateOf(readPerms()) }
            val permView = androidx.compose.ui.platform.LocalView.current
            DisposableEffect(permView) {
                val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
                    if (focused) perms = readPerms()
                }
                permView.viewTreeObserver.addOnWindowFocusChangeListener(listener)
                onDispose { permView.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
            }
            PfPermRow(
                icon = R.drawable.rf_transport_map_pin,
                label = HomeProfileChrome.tr("الموقع (GPS)"),
                // One short line (main, 24 Dec, D4-11 (ب)): the reserve that keeps this row out from under the
                // floating R button costs the text column about 72dp, and the long sentence wrapped to two lines
                // and then a word per line at 320. The detail lives on the permissions screen this row opens.
                reason = HomeProfileChrome.tr("لمواقيت الصلاة والطقس."),
                granted = perms.first,
                onOpen = onOpenPermissions,
            )
            PfPermRow(
                icon = R.drawable.rf_bell_ring,
                label = HomeProfileChrome.tr("الإشعارات"),
                reason = HomeProfileChrome.tr("عشان يوصلك تنبيه الصلاة وتنبيهاتك المهمة في معادها."),
                granted = perms.second,
                onOpen = onOpenPermissions,
            )
            PfPermRow(
                icon = R.drawable.rf_battery_charging,
                label = HomeProfileChrome.tr("بطارية بدون قيود"),
                reason = if (perms.third) HomeProfileChrome.tr("قيود البطارية مرفوعة؛ ده بيقلّل تأخير التنبيهات.")
                else HomeProfileChrome.tr("من إعدادات التطبيق، اختار البطارية ثم بدون قيود."),
                granted = perms.third,
                onOpen = onOpenPermissions,
                last = true,
            )
            // The system door, full width under the rows: a permission
            // refused for good can only change there.
            Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
                eg.rafeeq.app.ui.kit.RfAction(
                    text = HomeProfileChrome.tr("أذونات التطبيق"),
                    onClick = {
                        try {
                            permCtx.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.fromParts("package", permCtx.packageName, null),
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_: Exception) {
                            onOpenPermissions()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary,
                )
            }
        }
        PfGroup(HomeProfileChrome.tr("المظهر واللغة")) {
            Column(Modifier.fillMaxWidth().padding(RafeeqSpacing.lg), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
                // The group heading already says «المظهر واللغة»; this caption repeated «المظهر» under it (muse, 23 Dec).
                // «تلقائي» is the sliders (system setting), not the smartphone outline:
                // at 14dp that outline is an empty rectangle (Ahmed's video, 2026-12-14).
                // Dark vs black are two different icons: moon for «غامق», star for «أسود».
                // (Lucide's moon-star would be the ideal black icon, but res/drawable has no
                // lucide_moon_star.xml — only rf_prayer_moon and rf_prayer_star — so the star is the
                // distinct night-sky marker. If lucide_moon_star.xml is ever added, swap it in.)
                PfSegment(themeMode, onThemeMode, listOf(Triple("light", HomeProfileChrome.tr("فاتح"), R.drawable.rf_prayer_sun), Triple("dark", HomeProfileChrome.tr("غامق"), R.drawable.rf_prayer_moon), Triple("amoled", HomeProfileChrome.tr("أسود"), R.drawable.rf_prayer_star), Triple("system", HomeProfileChrome.tr("تلقائي"), R.drawable.rf_account_settings_2)))
                Text(HomeProfileChrome.tr("اللغة"), Modifier.padding(top = RafeeqSpacing.xs), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = pfMuted())
                PfSegment(lang, onLang, listOf(Triple("ar", HomeProfileChrome.tr("العربية"), null), Triple("en", "English", null)))
                Text(HomeProfileChrome.tr("قوة الاهتزاز"), Modifier.padding(top = RafeeqSpacing.xs), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = pfMuted())
                PfSegment(hapticLevel, onHaptic, HAPTIC_LEVELS.map { Triple(it.first, it.second, null) })
            }
            HorizontalDivider(color = pfLine())
            PfRow(R.drawable.rf_account_palette, HomeProfileChrome.tr("ثيمات الألوان"), { onOpenSheet("themes") }, hint = themeName, last = true)
        }
        PfGroup(HomeProfileChrome.tr("المساعدة")) {
            // Permanent way back into the quick tour: it used to show once
            // on first run and then be unreachable forever.
            PfRow(R.drawable.rf_prayer_compass, HomeProfileChrome.tr("جولة سريعة في رفيق"), { onOpenSheet("tour") }, hint = HomeProfileChrome.tr("اتعرف على أقسام التطبيق من الأول"))
            if (onOpenSupport != null) PfRow(R.drawable.rf_community_message_square, HomeProfileChrome.tr("تواصل معانا والرسائل"), onOpenSupport, hint = HomeProfileChrome.tr("سؤال، مشكلة، أو اقتراح"), badge = unreadSupport)
            // «بيتك» is removed from both builds (Ahmed, 13 Dec 2026): no account entry.
            PfRow(R.drawable.rf_prayer_book_open, HomeProfileChrome.tr("مصادر المعلومات"), { onOpenSheet("sources") }, hint = HomeProfileChrome.tr("مصادر الأسعار وطريقة التحقق"))
            PfRow(R.drawable.rf_prayer_book_text, HomeProfileChrome.tr("كل المصادر"), { onOpenSheet("all-sources") }, hint = HomeProfileChrome.tr("كل سطر والصفحة اللي بتقوله وتاريخ قراءتها"))
            PfRow(R.drawable.rf_services_landmark, HomeProfileChrome.tr("المصادر الرسمية"), { onOpenSheet("official") }, hint = HomeProfileChrome.tr("روابط المواقع الحكومية الرسمية"))
            PfRow(R.drawable.rf_services_shield_check, HomeProfileChrome.tr("سياسة الخصوصية"), { onOpenSheet("privacy") }, hint = HomeProfileChrome.tr("خصوصية بياناتك وحذف الحساب"), last = true)
        }
        // SocialLinks box
        Surface(Modifier.fillMaxWidth().padding(bottom = 20.dp), shape = RoundedCornerShape(FusionTokens.panelRadius), color = if (dark) p.night2 else p.paper) { SocialLinksSection(actions) }
        if (accountTools != null) Column(Modifier.padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) { accountTools() }
        if (socials.isNotEmpty()) Column(Modifier.padding(bottom = 20.dp)) {
            Text(HomeProfileChrome.tr("تابع رفيق"), Modifier.padding(start = RafeeqSpacing.xs, end = RafeeqSpacing.xs, bottom = RafeeqSpacing.sm), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pfMuted())
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(FusionTokens.panelRadius), color = pfCard(), border = BorderStroke(1.dp, pfLine())) {
                FlowRow(Modifier.padding(RafeeqSpacing.lg), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    socials.forEach { (l, u) -> Text(l, Modifier.heightIn(min = FusionTokens.minTarget).clip(RoundedCornerShape(FusionTokens.actionRadius)).background(if (dark) p.night else p.paper).clickable(role = Role.Button) { actions.openUrl(u) }.padding(horizontal = RafeeqSpacing.md, vertical = 6.dp).wrapContentHeight(Alignment.CenterVertically), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pfInk()) }
                }
            }
        }
        if (user != null) PfGroup(HomeProfileChrome.tr("الحساب")) {
            PfRow(R.drawable.rf_account_log_out, HomeProfileChrome.tr("تسجيل خروج"), { actions.signOut() }, showChevron = false)
            // Only after a sign-out attempt that found changes the account never received: the person is told what will
            // be deleted, and leaving is still their call. Nothing here can stop them signing out.
            if (actions.signOutWarning) {
                PfRow(
                    R.drawable.rf_account_log_out,
                    HomeProfileChrome.tr("اخرج على أي حال"),
                    { actions.signOutAnyway() },
                    hint = HomeProfileChrome.tr("التعديلات اللي ما اترفعتش هتتمسح"),
                    danger = true,
                    showChevron = false
                )
            }
            PfRow(R.drawable.rf_trash_2, HomeProfileChrome.tr("حذف حسابي وبياناتي"), onDeleteAccount, hint = HomeProfileChrome.tr("نهائي ومش بيرجع"), danger = true, showChevron = false, last = true)
        }
        // A system state, not a design element: the device key could not open some of the data this app
        // keeps on the phone. One line, the same caption style as the build number, and only when true.
        if (eg.rafeeq.app.storage.seal.SealHealth.needsAttention()) {
            Text(
                HomeProfileChrome.tr("في داتا محلية مش قادرة تتفتح على الجهاز ده"),
                Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg).padding(bottom = RafeeqSpacing.sm),
                fontSize = RafeeqType.caption,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                textAlign = TextAlign.Center,
                color = p.danger,
            )
        }
        // The build number lives in the footer again (main, 24 Dec): in the middle of the page it read as part of
        // the account card. The testTag stays, so the harness can still find the line by name on any run.
        Text(
            "Rafeeq v$versionName · build $buildNo",
            Modifier.fillMaxWidth().testTag("profile-version").padding(bottom = RafeeqSpacing.sm),
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            textAlign = TextAlign.Center,
            color = pfMuted(),
            style = TextStyle(textDirection = TextDirection.Ltr),
        )

        // No end spacer in the scaffold frame (P3 item 18): AppHost reserves the FAB band once
        // for every screen (Ahmed, 22 Dec), and a 0dp spacer here still cost the scaffold
        // column's 12dp gap above it — dead space stacked on the last group's own 20dp and the
        // band, the ~90dp void under the last account card. Standalone hosting (nav == null)
        // keeps a small breath only, where no band is reserved.
        if (nav == null) Spacer(Modifier.height(16.dp))
    }
    // No FAB lane and no sideways shift (Ahmed, 2026-12-18): content keeps
    // its full width with 16dp on both sides in either frame, and the one
    // bottom clearance is the spacer at the end of the body, inside the
    // scroll (96dp in total, counted at the spacer). The scaffold's own
    // bottom clearance is off and the standalone column adds no bottom
    // padding, so nothing stacks on it.
    // bottomClearance on (main, 25 Dec, from the 48-shot review): this screen turned the scaffold's reserve OFF and
    // relied on its own scroll, so the floating R sat on top of the notifications row's bell icon - and on the GPS
    // row at 320. The scaffold owns the reserve; the screen stops opting out of it.
    if (nav != null) ScreenScaffold(HomeProfileChrome.tr("حسابي"), nav, scroll = scrollable, bottomClearance = true, largeTitle = false) { body() }
    else Column(modifier.fillMaxWidth().let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }.padding(start = RafeeqSpacing.lg, end = RafeeqSpacing.lg, top = RafeeqSpacing.md)) { body() }
}

@Composable
private fun SocialLinksSection(actions: ProfileActions) {
    // SocialLinks.jsx: heading HomeProfileChrome.tr("تابعنا"), four tiles (Facebook, Instagram, Threads, X).
    val dark = LocalIsDark.current; val p = LocalRafeeq.current
    val items = listOf(Triple("Facebook", "https://www.facebook.com/app.rafeeq", R.drawable.rf_community_facebook), Triple("Instagram", "https://www.instagram.com/app.rafeeq/", R.drawable.rf_community_instagram),
        Triple("Threads", "https://www.threads.com/@app.rafeeq", R.drawable.rf_community_at_sign), Triple("X", "https://x.com/app_rafeeq", R.drawable.rf_x))
    Column(Modifier.padding(RafeeqSpacing.md), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        Text(HomeProfileChrome.tr("تابعنا"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pfInk())
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                row.forEach { (n, u, ic) ->
                    val tint = if (dark) p.mint else p.nile
                    Surface(Modifier.weight(1f).heightIn(min = 52.dp).clickable(role = Role.Button) { actions.openUrl(u) }, shape = RoundedCornerShape(FusionTokens.actionRadius), color = rafeeqCard(), border = BorderStroke(1.dp, pfLine())) {
                        Column(Modifier.padding(horizontal = RafeeqSpacing.xs, vertical = RafeeqSpacing.sm), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs, Alignment.CenterVertically)) {
                            // Every tile the same shape — icon, then its name
                            // under it (X and Threads included), so no tile
                            // reads as a different kind of control.
                            Icon(painterResource(ic), null, Modifier.size(20.dp), tint = tint)
                            Text(n, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.SemiBold, color = tint)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignedOutCard(actions: ProfileActions, busy: Boolean, error: String, message: String) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(FusionTokens.panelRadius), color = pfCard(), border = BorderStroke(1.dp, pfLine())) {
        // Compact card: the signed-out state is one action, not a hero. The icon tile, the gap above the
        // button and the inner padding were sized for a splash screen and left the card mostly empty.
        Column(Modifier.padding(RafeeqSpacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(bottom = RafeeqSpacing.sm).size(40.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.rf_account_user), null, Modifier.size(20.dp), tint = p.brandText) }
            Text(HomeProfileChrome.tr("سجّل دخولك"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = pfInk())
            // «سجّل دخولك» asked for an account without saying what it buys (main, 24 Dec).
            Text(
                HomeProfileChrome.tr("عشان تحفظ مصروفاتك ومستنداتك وتشارك في «اسأل مجرب» من أي جهاز."),
                Modifier.padding(top = RafeeqSpacing.xs),
                fontSize = RafeeqType.caption,
                lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                textAlign = TextAlign.Center,
                color = pfMuted(),
            )
            Spacer(Modifier.height(RafeeqSpacing.md))
            // Solid, not outlined (Gemini's 48-shot review, item 17): a hairline around a card-coloured button
            // inside a card is the weakest thing on the screen, and this is the one action the card exists for.
            // Busy keeps it filled but muted, so it reads as working rather than as a second, tappable control.
            Surface(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable(enabled = !busy, role = Role.Button) { actions.signInWithGoogle() }, shape = RoundedCornerShape(FusionTokens.actionRadius), color = if (busy) pfLine().copy(alpha = 0.45f) else p.brand, border = if (busy) BorderStroke(1.dp, pfLine()) else null) {
                Row(Modifier.padding(vertical = RafeeqSpacing.md), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    // The mark sits on white, not on the green fill (main, 25 Dec, from the independent review,
                    // item 5): Google's four colours on a saturated brand green is the one pairing the branding
                    // rules call out - the blue and the green of the G disappear into the fill and the mark reads
                    // as a smudge. A white disc behind it is the standard treatment and leaves the button's own
                    // colour alone.
                    Box(Modifier.size(28.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) { GoogleG() }
                    Spacer(Modifier.width(RafeeqSpacing.md))
                    Text(if (busy) HomeProfileChrome.tr("جارٍ الدخول...") else HomeProfileChrome.tr("المتابعة بجوجل"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = if (busy) pfMuted() else androidx.compose.ui.graphics.Color.White)
                }
            }
            if (error.isNotEmpty()) Text(error, Modifier.padding(top = RafeeqSpacing.sm), fontSize = RafeeqType.caption, color = p.danger)
            if (message.isNotEmpty()) Text(message, Modifier.padding(top = RafeeqSpacing.sm), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
        }
    }
}

@Composable
private fun GoogleG() {
    // The four-colour mark (res/drawable/ic_google_g.xml): Google's sign-in branding asks for the multicolour G,
    // and a single-colour letter is the wrong mark rather than a stand-in.
    // tint = Unspecified: Icon tints by content colour by default, which flattened the mark to one colour.
    Icon(painterResource(R.drawable.ic_google_g), contentDescription = null, modifier = Modifier.size(20.dp), tint = Color.Unspecified)
}

@Composable
private fun SignedInCard(u: ProfileUser, points: Int, invitee: Int, inviter: Int, shareMessage: String?, shareUrl: String, actions: ProfileActions, message: String, rewardsLive: Boolean, isPro: Boolean, onEdit: () -> Unit) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    val tier = ProfileLogic.tier(points)
    val code = ProfileLogic.registeredReferralCode(u.referralCode)
    val line = pfLine()
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(FusionTokens.panelRadius), color = pfCard(), border = BorderStroke(1.dp, line)) {
        Column {
            Box(Modifier.fillMaxWidth().background(p.nile)) {
                // A studio background sits behind the header at 40% over the brand colour (App.jsx:899-900), so the
                // name and the avatar keep their contrast; no background means the plain brand panel as before.
                val headerBackground = eg.rafeeq.app.profile.LocalProfileCatalog.current.image(u.backgroundId, "background")
                if (headerBackground != null) androidx.compose.foundation.Image(
                    headerBackground, contentDescription = null,
                    modifier = Modifier.matchParentSize().alpha(0.4f),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
                // «الأفق» (30 Dec): with no studio background the header is a photograph of Egypt, like every hero.
                else {
                    HorizonPhoto(preset = R.drawable.prayer_bg_qaitbay)
                    HorizonScrim(into = p.nile, top = p.night)
                }
                Column(Modifier.fillMaxWidth().padding(start = RafeeqSpacing.lg, end = RafeeqSpacing.lg, top = 24.dp, bottom = RafeeqSpacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.clip(CircleShape).background(p.paper.copy(alpha = 0.15f)).padding(RafeeqSpacing.xs)) { AvatarView(u.avatarId, u.frameId, isPro = isPro) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(ProfileLogic.headerName(u), fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = p.paper, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
                        if (isPro) eg.rafeeq.app.ui.kit.HorizonProBadge()
                    }
                    if (u.username.isNotEmpty()) Text("@${u.username}", fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = p.mint, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Ltr), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text(u.email, fontSize = RafeeqType.caption, color = p.paper.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(textDirection = TextDirection.Ltr), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text(HomeProfileChrome.tr("تعديل"), Modifier.heightIn(min = FusionTokens.minTarget).clip(RoundedCornerShape(FusionTokens.actionRadius)).background(p.paper.copy(alpha = 0.12f)).clickable(role = Role.Button, onClick = onEdit).padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm).wrapContentHeight(Alignment.CenterVertically), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.paper)
                }
            }
            // Points, tier and invite count all come from the backend. While it is not live they would be three
            // numbers that can never change, so they are not drawn at all rather than drawn as zero.
            if (rewardsLive) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    StatCell(Modifier.weight(1f), HomeProfileChrome.tr("نقطة")) { Text("${u.points}", fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = pfInk()) }
                    VerticalDivider(color = line)
                    StatCell(Modifier.weight(1f), HomeProfileChrome.tr("المستوى")) { TierChip(tier.id, tier.label) }
                    VerticalDivider(color = line)
                    StatCell(Modifier.weight(1f), HomeProfileChrome.tr("دعوة")) { Text("${u.referralsCount}", fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = pfInk()) }
                }
                HorizontalDivider(color = line)
            }
            if (code.isNotEmpty()) Column(Modifier.padding(RafeeqSpacing.lg)) {
                Surface(shape = RoundedCornerShape(FusionTokens.ticketRadius), color = if (dark) p.brand.copy(alpha = 0.10f) else p.mintWash.copy(alpha = 0.5f), border = BorderStroke(1.dp, p.brand.copy(alpha = 0.4f))) {
                    Row(Modifier.fillMaxWidth().padding(RafeeqSpacing.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
                        Icon(painterResource(R.drawable.rf_account_gift), null, Modifier.size(20.dp), tint = p.brandText)
                        Column(Modifier.weight(1f)) {
                            Text(HomeProfileChrome.tr("كود الدعوة بتاعك"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pfInk())
                            // The hint states what each side gets in points; without rewards there is nothing to state.
                            Text(
                                HomeProfileChrome.tr("شارك الكود مع صاحبك عشان يدخّله بعد التسجيل."),
                                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = pfMuted()
                            )
                        }
                        Row(Modifier.heightIn(min = FusionTokens.minTarget).clip(RoundedCornerShape(FusionTokens.actionRadius)).background(rafeeqCard()).clickable(role = Role.Button) { actions.copy(code) }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(code, fontSize = RafeeqType.body, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, color = p.brandText, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, style = TextStyle(textDirection = TextDirection.Ltr))
                            Icon(painterResource(R.drawable.rf_copy), HomeProfileChrome.tr("نسخ كود الدعوة"), Modifier.size(16.dp), tint = p.brandText)
                        }
                    }
                }
                Row(Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = FusionTokens.actionHeight).clip(RoundedCornerShape(FusionTokens.actionRadius)).background(p.brand).clickable(role = Role.Button) { actions.share(ProfileLogic.shareBase(null, code, false), ProfileLogic.withReferral(shareUrl, code)) }.padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.rf_share_2), null, Modifier.size(16.dp), tint = p.paper); Spacer(Modifier.width(RafeeqSpacing.sm))
                    Text(HomeProfileChrome.tr("شارك رفيق مع صحابك"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = p.paper)
                }
            } else Column(Modifier.padding(RafeeqSpacing.lg), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(HomeProfileChrome.tr("كود الدعوة لسه مش متأكد. كمّل بروفايلك أو حدّثه لما النت يرجع."), fontSize = RafeeqType.caption, color = pfMuted())
                eg.rafeeq.app.ui.kit.RfAction(HomeProfileChrome.tr("تحديث كود الدعوة"), onClick = actions::refreshReferral, family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary, small = true)
            }
            key(u.uid) {
                ReferralClaimCard(u.referredBy.isNotBlank(), actions)
            }
            if (message.isNotEmpty()) { HorizontalDivider(color = line); Text(message, Modifier.padding(horizontal = RafeeqSpacing.lg, vertical = 10.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.brand) }
        }
    }
}

/** Explicit native referral claim; the server is the only authority and the account key discards another user's draft. */
@Composable private fun ReferralClaimCard(alreadyClaimed: Boolean, actions: ProfileActions) {
    var draft by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(alreadyClaimed) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    if (done || alreadyClaimed) {
        Text(HomeProfileChrome.tr("كود دعوة اتفعّل على حسابك."), Modifier.padding(horizontal = RafeeqSpacing.lg, vertical = 8.dp), fontSize = RafeeqType.caption, color = pfMuted())
        return
    }
    Column(Modifier.padding(horizontal = RafeeqSpacing.lg, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = draft, onValueChange = { draft = it.take(32) },
            label = { Text(HomeProfileChrome.tr("معاك كود دعوة؟")) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), enabled = !busy,
        )
        val code = ProfileLogic.claimReferralCode(draft)
        Button(enabled = code.isNotEmpty() && !busy, onClick = {
            if (!busy) {
                busy = true
                scope.launch {
                    try {
                        val error = actions.claimReferral(code)
                        if (error == null) { done = true; actions.refreshReferral() }
                        else message = error
                    } finally { busy = false }
                }
            }
        }) { Text(HomeProfileChrome.tr("تفعيل كود الدعوة")) }
        if (message.isNotEmpty()) Text(message, fontSize = RafeeqType.caption, color = pfMuted())
    }
}

@Composable private fun StatCell(modifier: Modifier, label: String, top: @Composable () -> Unit) {
    // Polish (2026-12-10): the label was a hard-coded light slate (0xFF475569) — unreadable
    // on the dark card. It takes the profile muted token now, like every other label here.
    Column(modifier.padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.md), horizontalAlignment = Alignment.CenterHorizontally) { top(); Text(label, Modifier.padding(top = RafeeqSpacing.xs), fontSize = RafeeqType.caption, color = pfMuted()) }
}

@Composable private fun TierChip(id: String, label: String) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    // Tier colours are role tokens, not the tailwind pairs from communityProfile.js TIERS: the old
    // «guide» purple wash and the «expert» amber are gone — purple is not in the brand, and the gold
    // family (premium/goldText/goldSurface) carries both ranks now. «active» is the action colour.
    val (bg, fg) = when (id) {
        "active" -> p.action.copy(alpha = 0.15f) to p.brandText
        "guide" -> p.premium.copy(alpha = 0.15f) to p.goldText
        "expert" -> p.goldSurface to p.goldText
        "ambassador" -> (if (dark) p.brass else p.nile) to (if (dark) p.nile else p.brass)
        else -> (if (dark) p.night else p.paper) to p.onCardText
    }
    Text(label, Modifier.heightIn(min = 26.dp).clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 8.dp).wrapContentHeight(Alignment.CenterVertically), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, softWrap = false)
}
