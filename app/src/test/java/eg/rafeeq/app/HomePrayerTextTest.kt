package eg.rafeeq.app
import eg.rafeeq.app.ui.home.HomePrayerText
import org.junit.Assert.assertEquals
import org.junit.Test
class HomePrayerTextTest {
    @Test fun place() {
        assertEquals("الجيزة", HomePrayerText.place(false, false, false, null, null, "Giza"))
        assertEquals("Foo", HomePrayerText.place(false, false, false, null, null, "Foo"))
        assertEquals("القاهرة", HomePrayerText.place(false, false, false, null, "Cairo", null))
        assertEquals("طنطا", HomePrayerText.place(true, true, true, "طنطا", "x", null))
        assertEquals("القاهرة", HomePrayerText.place(true, true, true, "موقعك الحالي", "القاهرة", null))
        assertEquals("حسب موقع الجهاز", HomePrayerText.place(true, false, false, null, "GPS", null))
        assertEquals("حسب موقع الجهاز", HomePrayerText.place(true, false, false, null, null, null))
    }
    @Test fun hijri() {
        assertEquals("20 جمادى الآخرة 1448", HomePrayerText.hijri("2026-12-04", "20-06-1448", "2026-12-04", "dev"))
        assertEquals("dev", HomePrayerText.hijri("2026-12-03", "20-06-1448", "2026-12-04", "dev"))
        assertEquals("dev", HomePrayerText.hijri("2026-12-04", "", "2026-12-04", "dev"))
    }
}
