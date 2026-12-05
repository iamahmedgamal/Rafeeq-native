package eg.rafeeq.app.schools.ui

import eg.rafeeq.app.schools.SchoolsLogic

/** The nineteen states of docs/benchmark-spec.md, one constructor each. */
object SchoolsStates {
    private val sample = listOf(
        eg.rafeeq.app.schools.SchoolsLogic.School(
            id = "s1", name = "مدرسة النيل الدولية", type = "إنترناشونال", area = "القاهرة · مدينة نصر",
            address = "١٢ شارع عباس العقاد، مدينة نصر", fees = "٤٥٬٠٠٠ جنيه", phone = "٠١٠٠٠٠٠٠٠٠٠", gov = "القاهرة",
            stages = listOf("الحضانة", "الابتدائي"), lat = 30.05, lng = 31.34
        ),
        eg.rafeeq.app.schools.SchoolsLogic.School(
            id = "s2", name = "مدرسة الجيزة للغات", type = "لغات / خاص", area = "الجيزة · الدقي",
            address = "٥ شارع التحرير، الدقي", fees = "", phone = "", gov = "الجيزة",
            stages = listOf("الابتدائي"), lat = 30.03, lng = 31.21
        )
    )

    /** 25 rows for the first-page states, 30 where the footer has to show more pages. */
    private val page = List(25) { sample[it % sample.size].copy(id = "p$it") }
    private val many = List(30) { sample[it % sample.size].copy(id = "m$it") }

    /** Index 1..19 maps to the spec's numbered list; the index is what the render run iterates. */
    fun of(index: Int): Pair<SchoolsUi, Section> {
        val ready = SchoolsUi().loaded(sample, "2026-12-05")
        return when (index) {
            1 -> SchoolsUi().copy(source = SourcePhase.LOADING) to Section.DIR
            2 -> ready.copy(rows = page) to Section.DIR
            3 -> ready.copy(rows = many).withFilters(Filters(region = "القاهرة")) to Section.DIR
            4 -> ready.withFilters(Filters(query = "لا يوجد")) to Section.DIR
            5 -> SchoolsUi().loaded(emptyList(), "2026-12-05") to Section.DIR
            6 -> SchoolsUi().failed() to Section.DIR
            7 -> ready.copy(append = AppendPhase.LOADING) to Section.DIR
            8 -> ready.copy(append = AppendPhase.FAILED) to Section.DIR
            9 -> ready.copy(rows = many) to Section.DIR
            10 -> ready.copy(rows = many, visible = 100) to Section.DIR
            11 -> ready.fromCache(sample, "2026-12-05") to Section.DIR
            12 -> SchoolsUi().copy(source = SourcePhase.FAILED, offline = true) to Section.DIR
            13 -> ready.cardBusy("s1") to Section.DIR
            14 -> ready.cardBusy("s1").cardFailed() to Section.DIR
            15 -> ready.cardBusy("s1").cardLoaded(sample.first()) to Section.DIR
            16 -> ready to Section.WIZARD
            17 -> ready.nearestDenied() to Section.DIR
            18 -> ready.nearestBusy() to Section.DIR
            19 -> ready.nearestResult(sample.first(), 3.4) to Section.DIR
            else -> ready to Section.DIR
        }
    }
}
