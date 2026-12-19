package eg.rafeeq.app
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.profile.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** Sample people and numbers live in this test only. */
class ProfileShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    private fun both(name: String, shift: Int = 0, c: @Composable () -> Unit) {
        val c0 = c
        val c: @Composable () -> Unit = { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().clipToBounds()) { androidx.compose.foundation.layout.Box(Modifier.wrapContentHeight(androidx.compose.ui.Alignment.Top, unbounded = true).offset(y = (-shift).dp)) { c0() } } }
        paparazzi.snapshot("pf_$name") { RafeeqTheme { androidx.compose.material3.Surface(Modifier.fillMaxSize()) { c() } } }
        paparazzi.snapshot("pf_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { androidx.compose.material3.Surface(Modifier.fillMaxSize()) { c() } } }
    }
    private val u = ProfileUser("sample.user@example.com", "uid-sample", "Sample User", "اسم تجريبي", "sample_user", "av_1", "default", 90, 3, "", emptyList())
    @Test fun signedIn() = both("in") { ProfileScreen(u, "dark", {}, "medium", {}, "كلاسيك", 5, false, "2.10.53", "1", unreadSupport = 2, onOpenSupport = {}, message = "تم نسخ كود الدعوة ✓", socials = listOf("فيسبوك" to "x"), scrollable = false) }
    @Test fun signedInBottom() = both("in_bottom", 760) { ProfileScreen(u, "dark", {}, "medium", {}, "كلاسيك", 5, false, "2.10.53", "1", unreadSupport = 2, onOpenSupport = {}, message = "تم نسخ كود الدعوة ✓", socials = listOf("فيسبوك" to "x"), scrollable = false) }
    @Test fun signedOutBottom() = both("out_bottom", 760) { ProfileScreen(null, "light", {}, "off", {}, "كلاسيك", 0, true, "2.10.53", "1", scrollable = false) }
    @Test fun signedOut() = both("out") { ProfileScreen(null, "light", {}, "off", {}, "كلاسيك", 0, true, "2.10.53", "1", scrollable = false) }
    private fun panel(name: String, title: String, c: @Composable () -> Unit) = both(name) { eg.rafeeq.app.profile.PfSheetPanel(title, {}, scrollable = false) { c() } }
    @Test fun themes() = panel("themes", "ثيمات الألوان") { ThemesSheetBody("emerald_calm", false, emptySet(), "هذه السمة متاحة للمشتركين فقط.", {}, {}) }
    @Test fun sources() = panel("sources", "مصادر المعلومات") { SourcesSheetBody({}, {}) }
    @Test fun official() = panel("official", "المصادر الرسمية") { OfficialSheetBody({}, {}, SITE_ORIGIN) }
    @Test fun privacy() = panel("privacy", "سياسة الخصوصية وحذف البيانات") { PrivacySheetBody({}, {}, SITE_ORIGIN) }
    private val nprefs = NotifPrefs(mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "silent", "Maghrib" to "adhan", "Isha" to "off"), "voice", "cairo_abdulbasit", "tone2", true, true, true, true, false, QuietHours(true, "23:00", "06:30"),
        mapOf("smartAdhkar" to "sound", "smartFasting" to "silent", "smartServices" to "off", "smartFamily" to "off", "smartGeneral" to "silent"))
    private val npolicy = AdvicePolicy(true, 3, true, QuietHours(), mapOf("smartAdhkar" to "silent", "smartFasting" to "silent", "smartServices" to "off", "smartFamily" to "off", "smartGeneral" to "off"), "")
    private fun notif(name: String, shift: Int = 0, prefs: NotifPrefs = nprefs, msg: String = "") = both(name, shift) { eg.rafeeq.app.profile.PfSheetPanel("تنبيهات الصلاة والنغمات", {}, scrollable = false) { NotifSheetBody(prefs, npolicy, null, msg, false, false, {}) } }
    @Test fun notifTop() = notif("notif_top")
    @Test fun notifMid() = notif("notif_mid", 700)
    @Test fun notifBottom() = notif("notif_bottom", 1400, msg = NotifCopy.PREPARING)
    @Test fun editTop() = both("edit_top") { eg.rafeeq.app.profile.PfSheetPanel("تعديل البروفايل", {}, scrollable = false) { EditProfileBody(ProfileDraft("اسم تجريبي", "sample_user", "av_1", "default", "unspecified", ""), false, false, "", onSave = {}) {} } }
    @Test fun editPro() = both("edit_pro", 500) { eg.rafeeq.app.profile.PfSheetPanel("تعديل البروفايل", {}, scrollable = false) { EditProfileBody(ProfileDraft("اسم تجريبي", "sample_user", "av_1", "default", "male", "#0D9488"), true, false, "تعذر الحفظ", onSave = {}) {} } }
    private fun proScreen() = both0 {
        ProfileScreen(u, "dark", {}, "medium", {}, "كلاسيك", 5, false, "3.0.0-native-dev", "1", unreadSupport = 0,
            accountTools = {
                eg.rafeeq.app.pro.ui.ProBanner(isPro = false, loading = false, upsellEnabled = true, onClick = {})
                eg.rafeeq.app.pro.ui.SubscriptionCard(status = null, loading = false, viaFamily = false)
                eg.rafeeq.app.pro.ui.RewardsCenter(authorized = false)
            }, scrollable = false)
    }
    private fun both0(c: @Composable () -> Unit) = c
    @Test fun proTools() = both("pro_tools", 0) { proScreen()() }
    @Test fun proToolsLow() = both("pro_tools_low", 900) { proScreen()() }
    @Test fun proToolsLow2() = both("pro_tools_low2", 1400) { proScreen()() }
    @Test fun proCardOpen() = both("pro_card_open") { Box(Modifier.fillMaxSize().padding(16.dp)) {
        eg.rafeeq.app.pro.ui.SubscriptionCard(status = null, loading = false, viaFamily = false, startExpanded = true, onOpenPlayStore = {})
    } }
    @Test fun confirm() = both("confirm") { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { eg.rafeeq.app.ui.kit.ConfirmPanel("حذف الحساب والبيانات", "هل تريد طلب حذف الحساب والبيانات المرتبطة به؟ الإجراء لا يمكن التراجع عنه. قد تحتاج بعض السجلات إلى متابعة كما هو موضح في سياسة الخصوصية.", {}, {}, confirmText = "تأكيد طلب الحذف", danger = true) } }
}
