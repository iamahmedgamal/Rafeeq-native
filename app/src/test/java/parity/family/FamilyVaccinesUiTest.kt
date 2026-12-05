package parity.family

import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyText
import eg.rafeeq.app.family.FamilyVaccineEvidence
import eg.rafeeq.app.family.FamilyVaccines
import eg.rafeeq.app.family.ui.FamilyUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The vaccination tab's data rules and fixed copy: the old-record block, the optional row names, the note that
 * lives beside the tick, and the strings that were missing from the screen.
 */
class FamilyVaccinesUiTest {

    private fun ui(vaccines: List<String> = emptyList(), meta: Map<String, Map<String, String>> = emptyMap()) =
        FamilyUi(
            members = listOf(
                FamilyMember("self", "أنا", "شخصي"),
                FamilyMember("c1", "طفل", "طفل", vaccines = vaccines, vacMeta = meta)
            ),
            selId = "c1",
            pro = true
        )

    @Test
    fun anOptionalRowHidesItsDoseNumber() {
        assertEquals("لقاح فيروس الروتا", FamilyVaccines.displayName("لقاح فيروس الروتا - الجرعة الأولى"))
        assertEquals("لقاح الجديري المائي", FamilyVaccines.displayName("لقاح الجديري المائي - الجرعة الثانية"))
        assertEquals("المنشطة للمكورات الرئوية", FamilyVaccines.displayName("المنشطة للمكورات الرئوية"))
        // A mandatory row keeps its dose: the suffix is only stripped where legacy strips it.
        assertEquals("التطعيم الخماسي (الجرعة الأولى)", FamilyVaccines.displayName("التطعيم الخماسي (الجرعة الأولى)"))
    }

    @Test
    fun theOldRecordsAppearOnlyForAMemberThatCarriesThem() {
        assertEquals(2, FamilyVaccines.LEGACY_RECORDS.size)
        assertEquals(listOf("v_va1", "v_ob"), FamilyVaccines.LEGACY_RECORDS.map { it.id })
        assertTrue(
            "the old ids must not come back as live rows",
            FamilyVaccines.LEGACY_RECORDS.none { record ->
                FamilyVaccines.STAGES.any { stage ->
                    stage.mandatory.any { it.id == record.id } || stage.optional.any { it.id == record.id }
                }
            }
        )
        assertEquals(0, FamilyVaccines.legacyRecordsFor(listOf("v_bcg", "v_p1")).size)
        assertEquals(listOf("v_ob"), FamilyVaccines.legacyRecordsFor(listOf("v_bcg", "v_ob")).map { it.id })
        assertEquals(
            "كان بند واحد مجمّع. اتقسم دلوقتي لبندين: الشلل المنشط، وفيتامين أ. التطبيق مش بيفترض إن مكوّن منهم اتاخد.",
            FamilyVaccines.legacyRecordsFor(listOf("v_ob")).first().note
        )
    }

    @Test
    fun aNoteIsStoredNextToTheDateWithoutTouchingIt() {
        val after = ui(listOf("v_bcg"), mapOf("v_bcg" to mapOf("date" to "2026-10-02")))
            .updateVacMeta("v_bcg", "note", "مكتب الصحة - تشغيلة 123")
        val meta = after.members.first { it.id == "c1" }.vacMeta["v_bcg"]
        assertEquals("2026-10-02", meta?.get("date"))
        assertEquals("مكتب الصحة - تشغيلة 123", meta?.get("note"))
    }

    @Test
    fun theTabCopyIsLegacys() {
        assertEquals("سجلات قديمة اتعدّل تصنيفها", FamilyText.VAC_OLD_TITLE)
        assertEquals("سجل قديم زي ما اتسجل", FamilyText.VAC_OLD_HINT)
        assertEquals("راجع البنود المصحّحة تحت وعلّم عليها بنفسك.", FamilyText.VAC_OLD_REVIEW)
        assertEquals("إجباري · جدول وزارة الصحة", FamilyText.VAC_MANDATORY_BADGE)
        assertEquals("اختياري", FamilyText.VAC_OPTIONAL_BADGE)
        assertEquals("ملاحظة / مكتب الصحة / رقم التشغيلة", FamilyText.VAC_NOTE_MANDATORY)
        assertEquals("ملاحظة / فرع فاكسيرا", FamilyText.VAC_NOTE_OPTIONAL)
        assertTrue(FamilyText.VAC_NOTICE.startsWith("تنبيه طبي: الجداول هنا استرشادية"))
        assertTrue(FamilyText.VAC_OPTIONAL_NOTE.startsWith("راجع «المصدر الطبي والحدود» لكل بند"))
        assertTrue(FamilyText.VAC_FOOTER.contains("VACSERA"))
        assertTrue(FamilyText.VAC_SUPPLEMENT_NOTE.contains("مكمّل مش تطعيم"))
    }

