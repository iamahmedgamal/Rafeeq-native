package eg.rafeeq.app.profile

import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqRadius

/* Edit-profile sheet (App.jsx 610-642), Play build. Studio assets, backgrounds and custom avatars ARE ported
   (ProfileCatalog / ProfileAssets.kt, read through LocalProfileCatalog); this line used to say they were not. */

object EditProfileLogic {
    /** communityProfile.js normalizeUsername. */
    fun normalizeUsername(raw: String): String = raw.trim().lowercase().replace(Regex("\\s+"), "_").replace(Regex("[^a-z0-9_]"), "").take(20)
    /** App.jsx allowedCosmetic. */
    fun allowed(proOnly: Boolean, vipOnly: Boolean, owned: Boolean, isPro: Boolean) = !proOnly || owned || (isPro && !vipOnly)
}

/** The fields the save call posts (action update_profile). */
data class ProfileDraft(val displayName: String, val username: String, val avatarId: String, val frameId: String, val gender: String, val nameColor: String, val backgroundId: String = "")

/** One pickable tile: the avatar tile's frame and dimming, shared by built-in, custom and studio avatars.
 *  48dp square so the tap target clears the grid's minimum even though the avatar inside is 36dp. */
@Composable private fun pickTile(selected: Boolean, locked: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).let { if (selected) it.background(if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash).border(2.dp, p.brand, RoundedCornerShape(RafeeqRadius.control)) else it }
        .clickable(onClick = onClick).padding(4.dp), contentAlignment = Alignment.Center) {
        // The dimming alone said nothing: a faded avatar read as broken, not as locked (main, 23 Dec). The dim stays
        // lighter and the tile carries a lock the person can see, so the state is named instead of implied.
        Box(Modifier.let { if (locked) it.alpha(0.5f) else it }) { content() }
        if (locked) Box(
            Modifier.align(Alignment.BottomEnd).size(16.dp).clip(RoundedCornerShape(50))
                .background(if (dark) p.night else Color.White).border(1.dp, pfLine(), RoundedCornerShape(50)),
            contentAlignment = Alignment.Center
        ) { Icon(painterResource(eg.rafeeq.app.R.drawable.lucide_lock), null, Modifier.size(12.dp), tint = pfMuted()) }
    }
}

@Composable private fun studioName(text: String, pro: Boolean) {
    Text(text + if (pro) " ★" else "", fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = pfMuted(), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

@Composable private fun fieldLabel(t: String) = Text(t, Modifier.padding(bottom = 4.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = pfMuted())

@Composable private fun chip(text: String, sel: Boolean, locked: Boolean = false, swatch: Color? = null, onClick: () -> Unit) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Box(Modifier.clip(RoundedCornerShape(RafeeqRadius.control)).background(if (sel) p.brand else if (dark) p.night else p.paper).heightIn(min = 48.dp).semantics { selected = sel }.clickable(role = if (locked) Role.Button else Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp).let { if (locked) it.alpha(0.55f) else it }, contentAlignment = Alignment.Center) {
        // A locked frame reads as locked instead of just faded, the same rule the avatar tiles follow.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            // The chosen profile name color is an accent swatch, not the label ink. Gold/sky/
            // emerald text on light paper previously failed readable text contrast; other
            // colors failed in dark themes. Keep the existing theme text role for the label.
            if (swatch != null) Box(
                Modifier.size(14.dp).clip(RoundedCornerShape(50)).background(swatch)
                    .border(1.dp, if (sel) Color.White else pfLine(), RoundedCornerShape(50))
            )
            Text(text, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (sel) Color.White else if (dark) p.subtle else p.muted, maxLines = if (swatch == null) 1 else 2, softWrap = swatch != null, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (locked) Icon(painterResource(eg.rafeeq.app.R.drawable.lucide_lock), null, Modifier.size(12.dp), tint = if (sel) Color.White else pfMuted())
        }
    }
}

@Composable private fun input(value: String, onChange: (String) -> Unit, ltr: Boolean = false, placeholder: String = "") {
    val dark = LocalIsDark.current
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control)).background(eg.rafeeq.app.ui.theme.rafeeqCard()).border(1.dp, pfLine(), RoundedCornerShape(RafeeqRadius.control)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, fontSize = RafeeqType.body, color = pfMuted(), style = TextStyle(textDirection = TextDirection.Ltr))
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, cursorBrush = SolidColor(LocalRafeeq.current.brand),
            textStyle = TextStyle(fontSize = RafeeqType.body, color = pfInk(), textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content))
    }
}

/**
 * Avatars that are objects, not faces (Muse, 22 Dec): a boat, a lantern, a palm, a crown and a helmet read as
 * Material icons beside the drawn faces, so the picker hides them. Nothing is deleted from the data — someone who
 * already chose one keeps it, and it still shows as the selected tile.
 */
