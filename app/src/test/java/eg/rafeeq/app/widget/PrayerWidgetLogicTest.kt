package eg.rafeeq.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * The widget's brain, proved here rather than by reading it. Every expected value below comes from the
 * real provider answers for these places and dates.
 */
class PrayerWidgetLogicTest {

    private fun day(
        dateKey: String,
        fajr: String,
        sunrise: String,
        dhuhr: String,
        asr: String,
        maghrib: String,
        isha: String,
        hijri: String = ""
    ) = WidgetDay(dateKey, hijri, fajr, sunrise, dhuhr, asr, maghrib, isha)

    private fun snapshot(
        days: List<WidgetDay>,
        place: String = "السعودية · الرياض",
        zone: String = "Asia/Riyadh",
        dhikr: List<String> = listOf("ذكر أول", "ذكر ثاني", "ذكر ثالث")
    ) = WidgetSnapshot(place, "أم القرى", zone, dhikr, days)

    private val riyadh = listOf(
        day("2026-12-07", "05:01", "06:24", "11:44", "14:45", "17:04", "18:34", "٢٦ جمادى الآخرة ١٤٤٨"),
        day("2026-12-08", "05:02", "06:25", "11:45", "14:45", "17:05", "18:35", "٢٧ جمادى الآخرة ١٤٤٨")
    )
    private val tromsoJune = listOf(day("2027-06-21", "00:46", "00:46", "12:46", "17:58", "00:46", "00:46"))
    private val tromsoDecember = listOf(day("2027-12-21", "06:28", "11:42", "11:42", "12:14", "11:42", "16:44"))
    private val reykjavikJune = listOf(day("2027-06-21", "02:04", "02:55", "13:30", "18:22", "00:04", "00:52"))

    @Test
    fun `the widget shows the next prayer with the place, the method and the hijri date`() {
        val state = PrayerWidgetLogic.state(snapshot(riyadh), 1796634000000L) as WidgetState.Ready
        assertEquals("السعودية · الرياض", state.place)
        assertEquals("أم القرى", state.method)
        assertEquals("٢٦ جمادى الآخرة ١٤٤٨", state.hijri)
        assertEquals("العصر", state.nextLabel)
        assertEquals("2:45 م", state.nextTime)
        assertEquals(5, state.rows.size)
        assertEquals(KEY_ASR, state.rows.first { it.isNext }.key)
        assertFalse(state.polar)
    }

    @Test
    fun `each row carries its own meridiem, never the same one for the whole card`() {
        val state = PrayerWidgetLogic.state(snapshot(riyadh), 1796634000000L) as WidgetState.Ready
        assertEquals(
            listOf("5:01 ص", "11:44 ص", "2:45 م", "5:04 م", "6:34 م"),
            state.rows.map { it.time }
        )
        assertEquals("2:45 م", state.nextTime)
    }

    // This test used to protect the opposite rule: every number in the app, widget included, was written in
    // Arabic-Indic digits. The owner changed that rule - Western digits everywhere except inside the Quran text -
    // so the widget is checked against the rule that now holds. What it protects is unchanged: the widget follows
    // the app's numeral rule rather than drifting on its own.
    @Test
    fun `the widget's own text uses Western digits, like the rest of the app`() {
        val arabicIndic = Regex("[\u0660-\u0669]")
        val latin = Regex("[0-9]")
        assertFalse(arabicIndic.containsMatchIn(PrayerWidgetLogic.countdownLabel(72L * 60L * 1000L)))
        assertTrue(latin.containsMatchIn(PrayerWidgetLogic.countdownLabel(72L * 60L * 1000L)))
        assertEquals("5:01 ص", PrayerWidgetLogic.formatTime("05:01"))
        assertEquals("2:45 م", PrayerWidgetLogic.formatTime("14:45"))
    }

