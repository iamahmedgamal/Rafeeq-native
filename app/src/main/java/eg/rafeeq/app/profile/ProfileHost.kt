package eg.rafeeq.app.profile

import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.trains.TrainsGraph
import eg.rafeeq.trains.TrainsSourcesProvider

const val SITE_ORIGIN = "https://rafeeq-eg.pages.dev"

/** Owns which sheet is open and the delete-account confirm, around [ProfileScreen]. Sheets not built yet show nothing and are listed in the report. */
@Composable
fun ProfileHost(
    user: ProfileUser?, themeMode: String, onThemeMode: (String) -> Unit, hapticLevel: String, onHaptic: (String) -> Unit,
    appTheme: String, onAppTheme: (String) -> Unit, isPro: Boolean = false, grantedThemes: Set<String> = emptySet(),
    prayersOn: Int, silentAdhan: Boolean, versionName: String, buildNo: String,
    actions: ProfileActions = NoProfileActions, message: String = "", onDeleteConfirmed: (Boolean) -> Unit = {}, startSheet: String? = null,
    /** Whether a Drive backup exists, which is the only case where the confirm asks about the folder. */
    hasDriveBackup: Boolean = false,
    notifPrefs: NotifPrefs? = null, notifPolicy: AdvicePolicy? = null, remoteAudio: org.json.JSONObject? = null,
    onNotifChange: (NotifPrefs) -> Unit = {}, notifActions: NotifActions = NoNotifActions,
    notifMessage: String = "", notifPreviewPlaying: Boolean = false, notifTestBusy: Boolean = false,
    editInitial: ProfileDraft? = null, editBusy: Boolean = false, editMessage: String = "", onSaveProfile: (ProfileDraft) -> Unit = {},
    /** What this person already owns, so an earned avatar or frame is not drawn as locked (21 Dec, Muse). */
    ownedAvatars: Set<String> = emptySet(), ownedFrames: Set<String> = emptySet(),
    onSubscribe: () -> Unit = {},
    unreadSupport: Int = 0, onOpenSupport: (() -> Unit)? = null, onOpenPermissions: () -> Unit = {}, onOpenFamily: () -> Unit = {}, accountTools: (@Composable () -> Unit)? = null,
    signInBusy: Boolean = false, signInError: String = "", rewardsLive: Boolean = false,
    deleteOutcome: DeleteOutcome? = null, onDismissDeleteOutcome: () -> Unit = {},
    /** «أمسح مجلد Rafiq Vault من درايفك؟» — offered, never assumed: the folder is the person's. */
    onDeleteDriveBackup: (() -> Unit)? = null,
    alarmNote: String = "", onFixAlarms: (() -> Unit)? = null,
    /** The recorded-adhan choice (own key `rfq_adhan_sound_v1`), its saver, the id currently previewing, and the raw-resource lookup that hides rows whose recording is not bundled. */
    adhanChoice: AdhanSounds.AdhanChoice = AdhanSounds.AdhanChoice(), onAdhanChange: (AdhanSounds.AdhanChoice) -> Unit = {},
    adhanPreviewId: String? = null, rawExists: (String) -> Boolean = { false },
    /** The account screen's Pro card, for the themes sheet: a locked theme is where Pro is actually withheld. */
    themeProWall: (@Composable () -> Unit)? = null,
    /**
     * Live trains entries for the Sources sheet ([TrainsGraph.sourcesProvider]).
     * Null = resolved here from the trains graph; a caller (preview / test) can
     * inject its own. If resolving fails, the sheet falls back to its static
     * trains paragraph — the section is never empty.
     */
    trainsSources: TrainsSourcesProvider? = null,
    /** One line from AdhanScheduleStatus: the last scheduling pass, or why it failed. */
    adhanStatus: String = "",
    /** The host's Nav, passed through to [ProfileScreen] so it renders in the shared
     *  [ScreenScaffold] frame (title «حسابي», home logo, back). Null keeps the old frame. */
    nav: Nav? = null, lang: String = "ar", onLang: (String) -> Unit = {},
) {
    var sheet by rememberSaveable { mutableStateOf(startSheet) }
    var tourStep by rememberSaveable { mutableStateOf(-1) }
    val context = LocalContext.current
    val resolvedTrainsSources = trainsSources ?: remember(context) {
        runCatching { TrainsGraph.sourcesProvider(context) }.getOrNull()
    }
    var delOpen by rememberSaveable { mutableStateOf(false) }
    var driveToo by rememberSaveable { mutableStateOf(false) }
    var themeMsg by rememberSaveable { mutableStateOf("") }
    var upsell by rememberSaveable { mutableStateOf(false) }
    val themeName = AppThemes.all.find { it.id == appTheme }?.label ?: ""
    ProfileScreen(user, themeMode, onThemeMode, hapticLevel, onHaptic, themeName, prayersOn, silentAdhan, versionName, buildNo,
        unreadSupport, onOpenSupport, onOpenPermissions, { if (it == "tour") tourStep = 0 else sheet = it }, onOpenFamily = onOpenFamily, actions, message = message, accountTools = accountTools, onDeleteAccount = { delOpen = true }, onOpenPackages = onSubscribe,
        gBusy = signInBusy, signInError = signInError, rewardsLive = rewardsLive, nav = nav, lang = lang, onLang = onLang)
    if (notifPrefs != null && notifPolicy != null) PfSheet(sheet == "notif", HomeProfileChrome.tr("تنبيهات الصلاة"), { sheet = null }) {
        NotifSheetBody(notifPrefs, notifPolicy, remoteAudio, notifMessage, notifPreviewPlaying, notifTestBusy, onNotifChange, notifActions,
            alarmNote = alarmNote, onFixAlarms = onFixAlarms,
            adhanChoice = adhanChoice, onAdhanChange = onAdhanChange, adhanPreviewId = adhanPreviewId, rawExists = rawExists,
            adhanStatus = adhanStatus)
    }
    if (editInitial != null) PfSheet(sheet == "edit", HomeProfileChrome.tr("تعديل البروفايل"), { sheet = null }) { EditProfileBody(editInitial, isPro, editBusy, editMessage, ownedAvatars = ownedAvatars, ownedFrames = ownedFrames, onSave = onSaveProfile, onOpenPro = onSubscribe) }
    PfSheet(sheet == "themes", HomeProfileChrome.tr("ثيمات الألوان"), { sheet = null }) {
        ThemesSheetBody(
            appTheme, isPro, grantedThemes, themeMsg,
            onPick = { themeMsg = ""; onAppTheme(it) },
            onLockedTap = {
                themeMsg = HomeProfileChrome.tr("هذه السمة متاحة للمشتركين فقط.")
                // With the real card supplied, the sheet itself is where the person can act; the pointer dialog is
                // only the fallback for a caller that has no card to offer.
                if (themeProWall == null) upsell = true
            },
            proWall = themeProWall ?: {},
        )
    }
    if (tourStep >= 0) eg.rafeeq.app.tutorial.TourDialog(tourStep, { tourStep = it }, { tourStep = -1 })
    PfSheet(sheet == "sources", HomeProfileChrome.tr("مصادر المعلومات"), { sheet = null }) { SourcesSheetBody({ sheet = null }, actions::openUrl, trainsSources = resolvedTrainsSources) }
    PfSheet(sheet == "all-sources", HomeProfileChrome.tr("كل المصادر"), { sheet = null }) { AllSourcesSheetBody({ sheet = null }, actions::openUrl) }
    PfSheet(sheet == "official", HomeProfileChrome.tr("المصادر الرسمية"), { sheet = null }) { OfficialSheetBody({ sheet = null }, actions::openUrl, SITE_ORIGIN) }
    PfSheet(sheet == "privacy", HomeProfileChrome.tr("سياسة الخصوصية وحذف البيانات"), { sheet = null }) { PrivacySheetBody({ sheet = null }, actions::openUrl, SITE_ORIGIN) }
    // The outcome of a confirmed deletion request, stated as what actually happened: the server
    // queue either recorded it (executed after 7 days, cancellable until then) or it did not,
    // and nothing on the device was wiped either way. The fallback routes sit right here.
    if (deleteOutcome != null) androidx.compose.ui.window.Dialog(onDismissRequest = onDismissDeleteOutcome) {
        RfCard {
            SectionTitle(HomeProfileChrome.tr("طلب حذف الحساب"))
            MutedText(HomeProfileChrome.tr("حسابك وبياناتك على الجهاز زي ما هما لحد يوم التنفيذ."))
            Spacer(Modifier.height(8.dp))
            // One sentence, owned by the tested object (main, 20 Dec): the same outcome used to be written twice,
            // here and in AccountDeletionRequest.outcomeTextAr, so the two could drift apart.
            MutedText(AccountDeletionRequest.outcomeTextAr(deleteOutcome.requestSent))
            Spacer(Modifier.height(8.dp))
            MutedText(HomeProfileChrome.tr("المستندات اللي في الخزنة على الجهاز ما اتمسحتش، هي مش مربوطة بالحساب."))
            Spacer(Modifier.height(8.dp))
            // A paid subscription is Google's, not the account's: deleting the account does not end it, and a
            // person who thinks it does keeps paying for something they can no longer use.
            MutedText(HomeProfileChrome.tr("لو عندك اشتراك مدفوع في رفيق من Google Play، حذف الحساب مش بيلغيه. الغيه من Play Store ← الاشتراكات."))
            Spacer(Modifier.height(12.dp))
            if (onDeleteDriveBackup != null) {
                Spacer(Modifier.height(8.dp))
                MutedText(HomeProfileChrome.tr("نسخة الخزنة في درايفك مش بتتمسح مع الحساب. ملفات درايفك ملكك، فسايبينها زي ما هي إلا لو قلت."))
                RfButtonSecondary(HomeProfileChrome.tr("امسح مجلد Rafiq Vault من درايفي"), onClick = { onDeleteDriveBackup() })
            }
            Spacer(Modifier.height(8.dp))
            RfButton(HomeProfileChrome.tr("صفحة حذف الحساب"), onClick = { actions.openUrl(AccountDeletion.PAGE) })
            Spacer(Modifier.height(8.dp))
            RfButtonSecondary(HomeProfileChrome.tr("ابعت الطلب بالإيميل"), onClick = { actions.openUrl(AccountDeletion.mailto()) })
            Spacer(Modifier.height(8.dp))
            RfButtonSecondary(HomeProfileChrome.tr("تم"), onClick = { onDismissDeleteOutcome() })
        }
    }
    if (upsell) androidx.compose.ui.window.Dialog(onDismissRequest = { upsell = false }) {
        eg.rafeeq.app.pro.ui.ProUpsellCard(eg.rafeeq.app.pro.ProPolicy(), false, onSubscribe = { upsell = false; onSubscribe() }, onDismiss = { upsell = false })
    }
    ConfirmModal(delOpen, HomeProfileChrome.tr("حذف الحساب والبيانات"), HomeProfileChrome.tr("طلبك هيتسجل وهيتنفذ بعد 7 أيام، وتقدر تلغيه لحد يوم التنفيذ. بعد التنفيذ الحذف ما بيتراجعش عنه."),
        { delOpen = false; onDeleteConfirmed(driveToo) }, { delOpen = false }, confirmText = HomeProfileChrome.tr("تأكيد طلب الحذف"), danger = true,
        // Asked here, before anything is deleted, and off by default: the encrypted backup sits in the person's own
        // Drive, and deleting a Rafeeq account is not a reason to take their files. Saying nothing keeps it.
        extra = if (!hasDriveBackup) null else {
            {
                Row(Modifier.fillMaxWidth().clickable { driveToo = !driveToo }, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (driveToo) "☑" else "☐", fontSize = RafeeqType.title, modifier = Modifier.padding(end = 8.dp))
                    Text(
                        HomeProfileChrome.tr("امسح كمان مجلد Rafiq Vault من درايفي. سايبه زي ما هو لو ما اخترتهوش: ملفات درايفك ملكك."),
                        fontSize = RafeeqType.caption, lineHeight = 22.sp
                    )
                }
            }
        })
}

