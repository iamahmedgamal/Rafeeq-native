@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package eg.rafeeq.app.family.ui

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.community.ui.AvatarView
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.family.FamilyGuides
import eg.rafeeq.app.family.FamilyGuidesEdit
import eg.rafeeq.app.family.FamilyGuidesFilter
import eg.rafeeq.app.family.FamilyLogic
import eg.rafeeq.app.family.GrowthEntry
import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyRecords
import eg.rafeeq.app.family.FamilyReminders
import eg.rafeeq.app.family.FamilyReport
import eg.rafeeq.app.family.FamilySafety
import eg.rafeeq.app.family.VaccineRow
import eg.rafeeq.app.family.VitalReading
import eg.rafeeq.app.family.Vitals
import eg.rafeeq.app.family.FamilyStore
import eg.rafeeq.app.export.FamilyWorkbooks
import eg.rafeeq.app.family.FamilyWorkbookRows
import eg.rafeeq.app.family.FamilyPolicy
import eg.rafeeq.app.family.FamilyText
import eg.rafeeq.app.family.FamilyVaccineEvidence
import eg.rafeeq.app.family.FamilyVaccines
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.home.SearchField
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqPalette
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.emergency
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.subtleText
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * بيتك, lane D, built from components/Family.jsx (2.10.53). Strings are legacy verbatim.
 * All nine sections are built: vaccines, medications, fever, growth, labs, vitals, emergency card,
 * parenting Q&A and first aid. tabsFor still filters through BUILT_TABS, so a section that is ever
 * pulled out is absent rather than a placeholder.
 */