    @Test
    fun `after the last prayer it reaches into tomorrow, and no row of today claims to be next`() {
        val state = PrayerWidgetLogic.state(snapshot(riyadh), 1796662800000L) as WidgetState.Ready
        assertEquals("الفجر", state.nextLabel)
        assertEquals("5:02 ص", state.nextTime)
        assertEquals(5, state.rows.size)
        assertTrue(state.rows.none { it.isNext })
    }

    @Test
    fun `before dawn the next prayer is today's fajr`() {
        val state = PrayerWidgetLogic.state(snapshot(riyadh), 1796605200000L) as WidgetState.Ready
        assertEquals("الفجر", state.nextLabel)
        assertEquals("5:01 ص", state.nextTime)
        assertEquals(KEY_FAJR, state.rows.first { it.isNext }.key)
    }

    @Test
    fun `a midnight sun day keeps only the prayers that are real events`() {
        val state = PrayerWidgetLogic.state(snapshot(tromsoJune, zone = "Europe/Oslo"), 1813564800000L) as WidgetState.Ready
        assertTrue(state.polar)
        assertEquals(listOf(KEY_DHUHR, KEY_ASR), state.rows.map { it.key })
        assertEquals("الظهر", state.nextLabel)
        assertEquals("12:46 م", state.nextTime)
    }

    @Test
    fun `a clamped prayer is never the next prayer, even when its clock time is later`() {
        val state = PrayerWidgetLogic.state(snapshot(tromsoJune, zone = "Europe/Oslo"), 1813528800000L) as WidgetState.Ready
        assertTrue(state.polar)
        assertEquals("الظهر", state.nextLabel)
    }

    @Test
    fun `a polar night drops only the maghrib the clamp created`() {
        val state = PrayerWidgetLogic.state(snapshot(tromsoDecember, zone = "Europe/Oslo"), 1829376000000L) as WidgetState.Ready
        assertTrue(state.polar)
        assertEquals(listOf(KEY_FAJR, KEY_DHUHR, KEY_ASR, KEY_ISHA), state.rows.map { it.key })
        assertEquals("الظهر", state.nextLabel)
        assertEquals("11:42 ص", state.nextTime)
    }

    @Test
    fun `a sunset after midnight belongs to the next day, not to yesterday`() {
        val state = PrayerWidgetLogic.state(snapshot(reykjavikJune, zone = "Atlantic/Reykjavik"), 1813618800000L) as WidgetState.Ready
        assertFalse(state.polar)
        assertEquals("المغرب", state.nextLabel)
        assertEquals(1813622640000L, state.nextAtMillis)
    }

    @Test
    fun `a missing time prints nothing and a real one prints the app's own 12 hour form`() {
        assertEquals("5:01 ص", PrayerWidgetLogic.formatTime("05:01"))
        assertEquals("2:45 م", PrayerWidgetLogic.formatTime("14:45"))
        assertEquals("12:46 ص", PrayerWidgetLogic.formatTime("00:46"))
        assertEquals("12:46 م", PrayerWidgetLogic.formatTime("12:46"))
        assertEquals("", PrayerWidgetLogic.formatTime(""))
        assertEquals("", PrayerWidgetLogic.formatTime("—"))
        // 24:03..47:59 is the app-wide after-midnight encoding (HighLatitude.normalizeDayTimes,
        // PrayerCalendar.prayerInstant), so 25:00 is 1:00 AM the next day, not a bad time. The
        // guard against an impossible value moves to 48:00, which the encoding does not cover.
        assertEquals("1:00 ص", PrayerWidgetLogic.formatTime("25:00"))
        assertEquals("", PrayerWidgetLogic.formatTime("48:00"))
        assertFalse(PrayerWidgetLogic.hasTime("abc"))
    }

    @Test
    fun `the dhikr turns over at the place's own midnight, not at UTC's`() {
        assertEquals(4, PrayerWidgetLogic.dhikrIndex("2026-12-07", 30))
        assertEquals(5, PrayerWidgetLogic.dhikrIndex("2026-12-08", 30))
        assertEquals(0, PrayerWidgetLogic.dhikrIndex("1970-01-01", 30))
        val state = PrayerWidgetLogic.state(snapshot(riyadh), 1796634000000L) as WidgetState.Ready
        assertEquals("ذكر ثاني", state.dhikr)
    }

