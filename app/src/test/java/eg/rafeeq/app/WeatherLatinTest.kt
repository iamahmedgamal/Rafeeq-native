package eg.rafeeq.app

import eg.rafeeq.app.weather.WeatherLatin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherLatinTest {
    private val arabic = Regex("[\\u0600-\\u06FF]")

    @Test fun knownGovernorateAndCity() {
        assertEquals("Cairo", WeatherLatin.display("القاهرة", english = true))
        assertEquals("Cairo", WeatherLatin.display("محافظة القاهرة", english = true))
        assertEquals("Alexandria", WeatherLatin.display("الاسكندريه", english = true))
        assertEquals("Banha", WeatherLatin.display("بنها", english = true))
        assertEquals("Your current location", WeatherLatin.display("موقعك الحالي", english = true))
    }

    @Test fun dictionaryWinsOverTable() {
        assertEquals("Dict Cairo", WeatherLatin.display("القاهرة", english = true) { "Dict Cairo" })
    }

    @Test fun unknownPlaceNeverArabicInEnglish() {
        for (name in listOf("كفر البطيخ", "قرية النور", "عزبة الشريف", "منشأة القناطر")) {
            val out = WeatherLatin.display(name, english = true)
            assertTrue("$name -> $out", out.isNotBlank() && !arabic.containsMatchIn(out))
        }
        assertEquals("Kafr Batikh", WeatherLatin.display("كفر البطيخ", english = true))
    }

    @Test fun conditionKnownAndUnknown() {
        assertEquals("Clear", WeatherLatin.display("سماء صافية", english = true))
        assertEquals("Thunderstorms", WeatherLatin.display("عواصف رعدية", english = true))
        val out = WeatherLatin.display("رياح نشطة", english = true)
        assertTrue(out, !arabic.containsMatchIn(out))
    }

    @Test fun arabicModeUntouched() {
        assertEquals("القاهرة", WeatherLatin.display("القاهرة", english = false))
        assertEquals("كفر البطيخ", WeatherLatin.display("كفر البطيخ", english = false))
        assertEquals("سماء صافية", WeatherLatin.display("سماء صافية", english = false))
    }
}
