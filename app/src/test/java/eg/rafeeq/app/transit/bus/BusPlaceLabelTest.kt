package eg.rafeeq.app.transit.bus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * «الجيزةnull» (Ahmed's video, 19 Dec): the label was built as `displayName + (… ?: "")` where the left side of
 * the `+` was a nullable expression, and Kotlin turns `String + null` into the four letters n-u-l-l. The station
 * field and the picker list both printed it. These tests fail the build if any place label can contain it again.
 */
class BusPlaceLabelTest {

    private fun place(name: String, nameEn: String? = null) =
        UnifiedBusPlace(key = name, displayName = name, nameEn = nameEn, byOperator = emptyMap())

    @Test
    fun arabicNeverAppendsTheEnglishName() {
        assertEquals("الجيزة", place("الجيزة", "Giza EG").label(english = false))
        assertEquals("الإسكندرية", place("الإسكندرية", "Alexandria").label(english = false))
    }

    @Test
    fun arabicWithNoEnglishNameIsJustTheName() {
        assertEquals("الجيزة", place("الجيزة", null).label(english = false))
    }

    @Test
    fun englishAppendsTheOperatorsNameWithoutTheCountryCode() {
        assertEquals("الجيزة (Giza)", place("الجيزة", "Giza EG").label(english = true))
    }

    @Test
    fun englishWithNoUsableEnglishNameStaysClean() {
        assertEquals("الجيزة", place("الجيزة", null).label(english = true))
        assertEquals("الجيزة", place("الجيزة", "  ").label(english = true))
        assertEquals("الجيزة", place("الجيزة", "الجيزة").label(english = true))
    }

    @Test
    fun noLabelCanEverContainTheWordNull() {
        for (n in listOf("الجيزة", "الإسكندرية", "القاهرة", "شبرا الخيمة")) {
            for (en in listOf(null, "", "  ", "Giza EG", n)) {
                for (english in listOf(true, false)) {
                    val label = place(n, en).label(english)
                    assertFalse("label for $n/$en/english=$english was $label", label.contains("null"))
                }
            }
        }
    }
}