    @Test
    fun `a blank place is labelled from any real zone, not Cairo by name only`() {
        // The device snapshot that hid 62 days: place "" on a non-Cairo zone.
        val riyadhState = PrayerWidgetLogic.state(snapshot(riyadh, place = ""), 1796634000000L) as WidgetState.Ready
        assertEquals("Riyadh", riyadhState.place)
        val cairoState = PrayerWidgetLogic.state(
            snapshot(riyadh, place = "", zone = "Africa/Cairo"), 1796634000000L
        ) as WidgetState.Ready
        // Changed on purpose (main, 28 Dec): a blank place over Cairo days is the fallback, not the person's own
        // city, so it carries the labelled default. The guard this test exists for is the line above - a real
        // zone still names its own city and Cairo is not pasted over it - and that is untouched.
        assertEquals("القاهرة · افتراضي", cairoState.place)
        // Ahmed 2026-12-17: no known place shows Cairo by default, explicitly labelled,
        // never «افتح رفيق عشان نعرف مكانك» and never NoPlace.
        val now = java.time.Instant.parse("2026-12-16T22:41:00Z").toEpochMilli()
        val defaultState = PrayerWidgetLogic.state(
            WidgetSnapshot(), now, "Asia/Riyadh"
        ) as WidgetState.Ready
        assertEquals("القاهرة · افتراضي", defaultState.place)
        assertEquals("الفجر", defaultState.nextLabel)
        assertTrue(defaultState.nextTime.isNotEmpty())
        val badZone = PrayerWidgetLogic.state(
            snapshot(riyadh, place = "", zone = "Not/AZone"), now, "Asia/Riyadh"
        ) as WidgetState.Ready
        assertEquals("القاهرة · افتراضي", badZone.place)
    }

    @Test
    fun `a bare Cairo label stored as the place is the fallback, not a chosen city`() {
        // The frames of screens #1360 on 8bbd387b: the dark card said «القاهرة · افتراضي» and the light one said
        // «القاهرة» in the same minute, because the old healed() had written the zone label into the snapshot as if
        // it were the person's place. The picked form carries the country prefix; this bare one never does.
        val cairoDays = listOf(
            day("2026-12-28", "05:19", "06:47", "11:55", "14:44", "17:02", "18:26"),
        )
        val healed = PrayerWidgetLogic.healed(
            snapshot(cairoDays, place = "القاهرة", zone = "Africa/Cairo"),
            deviceZoneId = "Africa/Cairo",
        )
        assertEquals("القاهرة · افتراضي", healed.place)
        assertTrue(healed.isDefaultPlace)
        // A place the person actually picked keeps its own name and is never marked default - EXCEPT Cairo,
        // which the app writes the same way for its own fallback (PrayerPicker.placeLabel: «مصر · » + Cairo).
        // Moved on purpose (screens #1362, 28 Dec, main's decision): the light card drew «القاهرة» in the same
        // minute the dark card drew «القاهرة · افتراضي» because this form was let through as a chosen city.
        // The guard this test exists for is the governorate case right below, and that is untouched.
        val picked = PrayerWidgetLogic.healed(
            snapshot(cairoDays, place = "مصر · القاهرة", zone = "Africa/Cairo"),
            deviceZoneId = "Africa/Cairo",
        )
        assertEquals("القاهرة · افتراضي", picked.place)
        assertTrue("a Cairo the app wrote is the fallback, not a city the person chose", picked.isDefaultPlace)
        val englishCairo = PrayerWidgetLogic.healed(
            snapshot(cairoDays, place = "Egypt · Cairo", zone = "Africa/Cairo"),
            deviceZoneId = "Africa/Cairo",
        )
        assertEquals("القاهرة · افتراضي", englishCairo.place)
        assertTrue(englishCairo.isDefaultPlace)
        val giza = PrayerWidgetLogic.healed(
            snapshot(cairoDays, place = "الجيزة", zone = "Africa/Cairo"),
            deviceZoneId = "Africa/Cairo",
        )
        assertEquals("الجيزة", giza.place)
        assertFalse(giza.isDefaultPlace)
        val prefixedGiza = PrayerWidgetLogic.healed(
            snapshot(cairoDays, place = "مصر · الجيزة", zone = "Africa/Cairo"),
            deviceZoneId = "Africa/Cairo",
        )
        assertEquals("a governorate is not Cairo and keeps the name the person picked", "مصر · الجيزة", prefixedGiza.place)
        assertFalse(prefixedGiza.isDefaultPlace)
    }