private val NON_FACE_AVATARS = setOf("av_25", "av_26", "av_27", "av_28", "av_30")

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun EditProfileBody(
    initial: ProfileDraft, isPro: Boolean, busy: Boolean, message: String,
    ownedAvatars: Set<String> = emptySet(), ownedFrames: Set<String> = emptySet(),
    onSave: (ProfileDraft) -> Unit,
    /** A locked studio asset opens the Pro card, the way the web's openProUpsell() does. */
    onOpenPro: () -> Unit = {},
) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    val catalog = LocalProfileCatalog.current
    var name by remember { mutableStateOf(initial.displayName) }
    var user by remember { mutableStateOf(initial.username) }
    var gen by remember { mutableStateOf(initial.gender) }
    var av by remember { mutableStateOf(initial.avatarId) }
    var frame by remember { mutableStateOf(initial.frameId) }
    var color by remember { mutableStateOf(initial.nameColor) }
    var background by remember { mutableStateOf(initial.backgroundId) }
    var prevAv by remember { mutableStateOf("") }
    var prevFrame by remember { mutableStateOf("") }
    var localMsg by remember { mutableStateOf("") }
    val avDef = CommunityData.AVATARS.find { it.id == av }
    val frDef = CommunityData.FRAMES.find { it.id == frame }
    // An asset that was withdrawn from publication falls back to the default, the same rule the built-in
    // cosmetics follow: a profile never renders a value the server would refuse to save.
    val studioAv = catalog.visible(av, "avatar", isPro)
    val studioFrame = catalog.visible(frame, "frame", isPro)
    val shownAv = when {
        ProfileAssetsLogic.kindOf(av) == "custom" -> av
        ProfileAssetsLogic.kindOf(av) == "studio" -> if (studioAv != null) av else "av_1"
        EditProfileLogic.allowed(avDef?.proOnly == true, avDef?.vipOnly == true, av in ownedAvatars, isPro) -> av
        else -> "av_1"
    }
    val shownFrame = when {
        ProfileAssetsLogic.kindOf(frame) == "studio" -> if (studioFrame != null) frame else "default"
        EditProfileLogic.allowed(frDef?.proOnly == true, frDef?.vipOnly == true, frame in ownedFrames, isPro) -> frame
        else -> "default"
    }
    val shownBackground = if (catalog.visible(background, "background", isPro) != null) background else ""
    val previewing = prevAv.isNotEmpty() || prevFrame.isNotEmpty()

    // The save action is pinned to the sheet's base and the fields scroll under it (main, 23 Dec: «ثبّت زرار الحفظ
    // في قاعدة الشيت... الحفظ لازم يبان من غير سكرول»). It used to be the last item of one long scroll, so on a
    // phone it sat several screens below the fold.
    Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AvatarView(prevAv.ifEmpty { shownAv }, prevFrame.ifEmpty { shownFrame }, isPro = isPro || previewing, size = "md")
            if (previewing) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(HomeProfileChrome.tr("معاينة بس. متاحة للمشتركين."), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.brass else Color(0xFF8A6A2B))
                Text(HomeProfileChrome.tr("إلغاء المعاينة"), Modifier.heightIn(min = 48.dp).clickable { prevAv = ""; prevFrame = "" }.padding(horizontal = 8.dp, vertical = 12.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.brass else Color(0xFF8A6A2B), textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
            }
        }
        Column { fieldLabel(HomeProfileChrome.tr("الاسم الظاهر للناس")); input(name, { name = it }) }
        Column {
            fieldLabel(HomeProfileChrome.tr("اسم المستخدم")); input(user, { user = EditProfileLogic.normalizeUsername(it) }, ltr = true, placeholder = "username")
            Text(HomeProfileChrome.tr("الاسم المخصص من الإدارة هيفضل محفوظ طالما ما غيّرتوش. اختيار اسم جديد يخضع للحدود العادية."), Modifier.padding(top = 4.dp), fontSize = RafeeqType.caption, color = pfMuted())
        }
        Column { fieldLabel(HomeProfileChrome.tr("النوع")); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { CommunityData.GENDERS.forEach { g -> chip(g.label, gen == g.id) { gen = g.id } } } }
        Column {
            fieldLabel(HomeProfileChrome.tr("الصورة الرمزية"))
            // A short last row used to sit against the RTL start with three empty cells beside it; centred, the
            // leftover cells split evenly (main, 23 Dec: «وسّط الصف الأخير»).
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 5) {
                // The web's order (App.jsx:1068): the free avatars, then the dashboard's custom avatars, then the
                // pro and vip ones. A custom avatar is the published image this member may carry, plus their own.
                CommunityData.AVATARS.filter { !it.proOnly && !it.vipOnly }.filter { it.id == av || it.id !in NON_FACE_AVATARS }.forEach { a ->
                    pickTile(selected = av == a.id, onClick = { prevAv = ""; av = a.id }) { AvatarView(a.id, frame, isPro = a.proOnly, size = "sm") }
                }
                catalog.customAvatarsFor(av).forEach { ca ->
                    pickTile(selected = av == ca.url, onClick = { prevAv = ""; av = ca.url }) { AvatarView(ca.url, frame, size = "sm") }
                }
                CommunityData.AVATARS.filter { it.proOnly || it.vipOnly }.filter { it.id == av || it.id !in NON_FACE_AVATARS }
                    .filter { !it.vipOnly || it.id == av || it.id in ownedAvatars }
                    .forEach { a ->
                        val lk = !EditProfileLogic.allowed(a.proOnly, a.vipOnly, a.id in ownedAvatars, isPro)
                        pickTile(selected = av == a.id, locked = lk, onClick = { if (lk) prevAv = a.id else { prevAv = ""; av = a.id } }) {
                            AvatarView(a.id, frame, isPro = a.proOnly, size = "sm")
                        }
                    }
            }
        }
        Column {
            fieldLabel(HomeProfileChrome.tr("الإطار"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CommunityData.FRAMES.filter { !it.vipOnly || it.id == frame || it.id in ownedFrames }.forEach { f ->
                    val lk = !EditProfileLogic.allowed(f.proOnly, f.vipOnly, f.id in ownedFrames, isPro)
                    chip(f.label(false) + if (f.proOnly) " ★" else "", frame == f.id, lk) { if (lk) prevFrame = f.id else { prevFrame = ""; frame = f.id } }
                }
            }
        }
        // Studio assets, the dashboard's own art: avatars, frames and backgrounds, each section only when the
        // publish actually carries that kind. A pro asset for a member without the subscription opens the Pro
        // card (Muse's call, the web's behaviour), it does not enter a preview.
        val studioAvatars = catalog.ofKind("avatar")
        if (studioAvatars.isNotEmpty()) Column {
            fieldLabel(HomeProfileChrome.tr("صور الاستوديو"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 5) {
                studioAvatars.forEach { a ->
                    pickTile(selected = av == a.id, locked = a.proOnly && !isPro, onClick = {
                        if (a.proOnly && !isPro) onOpenPro() else { prevAv = ""; av = a.id }
                    }) { Column(horizontalAlignment = Alignment.CenterHorizontally) { AvatarView(a.id, frame, size = "sm"); studioName(a.name, a.proOnly) } }
                }
            }
        }
        val studioFrames = catalog.ofKind("frame")
        if (studioFrames.isNotEmpty()) Column {
            fieldLabel(HomeProfileChrome.tr("إطارات الاستوديو"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 5) {
                studioFrames.forEach { a ->
                    pickTile(selected = frame == a.id, locked = a.proOnly && !isPro, onClick = {
                        if (a.proOnly && !isPro) onOpenPro() else { prevFrame = ""; frame = a.id }
                    }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AvatarView("av_1", a.id, size = "sm")
                            studioName(a.name, a.proOnly)
                        }
                    }
                }
            }
        }
        val studioBackgrounds = catalog.ofKind("background")
        if (studioBackgrounds.isNotEmpty()) Column {
            fieldLabel(HomeProfileChrome.tr("الخلفيات"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                chip(HomeProfileChrome.tr("الافتراضية"), background.isEmpty()) { background = "" }
                studioBackgrounds.forEach { a ->
                    val lk = a.proOnly && !isPro
                    Box(Modifier.clip(RoundedCornerShape(RafeeqRadius.control)).let { if (background == a.id) it.border(2.dp, p.brand, RoundedCornerShape(RafeeqRadius.control)) else it }
                        .clickable { if (lk) onOpenPro() else background = a.id }.padding(4.dp).let { if (lk) it.alpha(0.4f) else it }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val img = catalog.image(a.id, "background")
                            Box(Modifier.width(96.dp).height(32.dp).clip(RoundedCornerShape(RafeeqRadius.small)).background(p.paper)) {
                                if (img != null) androidx.compose.foundation.Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                            }
                            studioName(a.name, a.proOnly)
                        }
                    }
                }
            }
        }
        if (isPro) Column {
            fieldLabel(HomeProfileChrome.tr("لون الاسم المتوهج"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                profileNameColorOptions().forEach { nc -> chip(nc.label, color == nc.hex, swatch = if (nc.hex.isEmpty()) null else Color(android.graphics.Color.parseColor(nc.hex))) { color = nc.hex } }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (localMsg.isNotEmpty()) Text(localMsg, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.danger)
        if (message.isNotEmpty()) Text(message, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.brandText)
        Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(p.brand).let { if (busy) it.alpha(0.6f) else it.clickable { if (name.isBlank()) localMsg = HomeProfileChrome.tr("اكتب الاسم الظاهر الأول.") else { localMsg = ""; onSave(ProfileDraft(name.trim(), user, shownAv, shownFrame, gen, if (isPro) color else "", shownBackground)) } } }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(if (busy) HomeProfileChrome.tr("جارٍ الحفظ...") else HomeProfileChrome.tr("حفظ"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
    }
}
