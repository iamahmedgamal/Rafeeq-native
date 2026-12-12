package eg.rafeeq.app.profile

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
     * Opens the plans page for a locked theme (Play: the store paywall, website: the manual route). Preferred over
     * [themeProWall]: the inline card carries no billing seam, so it can only show prices above a button that says
     * the plan is not open yet.
     */
    onOpenPlans: (() -> Unit)? = null,
    /**
     * Live trains entries for the Sources sheet ([TrainsGraph.sourcesProvider]).
     * Null = resolved here from the trains graph; a caller (preview / test) can
     * inject its own. If resolving fails, the sheet falls back to its static
     * trains paragraph — the section is never empty.
     */
    trainsSources: TrainsSourcesProvider? = null,
    /** The host's Nav, passed through to [ProfileScreen] so it renders in the shared
     *  [ScreenScaffold] frame (title «حسابي», home logo, back). Null keeps the old frame. */
    nav: Nav? = null,
) {
    var sheet by rememberSaveable { mutableStateOf(startSheet) }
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
        unreadSupport, onOpenSupport, onOpenPermissions, { sheet = it }, onOpenFamily = onOpenFamily, actions, message = message, accountTools = accountTools, onDeleteAccount = { delOpen = true },
        gBusy = signInBusy, signInError = signInError, rewardsLive = rewardsLive, nav = nav)
    if (notifPrefs != null && notifPolicy != null) PfSheet(sheet == "notif", "تنبيهات الصلاة", { sheet = null }) {
        NotifSheetBody(notifPrefs, notifPolicy, remoteAudio, notifMessage, notifPreviewPlaying, notifTestBusy, onNotifChange, notifActions,
            alarmNote = alarmNote, onFixAlarms = onFixAlarms,
            adhanChoice = adhanChoice, onAdhanChange = onAdhanChange, adhanPreviewId = adhanPreviewId, rawExists = rawExists)
    }
    if (editInitial != null) PfSheet(sheet == "edit", "تعديل البروفايل", { sheet = null }) { EditProfileBody(editInitial, isPro, editBusy, editMessage, onSave = onSaveProfile) }
    PfSheet(sheet == "themes", "ثيمات الألوان", { sheet = null }) {
        ThemesSheetBody(
            appTheme, isPro, grantedThemes, themeMsg,
            onPick = { themeMsg = ""; onAppTheme(it) },
            onLockedTap = {
                if (onOpenPlans != null) {
                    // The sheet closes first: the plans page is a lane route and would otherwise open under the sheet.
                    sheet = null
                    onOpenPlans()
                } else {
                    themeMsg = "هذه السمة متاحة للمشتركين فقط."
                    // With the real card supplied, the sheet itself is where the person can act; the pointer dialog is
                    // only the fallback for a caller that has no card to offer.
                    if (themeProWall == null) upsell = true
                }
            },
            proWall = themeProWall ?: {},
        )
    }
    PfSheet(sheet == "sources", "مصادر المعلومات", { sheet = null }) { SourcesSheetBody({ sheet = null }, actions::openUrl, trainsSources = resolvedTrainsSources) }
    PfSheet(sheet == "official", "المصادر الرسمية", { sheet = null }) { OfficialSheetBody({ sheet = null }, actions::openUrl, SITE_ORIGIN) }
    PfSheet(sheet == "privacy", "سياسة الخصوصية وحذف البيانات", { sheet = null }) { PrivacySheetBody({ sheet = null }, actions::openUrl, SITE_ORIGIN) }
    // The outcome of a confirmed deletion request, stated as what actually happened: the device's data went, the
    // account itself did not, because there is no server action to send the request to yet. Two different facts, so
    // two different sentences, and the route to finish the request is right here rather than in a support article.
    if (deleteOutcome != null) androidx.compose.ui.window.Dialog(onDismissRequest = onDismissDeleteOutcome) {
        RfCard {
            SectionTitle("طلب حذف الحساب")
            MutedText("حسابك وبياناتك على الجهاز زي ما هما لحد يوم التنفيذ.")
            Spacer(Modifier.height(6.dp))
            MutedText(if (deleteOutcome.requestSent) "طلبك مسجل، هيتنفذ بعد 7 أيام، وتقدر تلغيه لحد يوم التنفيذ من حسابي أو من الموقع." else "الطلب ما اتسجلش، وحسابك زي ما هو. حاول تاني أو كمّل من صفحة حذف الحساب.")
            Spacer(Modifier.height(6.dp))
            MutedText("المستندات اللي في الخزنة على الجهاز ما اتمسحتش، هي مش مربوطة بالحساب.")
            Spacer(Modifier.height(6.dp))
            // A paid subscription is Google's, not the account's: deleting the account does not end it, and a
            // person who thinks it does keeps paying for something they can no longer use.
            MutedText("لو عندك اشتراك مدفوع في رفيق من Google Play، حذف الحساب مش بيلغيه. الغيه من Play Store ← الاشتراكات.")
            Spacer(Modifier.height(10.dp))
            if (onDeleteDriveBackup != null) {
                Spacer(Modifier.height(6.dp))
                MutedText("نسخة الخزنة في درايفك مش بتتمسح مع الحساب. ملفات درايفك ملكك، فسايبينها زي ما هي إلا لو قلت.")
                RfButtonSecondary("امسح مجلد Rafiq Vault من درايفي", onClick = { onDeleteDriveBackup() })
            }
            Spacer(Modifier.height(6.dp))
            RfButton("صفحة حذف الحساب", onClick = { actions.openUrl(AccountDeletion.PAGE) })
            Spacer(Modifier.height(8.dp))
            RfButtonSecondary("ابعت الطلب بالإيميل", onClick = { actions.openUrl(AccountDeletion.mailto()) })
            Spacer(Modifier.height(8.dp))
            RfButtonSecondary("تم", onClick = { onDismissDeleteOutcome() })
        }
    }
    if (upsell) androidx.compose.ui.window.Dialog(onDismissRequest = { upsell = false }) {
        eg.rafeeq.app.pro.ui.ProUpsellCard(eg.rafeeq.app.pro.ProPolicy(), false, onSubscribe = { upsell = false; onSubscribe() }, onDismiss = { upsell = false })
    }
    ConfirmModal(delOpen, "حذف الحساب والبيانات", "طلبك هيتسجل وهيتنفذ بعد 7 أيام، وتقدر تلغيه لحد يوم التنفيذ. بعد التنفيذ الحذف ما بيتراجعش عنه.",
        { delOpen = false; onDeleteConfirmed(driveToo) }, { delOpen = false }, confirmText = "تأكيد طلب الحذف", danger = true,
        // Asked here, before anything is deleted, and off by default: the encrypted backup sits in the person's own
        // Drive, and deleting a Rafeeq account is not a reason to take their files. Saying nothing keeps it.
        extra = if (!hasDriveBackup) null else {
            {
                Row(Modifier.fillMaxWidth().clickable { driveToo = !driveToo }, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (driveToo) "☑" else "☐", fontSize = 16.sp, modifier = Modifier.padding(end = 8.dp))
                    Text(
                        "امسح كمان مجلد Rafiq Vault من درايفي. سايبه زي ما هو لو ما اخترتهوش: ملفات درايفك ملكك.",
                        fontSize = 12.sp, lineHeight = 22.sp
                    )
                }
            }
        })
}