    @Test
    fun `a blank place over Cairo days is labelled default, not the persons own city`() {
        // The other path to the same unknown place (screens #1346, 28 Dec): no device zone to lean on, but the
        // snapshot carries Africa/Cairo and computed days. It used to heal to plain «القاهرة», which presents the
        // fallback as a city the person chose - the rule of 17 Dec.
        val cairoDays = listOf(
            day("2026-12-28", "05:19", "06:47", "11:55", "14:44", "17:02", "18:26"),
        )
        val healed = PrayerWidgetLogic.healed(
            snapshot(cairoDays, place = "", zone = "Africa/Cairo"),
            deviceZoneId = "",
        )
        assertEquals("القاهرة · افتراضي", healed.place)
        assertTrue(healed.isDefaultPlace)
        assertEquals("Africa/Cairo", healed.timezone)
        // A zone that is not Cairo keeps naming its own city: the person's device zone is a real signal, and the
        // Cairo fallback must not be pasted over it.
        val riyadh = PrayerWidgetLogic.healed(
            snapshot(cairoDays, place = "", zone = "Asia/Riyadh"),
            deviceZoneId = "",
        )
        assertEquals("Riyadh", riyadh.place)
        assertFalse(riyadh.isDefaultPlace)
    }

    @Test
    fun `a stale blank place on Los Angeles days heals to Cairo on a Cairo device`() {
        // Instinct's device proof: device Africa/Cairo, stored place "" + timezone
        // America/Los_Angeles over 62 days, clock drawing 2:42 PM American time.
        val cairoDays = listOf(
            day("2026-12-17", "05:12", "06:45", "11:51", "14:39", "16:58", "18:21"),
            day("2026-12-18", "05:13", "06:46", "11:52", "14:40", "16:59", "18:22"),
        )
        val stale = snapshot(cairoDays, place = "", zone = "America/Los_Angeles")
        val healed = PrayerWidgetLogic.healed(stale, "Africa/Cairo")
        assertEquals("القاهرة · افتراضي", healed.place)
        assertEquals("Africa/Cairo", healed.timezone)
        // 2026-12-17 00:41 Cairo: before Fajr, next is today's Fajr 05:12.
        val now = java.time.Instant.parse("2026-12-16T22:41:00Z").toEpochMilli()
        val state = PrayerWidgetLogic.state(stale, now, "Africa/Cairo") as WidgetState.Ready
        assertEquals("القاهرة · افتراضي", state.place)
        assertEquals("5:12 ص", state.nextTime)
        // An Egypt place stored on the American zone heals the same way, any governorate.
        val giza = PrayerWidgetLogic.healed(
            snapshot(cairoDays, place = "الجيزة", zone = "America/Los_Angeles"), "America/Los_Angeles"
        )
        assertEquals("Africa/Cairo", giza.timezone)
    }

