@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package eg.rafeeq.app.family.ui

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.community.ui.AvatarView
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.family.FamilyGuides
import eg.rafeeq.app.family.FamilyGuidesEdit
import eg.rafeeq.app.family.FamilyGuidesFilter
import eg.rafeeq.app.family.FamilyLogic
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyStore
import eg.rafeeq.app.export.FamilyWorkbooks
import eg.rafeeq.app.family.FamilyWorkbookRows
import eg.rafeeq.app.family.FamilyPolicy
import eg.rafeeq.app.family.FamilyText
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.home.SearchField
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * بيتك, lane D, built from components/Family.jsx (2.10.53). Strings are legacy verbatim.
 * Two sections are built: growth and parenting Q&A. The medical sections left the app on 12 Dec 2026,
 * and tabsFor still filters through BUILT_TABS, so a section that is not built is absent rather than a
 * placeholder.
 */

@Composable
fun FamilyScreen(
    services: AppServices,
    nav: Nav,
    initialSel: String? = null,
    initialTab: String? = null
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) p.paper else p.ink
    val store = services.store
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }

    // The live Pro answer, not the build flag: the owner activates an account from the dashboard, and the family
    // limits have to lift for it here too.
    val proNow = eg.rafeeq.app.ui.kit.rememberPro(services)
    var ui by remember {
        mutableStateOf(
            FamilyUi.fromStored(FamilyStore.readMembers(store), initialSel, initialTab).copy(
                selfRole = store.get(FamilyStore.KEY_SELF_ROLE) ?: "شخصي",
                freeChildren = FamilyStore.readIds(store, FamilyStore.KEY_FREE_CHILDREN),
                showNames = FamilyStore.readBool(store, FamilyStore.KEY_REM_NAMES, true),
                remindersOn = FamilyStore.readBool(store, FamilyStore.KEY_REM_ON, true),
                pro = proNow
            )
        )
    }
    // The state above is built once, so a later answer from the account has to be carried into it.
    LaunchedEffect(proNow) { if (ui.pro != proNow) ui = ui.copy(pro = proNow) }
    var notice by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var roleOpen by rememberSaveable { mutableStateOf(false) }
    var addOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun commit(next: FamilyUi) {
        ui = next
        FamilyStore.writeMembers(store, next.members)
    }

    ScreenScaffold("بيتك", nav) {
        MutedText("القسم ده لتنظيم سجلات وتذكيرات أسرتك بس، مش نصيحة طبية. اسأل دكتورك في أي علاج. بياناتك محفوظة على جهازك.")
        // R54: the screen had no search. It searches what the screen already holds, and nothing else: the
        // members of this household and the sections that are built.
        SearchField(query, { query = it })
        if (query.isNotBlank()) {
            val q = query.trim()
            val memberHits = ui.members.filter { it.name.contains(q, ignoreCase = true) || it.relation.contains(q, ignoreCase = true) }
            val sectionHits = tabsFor().filter { it.label.contains(q, ignoreCase = true) }
            // The screen's own data only: the household and the sections built for this member.
            RfCard(Modifier.fillMaxWidth()) {
                if (memberHits.isEmpty() && sectionHits.isEmpty()) {
                    MutedText(String.format("ملقيناش حاجة اسمها «%s» في بيتك. جرّب اسم فرد من أسرتك أو اسم قسم.", ltr(q)))
                }
                if (memberHits.isNotEmpty()) {
                    MutedText("أفراد")
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        memberHits.forEach { member ->
                            RfChip(member.name, member.id == ui.active.id) { commit(ui.select(member.id)); query = "" }
                        }
                    }
                }
                if (sectionHits.isNotEmpty()) {
                    MutedText("أقسام")
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sectionHits.forEach { tab ->
                            RfChip(tab.label, tab == ui.tab) { commit(ui.selectTab(tab)); query = "" }
                        }
                    }
                }
            }
        }
        if (notice.isNotBlank()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.brand).padding(10.dp)
            ) { Text(notice, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White) }
        }

        // Member switcher (Family.jsx:360-372).
        RfCard(Modifier.fillMaxWidth()) {
            // The page heading above already says «بيتك», so the card does not say it again.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                RfButton("إضافة فرد", { addOpen = !addOpen })
            }
            Row(Modifier.fillMaxWidth()) {
                MutedText("أفراد الأسرة", Modifier.weight(1f))
                MutedText(FamilyText.arCount(ui.members.size, FamilyText.MEMBERS_FORMS))
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ui.members.forEach { member ->
                    val age = FamilyLogic.calcAge(member.birthDate, today).label
                    MemberAvatarChip(member, ui.selfRole, if (age.isBlank()) member.name else "${member.name} · $age", member.id == ui.active.id) {
                        commit(ui.select(member.id))
                    }
                }
            }
            // Family.jsx:373-386: the member's own actions.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RfButton(
                    if (ui.active.id == "self" || ui.active.relation == "شخصي") "تعديل بياناتي"
                    else "تعديل بيانات " + ui.active.name,
                    {
                        editId = ui.active.id
                        addOpen = true
                    },
                    enabled = ui.canEditMember(ui.active.id)
                )
                if (ui.active.id != "self" && ui.active.relation != "شخصي") {
                    RfButton("حذف", { deleteId = ui.active.id }, enabled = ui.members.size > 1)
                }
            }
            // "صفتك في الأسرة" (Family.jsx:384).
            MutedText("صفتك في الأسرة: " + ui.selfRole + " (تغيير)", Modifier.clickable { roleOpen = !roleOpen })
            if (roleOpen) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FamilyLogic.SELF_ROLES.forEach { role ->
                        RfChip(role, role == ui.selfRole) {
                            commit(ui.setSelfRole(role))
                            roleOpen = false
                        }
                    }
                }
            }
            if (addOpen) AddMemberForm(ink, ui.members.firstOrNull { it.id == editId }) { name, relation, custom, birth ->
                if (editId != null) {
                    commit(ui.updateMember(editId!!, name, relation, custom, birth))
                } else {
                    val next = ui.members + FamilyMember(
                        id = "m" + System.currentTimeMillis(), name = name, relation = relation, birthDate = birth
                    )
                    commit(ui.copy(members = next, selId = next.last().id))
                }
                addOpen = false
                editId = null
                notice = ""
            }
        }

        // Family.jsx:341: choose the child the free plan keeps editable.
        if (!ui.pro && ui.children.size > FamilyPolicy.DEFAULTS.freeChildren) {
            RfCard(Modifier.fillMaxWidth()) {
                Text(FamilyText.freeChildPrompt(FamilyPolicy.DEFAULTS.freeChildren), fontSize = RafeeqType.caption, color = ink)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ui.children.forEach { child ->
                        val free = ui.activeFree.contains(child.id)
                        RfChip(if (free) child.name + " ✓" else child.name, free) { commit(ui.chooseFree(child.id)) }
                    }
                }
            }
            // The wall: the other children's records are what Pro opens, and the card offering it is the account
            // screen's own, so the product reads the same here as it does there.
            eg.rafeeq.app.pro.ui.ProWall(
                services,
                "بيانات كل الأطفال",
                "الباقة المجانية بتفتح بيانات طفل واحد. برو بتفتح لحد " + FamilyPolicy.DEFAULTS.proMembers + " أفراد في الأسرة.",
            )
        }

        // Family.jsx:322: the delete confirm, naming the member. Legacy's dialog buttons.
        ui.members.firstOrNull { it.id == deleteId }?.let { doomed ->
            DeleteMemberConfirm(
                name = doomed.name,
                ink = ink,
                onConfirm = {
                    commit(ui.removeMember(doomed.id))
                    deleteId = null
                    addOpen = false
                    editId = null
                },
                onCancel = { deleteId = null }
            )
        }

        // Section switch (Family.jsx:403). One row that scrolls sideways: wrapping put «إسعافات وطوارئ»
        // alone on a second line, right-aligned, which read as a different kind of control.
        Row(
            // edge-gate: allow the tab strip scrolls sideways by design, the half-chip at the edge is the cue, and b1_tab_strip_3x shows it.
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabsFor().forEach { tab ->
                RfChip(tab.label, tab == ui.tab) { commit(ui.selectTab(tab)) }
            }
        }
        if (ui.locked) MutedText("الملف محفوظ للقراءة. اختار الطفل المجاني أو جدّد Pro عشان تعدّل بياناته.")

        when (ui.tab) {
            FamilyTab.QA -> QaTab(ink, services.urlOpener)
        }

        // Family.jsx:348-352: the whole family as one readable workbook. It carries what the tab still holds -
        // the household, member by member - and nothing medical, because nothing medical is stored here.
        if (services.exportIo.available()) {
            RfCard(Modifier.fillMaxWidth()) {
                MutedText("خيارات تصدير بيانات الأسرة (اختياري)")
                RfButton("ملف Excel لكل الأسرة (اختياري)", {
                    scope.launch {
                        val written = runCatching {
                            services.exportIo.share(
                                FamilyWorkbooks.HEALTH_FILE_NAME,
                                FamilyWorkbooks.XLSX_MIME,
                                FamilyWorkbookRows.healthWorkbook(ui.members)
                            )
                        }.getOrDefault(false)
                        notice = if (written) "" else "ما قدرناش نحفظ ملف Excel. جرّب تاني."
                    }
                })
                MutedText(
                    "ملف مقروء فيه أفراد الأسرة وتاريخ ميلادهم زي ما اتسجلوا. " +
                        "بيتحفظ على جهازك من غير مشاركة، فاحفظه في مكان آمن."
                )
            }
        }

    }
}