@Composable
fun FamilyScreen(
    services: AppServices,
    nav: Nav,
    dialer: FamilyDialer = NoFamilyDialer,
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
                meds = FamilyStore.readMeds(store),
                fevers = FamilyStore.readFevers(store),
                growth = FamilyStore.readGrowth(store),
                labs = FamilyStore.readLabs(store),
                doses = FamilyStore.readDoses(store),
                vitals = FamilyStore.readVitals(store),
                infantLogs = FamilyStore.readInfant(store),
                selfRole = store.get(FamilyStore.KEY_SELF_ROLE) ?: "شخصي",
                freeChildren = FamilyStore.readIds(store, FamilyStore.KEY_FREE_CHILDREN),
                showNames = FamilyStore.readBool(store, FamilyReminders.KEY_REM_NAMES, true),
                remindersOn = FamilyStore.readBool(store, FamilyReminders.KEY_REM_ON, true),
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
    var confirmPast by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun commit(next: FamilyUi) {
        ui = next
        FamilyStore.writeMembers(store, next.members)
        FamilyStore.writeMeds(store, next.meds)
        FamilyStore.writeFevers(store, next.fevers)
        FamilyStore.writeGrowth(store, next.growth)
        FamilyStore.writeLabs(store, next.labs)
        FamilyStore.writeDoses(store, next.doses)
        FamilyStore.writeVitals(store, next.vitals)
        FamilyStore.writeInfant(store, next.infantLogs)
    }

    ScreenScaffold("بيتك", nav) {
        MutedText("القسم ده لتنظيم سجلات وتذكيرات أسرتك بس، مش نصيحة طبية. اسأل دكتورك في أي علاج. بياناتك محفوظة على جهازك.")
        // R54: the screen had no search. It searches what the screen already holds, and nothing else: the
        // members of this household, the sections built for the selected member, that member's medicines and,
        // when the member has the tab at all, the vaccination schedule.
        SearchField(query, { query = it })
        if (query.isNotBlank()) {
            val q = query.trim()
            val memberHits = ui.members.filter { it.name.contains(q, ignoreCase = true) || it.relation.contains(q, ignoreCase = true) }
            val sectionHits = tabsFor(ui.active).filter { it.label.contains(q, ignoreCase = true) }
            // The lists this member actually has: their medicines, and the vaccination schedule when the
            // member has that tab at all. Nothing outside the screen's own data is searched.
            val medHits = ui.meds.filter { it.memberId == ui.active.id && it.name.contains(q, ignoreCase = true) }
            val vaccineHits = if (tabsFor(ui.active).contains(FamilyTab.VACCINES))
                FamilyVaccines.STAGES.flatMap { it.mandatory + it.optional }
                    .filter { it.name.contains(q, ignoreCase = true) }.distinctBy { it.id }
            else emptyList()
            RfCard(Modifier.fillMaxWidth()) {
                if (memberHits.isEmpty() && sectionHits.isEmpty() && medHits.isEmpty() && vaccineHits.isEmpty()) {
                    MutedText(String.format("ملقيناش حاجة اسمها «%s» في بيتك. جرّب اسم فرد من أسرتك أو اسم قسم أو اسم دوا أو تطعيم.", ltr(q)))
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
                if (medHits.isNotEmpty()) {
                    MutedText(String.format("أدوية %s", ltr(ui.active.name)))
                    medHits.take(8).forEach { med ->
                        Text(
                            String.format("%s%s", med.name, if (med.dose.isNotBlank()) " · " + ltr(med.dose) else ""),
                            Modifier.fillMaxWidth().clickable { commit(ui.selectTab(FamilyTab.MEDS)); query = "" }.padding(vertical = 6.dp),
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink
                        )
                    }
                }
                if (vaccineHits.isNotEmpty()) {
                    MutedText("تطعيمات")
                    vaccineHits.take(8).forEach { row ->
                        Text(
                            row.name,
                            Modifier.fillMaxWidth().clickable { commit(ui.selectTab(FamilyTab.VACCINES)); query = "" }.padding(vertical = 6.dp),
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink
                        )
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
                        confirmPast = false
                    }
                }
            }
            // Family.jsx:376: one member's medications as a spreadsheet. The control exists only when the
            // build can write a file, because a button that cannot save is worse than no button.
            if (services.exportIo.available()) {
                val ownMeds = ui.meds.filter { it.memberId == ui.active.id }
                RfButton("ملف Excel (اختياري)", {
                    scope.launch {
                        val written = runCatching {
                            services.exportIo.share(
                                FamilyWorkbooks.MEDS_FILE_NAME,
                                FamilyWorkbooks.XLSX_MIME,
                                FamilyWorkbookRows.medicationsWorkbook(ui.active.name, ownMeds)
                            )
                        }.getOrDefault(false)
                        notice = if (written) "" else "ما قدرناش نحفظ ملف Excel. جرّب تاني."
                    }
                }, enabled = ownMeds.isNotEmpty())
                MutedText(
                    "ملف Excel فيه أدوية " + ui.active.name +
                        " بس (مش كل الأسرة) زي ما اتسجلت، وبيتحفظ على جهازك من غير مشاركة. ده بيانات صحية حساسة، فاحفظه في مكان آمن."
                )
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
            tabsFor(ui.active).forEach { tab ->
                RfChip(tab.label, tab == ui.tab) { commit(ui.selectTab(tab)) }
            }
        }
        if (ui.locked) MutedText("الملف محفوظ للقراءة. اختار الطفل المجاني أو جدّد Pro عشان تعدّل بياناته.")

        when (ui.tab) {
            FamilyTab.VACCINES -> VaccinesTab(ui, today, zone, confirmPast, ink, { confirmPast = it }, { id -> commit(ui.toggleVaccine(id, today)) }, { id, value ->
                commit(ui.updateVacMeta(id, "date", value))
            }, { id, value ->
                commit(ui.updateVacMeta(id, "note", value))
            }, { ids ->
                val next = ui.copy(members = ui.members.map {
                    if (it.id == ui.active.id) it.copy(vaccines = (it.vaccines + ids).distinct()) else it
                })
                commit(next)
                confirmPast = false
                notice = "اتعلّمت التطعيمات المذكورة بعد تأكيدك إنها اتاخدت فعلًا."
            })
            FamilyTab.MEDS -> MedsTab(ui, zone, ink, onAdd = { med ->
                commit(ui.copy(meds = ui.meds + med))
                notice = ""
            }, onRemove = { id -> commit(ui.copy(meds = ui.meds.filterNot { it.id == id })) }, onError = { notice = it },
                onRegisterDose = { id -> commit(ui.registerDose(id, Instant.now())) },
                onToggleStopped = { id -> commit(ui.toggleStopped(id)) })
            FamilyTab.FEVER -> FeverTab(ui, zone, ink,
                onAdd = { temp, note, hours ->
                    commit(ui.addFever(temp, note, hours, Instant.now(), "fv_" + System.currentTimeMillis()))
                },
                onRemove = { id -> commit(ui.removeFever(id)) },
                onClear = { commit(ui.clearFevers()) })
            FamilyTab.GROWTH -> GrowthTab(ui, today, ink,
                onAdd = { date, w, h, head ->
                    commit(ui.addGrowth(date, w, h, head, "gr_" + System.currentTimeMillis()))
                },
                onRemove = { id -> commit(ui.removeGrowth(id)) })
            FamilyTab.LABS -> LabsTab(ui, today, ink,
                onAdd = { name, value, min, max, date, center, note, photo ->
                    commit(ui.addLab(name, value, min, max, date, center, note, photo, "lb_" + System.currentTimeMillis()))
                },
                onRemove = { id -> commit(ui.removeLab(id)) })
            FamilyTab.VITALS -> VitalsTab(ui, ink, { type, values ->
                val next = ui.addVital(type, values, Instant.now(), "vit_" + System.currentTimeMillis())
                if (next != null) {
                    commit(next)
                    notice = ""
                } else {
                    notice = "راجع الأرقام، في قيمة ناقصة أو خارج المدى المعقول."
                }
            }, { id -> commit(ui.removeVital(id)) })
            FamilyTab.QA -> QaTab(ink, services.urlOpener)
            FamilyTab.FIRSTAID -> FirstAidTab(ink, dialer)
            FamilyTab.EMERGENCY -> EmergencyTab(
                ui, ink,
                onSave = { card -> commit(ui.setMedicalCard(card)) },
                // The real renderer: the card's payload is encoded and drawn by the native encoder.
                qr = { text -> eg.rafeeq.app.qr.QrCode(text) }
            )
        }

        // InfantTracker.jsx:356: the quick log is for a child who can be edited.
        if (!ui.locked && ui.active.relation == "طفل") {
            InfantTrackerCard(ui, ink,
                { type, detail -> commit(ui.addInfant(type, detail, System.currentTimeMillis(), "inf_" + System.currentTimeMillis())) },
                { id -> commit(ui.removeInfant(id)) })
        }

        // The household block's one local piece: the dose log, on this device only.
        DoseLogCard(ui, ink, { med, dose, note ->
            commit(ui.recordDose(med, dose, note, Instant.now(), "dose_" + System.currentTimeMillis()))
            notice = "اتحفظت جرعة " + med.name + "."
        })

        // Family.jsx:350: the report is a Pro export for the selected member. It appears only when the build
        // has a real export seam, because a button that cannot write a file is worse than no button.
        // Family.jsx:348-352: the whole family as one readable workbook. Legacy folds it into a disclosure;
        // this is the same section as a card, with the same words.
        if (services.exportIo.available()) {
            RfCard(Modifier.fillMaxWidth()) {
                MutedText("خيارات تصدير كل بيانات الأسرة (اختياري)")
                RfButton("ملف Excel لكل الأسرة (اختياري)", {
                    scope.launch {
                        val written = runCatching {
                            services.exportIo.share(
                                FamilyWorkbooks.HEALTH_FILE_NAME,
                                FamilyWorkbooks.XLSX_MIME,
                                FamilyWorkbookRows.healthWorkbook(
                                    ui.members, ui.meds, ui.fevers, ui.growth, ui.labs
                                )
                            )
                        }.getOrDefault(false)
                        notice = if (written) "" else "ما قدرناش نحفظ ملف Excel. جرّب تاني."
                    }
                })
                // Family.jsx:349, verbatim except its last sentence. Legacy ends this paragraph with
                // "للصورة استخدم «بطاقة متابعة الأدوية» ومعاينتها", which points at the card-options disclosure
                // and its image preview. That control is not in this build, so the sentence is left out rather
                // than sending the reader to something that is not there.
                MutedText(
                    "ملف مقروء فيه سجل أفراد الأسرة والأدوية والجرعات والتطعيمات والحرارة والنمو والتحاليل زي ما اتسجلوا، " +
                        "من غير صور مرفقات التحاليل أو نصيحة طبية. بيانات صحية حساسة وغير مشفّرة، بتتحفظ على جهازك من غير مشاركة. " +
                        "احفظه في مكان آمن."
                )
            }
        }

        if (proNow && services.exportIo.available()) {
            RfCard(Modifier.fillMaxWidth()) {
                RfButton("تقرير PDF للتطعيمات والنمو (${ui.active.name}) (برو)", {
                    scope.launch {
                        val written = services.exportIo.share(
                            FamilyReport.FILE_NAME,
                            FamilyReport.MIME,
                            FamilyReport.bytes(ui.active, ui.growth, today)
                        )
                        notice = if (written) "" else "ما قدرناش نحفظ الملف. جرّب تاني."
                    }
                })
            }
        }
    }
}

@Composable
private fun DoseLogCard(ui: FamilyUi, ink: Color, onRecord: (FamilyMed, String, String) -> Unit) {
    val p = LocalRafeeq.current
    val meds = ui.meds.filter { it.memberId == ui.active.id && !it.stopped }
    var medId by rememberSaveable { mutableStateOf("") }
    var dose by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var warning by rememberSaveable { mutableStateOf<FamilySafety.DuplicateCheck?>(null) }
    val selected = meds.firstOrNull { it.id == medId } ?: meds.firstOrNull()
    val fmt = remember { DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.forLanguageTag("ar-EG")) }

    fun save(force: Boolean) {
        val med = selected ?: return
        val dup = ui.doseDuplicate(med, Instant.now())
        if (dup.duplicate && !force) {
            warning = dup
            return
        }
        onRecord(med, dose, note)
        warning = null
        dose = ""
        note = ""
    }

    RfCard(Modifier.fillMaxWidth()) {
        Text("سجل جرعات البيت", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
        MutedText("الجرعات اللي بتتسجل هنا بتتحفظ على موبايلك بس، ومش بتتبعت لأي حد.")
        if (meds.isEmpty()) {
            MutedText("مفيش دوا متسجل للفرد ده. ضيف الدوا الأول من «الأدوية والجرعات».")
        } else {
            MutedText("الدوا")
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                meds.forEach { med ->
                    RfChip(med.name, med.id == (selected?.id ?: "")) {
                        medId = med.id
                        warning = null
                    }
                }
            }
            OutlinedTextField(dose, { dose = it }, label = { Text("الجرعة اللي اتاخدت فعلًا", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, label = { Text("ملاحظة (اختياري)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            RfButton("سجل الجرعة", { save(false) }, enabled = ui.editable)
        }
        if (ui.memberDoses.isNotEmpty()) {
            MutedText("آخر الجرعات")
            ui.memberDoses.take(6).forEach { entry ->
                val when_ = runCatching { Instant.parse(entry.at).atZone(ZoneId.systemDefault()).format(fmt) }.getOrDefault("")
                Text(entry.medName + " — " + entry.dose, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                MutedText(when_ + if (entry.note.isNotBlank()) " · " + entry.note else "")
            }
        } else {
            MutedText("لسه مفيش جرعات متسجلة.")
        }
    }

    val dup = warning
    if (dup != null && selected != null) {
        ConfirmModal(
            open = true,
            title = "تنبيه تكرار",
            message = "فيه جرعة " + selected.name + " لـ " + ui.active.name + " اتسجلت قبل كده من " + (dup.minutesAgo ?: 0L) +
                " دقيقة. لو متأكد إنها مش تكرار، سجلها برضه.",
            confirmText = "سجل برضه",
            danger = true,
            onConfirm = { save(true) },
            onCancel = { warning = null }
        )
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
private fun FirstAidTab(ink: Color, dialer: FamilyDialer) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val scope = rememberCoroutineScope()
    // Legacy amber panel: border-amber-300/70 on bg-amber-50 with amber-950 text, and amber-600/40 on
    // amber-950/30 with amber-100 text in dark. The mark sits with the text, as in the legacy.
    // Colours are the gold roles now (goldSurface / goldText, goldText at the legacy alphas for the
    // border), so the panel stays amber in both themes instead of a fixed light wash in dark mode.
    val bannerBg = p.goldSurface
    val bannerLine = p.goldText.copy(alpha = if (dark) 0.4f else 0.7f)
    val bannerInk = p.goldText
    // Legacy's step body: slate-600 in light, slate-300 in dark — the muted token in light and the
    // subtle token in dark, which hold exactly those two values.
    val stepInk = if (dark) p.subtleText else p.mutedText

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bannerBg)
                .border(1.dp, bannerLine, RoundedCornerShape(16.dp)).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(painterResource(R.drawable.lucide_alert_triangle), null, Modifier.size(14.dp), tint = bannerInk)
            Text(FIRST_AID_BANNER, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = bannerInk, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
        }
        FamilyGuides.FIRST_AID.forEach { guide ->
            RfCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    Text(guide.title, fontSize = RafeeqType.body, fontWeight = FontWeight.ExtraBold, color = ink, modifier = Modifier.weight(1f))
                    val label = "طوارئ " + guide.emergencyPhone
                    // The number is always visible. It is a button only when a call can actually be placed.
                    if (dialer.available()) {
                        // Emergency-call pill (the legacy rose-600) with white text and a phone mark;
                        // white on the emergency role is 4.73:1. It is not the failure role: a call is not a failure.
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(p.emergency)
                                .clickable { scope.launch { dialer.dial(guide.emergencyPhone) } }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)
                        ) {
                            Icon(painterResource(R.drawable.lucide_phone), null, Modifier.size(14.dp), tint = Color.White)
                            Text(ltr(label), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    } else {
                        Text(ltr(label), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.danger)
                    }
                }
                // A real numbered row: the numeral keeps the list position on the right in RTL and never
                // rides inside the prose, where bidi would move it to the wrong side of the line.
                guide.steps.forEachIndexed { index, step ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            ltr((index + 1).toString() + "."),
                            fontSize = RafeeqType.caption, color = stepInk,
                            modifier = Modifier.width(18.dp), textAlign = TextAlign.Start
                        )
                        Text(step, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = stepInk, modifier = Modifier.weight(1f))
                    }
                }
                // Item 13 (2026-12-09): the first-aid source line is gone — it lives in «مصادر المعلومات».
            }
        }
    }
}

/**
 * Family.jsx:716. The unverified-edit sentence. Item 13 (2026-12-09): the words "مصدر التعديل" are
 * plain text now — the edit's source link is gone; sources live only in «مصادر المعلومات».
 */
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

/** Family.jsx:694, verbatim except the attribution, which lives in «مصادر المعلومات» (item 13, 2026-12-09). */
private const val FIRST_AID_BANNER = "إرشادات إسعافات أولية عامة (تعمل أوفلاين) — لا تُعد تشخيصاً طبياً ولا تحدد جرعات أدوية. في الطوارئ اتصل بالإسعاف (123)."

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

/** "{done} / {total}" in an LTR isolate, so RTL does not flip it into "{total} / {done}". */
internal fun vaccineCountLabel(done: Int, total: Int): String = "$total جرعة إجبارية · $done مسجّلة"

@Composable
private fun VaccinesTab(
    ui: FamilyUi,
    today: LocalDate,
    zone: ZoneId,
    confirmPast: Boolean,
    ink: Color,
    onConfirmPast: (Boolean) -> Unit,
    onToggle: (String) -> Unit,
    onDate: (String, String) -> Unit,
    onNote: (String, String) -> Unit,
    onTickPast: (List<String>) -> Unit
) {
    val p = LocalRafeeq.current
    var vacFilter by remember { mutableStateOf(FamilyVaccines.FILTER_ALL) }
    val stages = FamilyVaccines.STAGES
    val next = ui.nextStage(Instant.now(), zone, stages)
    val (done, total) = ui.vaccineProgress(stages)
    val past = ui.pastItems(today, stages)
    val ageLabel = FamilyLogic.calcAge(ui.active.birthDate, today).label

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        if (next != null) {
            // White on the brass measures 1.77:1. Dark ink on the same brass is 9.6:1, so the card keeps
            // its colour and changes its text. This stays a literal on purpose: brass is one colour in every
            // theme, and a palette token for a single pairing invites someone to change brass later and break
            // the 9.6:1 silently. If brass changes, this number has to be measured again.
            val onBrass = Color(0xFF091D20)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.brass).padding(14.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text("موعد التطعيم الجاي · ${ui.active.name}", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = onBrass, modifier = Modifier.weight(1f))
                    Text(next.stage.label, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = onBrass)
                }
                Text(
                    if (next.overdue) "متأخر ${next.days} يوم" else if (next.days == 0) "اليوم!" else "باقي ${next.days} يوم",
                    fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = onBrass
                )
                if (!next.overdue && next.missedStage != null) {
                    Text("فاتك تطعيم ${next.missedStage.label} من ${next.missed} يوم", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = onBrass)
                }
            }
        }
        RfCard(Modifier.fillMaxWidth()) {
            // Legacy Family.jsx:425 prints "{done} / {total}" and the age on one line. At 320dp that line
            // squeezed the age into a column of two letters, so the count and the age wrap instead and the
            // button gets its own row.
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)
            ) {
                // In RTL the bidi algorithm swaps the numbers around the slash, so a child with nothing
                // ticked rendered as "18 / 0" and read as eighteen doses given. The isolate keeps the order.
                // "0 / 18" reads backwards in Arabic, so the count is words: how many, and how many done.
                Text(vaccineCountLabel(done, total), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
                MutedText(ageLabel)
            }
            // Family.jsx:429, verbatim. This label is the control the optional-vaccine note names as
            // «تحديد السابقة», so it has to carry that name; an earlier invented label left the note pointing
            // at a control that, as labelled, was not on the screen.
            RfButton("تحديد السابقة لعمره", { onConfirmPast(!confirmPast) }, enabled = ui.editable)
            if (confirmPast) {
                MutedText("هتتعلّم الجرعات دي على إنها اتاخدت فعلًا. علّم عليها لو متأكد إنها اتاخدت بالفعل، مش لمجرد إن السن عدّى. فيتامين أ والإضافي مش داخلين.")
                if (past.isEmpty()) MutedText("مفيش جرعات إجبارية محتاجة تعليم.")
                else {
                    past.forEach { dose -> MutedText("• ${dose.name} (${dose.stage.label})") }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RfButton(FamilyText.CONFIRM_PAST, { onTickPast(past.map { it.id }.distinct()) }, enabled = ui.editable)
                        RfButton(FamilyText.CANCEL, { onConfirmPast(false) })
                    }
                }
            }
        }
        // Family.jsx:433: the three filters. Legacy wraps them, which leaves «التطعيمات الإضافية» alone on
        // a second line reading as broken, so this is one scrollable row like the tab strip.
        Row(
            // edge-gate: allow the filter row scrolls sideways, the cut chip at the edge is the cue, same as the tab strip.
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                FamilyVaccines.FILTER_ALL to "الكل",
                FamilyVaccines.FILTER_MANDATORY to "تطعيمات الصحة",
                FamilyVaccines.FILTER_OPTIONAL to "التطعيمات الإضافية"
            ).forEach { (key, label) -> RfChip(label, vacFilter == key) { vacFilter = key } }
        }

        // Family.jsx:440: records whose classification changed, shown only when the member still carries them.
        val old = FamilyVaccines.legacyRecordsFor(ui.active.vaccines)
        if (old.isNotEmpty()) {
            RfCard(Modifier.fillMaxWidth()) {
                Text(FamilyText.VAC_OLD_TITLE, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
                old.forEach { record ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(record.name, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                        MutedText(record.age + " · " + FamilyText.VAC_OLD_HINT)
                        Text(record.note + " " + FamilyText.VAC_OLD_REVIEW, fontSize = RafeeqType.caption, color = ink)
                    }
                }
            }
        }

        stages.forEach { stage ->
            RfCard(Modifier.fillMaxWidth()) {
                Text(stage.label, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
                Text(FamilyText.VAC_NOTICE, fontSize = RafeeqType.caption, color = ink)
                if (vacFilter != FamilyVaccines.FILTER_OPTIONAL) {
                    Text(FamilyText.VAC_MANDATORY_BADGE, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brand)
                    stage.mandatory.forEach { row ->
                        VaccineRowCard(ui, row, false, FamilyText.VAC_NOTE_MANDATORY, ink, onToggle, onDate, onNote)
                    }
                }
                if (vacFilter != FamilyVaccines.FILTER_MANDATORY && stage.optional.isNotEmpty()) {
                    Text(FamilyText.VAC_OPTIONAL_BADGE, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                    MutedText(FamilyText.VAC_OPTIONAL_NOTE)
                    stage.optional.forEach { row ->
                        VaccineRowCard(ui, row, true, FamilyText.VAC_NOTE_OPTIONAL, ink, onToggle, onDate, onNote)
                    }
                }
            }
        }
        // Item 13 (2026-12-09): the vaccine source footer is gone — sources live in «مصادر المعلومات».
    }
}

/** One vaccine line: the tick, the name, the method or place, and, once ticked, its date and note. */
@Composable
private fun VaccineRowCard(
    ui: FamilyUi,
    row: VaccineRow,
    stripDose: Boolean,
    notePlaceholder: String,
    ink: Color,
    onToggle: (String) -> Unit,
    onDate: (String, String) -> Unit,
    onNote: (String, String) -> Unit
) {
    val p = LocalRafeeq.current
    val checked = ui.active.vaccines.contains(row.id)
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth().clickable(enabled = ui.editable) { onToggle(row.id) }, verticalAlignment = Alignment.CenterVertically) {
            Text(if (checked) "☑" else "☐", fontSize = RafeeqType.title, color = if (checked) p.brand else ink)
            Spacer(Modifier.width(6.dp))
            Text(
                if (stripDose) FamilyVaccines.displayName(row.name) else row.name,
                fontSize = RafeeqType.caption, color = ink, modifier = Modifier.weight(1f)
            )
        }
        if (row.method.isNotBlank()) MutedText(row.method)
        if (row.place.isNotBlank()) MutedText(row.place)
        if (row.supplement) Text(FamilyText.VAC_SUPPLEMENT_NOTE, fontSize = RafeeqType.caption, color = ink)
        // Family.jsx:483: the product evidence sits under the optional rows only, closed until asked for.
        if (stripDose) {
            val evidence = FamilyVaccineEvidence.forVaccine(row.id)
            if (evidence != null) {
                var open by rememberSaveable { mutableStateOf(false) }
                Text(
                    FamilyVaccineEvidence.SUMMARY_PREFIX + evidence.title,
                    fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink,
                    modifier = Modifier.clickable { open = !open }
                )
                if (open) {
                    Text(evidence.summary, fontSize = RafeeqType.caption, color = ink)
                    Text(evidence.limit, fontSize = RafeeqType.caption, color = p.warning)
                    // Polish (2026-12-10): the «تاريخ قراءة المصادر» line lived here too — the
                    // reports themselves are listed in «مصادر المعلومات» in «حسابي» now.
                }
            }
        }
        if (checked) {
            OutlinedTextField(
                value = ui.active.vacMeta[row.id]?.get("date") ?: "",
                onValueChange = { onDate(row.id, it) },
                label = { Text("تاريخ أخذ التطعيم", fontSize = RafeeqType.caption) },
                singleLine = true,
                enabled = ui.editable,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = ui.active.vacMeta[row.id]?.get("note") ?: "",
                onValueChange = { onNote(row.id, it) },
                label = { Text(notePlaceholder, fontSize = RafeeqType.caption) },
                singleLine = true,
                enabled = ui.editable,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeverTab(
    ui: FamilyUi,
    zone: ZoneId,
    ink: Color,
    onAdd: (String, String, Int) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit
) {
    val p = LocalRafeeq.current
    var temp by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var remindHours by rememberSaveable { mutableStateOf(0) }
    var remindOpen by rememberSaveable { mutableStateOf(false) }
    // Family.jsx:605 calls dmyTime with year:false, so the timeline shows the day and month and the time,
    // never the weekday.
    val fmt = remember { DateTimeFormatter.ofPattern("dd/MM HH:mm") }
    val timeline = ui.timeline()

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        RfCard(Modifier.fillMaxWidth()) {
            Text("تسجيل درجة الحرارة (${ui.active.name})", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
            MutedText("سجل قراءات الحرارة مع جرعات الأدوية في خط زمني موحد لمتابعتها مع الطبيب (للحفظ فقط دون تشخيص).")
            OutlinedTextField(temp, { temp = it }, label = { Text("درجة الحرارة بالمئوية، مثال 38.2", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, label = { Text("ملاحظة (مثال: كمادات فاترة / خمول)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("37.0", "37.5", "38.0", "38.5", "39.0").forEach { quick ->
                    RfChip("$quick°C", temp == quick) { temp = quick }
                }
            }
            // Family.jsx:583 uses a select here. Four chips stacked one per row at 320dp, so it is a dropdown.
            ExposedDropdownMenuBox(expanded = remindOpen, onExpandedChange = { remindOpen = it }) {
                OutlinedTextField(
                    value = FamilyText.remindLabel(remindHours),
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = remindOpen) },
                    modifier = Modifier.fillMaxWidth().menuAnchor()
                )
                ExposedDropdownMenu(expanded = remindOpen, onDismissRequest = { remindOpen = false }) {
                    listOf(0, 2, 4, 6).forEach { hours ->
                        DropdownMenuItem(
                            text = { Text(FamilyText.remindLabel(hours), fontSize = RafeeqType.caption) },
                            onClick = { remindHours = hours; remindOpen = false }
                        )
                    }
                }
            }
            RfButton("حفظ قراءة الحرارة في السجل", {
                onAdd(temp, note, remindHours)
                temp = ""; note = ""; remindHours = 0
            }, enabled = ui.editable && temp.isNotBlank())
        }
        RfCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("الخط الزمني الموحد للحرارة والجرعات (${timeline.size})", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f))
                if (ui.memberFevers.isNotEmpty() && ui.editable) {
                    Text(
                        "مسح قراءات الحرارة", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.danger,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onClear() }.padding(horizontal = 6.dp, vertical = RafeeqSpacing.xs)
                    )
                }
            }
            // The empty line is body text on the screen surface, where the muted slate measures 4.41 in light;
            // it uses the same darker meta tone as the row lines (7.0 light, 6.8 dark).
            if (timeline.isEmpty()) Text(FamilyText.FEVER_EMPTY, fontSize = RafeeqType.caption, color = p.mutedText)
            timeline.forEach { event ->
                // The row tint follows the theme. Legacy's mint wash is a light surface, and in dark mode it
                // stayed light under white text: white on #E4F2EE is about 1.2 to 1, which is what made the
                // timeline read washed out there.
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (LocalIsDark.current) p.night else p.mintWash).padding(RafeeqSpacing.sm)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val fever = event.kind == "fever"
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (fever) p.goldSurface else p.brand.copy(alpha = 0.15f))
                                .padding(horizontal = RafeeqSpacing.sm, vertical = 2.dp)
                        ) {
                            Text(
                                if (fever) "حرارة" else "جرعة دواء",
                                fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
                                // Brand teal on the tinted chip measures 3.9 to 1 on the light wash, under the 4.5 line for
                                // 12sp text, so the light theme uses the darker nile ink on the same chip (8.2 to 1).
                                color = if (fever) p.goldText else if (LocalIsDark.current) p.mint else p.nile
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(event.title, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f))
                        // Family.jsx:606: only a fever reading can be deleted here, a dose cannot.
                        if (fever && ui.editable) {
                            Text(
                                "حذف", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.danger,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onRemove(event.id) }.padding(horizontal = 6.dp, vertical = RafeeqSpacing.xs)
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // MutedText's slate measures 4.1 to 1 on the light wash, so the row's meta line uses a
                        // darker slate there (6.4 to 1) and the standard muted tone on the dark row (6.8 to 1).
                        val meta = p.mutedText
                        if (event.sub.isNotBlank()) Text(event.sub, fontSize = RafeeqType.caption, color = meta, modifier = Modifier.weight(1f))
                        Text(ltr(event.at.atZone(zone).format(fmt)), fontSize = RafeeqType.caption, color = meta)
                    }
                }
            }
        }
    }
}

