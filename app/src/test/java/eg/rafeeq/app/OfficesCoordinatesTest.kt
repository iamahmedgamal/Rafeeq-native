package eg.rafeeq.app

import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A verified pin must be where its own name says it is.
 *
 * The office directory shipped ten pins with latitude and longitude transposed: the row read «محكمة المنيا
 * العمالية» and its coordinate sat 391 km away, while the same two numbers in the other order landed on the
 * court next door (Gemini review, 23 Dec). Nothing caught it, because the obvious check — how far the row is
 * from its governorate's median — passes in a compact governorate: a transposed pin in Dakahlia is only ~50 km
 * off, well inside the spread of the governorate's own rows.
 *
 * The check that does catch it compares a row to the other rows that name the same place: if swapping lat and
 * lng brings the row from more than [FAR_KM] to less than [NEAR_KM] of a peer that shares a distinctive place
 * word, the pin is a transposition, and the row is red. The failure message names both rows and both distances
 * so the next person fixes the data instead of guessing which threshold to move.
 */
class OfficesCoordinatesTest {

    private companion object {
        /** Beyond this the row and its namesake are two different places. */
        const val FAR_KM = 25.0
        /** Within this the swapped pair lands on the namesake: the same building, not a coincidence. */
        const val NEAR_KM = 5.0
        /** A word shared by more rows than this is a governorate-wide word («القاهرة»), not a place name. */
        const val MAX_SHARED_ROWS = 8

        /** The words every row in a family carries; they name the kind of office, never the place. */
        val STOP = setOf(
            "محكمة", "مأمورية", "مكتب", "وحدة", "قطاع", "عام", "خاص", "حكومي", "إداره", "ادارة", "مرور",
            "الشهر", "العقاري", "مديرية", "مديريه", "فرع", "مركز", "ديوان", "منطقه", "منطقة", "مبانى", "مباني",
            "خدمة", "عملاء", "تأمينات", "التأمينات", "الاجتماعية", "اجتماعية", "التعليمية", "تعليمية", "مستشفى",
            "بنك", "الدم", "شركة", "مياه", "الشرب", "والصرف", "الصحى", "الصحي", "شمال", "جنوب", "شرق", "غرب",
            "اول", "ثان", "ثالث", "جديدة", "جديد", "الابتدائية", "الابتدائيه", "الجزئية", "الجزئيه", "الاسرة",
            "الأسرة", "العمالية", "الاستئناف", "إستئناف", "استئناف", "بندر", "سجل", "مدنى", "مدني", "توثيق",
            "شهر",
        )

        val WORD = Regex("[\\u0600-\\u06FF]{4,}")
    }

    private fun assetText(): String {
        val roots = listOf("src/main/assets/data/offices.json", "app/src/main/assets/data/offices.json")
        val f = roots.map { File(it) }.firstOrNull { it.isFile } ?: error("offices asset not found")
        return f.readText()
    }

    private fun tokens(name: String): Set<String> =
        WORD.findAll(name).map { it.value }.filter { it !in STOP }.toSet()

    /** Great-circle distance in km — the same formula OfficesLogic.haversineKm uses. */
    private fun km(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * r * asin(sqrt(a))
    }

    @Test
    fun aVerifiedPinIsNeverTheTransposeOfItsOwnPlace() {
        val rows = JSONObject(assetText()).getJSONArray("rows")
        data class Row(val id: String, val name: String, val group: String, val lat: Double, val lng: Double, val verified: Boolean)

        val parsed = (0 until rows.length()).mapNotNull { i ->
            val o = rows.getJSONObject(i)
            val lat = o.optDouble("lat", Double.NaN)
            val lng = o.optDouble("lng", Double.NaN)
            if (lat.isNaN() || lng.isNaN()) return@mapNotNull null
            Row(
                id = o.optString("id"),
                name = o.optString("name"),
                group = o.optString("group"),
                lat = lat,
                lng = lng,
                verified = o.optBoolean("coordinatesVerified", false),
            )
        }
        assertTrue("the offices asset carried no coordinates", parsed.size > 500)

        val wordCount = HashMap<String, Int>()
        for (r in parsed) for (w in tokens(r.name)) wordCount[w] = (wordCount[w] ?: 0) + 1

        val failures = ArrayList<String>()
        for (r in parsed) {
            if (!r.verified) continue
            val mine = tokens(r.name)
            if (mine.isEmpty()) continue
            var best: Triple<Double, Row, Set<String>>? = null
            for (p in parsed) {
                if (p.id == r.id || p.group != r.group) continue
                val shared = mine intersect tokens(p.name)
                if (shared.isEmpty()) continue
                if (shared.minOf { wordCount[it] ?: 0 } > MAX_SHARED_ROWS) continue
                val d = km(r.lat, r.lng, p.lat, p.lng)
                if (best == null || d < best.first) best = Triple(d, p, shared)
            }
            val (dist, peer, shared) = best ?: continue
            val swapped = km(r.lng, r.lat, peer.lat, peer.lng)
            if (dist > FAR_KM && swapped < NEAR_KM) {
                failures += "${r.id} «${r.name}» في ${r.group} يبعد ${dist.toInt()} كم عن «${peer.name}» " +
                    "بينما ${swapped.toInt()} كم لو اتبدل lat/lng — الكلمة المشتركة: ${shared.joinToString("، ")}"
            }
        }
        assertTrue(
            "إحداثيات مقلوبة على صفوف معلّمة coordinatesVerified:\n" + failures.joinToString("\n"),
            failures.isEmpty(),
        )
    }

    /**
     * The flag is a claim, not a default: a row that cannot be vouched for must not carry it. This one is the
     * shape the directory actually uses — the flag is rare enough to mean something (a fifth of the rows have
     * coordinates at all, and not every one of those was measured).
     */
    @Test
    fun theVerifiedFlagIsAChoiceNotADefault() {
        val rows = JSONObject(assetText()).getJSONArray("rows")
        var withCoords = 0
        var verified = 0
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i)
            if (o.optDouble("lat", Double.NaN).isNaN()) continue
            withCoords++
            if (o.optBoolean("coordinatesVerified", false)) verified++
        }
        assertTrue("no row carries coordinates", withCoords > 0)
        assertTrue("every row with a coordinate is marked verified — the flag stopped meaning anything", verified < withCoords)
    }
}