@Composable
private fun QaTab(ink: Color, opener: eg.rafeeq.app.core.UrlOpener) {
    val p = LocalRafeeq.current
    var age by remember { mutableStateOf(FamilyGuides.QA_AGES.first()) }
    val rows = FamilyGuidesFilter.filterQa(age = age)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        // Family.jsx:713: the age chips, then the rows the chosen chip keeps.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FamilyGuides.QA_AGES.forEach { chip -> RfChip(chip, chip == age) { age = chip } }
        }
        rows.forEach { row ->
            RfCard(Modifier.fillMaxWidth()) {
                Text(
                    row.age, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brand,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(p.mintWash).padding(horizontal = RafeeqSpacing.sm, vertical = 2.dp)
                )
                Text(row.q, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
                Text(row.a, fontSize = RafeeqType.caption, color = ink)
                // Family.jsx:716: an unverified edit says so, and never borrows the original source's name.
                // Item 13 (2026-12-09): the edit's source link is gone too — sources live only in
                // «مصادر المعلومات». The sentence still says the edit is unconfirmed, without the link.
                if (FamilyGuidesEdit.isUnconfirmed(row)) {
                    QaEditNotice(row.edit?.sourceDate ?: "", null, p.warning, opener)
                } else {
                    // Item 13 (2026-12-09): no source line on this card.
                }
            }
        }
    }
}

