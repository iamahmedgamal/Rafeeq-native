package parity.worship

import eg.rafeeq.app.worship.Khatma
import eg.rafeeq.app.worship.MushafIndex
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.PrayerCities
import eg.rafeeq.app.worship.PrayerDay
import eg.rafeeq.app.worship.WorshipDateFormat
import eg.rafeeq.app.worship.AudioResume
import eg.rafeeq.app.worship.WirdResumeReader
import eg.rafeeq.app.worship.WorshipHelpers
import eg.rafeeq.app.expenses.Json
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * Runs the Kotlin port over the same inputs the legacy JS was run on (WorshipCases.kt is
 * generated from the same case list as out/js.json) and writes out/kt.json.
 * compare.mjs diffs the two files; every value is a plain string.
 */
private val results = LinkedHashMap<String, String>()
private val counters = HashMap<String, Int>()

private fun emit(family: String, value: String?) {
    val index = counters.getOrDefault(family, 0)
    results["$family#$index"] = value ?: "null"
    counters[family] = index + 1
}

/**
 * The fixture stores a whole number as `15`, not `15.0`. Printing the Double raw turned four correct
 * boxes into four red checks that said nothing about the app, so the number is printed the way the
 * legacy value is written.
 */
private fun boxNum(v: Double): String { val l = v.toLong(); return if (l.toDouble() == v) l.toString() else v.toString() }

private val TIMINGS = linkedMapOf(
    "Fajr" to "04:52", "Sunrise" to "06:15", "Dhuhr" to "11:58",
    "Asr" to "15:05", "Maghrib" to "16:58", "Isha" to "18:35"
)

private fun dayFromFullSpec(spec: String): PrayerDay {
    val parts = spec.split("|")
    val dateKey = parts[0]
    val timezone = parts.getOrNull(1)?.ifBlank { null }
    val times = parts.getOrNull(2)?.split(",") ?: emptyList()
    val timings = LinkedHashMap<String, String>()
    times.forEachIndexed { i, v -> if (i < PrayerCalendar.PRAYER_KEYS.size) timings[PrayerCalendar.PRAYER_KEYS[i]] = v }
    return PrayerDay(dateKey, timezone, timings)
}

private fun dayFromShortSpec(spec: String): PrayerDay {
    val parts = spec.split("|")
    val timings = linkedMapOf<String, String>()
    if (parts.size > 2) timings["Fajr"] = parts[2]
    if (parts.size > 3) timings["Isha"] = parts[3]
    return PrayerDay(parts[0], parts.getOrNull(1)?.ifBlank { null }, timings)
}

private fun monthLog(json: String): Map<String, Map<String, Boolean>> {
    val out = LinkedHashMap<String, Map<String, Boolean>>()
    Regex("\"(\\d{4}-\\d{2}-\\d{2})\"\\s*:\\s*\\{([^}]*)\\}").findAll(json).forEach { m ->
        val flags = LinkedHashMap<String, Boolean>()
        PrayerCalendar.PRAYER_KEYS.forEach { k ->
            flags[k] = Regex("\"$k\"\\s*:\\s*true").containsMatchIn(m.groupValues[2])
        }
        out[m.groupValues[1]] = flags
    }
    return out
}

