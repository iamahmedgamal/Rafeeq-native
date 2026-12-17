package eg.rafeeq.app.profile

import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.community.CommunityData
import eg.rafeeq.app.community.ui.AvatarView
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/* Edit-profile sheet (App.jsx 610-642), Play build. Studio assets, backgrounds and custom avatars are NOT ported (studioAssets/customAvatars empty here). */

object EditProfileLogic {
    /** communityProfile.js normalizeUsername. */
    fun normalizeUsername(raw: String): String = raw.trim().lowercase().replace(Regex("\\s+"), "_").replace(Regex("[^a-z0-9_]"), "").take(20)
    /** App.jsx allowedCosmetic. */
    fun allowed(proOnly: Boolean, vipOnly: Boolean, owned: Boolean, isPro: Boolean) = !proOnly || owned || (isPro && !vipOnly)
}

data class ProNameColor(val id: String, val label: String, val hex: String)
val PRO_NAME_COLORS = listOf(
    ProNameColor("default", HomeProfileChrome.tr("افتراضي"), ""), ProNameColor("gold", HomeProfileChrome.tr("ذهبي ملكي"), "#D97706"), ProNameColor("emerald", HomeProfileChrome.tr("زمردي النيل"), "#0D9488"),
    ProNameColor("sky", HomeProfileChrome.tr("ياقوتي سماوي"), "#0284C7"), ProNameColor("rose", HomeProfileChrome.tr("عنابي دافئ"), "#BE123C"), ProNameColor("violet", HomeProfileChrome.tr("بنفسجي ملكي"), "#7C3AED"),
)

/** The fields the save call posts (action update_profile). */
data class ProfileDraft(val displayName: String, val username: String, val avatarId: String, val frameId: String, val gender: String, val nameColor: String)