@Composable
private fun GrowthTab(
    ui: FamilyUi,
    today: LocalDate,
    ink: Color,
    onAdd: (String, String, String, String) -> Unit,
    onRemove: (String) -> Unit
) {
    val p = LocalRafeeq.current
    var date by remember { mutableStateOf(today.toString()) }
    var weight by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var head by rememberSaveable { mutableStateOf("") }
    val series = FamilyRecords.growthSeries(ui.memberGrowth)
    val who = ui.whoRef(today)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        if (ui.memberGrowth.isNotEmpty()) {
            RfCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("منحنى تطور الوزن (${ui.active.name})", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f))
                    val newest = ui.memberGrowth.first()
                    MutedText(if (newest.w > 0) "${newest.w} كجم (${Math.round(newest.w * 1000)} جم)" else "")
                }
                if (series.size >= 2) {
                    WeightChart(series, p.brand, p.brass, p.nile)
                } else {
                    MutedText("أضف قياساً ثانياً لعرض منحنى التطور البياني.")
                }
            }
        }
        if (who != null) {
            MutedText("النطاق الاسترشادي لعمر الطفل (WHO): " + "الوزن " + ltr("${who.wMin} - ${who.wMax}") + " كجم · الطول " + ltr("${who.hMin} - ${who.hMax}") + " سم")
        }
        RfCard(Modifier.fillMaxWidth()) {
            OutlinedTextField(date, { date = it }, label = { Text("التاريخ (سنة-شهر-يوم)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(weight, { weight = it }, label = { Text("الوزن (كجم)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(height, { height = it }, label = { Text("الطول (سم)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            RfButton("تسجيل القياس", {
                onAdd(date, weight, height, head)
                weight = ""; height = ""; head = ""
            }, enabled = ui.editable && (weight.isNotBlank() || height.isNotBlank()))
        }
        ui.memberGrowth.forEach { entry ->
            RfCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(entry.date, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f))
                    MutedText("الوزن: ${entry.w} كجم · الطول: ${entry.h} سم")
                }
            }
        }
    }
}