    @Test
    fun everyOptionalRowHasItsProductEvidence() {
        val optionalIds = FamilyVaccines.STAGES.flatMap { stage -> stage.optional.map { it.id } }
        assertEquals(13, optionalIds.size)
        optionalIds.forEach { id ->
            val entry = FamilyVaccineEvidence.forVaccine(id)
            assertTrue("$id has no evidence entry", entry != null)
            assertTrue("$id has no source", entry!!.sources.isNotEmpty())
            assertTrue(entry.sources.all { it.url.startsWith("https://") })
            assertTrue(entry.summary.isNotBlank() && entry.limit.isNotBlank())
        }
        assertEquals("فيروس الروتا", FamilyVaccineEvidence.forVaccine("v_r1")?.title)
        assertEquals(FamilyVaccineEvidence.forVaccine("v_r1"), FamilyVaccineEvidence.forVaccine("v_r3"))
        assertEquals(null, FamilyVaccineEvidence.forVaccine("v_bcg"))
        assertEquals(6, FamilyVaccineEvidence.ENTRIES.size)
    }

    @Test
    fun theEvidenceDisclosureLinesAreTheDatasOwn() {
        assertEquals("2026-11-26", FamilyVaccineEvidence.CHECKED_AT)
        assertEquals("المصدر الطبي والحدود · ", FamilyVaccineEvidence.SUMMARY_PREFIX)
        assertEquals(
            "تاريخ قراءة المصادر: 2026-11-26. تقارير تقييم منتجات، مش جدول قومي للتطعيمات الاختيارية ولا تأكيد سعر أو مخزون.",
            FamilyVaccineEvidence.checkedLine()
        )
    }

    @Test
    fun theFirstReminderIsReadInTheDeviceZone() {
        val cairo = java.time.ZoneId.of("Africa/Cairo")
        assertEquals(
            "the form writes local wall clock, the reminder stores an instant",
            "2026-12-05T06:30:00Z",
            eg.rafeeq.app.family.FamilyLogic.startAtFromLocal("2026-12-05T08:30", cairo)
        )
        assertEquals(null, eg.rafeeq.app.family.FamilyLogic.startAtFromLocal("بكرة الصبح", cairo))
        assertEquals(null, eg.rafeeq.app.family.FamilyLogic.startAtFromLocal("", cairo))
    }

    @Test
    fun theMedicineFormCopyIsLegacys() {
        assertEquals("إضافة دواء أو مكمل", FamilyText.MED_ADD)
        assertEquals("إخفاء", FamilyText.MED_HIDE)
        assertEquals("اسم الدواء كما في الروشتة", FamilyText.MED_NAME_PH)
        assertEquals("الجرعة كما في الوصفة، من غير اقتراح من رفيق", FamilyText.MED_DOSE_PH)
        assertEquals("حسب التعليمات المسجلة عندك", FamilyText.MED_HRS_PH)
        assertEquals("المدة اللي حددها الطبيب أو الصيدلي", FamilyText.MED_DAYS_PH)
        assertEquals("ميعاد أول تذكير", FamilyText.MED_START_LABEL)
        assertEquals("خيارات إضافية (الطبيب، التشخيص، تذكير مستمر)", FamilyText.MED_OPTIONS)
        assertEquals("اسم الطبيب المعالج (اختياري)", FamilyText.MED_DOCTOR_PH)
        assertEquals("سبب الزيارة أو التشخيص (اختياري)", FamilyText.MED_DIAG_PH)
        assertEquals("تذكير مستمر بدون تاريخ انتهاء، حسب التعليمات المسجلة", FamilyText.MED_ONGOING)
        assertEquals("حفظ الدواء في الروشتة", FamilyText.MED_SAVE)
        assertTrue(FamilyText.MED_HELPER.startsWith("سجّل اسم الدواء والجرعة والفاصل والمدة"))
    }
}