@Composable private fun fieldLabel(t: String) = Text(t, Modifier.padding(bottom = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pfMuted())

@Composable private fun chip(text: String, sel: Boolean, locked: Boolean = false, color: Color? = null, onClick: () -> Unit) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) p.brand else if (dark) p.night else p.paper).heightIn(min = 44.dp).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp).let { if (locked) it.alpha(0.4f) else it }) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else color ?: if (dark) Color(0xFFC4D6D2) else Color(0xFF40565B), maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable private fun input(value: String, onChange: (String) -> Unit, ltr: Boolean = false, placeholder: String = "") {
    val dark = LocalIsDark.current
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(eg.rafeeq.app.ui.theme.rafeeqCard()).border(1.dp, pfLine(), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, fontSize = 14.sp, color = pfMuted(), style = TextStyle(textDirection = TextDirection.Ltr))
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, cursorBrush = SolidColor(LocalRafeeq.current.brand),
            textStyle = TextStyle(fontSize = 14.sp, color = pfInk(), textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content))
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun EditProfileBody(
    initial: ProfileDraft, isPro: Boolean, busy: Boolean, message: String,
    ownedAvatars: Set<String> = emptySet(), ownedFrames: Set<String> = emptySet(),
    onSave: (ProfileDraft) -> Unit,
) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    var name by remember { mutableStateOf(initial.displayName) }
    var user by remember { mutableStateOf(initial.username) }
    var gen by remember { mutableStateOf(initial.gender) }
    var av by remember { mutableStateOf(initial.avatarId) }
    var frame by remember { mutableStateOf(initial.frameId) }
    var color by remember { mutableStateOf(initial.nameColor) }
    var prevAv by remember { mutableStateOf("") }
    var prevFrame by remember { mutableStateOf("") }
    var localMsg by remember { mutableStateOf("") }
    val avDef = CommunityData.AVATARS.find { it.id == av }
    val frDef = CommunityData.FRAMES.find { it.id == frame }
    val shownAv = if (EditProfileLogic.allowed(avDef?.proOnly == true, avDef?.vipOnly == true, av in ownedAvatars, isPro)) av else "av_1"
    val shownFrame = if (EditProfileLogic.allowed(frDef?.proOnly == true, frDef?.vipOnly == true, frame in ownedFrames, isPro)) frame else "default"
    val previewing = prevAv.isNotEmpty() || prevFrame.isNotEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AvatarView(prevAv.ifEmpty { shownAv }, prevFrame.ifEmpty { shownFrame }, isPro = isPro || previewing, size = "md")
            if (previewing) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(HomeProfileChrome.tr("معاينة بس. متاحة للمشتركين."), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) p.brass else Color(0xFF8A6A2B))
                Text(HomeProfileChrome.tr("إلغاء المعاينة"), Modifier.heightIn(min = 48.dp).clickable { prevAv = ""; prevFrame = "" }.padding(horizontal = 8.dp, vertical = 12.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) p.brass else Color(0xFF8A6A2B), textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
            }
        }
        Column { fieldLabel(HomeProfileChrome.tr("الاسم الظاهر للناس")); input(name, { name = it }) }
        Column {
            fieldLabel(HomeProfileChrome.tr("اسم المستخدم")); input(user, { user = EditProfileLogic.normalizeUsername(it) }, ltr = true, placeholder = "username")
            Text(HomeProfileChrome.tr("الاسم المخصص من الإدارة هيفضل محفوظ طالما ما غيّرتوش. اختيار اسم جديد يخضع للحدود العادية."), Modifier.padding(top = 4.dp), fontSize = 12.sp, color = pfMuted())
        }
        Column { fieldLabel(HomeProfileChrome.tr("النوع")); FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { CommunityData.GENDERS.forEach { g -> chip(g.label, gen == g.id) { gen = g.id } } } }
        Column {
            fieldLabel(HomeProfileChrome.tr("الصورة الرمزية"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = 5) {
                CommunityData.AVATARS.filter { !it.vipOnly || it.id == av || it.id in ownedAvatars }.forEach { a ->
                    val lk = !EditProfileLogic.allowed(a.proOnly, a.vipOnly, a.id in ownedAvatars, isPro)
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).let { if (av == a.id) it.background(if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash).border(2.dp, p.brand, RoundedCornerShape(12.dp)) else it }
                        .clickable { if (lk) prevAv = a.id else { prevAv = ""; av = a.id } }.padding(4.dp).let { if (lk) it.alpha(0.4f) else it }) {
                        AvatarView(a.id, frame, isPro = a.proOnly, size = "sm")
                    }
                }
            }
        }
        Column {
            fieldLabel(HomeProfileChrome.tr("الإطار"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CommunityData.FRAMES.filter { !it.vipOnly || it.id == frame || it.id in ownedFrames }.forEach { f ->
                    val lk = !EditProfileLogic.allowed(f.proOnly, f.vipOnly, f.id in ownedFrames, isPro)
                    chip(f.label(false) + if (f.proOnly) " ★" else "", frame == f.id, lk) { if (lk) prevFrame = f.id else { prevFrame = ""; frame = f.id } }
                }
            }
        }
        if (isPro) Column {
            fieldLabel(HomeProfileChrome.tr("لون الاسم المتوهج"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PRO_NAME_COLORS.forEach { nc -> chip(HomeProfileChrome.tr(nc.label), color == nc.hex, color = if (nc.hex.isEmpty()) null else Color(android.graphics.Color.parseColor(nc.hex))) { color = nc.hex } }
            }
        }
        if (localMsg.isNotEmpty()) Text(localMsg, fontSize = 12.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = p.danger)
        if (message.isNotEmpty()) Text(message, fontSize = 12.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = p.brand)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.brand).let { if (busy) it.alpha(0.6f) else it.clickable { if (name.isBlank()) localMsg = HomeProfileChrome.tr("اكتب الاسم الظاهر الأول.") else { localMsg = ""; onSave(ProfileDraft(name.trim(), user, shownAv, shownFrame, gen, if (isPro) color else "")) } } }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(if (busy) HomeProfileChrome.tr("جاري الحفظ...") else HomeProfileChrome.tr("حفظ"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}