/**
 * The weight chart (Family.jsx growth block): up to eight newest measurements, oldest first, with the same
 * three guide lines, the weight above each point and the month and day below it.
 *
 * The geometry is legacy's: it plots into a 300 by 105 box, so the drawing is scaled to fit and centred, and
 * the labels sit in rows aligned to the same columns rather than being measured into the canvas.
 */
@Composable
private fun WeightChart(entries: List<GrowthEntry>, line: Color, dot: Color, ink: Color) {
    val p = LocalRafeeq.current
    val points = FamilyRecords.weightChart(entries)
    if (points.size < 2) return
    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = line)
    val dateStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, color = p.mutedText)

    // The canvas has its own coordinates and always puts the oldest measurement on the left, so the two label
    // rows are laid out left to right as well. In the screen's RTL direction they would otherwise be mirrored
    // against the line they label.
    Column(Modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth()) {
                points.forEach { point ->
                    Text(
                        point.label, style = labelStyle, maxLines = 1,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val scale = minOf(size.width / 300f, size.height / 105f)
            val dx = (size.width - 300f * scale) / 2f
            for ((unitY, dashed) in listOf(22f to true, 50f to true, 78f to false)) {
                drawLine(
                    // Chart gridlines, intentionally theme-independent: the pale slate lines have to stay
                    // visible on the dark card too, and a theme divider token would vanish there.
                    color = if (dashed) Color(0xFFE2E8F0) else Color(0xFFCBD5E1),
                    start = Offset(dx + 15f * scale, unitY * scale),
                    end = Offset(dx + 285f * scale, unitY * scale),
                    strokeWidth = 1f * scale,
                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(3f * scale, 3f * scale)) else null
                )
            }
            val path = Path()
            points.forEachIndexed { index, point ->
                val x = dx + point.x * scale
                val y = point.y * scale
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = line, style = Stroke(width = 3f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
            points.forEach { point ->
                val centre = Offset(dx + point.x * scale, point.y * scale)
                drawCircle(color = dot, radius = 4.5f * scale, center = centre)
                drawCircle(color = ink, radius = 4.5f * scale, center = centre, style = Stroke(width = 1.2f * scale))
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth()) {
                points.forEach { point ->
                    Text(
                        point.dayLabel, style = dateStyle, maxLines = 1,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun LabsTab(
    ui: FamilyUi,
    today: LocalDate,
    ink: Color,
    onAdd: (String, String, String, String, String, String, String, String) -> Unit,
    onRemove: (String) -> Unit
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    var name by rememberSaveable { mutableStateOf("") }
    var value by rememberSaveable { mutableStateOf("") }
    var min by rememberSaveable { mutableStateOf("") }
    var max by rememberSaveable { mutableStateOf("") }
    var date by remember { mutableStateOf(today.toString()) }
    var center by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf("") }
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    var centerOpen by rememberSaveable { mutableStateOf(false) }
    var photoFull by rememberSaveable { mutableStateOf(false) }
    // The labs list is one stored string, so a photo that would overrun the budget is refused here and said out
    // loud, instead of being dropped silently or failing the save later.
    val pick = rememberLabPhotoPicker { url ->
        if (FamilyRecords.canAttachPhoto(ui.labs, url)) { photo = url; photoFull = false } else photoFull = true
    }
    // Family.jsx:185 builds the datalist from every lab center already recorded, across members.
    val suggestions = ui.knownLabs.filter { center.isBlank() || it.contains(center.trim(), ignoreCase = true) }
    val meta = p.mutedText

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        RfCard(Modifier.fillMaxWidth()) {
            Text("تسجيل نتيجة تحليل (للحفظ فقط — استشر طبيبك لتفسير النتائج)", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink)
            OutlinedTextField(name, { name = it }, label = { Text("اسم التحليل (مثال: CBC / Hb / CRP)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value, { value = it }, label = { Text("النتيجة كما في التقرير", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(min, { min = it }, label = { Text("أقل معدل طبيعي (اختياري)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(max, { max = it }, label = { Text("أعلى معدل طبيعي (اختياري)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(date, { date = it }, label = { Text("تاريخ التحليل", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            ExposedDropdownMenuBox(
                expanded = centerOpen && suggestions.isNotEmpty(),
                onExpandedChange = { if (suggestions.isNotEmpty()) centerOpen = it }
            ) {
                OutlinedTextField(
                    center,
                    { center = it; centerOpen = true },
                    label = { Text("اسم المعمل (اختياري — يُحفظ للإكمال التلقائي)", fontSize = RafeeqType.caption) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().menuAnchor()
                )
                ExposedDropdownMenu(expanded = centerOpen && suggestions.isNotEmpty(), onDismissRequest = { centerOpen = false }) {
                    suggestions.forEach { s ->
                        DropdownMenuItem(text = { Text(s, fontSize = RafeeqType.caption) }, onClick = { center = s; centerOpen = false })
                    }
                }
            }
            OutlinedTextField(note, { note = it }, label = { Text("ملاحظة الطبيب (اختياري)", fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(if (dark) p.night else p.paper)
                        .clickable { pick() }.padding(horizontal = 10.dp, vertical = RafeeqSpacing.sm)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.lucide_camera), null, Modifier.size(14.dp), tint = if (dark) p.brandLight else p.brand)
                        Spacer(Modifier.width(RafeeqSpacing.xs))
                        Text(
                            if (photo.isNotBlank()) "تم إرفاق صورة التقرير ✓" else "إرفاق صورة التقرير محلياً (اختياري)",
                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.brandLight else p.brand
                        )
                    }
                }
                if (photo.isNotBlank()) {
                    LabPhotoThumb(photo, if (dark) p.nightLine else p.line, if (dark) p.night else p.paper, 36) { preview = photo }
                    Text(
                        "إزالة الصورة", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.danger,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { photo = "" }.padding(RafeeqSpacing.xs)
                    )
                }
            }
            if (photoFull) Text(FamilyText.LABS_PHOTO_FULL, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.danger)
            RfButton("حفظ النتيجة في السجل", {
                onAdd(name, value, min, max, date, center, note, photo)
                name = ""; value = ""; min = ""; max = ""; center = ""; note = ""; photo = ""
            }, enabled = ui.editable && name.isNotBlank() && value.isNotBlank())
        }
        if (ui.memberLabs.isEmpty()) Text(FamilyText.LABS_EMPTY, fontSize = RafeeqType.caption, color = p.mutedText)
        ui.memberLabs.forEach { lab ->
            val flag = FamilyRecords.labFlag(lab)
            RfCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    if (lab.photo.isNotBlank()) {
                        LabPhotoThumb(lab.photo, if (dark) p.nightLine else p.line, if (dark) p.night else p.paper) { preview = lab.photo }
                        Spacer(Modifier.width(RafeeqSpacing.sm))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)
                        ) {
                            Text("${lab.name}: ${lab.value}", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                            if (flag.isNotBlank()) {
                                MedChip(flag, p.goldSurface, p.goldText)
                            }
                            if (lab.center.isNotBlank()) LabCenterChip(lab.center, dark, p)
                        }
                        val minRef = lab.min.trim()
                        val maxRef = lab.max.trim()
                        val printedRef = when {
                            minRef.isNotEmpty() && maxRef.isNotEmpty() -> "$minRef–$maxRef"
                            minRef.isNotEmpty() -> "من $minRef"
                            maxRef.isNotEmpty() -> "لحد $maxRef"
                            else -> ""
                        }
                        val range = if (printedRef.isNotEmpty()) " · المرجع المطبوع: $printedRef" else ""
                        Text(lab.date + range + if (lab.note.isNotBlank()) " · ${lab.note}" else "", fontSize = RafeeqType.caption, color = meta)
                    }
                    Text(
                        "حذف", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.danger,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = ui.editable) { onRemove(lab.id) }.padding(horizontal = 6.dp, vertical = RafeeqSpacing.xs)
                    )
                }
            }
        }
    }
    preview?.let { url -> LabPhotoDialog(url) { preview = null } }
}

/** The lab-center chip, the shape legacy gives it: a rounded label with the flask icon in front. */
@Composable
private fun LabCenterChip(center: String, dark: Boolean, p: RafeeqPalette) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (dark) p.night else p.paper).padding(horizontal = RafeeqSpacing.sm, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.lucide_flask_conical), null, Modifier.size(11.dp), tint = if (dark) p.subtleText else p.nile)
        Spacer(Modifier.width(3.dp))
        Text(center, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.subtleText else p.nile)
    }
}

/** A small rounded label, the shape legacy uses for the state, doctor and diagnosis chips on a medication. */
@Composable
private fun MedChip(text: String, background: Color, foreground: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(background).padding(horizontal = RafeeqSpacing.sm, vertical = 2.dp)
    ) {
        Text(text, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = foreground)
    }
}