@Composable
internal fun QaEditNotice(date: String, url: String?, color: Color, opener: eg.rafeeq.app.core.UrlOpener) {
    val line = FamilyText.qaEditLine(date)
    val anchor = FamilyText.qaEditAnchor(date)
    val annotated = remember(line, url) {
        buildAnnotatedString {
            append(line)
            if (url != null) {
                addStyle(
                    SpanStyle(textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Bold),
                    anchor.first, anchor.last + 1
                )
                addStringAnnotation("url", url, anchor.first, anchor.last + 1)
            }
        }
    }
    var layout by rememberSaveable { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        annotated, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = color,
        onTextLayout = { layout = it },
        modifier = Modifier.pointerInput(url) {
            detectTapGestures { position ->
                val lr = layout ?: return@detectTapGestures
                val offset = lr.getOffsetForPosition(position)
                val hit = annotated.getStringAnnotations("url", offset, offset).firstOrNull()
                if (hit != null) opener.open(hit.item)
            }
        }
    )
}

/** Family.jsx:322. Its own composable so a render can show the confirm without driving the screen. */
@Composable
internal fun DeleteMemberConfirm(name: String, ink: Color, onConfirm: () -> Unit, onCancel: () -> Unit) {
    RfCard(Modifier.fillMaxWidth()) {
        Text(FamilyText.DELETE_TITLE, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
        MutedText(FamilyText.deleteMessage(name))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RfButton(FamilyText.CONFIRM, onConfirm)
            RfButton(FamilyText.CANCEL, onCancel)
        }
    }
}

