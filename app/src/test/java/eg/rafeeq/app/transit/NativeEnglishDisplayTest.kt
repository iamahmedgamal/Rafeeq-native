package eg.rafeeq.app.transit

import eg.rafeeq.app.i18n.ProTravelChrome
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.services.PaperGuide
import eg.rafeeq.app.worship.AsrSchool
import eg.rafeeq.app.worship.HighLatitudeRule
import eg.rafeeq.app.worship.WorshipHelpers
import java.time.Instant
import java.time.ZoneId
import eg.rafeeq.app.pro.ManualPro
import eg.rafeeq.app.transit.ui.tripDurationLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NativeEnglishDisplayTest {
    @Test fun theManualPaymentHelpAndTransitNoticesUseTheNativeDisplayDictionary() {
        val before = Strings.lang
        try {
            Strings.lang = "en"
            assertEquals("Choose a plan and transfer the amount via InstaPay or PayPal.", ProTravelChrome.tr(ManualPro.HOW))
            assertEquals("≈ \$2.00/month", ProTravelChrome.tr("يعادل \${amount} شهريًا", mapOf("amount" to "2.00")))
            assertEquals("Seat 7, available", TransitServicesChrome.tr("مقعد {n} فاضي", mapOf("n" to 7)))
            assertEquals("Seat 7, booked", TransitServicesChrome.tr("مقعد {n} محجوز", mapOf("n" to 7)))
            assertEquals("Change at Ramses.", TransitServicesChrome.tr("بدّل في رمسيس."))
            assertEquals("Check the train fare with the operator.", TransitServicesChrome.tr("سعر القطار نفسه بيتأكد عند الشركة."))
            assertEquals("Enter a time such as 10:00 or 19:30 to sort trains around it.", TransitServicesChrome.tr("اكتب الوقت زي 10:00 أو 7:30 م، وهنرتّب القطارات على أساسه."))
            Strings.lang = "ar"
            assertEquals(ManualPro.HOW, ProTravelChrome.tr(ManualPro.HOW))
        } finally {
            Strings.lang = before
        }
    }

    @Test fun coachDurationKeepsItsArithmeticAndMissingStateInBothLanguages() {
        val start = "2026-12-20T23:30:00"
        assertEquals("1h 10m", tripDurationLabel(start, "2026-12-21T00:40:00", "en"))
        assertEquals("1س 10د", tripDurationLabel(start, "2026-12-21T00:40:00", "ar"))
        assertEquals("20m", tripDurationLabel(start, "2026-12-20T23:50:00", "en"))
        assertEquals("2h", tripDurationLabel(start, "2026-12-21T01:30:00", "en"))
        assertNull(tripDurationLabel(start, null, "en"))
    }

    @Test fun paperGuideTemplatesAndWorshipLabelsUseTheSelectedLanguage() {
        val before = Strings.lang
        try {
            val now = Instant.parse("2026-12-20T12:00:00Z")
            val cairo = ZoneId.of("Africa/Cairo")
            val days = listOf(
                "10-09-1448" to "The blessed month of Ramadan",
                "09-12-1448" to "Fasting the Day of Arafah",
                "10-01-1448" to "Fasting the Day of Ashura",
                "13-06-1448" to "The White Days (13 AH)",
                "12-06-1448" to "Tomorrow the White Days begin (13 AH)",
            )
            Strings.lang = "ar"
            assertEquals("حنفي", AsrSchool.HANAFI.label)
            assertEquals("مكية", WorshipChrome.tr("مكية"))
            Strings.lang = "en"
            assertEquals("Hanafi", AsrSchool.HANAFI.label)
            assertEquals("Makki", WorshipChrome.tr("مكية"))
            assertEquals("Madani", WorshipChrome.tr("مدنية"))
            val arabic = Regex("[\\u0600-\\u06FF]")
            org.junit.Assert.assertFalse(arabic.containsMatchIn(HighLatitudeRule.MIDDLE.label))
            for ((day, title) in days) assertEquals(title, WorshipHelpers.getFastingReminder(day, now, cairo)?.title)
            for (line in listOf(PaperGuide.COPY_LINE, PaperGuide.ORIGINAL_LINE, PaperGuide.SELF_LINE, PaperGuide.DATA_LINE, PaperGuide.NOTE_LINE, PaperGuide.LOOKED_LINE)) {
                val rendered = TransitServicesChrome.tr(line, mapOf("date" to "20 December", "reason" to "No official listing"))
                org.junit.Assert.assertFalse(rendered, arabic.containsMatchIn(rendered))
            }
        } finally {
            Strings.lang = before
        }
    }

}