@Composable
private fun MedsTab(
    ui: FamilyUi,
    zone: ZoneId,
    ink: Color,
    onAdd: (FamilyMed) -> Unit,
    onRemove: (String) -> Unit,
    onError: (String) -> Unit,
    onRegisterDose: (String) -> Unit,
    onToggleStopped: (String) -> Unit
) {
    val p = LocalRafeeq.current
    var name by rememberSaveable { mutableStateOf("") }
    var dose by rememberSaveable { mutableStateOf("") }
    var hours by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableStateOf("") }
    var ongoing by rememberSaveable { mutableStateOf(false) }
    var doctor by rememberSaveable { mutableStateOf("") }
    var diag by rememberSaveable { mutableStateOf("") }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var optionsOpen by rememberSaveable { mutableStateOf(false) }
    // The first reminder is the parent's own instruction, so it starts at now and is theirs to move.
    var start by remember { mutableStateOf(java.time.LocalDateTime.now().withSecond(0).withNano(0).toString().take(16)) }
    val mine = ui.meds.filter { it.memberId == ui.active.id }
    val fmt = remember { DateTimeFormatter.ofPattern("EEE HH:mm", Locale.forLanguageTag("ar-EG")) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        mine.forEach { med ->
            RfCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${med.name} — ${med.dose}", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f))
                    // Legacy's delete is a small trash icon in the corner. This build has no icon dependency, so
                    // the word stands in, at the icon's weight rather than as a filled button.
                    if (ui.editable) {
                        Text(
                            "حذف", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.danger,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onRemove(med.id) }.padding(horizontal = RafeeqSpacing.sm, vertical = 6.dp)
                        )
                    }
                }
                // Family.jsx:531-534: the state chip for a supplement, then the doctor and the diagnosis when
                // the parent recorded them. A course shows none of the three.
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)
                ) {
                    if (med.ongoing) {
                        MedChip(
                            if (med.stopped) FamilyText.SUPPLEMENT_STOPPED else FamilyText.SUPPLEMENT_ONGOING,
                            p.brand.copy(alpha = 0.15f), if (LocalIsDark.current) p.mint else p.brand
                        )
                    }
                    if (med.doctor.isNotBlank()) MedChip(String.format("د. %s", ltr(med.doctor)), p.paper, if (LocalIsDark.current) p.subtleText else p.nile)
                    if (med.diag.isNotBlank()) MedChip(med.diag, p.goldSurface, p.goldText)
                }
                MutedText(
                    if (med.ongoing) FamilyText.medOngoingLine(med.hrs, med.taken)
                    else FamilyText.medCourseLine(med.hrs, med.days, med.taken, med.total)
                )
                val next = FamilyLogic.nextDoseOf(med, Instant.now(), zone)
                if (next != null) MutedText(FamilyText.nextDoseLine(next.atZone(zone).format(fmt)))
                med.doseHistory.lastOrNull()?.let { iso ->
                    val at = runCatching { Instant.parse(iso) }.getOrNull()
                    if (at != null) MutedText(FamilyText.lastDoseLine(at.atZone(zone).format(fmt)))
                }
                // Family.jsx:537-541: one tick per dose of the day, and the progress bar under it. A tick that
                // is not yet taken records a dose; a taken one does nothing, as in legacy.
                val daily = FamilyLogic.dailyDoses(med)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (LocalIsDark.current) p.night else p.paper).padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        FamilyText.dailyDosesLine(med.ongoing, daily.day, med.days),
                        fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink
                    )
                    Row(Modifier.fillMaxWidth().padding(top = RafeeqSpacing.xs), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs, Alignment.End)) {
                        repeat(daily.perDay) { index ->
                            val done = index < daily.takenToday || (!med.ongoing && med.taken >= med.total)
                            Box(
                                Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (done) p.brand else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (done) p.brand else if (LocalIsDark.current) p.nightLine else p.line,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable(enabled = !done && !med.stopped && ui.editable) { onRegisterDose(med.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (done) Icon(painterResource(R.drawable.lucide_check), contentDescription = "تم", Modifier.size(14.dp), tint = Color.White)
                            }
                        }
                    }
                }
                val pct = if (med.ongoing) 100 else if (med.total <= 0) 0 else minOf(100, Math.round(med.taken * 100f / med.total))
                Box(
                    Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(p.dividerLine)
                ) {
                    Box(Modifier.fillMaxWidth(pct / 100f).height(8.dp).clip(RoundedCornerShape(50)).background(p.brand))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!med.stopped) {
                        RfButton(FamilyText.DOSE_RECORDED, { onRegisterDose(med.id) }, enabled = ui.editable)
                    }
                    if (med.ongoing) {
                        RfButton(
                            if (med.stopped) FamilyText.RESUME_SUPPLEMENT else FamilyText.STOP_SUPPLEMENT,
                            { onToggleStopped(med.id) },
                            enabled = ui.editable
                        )
                    }
                }
            }
        }
        if (!formOpen) {
            RfButton(FamilyText.MED_ADD, { formOpen = true }, enabled = ui.editable)
        }
        if (formOpen) {
            RfCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(FamilyText.MED_ADD, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f))
                    RfButton(FamilyText.MED_HIDE, { formOpen = false })
                }
                MutedText(FamilyText.MED_HELPER)
                OutlinedTextField(name, { name = it }, label = { Text(FamilyText.MED_NAME_LABEL, fontSize = RafeeqType.caption) }, placeholder = { Text(FamilyText.MED_NAME_PH, fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(dose, { dose = it }, label = { Text(FamilyText.MED_DOSE_LABEL, fontSize = RafeeqType.caption) }, placeholder = { Text(FamilyText.MED_DOSE_PH, fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(hours, { hours = it }, label = { Text(FamilyText.MED_HRS_LABEL, fontSize = RafeeqType.caption) }, placeholder = { Text(FamilyText.MED_HRS_PH, fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (!ongoing) {
                    OutlinedTextField(days, { days = it }, label = { Text(FamilyText.MED_DAYS_LABEL, fontSize = RafeeqType.caption) }, placeholder = { Text(FamilyText.MED_DAYS_PH, fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(start, { start = it }, label = { Text(FamilyText.MED_START_LABEL, fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                MutedText(FamilyText.MED_OPTIONS, Modifier.clickable { optionsOpen = !optionsOpen })
                if (optionsOpen) {
                    OutlinedTextField(doctor, { doctor = it }, label = { Text(FamilyText.MED_DOCTOR_PH, fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(diag, { diag = it }, label = { Text(FamilyText.MED_DIAG_PH, fontSize = RafeeqType.caption) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth().clickable { ongoing = !ongoing }, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (ongoing) "☑" else "☐", fontSize = RafeeqType.title, color = if (ongoing) p.brand else ink)
                        Spacer(Modifier.width(6.dp))
                        Text(FamilyText.MED_ONGOING, fontSize = RafeeqType.caption, color = ink)
                    }
                }
                RfButton(FamilyText.MED_SAVE, {
                    try {
                        val schedule = FamilyLogic.manualMedicationSchedule(
                            hours, days, ongoing, FamilyLogic.startAtFromLocal(start, zone)
                        )
                        onAdd(
                            FamilyMed(
                                id = "med" + System.currentTimeMillis(),
                                memberId = ui.active.id,
                                name = name.trim(),
                                dose = dose.trim(),
                                hrs = schedule.hrs,
                                days = schedule.days,
                                total = schedule.total,
                                taken = 0,
                                startAt = schedule.startAt,
                                ongoing = ongoing,
                                doctor = doctor.trim(),
                                diag = diag.trim()
                            )
                        )
                        name = ""; dose = ""; hours = ""; days = ""; doctor = ""; diag = ""
                        optionsOpen = false
                        formOpen = false
                    } catch (error: IllegalArgumentException) {
                        onError(error.message ?: "")
                    }
                }, enabled = ui.editable && name.isNotBlank())
            }
        }
    }
}
