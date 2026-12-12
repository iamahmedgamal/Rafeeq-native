@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package eg.rafeeq.app.family.ui

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.community.ui.AvatarView
import eg.rafeeq.app.core.AppServices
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
 * أفراد البيت, built from components/Family.jsx (2.10.53). Strings are legacy verbatim.
 *
 * It is a page inside «حسابي» now, not a tab: the parenting questions were its only section and they left the
 * app on 12 Dec 2026, so what is left is the household - who is in it, their relation, their birth date, and
 * the workbook the household exports. Nothing here reads or writes anything medical.
 */

@Composable
fun FamilyScreen(
    services: AppServices,
    nav: Nav,
    initialSel: String? = null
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
            FamilyUi.fromStored(FamilyStore.readMembers(store), initialSel).copy(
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
        // members of this household.
        SearchField(query, { query = it })
        if (query.isNotBlank()) {
            val q = query.trim()
            val memberHits = ui.members.filter { it.name.contains(q, ignoreCase = true) || it.relation.contains(q, ignoreCase = true) }
            RfCard(Modifier.fillMaxWidth()) {
                if (memberHits.isEmpty()) {
                    MutedText(String.format("ملقيناش حاجة اسمها «%s» في بيتك. جرّب اسم فرد من أسرتك.", ltr(q)))
                } else {
                    MutedText("أفراد")
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        memberHits.forEach { member ->
                            RfChip(member.name, member.id == ui.active.id) { commit(ui.select(member.id)); query = "" }
                        }
                    }
                }
            }
        }
        if (notice.isNotBlank()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.brand).padding(10.dp)
            ) { Text(notice, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.paper) }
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
                onOpenPlans = { nav.open("profile", "pro") },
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

        if (ui.locked) MutedText("الملف محفوظ للقراءة. اختار الطفل المجاني أو جدّد Pro عشان تعدّل بياناته.")

        // Family.jsx:348-352: the whole family as one readable workbook. It carries what the tab still holds -
        // the household, member by member - and nothing medical, because nothing medical is stored here.
        if (services.exportIo.available()) {
            RfCard(Modifier.fillMaxWidth()) {
                // Item 24: «(اختياري)» twice, one line above the other. The heading carries it once; the button is
                // just the thing you press.
                MutedText("خيارات تصدير بيانات الأسرة (اختياري)")
                RfButton("ملف Excel لكل الأسرة", {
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
    val fill = if (selected) (if (dark) p.night2 else p.selectedFill) else (eg.rafeeq.app.ui.theme.rafeeqCard())
    val edge = if (selected) (if (dark) p.mint else p.selectedBorder) else (if (dark) p.nightLine else p.line)
    val label = if (selected) (if (dark) p.mint else p.selectedText) else (if (dark) p.paper else p.nile)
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
        // Item 14: a lone typing cursor under a label. The calendar is beside it now and writes the same
        // year-month-day the field and calcAge already read.
        var showBirthPicker by remember(initial?.id) { mutableStateOf(false) }
        OutlinedTextField(
            birth, { birth = it },
            label = { Text("تاريخ الميلاد (سنة-شهر-يوم)", fontSize = RafeeqType.caption) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                IconButton(
                    onClick = { showBirthPicker = true },
                    modifier = Modifier.semantics { contentDescription = "اختار تاريخ الميلاد من التقويم" },
                ) { Icon(painterResource(eg.rafeeq.app.R.drawable.lucide_calendar), null, Modifier.size(18.dp), tint = ink) }
            }
        )
        if (showBirthPicker) {
            val birthPicker = rememberDatePickerState(
                initialSelectedDateMillis = runCatching {
                    java.time.LocalDate.parse(birth).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                }.getOrNull(),
            )
            DatePickerDialog(
                onDismissRequest = { showBirthPicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        birthPicker.selectedDateMillis?.let { ms ->
                            val d = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                            birth = "%04d-%02d-%02d".format(d.year, d.monthValue, d.dayOfMonth)
                        }
                        showBirthPicker = false
                    }) { Text("اختار", fontWeight = FontWeight.Bold) }
                },
                dismissButton = { TextButton(onClick = { showBirthPicker = false }) { Text("إلغاء", fontWeight = FontWeight.Bold) } },
            ) { DatePicker(state = birthPicker) }
        }
        RfButton(if (initial != null) "حفظ التعديل" else "حفظ", {
            if (name.isNotBlank()) onSave(name.trim(), relation, custom.trim(), birth.trim())
        }, enabled = name.isNotBlank())
    }
}