    @Test
    fun `with no day for today, or a zone the app never used, it asks for a refresh instead of guessing`() {
        assertTrue(PrayerWidgetLogic.state(snapshot(emptyList()), 1796634000000L) is WidgetState.NoTimes)
        assertTrue(PrayerWidgetLogic.state(snapshot(riyadh, zone = ""), 1796634000000L) is WidgetState.NoTimes)
        assertTrue(PrayerWidgetLogic.state(snapshot(riyadh, zone = "Not/AZone"), 1796634000000L) is WidgetState.NoTimes)
        assertTrue(PrayerWidgetLogic.state(snapshot(riyadh), 1797000000000L) is WidgetState.NoTimes)
    }

    @Test
    fun `the countdown never reads zero minutes while there is time left`() {
        assertEquals("بعد 1س 12د", PrayerWidgetLogic.countdownLabel(72L * 60L * 1000L))
        assertEquals("بعد 1د", PrayerWidgetLogic.countdownLabel(30_000L))
        assertEquals("بعد 1د", PrayerWidgetLogic.countdownLabel(60_000L))
        assertEquals("", PrayerWidgetLogic.countdownLabel(0L))
        assertEquals("", PrayerWidgetLogic.countdownLabel(-5L))
    }

    @Test
    fun `the progress bar is the share of the gap between two prayers that has passed`() {
        val previous = 1_000_000L
        val next = previous + 4L * 60L * 60L * 1000L
        assertEquals(0f, PrayerWidgetLogic.progressFraction(previous, next, previous), 0.001f)
        assertEquals(0.5f, PrayerWidgetLogic.progressFraction(previous, next, previous + 2L * 60L * 60L * 1000L), 0.001f)
        assertEquals(1f, PrayerWidgetLogic.progressFraction(previous, next, next), 0.001f)
        // No previous prayer on record: no bar, never a guessed fraction.
        assertEquals(0f, PrayerWidgetLogic.progressFraction(0L, next, next - 1L), 0.001f)
    }

    @Test
    fun `the six rows put Shuruq between Fajr and Dhuhr and never mark it as the next prayer`() {
        val zone = TimeZone.getTimeZone("Asia/Riyadh")
        val rows = PrayerWidgetLogic.sixRows(riyadh[0], KEY_DHUHR, true, 0L, zone)
        assertEquals(
            listOf(KEY_FAJR, KEY_SUNRISE, KEY_DHUHR, KEY_ASR, KEY_MAGHRIB, KEY_ISHA),
            rows.map { it.key }
        )
        assertEquals("الشروق", rows[1].label)
        assertTrue(rows[1].isEvent)
        assertFalse(rows[1].isNext)
        assertTrue(rows[2].isNext)
    }

    @Test
    fun `the rows that already happened are marked past and the rest are not`() {
        val zone = TimeZone.getTimeZone("Asia/Riyadh")
        // 2026-12-07 13:00 in Riyadh: Fajr, Shuruq and Dhuhr have passed; Asr onwards have not.
        val now = 1796637600000L
        val rows = PrayerWidgetLogic.sixRows(riyadh[0], KEY_ASR, true, now, zone)
        assertEquals(listOf(true, true, true, false, false, false), rows.map { it.isPast })
        assertTrue(rows[3].isNext)
    }

    @Test
    fun `Friday names the Dhuhr row الجمعة`() {
        val zone = TimeZone.getTimeZone("Asia/Riyadh")
        assertTrue(PrayerWidgetLogic.isFridayLabel("2026-12-18", zone))
        assertFalse(PrayerWidgetLogic.isFridayLabel("2026-12-16", zone))
        val friday = listOf(day("2026-12-18", "05:06", "06:29", "11:50", "14:48", "17:07", "18:37"))
        val state = PrayerWidgetLogic.state(snapshot(friday), 1797584400000L)
        assertTrue(state is WidgetState.Ready)
        val ready = state as WidgetState.Ready
        assertTrue(ready.friday)
        assertEquals("الجمعة", ready.rows.first { it.key == KEY_DHUHR }.label)
        assertEquals("الجمعة", ready.allRows.first { it.key == KEY_DHUHR }.label)
    }

