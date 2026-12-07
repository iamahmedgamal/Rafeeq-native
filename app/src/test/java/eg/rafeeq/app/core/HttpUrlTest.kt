package eg.rafeeq.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a request goes: the base for a path, its own host for an absolute URL, and never two schemes. */
class HttpUrlTest {
    private val base = "https://rafeeq-eg.pages.dev"

    @Test
    fun aRelativePathIsResolvedAgainstTheBase() {
        assertEquals("https://rafeeq-eg.pages.dev/api/today", HttpUrl.resolve(base, "/api/today").toString())
    }

    @Test
    fun aBaseWithATrailingSlashDoesNotDoubleIt() {
        assertEquals("https://rafeeq-eg.pages.dev/api/today", HttpUrl.resolve("$base/", "/api/today").toString())
    }

    @Test
    fun anAbsoluteUrlIsUsedAsItStands() {
        val aladhan = "https://api.aladhan.com/v1/timingsByCity?city=Cairo&country=Egypt"
        val quran = "https://api.alquran.cloud/v1/page/3/quran-uthmani"
        assertEquals(aladhan, HttpUrl.resolve(base, aladhan).toString())
        assertEquals(quran, HttpUrl.resolve(base, quran).toString())
        assertEquals(quran, HttpUrl.resolve("http://127.0.0.1:8080", quran).toString())
    }


    @Test
    fun aSchemeRelativePathKeepsTheBaseSchemeAndTakesItsOwnHost() {
        assertEquals("https://api.aladhan.com/v1/timings", HttpUrl.resolve("https://rafeeq-eg.pages.dev", "//api.aladhan.com/v1/timings").toString())
        assertEquals("http://cdn.example.org/page.png", HttpUrl.resolve("http://127.0.0.1:8080", "//cdn.example.org/page.png").toString())
    }

    @Test
    fun theResolvedUrlNeverCarriesTwoSchemes() {
        val paths = listOf(
            "/api/today",
            "api/today",
            "https://api.aladhan.com/v1/timings",
            "http://api.alquran.cloud/v1/page/1/quran-uthmani",
            "https://nominatim.openstreetmap.org/reverse?lat=30&lon=31",
            "//api.aladhan.com/v1/timings"
        )
        val bases = listOf(base, "$base/", "http://127.0.0.1:8080", "https://rafeeq-eg.pages.dev/v1")
        for (b in bases) for (p in paths) {
            val url = HttpUrl.resolve(b, p).toString()
            assertEquals("two schemes in $url", 1, Regex("://").findAll(url).count())
        }
    }
}