private class WStore(seed: Map<String, String> = emptyMap()) : eg.rafeeq.app.worship.WorshipStore {
    val map = LinkedHashMap<String, String>(seed)
    override fun get(key: String): String? = map[key]
    override fun set(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

private fun seedMap(json: String?): Map<String, String> {
    val obj = Json.asObject(Json.parse(json ?: "{}")) ?: return emptyMap()
    return obj.entries.associate { it.key to (it.value?.toString() ?: "") }
}

private fun audioSig(a: AudioResume?): String =
    if (a == null) "none" else "${a.page},${a.ayah},${a.surah},${a.surahName},${a.mode},${a.reciter}"

/**
 * Families the Kotlin port no longer computes, because the functions behind them were deleted from the app
 * (main, 25 Dec): getNextPrayer and getPrayerIntervalProgress had no caller in app/src/main, and the live path they
 * shadowed - getDatedPrayerState - has its own `datedState` family here.
 *
 * The legacy fixture still carries their cases, so the gate has to be told they are retired on purpose. It is told
 * here, by name, and WorshipParityTest asserts the missing set equals this set exactly: a family that stops emitting
 * without appearing below still fails the run, and a family listed here that starts emitting again fails too.
 */
val RETIRED_FAMILIES: Set<String> = setOf("nextPrayer", "intervalProgress")

/**
 * Families today's web has and the port does not implement yet: arDateTime, arDateTimeNoTime, dateFieldError,
 * mushafFrameAspect (11 cases). They stay in the fixture and stay named — the test asserts the port emits nothing
 * for them, so the gap shows up in the report instead of being skipped in silence, and the day someone ports one
 * the test flips red and says to take it off this list (main, 28 Dec: «تفضل ظاهرة كفجوة معروفة»).
 */
val KNOWN_GAP_FAMILIES: Set<String> =
    setOf("arDateTime", "arDateTimeNoTime", "dateFieldError", "mushafFrameAspect")

/**
 * Families where the port is deliberately AHEAD of the web, with the reason written down. The web's
 * readWirdResume trusts a stored `surahNum` and prints a surah name that can be wrong for the page; the port
 * derives the surah from the page, and the web's own surahForPage(50) = 3 agrees with the port, not with its own
 * stored value (main, 28 Dec: the port stays, the web bug becomes a web item). The test asserts the divergence is
 * still exactly this and still present, so a silent catch-up on either side is caught.
 */
val PORT_AHEAD_FAMILIES: Map<String, String> = mapOf(
    // Three families left this list on 29 Dec 2026, on measurement rather than on argument:
    // - readWirdResume and wirdSurahLabel: the web derives the surah from the page now (wirdResume.js:135-140,
    //   «the stored one wins when it really is the surah of this page»), so both sides agree.
    // - fasting: the port now reproduces the web case for case - the eve line on day 1 of Ramadan, the white days
    //   on day 12, and the web's own wording for the white-day and Monday titles. The fixture carries the same.
    "arTime" to "24:00 stays 12:00 ص, and an invalid or empty input is «—»; the web prints «24:00», «abc» and " +
        "the empty string onto the prayer-times card (main, 28 Dec: the port is right, the web has the bug)",
    "surahAudioUrls" to "the port returns a primary URL AND its mirror so playback survives the first host " +
        "failing; the web returns one (main, 28 Dec: the mirror is a fallback, not an extra)",
    "ayahAudioUrls" to "same: primary plus mirror, where the web returns the primary alone",
)

/** Every case, computed by the Kotlin port. Reused by the CLI below and by WorshipParityTest. */
fun buildResults(): Map<String, String> {
    results.clear()
    counters.clear()

    WorshipCases.localDateKey.forEach { c ->
        emit("localDateKey", PrayerCalendar.localDateKey(Instant.ofEpochMilli(c[0].toLong()), ZoneId.of(c[1])))
    }
    WorshipCases.prayerInstant.forEach { c ->
        val at = PrayerCalendar.prayerInstant(c[0], c[1], ZoneId.of(c[2]))
        emit("prayerInstant", at?.toEpochMilli()?.toString())
    }
    WorshipCases.formatPrayerTime.forEach { c -> emit("formatPrayerTime", PrayerCalendar.formatPrayerTime(c[0], c[1])) }
    WorshipCases.prayerMethodLabel.forEach { c ->
        val id = Regex("\"id\"\\s*:\\s*(\\d+)").find(c[0])?.groupValues?.get(1)?.toIntOrNull()
        emit("prayerMethodLabel", PrayerCalendar.prayerMethodLabel(id))
    }
    WorshipCases.upcomingPrayerDays.forEach { c ->
        val days = if (c[1].isBlank()) emptyList() else c[1].split(";").map(::dayFromShortSpec)
        val got = PrayerCalendar.upcomingPrayerDays(days, Instant.ofEpochMilli(c[0].toLong()))
        emit("upcomingPrayerDays", got.joinToString(",") { it.dateKey })
    }
    WorshipCases.prayerCityLabel.forEach { c -> emit("prayerCityLabel", PrayerCities.label(c[0])) }
    WorshipCases.qibla.forEach { c ->
        val q = WorshipHelpers.calcQiblaAngle(c[0].toDouble(), c[1].toDouble())
        emit("qibla", "${q.degrees}|${q.dirLabel}")
    }
    WorshipCases.fasting.forEach { c ->
        val f = WorshipHelpers.getFastingReminder(c[0], Instant.ofEpochMilli(c[1].toLong()), ZoneId.of(c[2]))
        emit("fasting", f?.let { "${it.kind}|${it.title}|${it.detail}" })
    }
    WorshipCases.monthCalendar.forEach { c ->
        val cal = WorshipHelpers.getMonthPrayerCalendar(monthLog(c[0]), c[1].toInt(), c[2].toInt())
        emit("monthCalendar", "${cal.startWeekday};" + cal.cells.joinToString(",") { "${it.day}:${it.done}/${it.total}" })
    }
    WorshipCases.datedState.forEach { c ->
        val snapshot = if (c[1].isBlank()) null else dayFromFullSpec(c[1])
        val calendar = if (c[2].isBlank()) emptyList() else c[2].split(";").map(::dayFromFullSpec)
        val st = WorshipHelpers.getDatedPrayerState(snapshot, calendar, Instant.ofEpochMilli(c[0].toLong()))
        val next = st.next?.let { "${it.key},${it.label},${it.dateKey},${it.time},${it.minsLeft}" } ?: "none"
        val prog = st.progress?.let { "${it.pct},${it.urgencyColor},${it.minsLeft},${it.nextLabel}" } ?: "none"
        emit("datedState", "${st.todayKey}|${st.timezone}|$next|$prog|${st.today?.dateKey ?: "none"}")
    }
    WorshipCases.surahForPage.forEach { c -> emit("surahForPage", MushafIndex.surahForPage(c[0].toInt()).toString()) }
    WorshipCases.juzForPage.forEach { c -> emit("juzForPage", MushafIndex.juzForPage(c[0].toInt()).toString()) }
    WorshipCases.svgUrl.forEach { c -> emit("svgUrl", MushafIndex.mushafSvgUrl(c[0].toInt())) }
    // pngUrl is gone on purpose (22 Dec): the URL 404s, and a dead URL pinned as an expectation is worse than
    // no case at all. The generator retired it; this harness no longer asks the port for it.
    WorshipCases.firstSurahInSvg.forEach { c -> emit("firstSurahInSvg", MushafIndex.firstSurahInSvg(c[0]).toString()) }
    WorshipCases.cropMushafSvg.forEach { c -> emit("cropMushafSvg", MushafIndex.cropMushafSvg(c[0])) }
    WorshipCases.isValidMushafSvg.forEach { c -> emit("isValidMushafSvg", MushafIndex.isValidMushafSvg(c[0]).toString()) }
    WorshipCases.dmy.forEach { c -> emit("dmy", WorshipDateFormat.dmy(c[0])) }
    WorshipCases.isoToDmy.forEach { c -> emit("isoToDmy", WorshipDateFormat.isoToDmy(c[0])) }
    WorshipCases.dmyToIso.forEach { c -> emit("dmyToIso", WorshipDateFormat.dmyToIso(c[0])) }
    WorshipCases.maskDmy.forEach { c -> emit("maskDmy", WorshipDateFormat.maskDmy(c[0])) }
    WorshipCases.hijriApiToWords.forEach { c -> emit("hijriApiToWords", WorshipDateFormat.hijriApiToWords(c[0])) }
    WorshipCases.remainingAr.forEach { c -> emit("remainingAr", WorshipDateFormat.remainingAr(c[0].toInt())) }
    WorshipCases.khatmaStreak.forEach { c ->
        val done = Regex("\"(\\d{4}-\\d{2}-\\d{2})\"\\s*:\\s*true").findAll(c[0]).map { it.groupValues[1] }.toSet()
        emit("khatmaStreak", Khatma.streak(done, LocalDate.parse(c[1])).toString())
    }
    WorshipCases.khatmaPlan.forEach { c ->
        val days = c[0].toInt()
        emit("khatmaPlan", "${Khatma.pagesPerDay(days)}|${Khatma.pagesPerSalah(days)}")
    }

    WorshipCases.readWirdResume.forEach { c ->
        val store = WStore(seedMap(c[0]))
        val r = WirdResumeReader.readWirdResume(store, Instant.ofEpochMilli(c[1].toLong()))
        emit("readWirdResume", r?.let {
            "${it.page}|${it.surahNum}|${it.surahName}|${audioSig(it.audio)}|${it.bookmarked}|${it.at}|${WirdResumeReader.wirdResumeLabel(it)}"
        })
    }
    WorshipCases.readBookmarks.forEach { c ->
        emit("readBookmarks", WirdResumeReader.readBookmarks(WStore(seedMap(c[0]))).joinToString(","))
    }
    WorshipCases.saveAudioResume.forEach { c ->
        val store = WStore()
        val entry = Json.asObject(Json.parse(c[0])) ?: emptyMap()
        val ok = WirdResumeReader.saveAudioResume(
            store,
            AudioResume(
                page = Json.number(entry["page"])?.toInt() ?: 0,
                ayah = Json.number(entry["ayah"])?.toInt() ?: 0,
                surah = Json.number(entry["surah"])?.toInt() ?: 0,
                surahName = Json.string(entry["surahName"]) ?: "",
                mode = Json.string(entry["mode"]) ?: "page",
                reciter = Json.string(entry["reciter"]) ?: ""
            ),
            Instant.ofEpochMilli(c[1].toLong())
        )
        emit("saveAudioResume", "$ok|${store.get(WirdResumeReader.AUDIO_KEY) ?: ""}")
    }
    WorshipCases.markWirdRead.forEach { c ->
        val store = WStore()
        val ok = WirdResumeReader.markWirdRead(store, c[0].toInt(), 2, "البقرة", Instant.ofEpochMilli(c[1].toLong()))
        emit("markWirdRead", "$ok|${store.get(WirdResumeReader.READ_KEY) ?: ""}")
    }
    // The families the current web fixture carries that the harness did not compare yet. Each one is
    // wired to the function the app actually uses, never to a copy of the expected value.
    WorshipCases.arDate.forEach { c -> emit("arDate", WorshipDateFormat.arabicDate(c[0])) }
    WorshipCases.arTime.forEach { c -> emit("arTime", PrayerCalendar.formatPrayerTime(c[0])) }
    WorshipCases.todayIso.forEach { c -> emit("todayIso", PrayerCalendar.localDateKey(Instant.parse(c[0]), ZoneId.of(c[1]))) }
    WorshipCases.wirdResumePage.forEach { c ->
        emit("wirdResumePage", WirdResumeReader.wirdResumePage(WStore(seedMap(c[0])), Instant.ofEpochMilli(c[1].toLong())).toString())
    }
    // The home card's own line: «سورة البقرة» or «تابع من حيث وقفت». It is a different function from
    // wirdResumeLabel («صفحة 42 · سورة البقرة»), and the harness emitted the second one under the first one's name
    // until 29 Dec, which is why this family read red while the port had no wirdSurahLabel at all.
    WorshipCases.wirdSurahLabel.forEach { c ->
        val store = WStore(seedMap(c[0]))
        emit("wirdSurahLabel", WirdResumeReader.wirdSurahLabel(WirdResumeReader.readWirdResume(store, Instant.ofEpochMilli(c[1].toLong()))))
    }
    WorshipCases.surahAudioUrls.forEach { c ->
        val r = eg.rafeeq.app.mushaf.MushafReciters.byId(c[0])
        emit("surahAudioUrls", r?.let { eg.rafeeq.app.mushaf.MushafReciters.surahAudioUrls(it, c[1].toInt()) }?.joinToString(",") ?: "")
    }
    WorshipCases.ayahAudioUrls.forEach { c ->
        val r = eg.rafeeq.app.mushaf.MushafReciters.byId(c[0])
        emit("ayahAudioUrls", r?.let { eg.rafeeq.app.mushaf.MushafReciters.ayahAudioUrls(it, c[1].toInt(), c[2].toInt()) }?.joinToString(",") ?: "")
    }
    // The two mushaf boxes the fixture carries: both are internal now, and the check goes through the same
    // functions cropMushafSvg uses, so a change in the framing shows up here first.
    WorshipCases.mushafInkBox.forEach { c ->
        emit("mushafInkBox", eg.rafeeq.app.worship.MushafIndex.mushafInkBox(c[0])?.let { "${boxNum(it.x)}|${boxNum(it.y)}|${boxNum(it.w)}|${boxNum(it.h)}" })
    }
    WorshipCases.mushafUnionBox.forEach { c ->
        fun box(s: String) = eg.rafeeq.app.expenses.Json.asObject(eg.rafeeq.app.expenses.Json.parse(s))?.let { o ->
            eg.rafeeq.app.worship.MushafIndex.MushafBox(
                eg.rafeeq.app.expenses.Json.number(o["x"]) ?: 0.0,
                eg.rafeeq.app.expenses.Json.number(o["y"]) ?: 0.0,
                eg.rafeeq.app.expenses.Json.number(o["w"]) ?: 0.0,
                eg.rafeeq.app.expenses.Json.number(o["h"]) ?: 0.0,
            )
        }
        emit("mushafUnionBox", eg.rafeeq.app.worship.MushafIndex.mushafUnionBox(box(c[0]), box(c[1]))?.let { "${boxNum(it.x)}|${boxNum(it.y)}|${boxNum(it.w)}|${boxNum(it.h)}" })
    }
    WorshipCases.reciters.forEach {
        val all = eg.rafeeq.app.mushaf.MushafReciters.ALL
        emit("reciters", "${all.size}|" + all.joinToString(",") { r -> r.id })
    }

    return results
}

fun main(args: Array<String>) {
    val outDir = File(if (args.isNotEmpty()) args[0] else "native/parity/worship/out")
    outDir.mkdirs()
    val results = buildResults()
    File(outDir, "kt.json").writeText(jsonOf(results))
    println("kotlin: ${results.size} cases -> ${File(outDir, "kt.json").path}")
}

private fun jsonOf(map: Map<String, String>): String =
    map.entries.joinToString(",", "{", "}") { (k, v) -> "\"${esc(k)}\":\"${esc(v)}\"" }

private fun esc(s: String): String = s
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
    .replace("\n", "\\n")
    .replace("\r", "\\r")
    .replace("\t", "\\t")