    @Test
    fun `the date line is written out in Western digits`() {
        val zone = TimeZone.getTimeZone("Asia/Riyadh")
        val text = PrayerWidgetLogic.gregorianDate(1797411600000L, zone)
        assertTrue(text, text.contains("2026"))
        assertTrue(text, text.contains("16"))
        assertFalse(text, text.any { it in '\u0660'..'\u0669' })
    }

    @Test
    fun `an English widget writes the date in English`() {
        val zone = TimeZone.getTimeZone("Asia/Riyadh")
        val was = eg.rafeeq.app.i18n.Strings.lang
        try {
            eg.rafeeq.app.i18n.Strings.lang = "en"
            val text = PrayerWidgetLogic.gregorianDate(1797411600000L, zone)
            assertTrue(text, text.contains("December"))
            assertFalse(text, text.any { it in '\u0600'..'\u06FF' })
        } finally {
            eg.rafeeq.app.i18n.Strings.lang = was
        }
    }

    @Test
    fun `the time splits into digits and a meridiem that can be drawn apart`() {
        assertEquals("٠٥:٠١" to "ص", PrayerWidgetLogic.timeParts("٠٥:٠١ ص"))
        assertEquals("٠٢:٤٥" to "م", PrayerWidgetLogic.timeParts("٠٢:٤٥ م"))
        assertEquals("05:01" to "", PrayerWidgetLogic.timeParts("05:01"))
        assertEquals("" to "", PrayerWidgetLogic.timeParts(""))
    }

    @Test
    fun `egypt matching is per token, so Misrata and look-alike foreign labels stay foreign`() {
        assertTrue(PrayerWidgetLogic.isEgyptPlace("مصر · القاهرة"))
        assertTrue(PrayerWidgetLogic.isEgyptPlace("الجيزة"))
        assertTrue(PrayerWidgetLogic.isEgyptPlace("مصر · الدقهلية (المنصورة)"))
        assertTrue(PrayerWidgetLogic.isEgyptPlace("Egypt · Cairo"))
        assertTrue(PrayerWidgetLogic.isEgyptPlace("القاهرة · افتراضي"))
        // Substrings of Egypt names inside foreign labels are not Egypt.
        assertFalse(PrayerWidgetLogic.isEgyptPlace("ليبيا · مصراتة"))
        assertFalse(PrayerWidgetLogic.isEgyptPlace("الصحراء الغربية · العيون"))
        assertFalse(PrayerWidgetLogic.isEgyptPlace("تيمور الشرقية · ديلي"))
        assertFalse(PrayerWidgetLogic.isEgyptPlace("السعودية · الرياض"))
        assertFalse(PrayerWidgetLogic.isEgyptPlace("حسب موقع الجهاز"))
        val misrata = PrayerWidgetLogic.healed(
            snapshot(riyadh, place = "ليبيا · مصراتة", zone = "Africa/Tripoli"), "Africa/Cairo"
        )
        assertEquals("ليبيا · مصراتة", misrata.place)
        assertEquals("Africa/Tripoli", misrata.timezone)
        assertFalse(misrata.isDefaultPlace)
    }

    @Test
    fun `the default place computes Cairo even over a stored row with blank times`() {
        val now = java.time.Instant.parse("2026-12-16T22:41:00Z").toEpochMilli()
        val blankRow = WidgetSnapshot(
            place = "القاهرة · افتراضي",
            timezone = "Africa/Cairo",
            days = listOf(day("2026-12-17", "", "", "", "", "", "")),
            isDefaultPlace = true
        )
        val state = PrayerWidgetLogic.state(blankRow, now, "Asia/Riyadh") as WidgetState.Ready
        assertEquals("القاهرة · افتراضي", state.place)
        assertEquals("الفجر", state.nextLabel)
        assertEquals("5:12 ص", state.nextTime)
    }

