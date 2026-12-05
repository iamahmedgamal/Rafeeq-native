package eg.rafeeq.app.profile

import androidx.compose.runtime.*
import eg.rafeeq.app.ui.kit.ConfirmModal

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
) {
    var sheet by remember { mutableStateOf(startSheet) }
    var delOpen by remember { mutableStateOf(false) }
    var themeMsg by remember { mutableStateOf("") }
    var upsell by remember { mutableStateOf(false) }
    val themeName = AppThemes.all.find { it.id == appTheme }?.label ?: ""
    ProfileScreen(user, themeMode, onThemeMode, hapticLevel, onHaptic, themeName, prayersOn, silentAdhan, versionName, buildNo,
        unreadSupport, onOpenSupport, onOpenPermissions, { sheet = it }, actions, message = message, accountTools = accountTools, onDeleteAccount = { delOpen = true },
        gBusy = signInBusy, signInError = signInError, rewardsLive = rewardsLive)
    if (notifPrefs != null && notifPolicy != null) PfSheet(sheet == "notif", "تنبيهات الصلاة", { sheet = null }) {
        NotifSheetBody(notifPrefs, notifPolicy, remoteAudio, notifMessage, notifPreviewPlaying, notifTestBusy, onNotifChange, notifActions)
    }
    if (editInitial != null) PfSheet(sheet == "edit", "تعديل البروفايل", { sheet = null }) { EditProfileBody(editInitial, isPro, editBusy, editMessage, onSave = onSaveProfile) }
    PfSheet(sheet == "themes", "ثيمات الألوان", { sheet = null }) { ThemesSheetBody(appTheme, isPro, grantedThemes, themeMsg, { themeMsg = ""; onAppTheme(it) }, { themeMsg = "هذه السمة متاحة للمشتركين فقط."; upsell = true }) }
    PfSheet(sheet == "sources", "مصادر المعلومات", { sheet = null }) { SourcesSheetBody({ sheet = null }, actions::openUrl) }
    PfSheet(sheet == "official", "المصادر الرسمية", { sheet = null }) { OfficialSheetBody({ sheet = null }, actions::openUrl, SITE_ORIGIN) }
    PfSheet(sheet == "privacy", "سياسة الخصوصية وحذف البيانات", { sheet = null }) { PrivacySheetBody({ sheet = null }, actions::openUrl, SITE_ORIGIN) }
    if (upsell) androidx.compose.ui.window.Dialog(onDismissRequest = { upsell = false }) {
        eg.rafeeq.app.pro.ui.ProUpsellCard(eg.rafeeq.app.pro.ProPolicy(), false, onSubscribe = { upsell = false; onSubscribe() }, onDismiss = { upsell = false })
    }
    ConfirmModal(delOpen, "حذف الحساب والبيانات", "هل تريد طلب حذف الحساب والبيانات المرتبطة به؟ الإجراء لا يمكن التراجع عنه. قد تحتاج بعض السجلات إلى متابعة كما هو موضح في سياسة الخصوصية.",
        { delOpen = false; onDeleteConfirmed() }, { delOpen = false }, confirmText = "تأكيد طلب الحذف", danger = true)
}
