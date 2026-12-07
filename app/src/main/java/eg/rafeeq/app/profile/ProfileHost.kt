package eg.rafeeq.app.profile

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.ui.kit.*

const val SITE_ORIGIN = "https://rafeeq-eg.pages.dev"

/** Owns which sheet is open and the delete-account confirm, around [ProfileScreen]. Sheets not built yet show nothing and are listed in the report. */
@Composable
fun ProfileHost(
    user: ProfileUser?, themeMode: String, onThemeMode: (String) -> Unit, hapticLevel: String, onHaptic: (String) -> Unit,
    appTheme: String, onAppTheme: (String) -> Unit, isPro: Boolean = false, grantedThemes: Set<String> = emptySet(),
    prayersOn: Int, silentAdhan: Boolean, versionName: String, buildNo: String,
    actions: ProfileActions = NoProfileActions, message: String = "", onDeleteConfirmed: () -> Unit = {}, startSheet: String? = null,
    notifPrefs: NotifPrefs? = null, notifPolicy: AdvicePolicy? = null, remoteAudio: org.json.JSONObject? = null,
    onNotifChange: (NotifPrefs) -> Unit = {}, notifActions: NotifActions = NoNotifActions,
    notifMessage: String = "", notifPreviewPlaying: Boolean = false, notifTestBusy: Boolean = false,
    editInitial: ProfileDraft? = null, editBusy: Boolean = false, editMessage: String = "", onSaveProfile: (ProfileDraft) -> Unit = {},
    onSubscribe: () -> Unit = {},
    unreadSupport: Int = 0, onOpenSupport: (() -> Unit)? = null, onOpenPermissions: () -> Unit = {}, accountTools: (@Composable () -> Unit)? = null,
    signInBusy: Boolean = false, signInError: String = "", rewardsLive: Boolean = false,
    deleteOutcome: DeleteOutcome? = null, onDismissDeleteOutcome: () -> Unit = {},
    /** The explicit device wipe: clears everything, the vault included. Null when the caller cannot do it. */
    onWipeDevice: (() -> Unit)? = null,
    alarmNote: String = "", onFixAlarms: (() -> Unit)? = null,
    /** The account screen's Pro card, for the themes sheet: a locked theme is where Pro is actually withheld. */
    themeProWall: (@Composable () -> Unit)? = null,
) {
    var sheet by remember { mutableStateOf(startSheet) }
    var delOpen by remember { mutableStateOf(false) }
    var themeMsg by remember { mutableStateOf("") }
    var upsell by remember { mutableStateOf(false) }
    var wipeOpen by remember { mutableStateOf(false) }
    val themeName = AppThemes.all.find { it.id == appTheme }?.label ?: ""
    ProfileScreen(user, themeMode, onThemeMode, hapticLevel, onHaptic, themeName, prayersOn, silentAdhan, versionName, buildNo,
        unreadSupport, onOpenSupport, onOpenPermissions, { sheet = it }, actions, message = message, accountTools = accountTools, onDeleteAccount = { delOpen = true },
        gBusy = signInBusy, signInError = signInError, rewardsLive = rewardsLive,
        onWipeDevice = if (onWipeDevice != null) ({ wipeOpen = true }) else null)
    if (notifPrefs != null && notifPolicy != null) PfSheet(sheet == "notif", "تنبيهات الصلاة", { sheet = null }) {
        NotifSheetBody(notifPrefs, notifPolicy, remoteAudio, notifMessage, notifPreviewPlaying, notifTestBusy, onNotifChange, notifActions,
            alarmNote = alarmNote, onFixAlarms = onFixAlarms)
    }
    if (editInitial != null) PfSheet(sheet == "edit", "تعديل البروفايل", { sheet = null }) { EditProfileBody(editInitial, isPro, editBusy, editMessage, onSave = onSaveProfile) }
    PfSheet(sheet == "themes", "ثيمات الألوان", { sheet = null }) {
        ThemesSheetBody(
            appTheme, isPro, grantedThemes, themeMsg,
            onPick = { themeMsg = ""; onAppTheme(it) },
            onLockedTap = {
                themeMsg = "هذه السمة متاحة للمشتركين فقط."
                // With the real card supplied, the sheet itself is where the person can act; the pointer dialog is
                // only the fallback for a caller that has no card to offer.
                if (themeProWall == null) upsell = true
            },
            proWall = themeProWall ?: {},
        )
    }
    PfSheet(sheet == "sources", "مصادر المعلومات", { sheet = null }) { SourcesSheetBody({ sheet = null }, actions::openUrl) }
    PfSheet(sheet == "official", "المصادر الرسمية", { sheet = null }) { OfficialSheetBody({ sheet = null }, actions::openUrl, SITE_ORIGIN) }
    PfSheet(sheet == "privacy", "سياسة الخصوصية وحذف البيانات", { sheet = null }) { PrivacySheetBody({ sheet = null }, actions::openUrl, SITE_ORIGIN) }
    // The outcome of a confirmed deletion request, stated as what actually happened: the device's data went, the
    // account itself did not, because there is no server action to send the request to yet. Two different facts, so
    // two different sentences, and the route to finish the request is right here rather than in a support article.
    val deletion = deleteOutcome
    if (deletion != null) androidx.compose.ui.window.Dialog(onDismissRequest = onDismissDeleteOutcome) {
        RfCard {
            SectionTitle("طلب حذف الحساب")
            // What happened, in the two halves it actually has: this device, and the account. Each half is stated only
            // when it is true, so a request that never left the phone cannot read as a request the team has.
            if (deletion.localKeysRemoved > 0) MutedText("اتمسح من الجهاز ده كل اللي التطبيق كان حافظه عنك.")
            else MutedText("مفيش بيانات محفوظة على الجهاز ده كانت محتاجة تتمسح.")
            Spacer(Modifier.height(6.dp))
            if (deletion.requestSent) {
                MutedText("الطلب وصل لفريق رفيق ومسجل باسم حسابك، وبيتراجع. الحساب هيتشال بعد المراجعة.")
                Spacer(Modifier.height(6.dp))
                MutedText("لو الحساب اتشال، مش هتقدر ترجع له تاني بنفس البريد.")
            } else {
                MutedText("الحساب نفسه على السيرفر لسه موجود، لأن الطلب ما وصلوش. كمّل الطلب من صفحة حذف الحساب أو ابعته بالإيميل من بريدك.")
            }
            Spacer(Modifier.height(6.dp))
            MutedText("المستندات اللي في الخزنة على الجهاز ما اتمسحتش، هي مش مربوطة بالحساب.")
            Spacer(Modifier.height(10.dp))
            if (!deletion.requestSent) {
                RfButton("صفحة حذف الحساب", onClick = { actions.openUrl(AccountDeletion.PAGE) })
                Spacer(Modifier.height(8.dp))
                RfButtonSecondary("ابعت الطلب بالإيميل", onClick = { actions.openUrl(AccountDeletion.mailto()) })
                Spacer(Modifier.height(8.dp))
            }
            RfButtonSecondary("تم", onClick = { onDismissDeleteOutcome() })
        }
    }
    if (upsell) androidx.compose.ui.window.Dialog(onDismissRequest = { upsell = false }) {
        eg.rafeeq.app.pro.ui.ProUpsellCard(eg.rafeeq.app.pro.ProPolicy(), false, onSubscribe = { upsell = false; onSubscribe() }, onDismiss = { upsell = false })
    }
    // The one confirmation in the app that has to say the documents are gone for good: a wipe that keeps them is not
    // a wipe, and a wipe that hides the cost is a trap. It also says the account itself is untouched, because the
    // person holding a borrowed phone needs to know this is not the same thing as deleting their account.
    val wipe = onWipeDevice
    if (wipe != null) ConfirmModal(
        wipeOpen,
        "امسح كل حاجة على الجهاز ده",
        "هيتشال كل اللي التطبيق حافظه على الجهاز: المحادثات والتذاكر والأسرة والمصروفات والأهداف والميزانية، والخزنة كمان. " +
            "المستندات اللي في الخزنة مش هترجع تاني، ومحدش هيعرف يفتحها بعد كده. الحساب نفسه مش هيتأثر، وتقدر تدخل تاني في أي وقت.",
        { wipeOpen = false; wipe() },
        { wipeOpen = false },
        confirmText = "امسح كل حاجة",
        danger = true
    )
    ConfirmModal(delOpen, "حذف الحساب والبيانات", "هل تريد طلب حذف الحساب والبيانات المرتبطة به؟ الإجراء لا يمكن التراجع عنه. قد تحتاج بعض السجلات إلى متابعة كما هو موضح في سياسة الخصوصية.",
        { delOpen = false; onDeleteConfirmed() }, { delOpen = false }, confirmText = "تأكيد طلب الحذف", danger = true)
}