/**
 * Legacy AvatarSvg character for a family member, by relation (AvatarGlyphs.kt is generated from
 * AvatarSvg.jsx; AvatarView renders it). The member model carries no avatar id yet, so the
 * relation picks the character; self follows «صفتك في الأسرة». Internal motion only — AvatarView
 * renders the still state, nothing bobs.
 */
internal fun familyAvatarId(member: FamilyMember, selfRole: String): String {
    val relation = if (member.id == "self" || member.relation == "شخصي") selfRole else member.relation
    return when (relation) {
        "طفل", "ابن" -> "h_boy_cap"
        "طفلة", "ابنة" -> "h_girl_bow"
        "الزوجة" -> "h_hijab"
        "أم" -> "h_elder_f"
        "أب" -> "h_elder"
        "الزوج", "شخص بالغ", "شخصي" -> "h_man"
        else -> "owl"
    }
}

/** Member switcher chip: RfChip's selected/unselected styling, with the legacy avatar beside the name. */
@Composable
internal fun MemberAvatarChip(member: FamilyMember, selfRole: String, text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    val fill = if (selected) (if (dark) p.night2 else p.selectedFill) else (if (dark) p.night2 else Color.White)
    val edge = if (selected) (if (dark) p.mint else p.selectedBorder) else (if (dark) p.nightLine else p.line)
    val label = if (selected) (if (dark) p.mint else p.selectedText) else (if (dark) Color.White else p.nile)
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = fill, border = BorderStroke(if (selected) 1.5.dp else 1.dp, edge)) {
        Row(
            Modifier.padding(start = 4.dp, end = RafeeqSpacing.md, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AvatarView(familyAvatarId(member, selfRole), size = "sm")
            Text(text, fontSize = RafeeqType.caption, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, color = label)
        }
    }
}

/** Family.jsx:376-380. Internal so a render can show the add and edit forms. */
@Composable
internal fun AddMemberForm(ink: Color, initial: FamilyMember?, onSave: (String, String, String, String) -> Unit) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var relation by remember(initial?.id) { mutableStateOf(initial?.relation ?: "طفل") }
    var custom by rememberSaveable(initial?.id) { mutableStateOf("") }
    var birth by remember(initial?.id) { mutableStateOf(initial?.birthDate ?: "") }
    Column(Modifier.fillMaxWidth().padding(top = RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text("اللقب العائلي (مثال: الطفل الثاني)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FamilyLogic.RELATIONS.forEach { option ->
                RfChip(FamilyLogic.relationLabel(option), relation == option) { relation = option }
            }
        }
        if (FamilyLogic.takesCustomRelation(relation)) {
            OutlinedTextField(custom, { custom = it }, label = { Text("اكتب الصفة (مثلاً: جدي، أختي)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        OutlinedTextField(birth, { birth = it }, label = { Text("تاريخ الميلاد (سنة-شهر-يوم)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        RfButton(if (initial != null) "حفظ التعديل" else "حفظ", {
            if (name.isNotBlank()) onSave(name.trim(), relation, custom.trim(), birth.trim())
        }, enabled = name.isNotBlank())
    }
}