    @Test
    fun `between Isha and Fajr the progress bar floors on yesterday's Isha, not zero`() {
        // 2026-12-08 02:00 in Riyadh: yesterday's Isha 18:34 floors the bar to Fajr 05:02.
        val now = java.time.Instant.parse("2026-12-07T23:00:00Z").toEpochMilli()
        val state = PrayerWidgetLogic.state(snapshot(riyadh), now) as WidgetState.Ready
        assertEquals("الفجر", state.nextLabel)
        assertEquals(
            java.time.Instant.parse("2026-12-07T15:34:00Z").toEpochMilli(),
            state.previousAtMillis
        )
        val fraction = PrayerWidgetLogic.progressFraction(state.previousAtMillis, state.nextAtMillis, now)
        assertTrue(fraction.toString(), fraction > 0f && fraction < 1f)
        // The Cairo default computes yesterday too: 00:41 Cairo floors on 16 Dec Isha.
        val defaultNow = java.time.Instant.parse("2026-12-16T22:41:00Z").toEpochMilli()
        val defaultState = PrayerWidgetLogic.state(WidgetSnapshot(), defaultNow, "Asia/Riyadh")
            as WidgetState.Ready
        assertTrue(defaultState.previousAtMillis in
            java.time.Instant.parse("2026-12-16T16:00:00Z").toEpochMilli()..
            java.time.Instant.parse("2026-12-16T17:00:00Z").toEpochMilli())
    }

    @Test
    fun `after Fajr and before Shuruq the next prayer is Dhuhr and Shuruq is never next`() {
        // 2026-12-07 05:30 in Riyadh: Fajr 05:01 passed, Shuruq 06:24 still ahead.
        val now = java.time.Instant.parse("2026-12-07T02:30:00Z").toEpochMilli()
        val state = PrayerWidgetLogic.state(snapshot(riyadh), now) as WidgetState.Ready
        assertEquals("الظهر", state.nextLabel)
        val shuruq = state.allRows.first { it.key == KEY_SUNRISE }
        assertTrue(shuruq.isEvent)
        assertFalse(shuruq.isNext)
        assertFalse(shuruq.isPast)
        assertTrue(state.allRows.first { it.key == KEY_FAJR }.isPast)
        assertEquals(
            java.time.Instant.parse("2026-12-07T02:01:00Z").toEpochMilli(),
            state.previousAtMillis
        )
    }

    @Test
    fun `a known city anywhere keeps its own place and zone, never the Cairo default`() {
        val healed = PrayerWidgetLogic.healed(snapshot(riyadh), "Africa/Cairo")
        assertEquals("السعودية · الرياض", healed.place)
        assertEquals("Asia/Riyadh", healed.timezone)
        assertFalse(healed.isDefaultPlace)
        val day = PrayerWidgetLogic.defaultCairoDay("2026-12-17")!!
        // Egyptian-method Cairo, 17 Dec 2026: Fajr about 05:12, Maghrib about 16:58.
        assertTrue(day.fajr, day.fajr in "05:10".."05:14")
        assertTrue(day.maghrib, day.maghrib in "16:56".."17:00")
    }

    @Test
    fun `a stored time keeps its zone suffix out of the clock`() {
        // The app stores «05:12 (EET)»; the widget must read the clock, not choke on the zone.
        assertEquals(312, PrayerWidgetLogic.minutes("05:12 (EET)"))
        assertEquals(312, PrayerWidgetLogic.minutes("05:12"))
        assertEquals(-1, PrayerWidgetLogic.minutes(""))
        assertEquals(-1, PrayerWidgetLogic.minutes("غير متاح"))
    }

    @Test
    fun `a stored time with the AlAdhan zone suffix still parses`() {
        // Instinct's device snapshot: "05:12 (EET)" made minutes() return -1 and
        // the widget drew NoTimes over a sound snapshot.
        assertEquals(5 * 60 + 12, PrayerWidgetLogic.minutes("05:12 (EET)"))
        assertEquals(18 * 60 + 21, PrayerWidgetLogic.minutes("18:21 (EET)"))
        assertEquals("5:12 ص", PrayerWidgetLogic.formatTime("05:12 (EET)"))
    }
}
