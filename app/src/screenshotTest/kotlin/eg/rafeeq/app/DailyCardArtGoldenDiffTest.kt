package eg.rafeeq.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.cards.DailyCard
import eg.rafeeq.app.cards.DailyCardArt
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * المقارنة الذهبية اللي طلبها الـmain (2026-12-23)، مقسومة نصّين بعد ملاحظته في ٢٤ ديسمبر:
 * **رقم واحد ما ينفعش يخدم شغلتين**، لأن البوابة اللي بتفشل عشان الريندرر بتتبطّل بعد أسبوع.
 *
 * ١) **الباندز = التصميم.** صفوف الحبر في المرجع وفي ريندر التطبيق: نفس العدد، نفس الترتيب،
 *    وكل باند لازم يتقاطع مع نظيره بنسبة ≥ 80% من ارتفاع أقصرهم. كسر سطر غلط أو بلوك اتحرك
 *    أو سطر اختفى = فشل، من غير أي تسامح بكسلي. الفرق المسموح هنا هو إزاحة أساس السطر بين
 *    محركين نص (كومبوز vs كروم)، وبتتطبع بالأرقام في اللوج مش بتتخفي.
 *
 * ٢) **البكسلات = الرسترة.** سقف واسع ومكتوب مصدره: نفس التصميم مرسوم مرتين في الاستوديو
 *    سجل **متوسط 10.8 لكل قناة و7.48% من البكسلات فرقها > 24** (٢٤ ديسمبر). السقف هنا
 *    `mean ≤ 12` و`share ≤ 10%` — فوق اللي التصميم الواحد بيسجله، عشان البوابة تفشل على
 *    تصميم اتغير مش على ماكينة رسمت. الرقم اللي بيتطبع في اللوج هو اللي يحدد التضييق بعدين.
 *
 * التست بيرسم بنفسه (Paparazzi) وبعدين يقارن في نفس الميثود: مفيش اعتماد على ترتيب لقطة
 * تانية، ومفيش «بيتخطى نفسه» لما الريندرر موجود. من غير `-Ppaparazzi=true` الملف ده أصلاً
 * مش بيتكومبايل (زي باقي لقطات التصميم).
 *
 * المرجع: `src/screenshotTest/resources/golden/daily-card-fees-date-studio.png` — ريندر
 * استوديو **أصلي 1080** من الداشبورد بعد نشر لوك-أب الفوتر (٢٤ ديسمبر ٠٨:٠٨ ص)، لكارت
 * «راجع الرسم» بنفس حقوله بالحرف. تفاصيل مصدره في README جنبه في نفس المجلد.
 */
class DailyCardArtGoldenDiffTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 1080,
            screenHeight = 1080,
            density = Density.XXHIGH,
        ),
    )

    private val shot = "art_golden_check"
    private val snapshots = File("src/test/snapshots/images")
    private val reference = File("src/screenshotTest/resources/golden/daily-card-fees-date-studio.png")

    // حدود البكسلات — الرسترة، مش التصميم. المصدر: قياس ٢٤ ديسمبر (mean 10.8، share 7.48%).
    private val maxMeanAbsolute = 12.0
    private val maxShareOfBigDiffs = 0.10
    private val bigDiff = 24
    // التقاطع الأدنى لكل باند: 80% من ارتفاع أقصر باند.
    private val minBandOverlap = 0.80

    private val feesDate = DailyCard(
        id = "advice-fees-date",
        title = "راجع الرسم",
        body = "رفيق بيكتب تاريخ مراجعة كل رسم. راجعه قبل ما تدفع.",
        kind = "advice",
        palette = "nile",
        source = "https://rafeeq-eg.pages.dev/services/",
        attribution = "نصيحة من رفيق، مش حديث ولا آية",
    )

    @Test
    fun theAppRenderMatchesTheStudioCard() {
        paparazzi.snapshot(shot) {
            RafeeqTheme(theme = "classic") {
                Box(Modifier.fillMaxSize()) {
                    DailyCardArt.CardArt(feesDate, Modifier.fillMaxWidth().aspectRatio(1f))
                }
            }
        }

        val app = awaitSnapshot()
        assertTrue("مرجع الاستوديو مش موجود: ${reference.absolutePath}", reference.exists())
        val studio = ImageIO.read(reference)
        assertEquals(
            "لقطة التطبيق ${app.width}x${app.height} والمرجع ${studio.width}x${studio.height}",
            "${studio.width}x${studio.height}",
            "${app.width}x${app.height}",
        )

        // ١) الباندز: التصميم
        val appBands = bands(app)
        val studioBands = bands(studio)
        assertEquals(
            "عدد بلوكات النص: التطبيق $appBands والمرجع $studioBands",
            studioBands.size,
            appBands.size,
        )
        val shifts = mutableListOf<String>()
        for (i in studioBands.indices) {
            val a = appBands[i]
            val b = studioBands[i]
            val overlap = min(a.last, b.last) - max(a.first, b.first) + 1
            val ratio = overlap.toDouble() / min(a.last - a.first + 1, b.last - b.first + 1)
            shifts += "${a.first - b.first}px"
            assertTrue(
                "الباند ${i + 1} مش في مكانه: التطبيق ${a.first}..${a.last} والمرجع ${b.first}..${b.last}",
                ratio >= minBandOverlap,
            )
        }

        // ٢) البكسلات: الرسترة
        var sum = 0L
        var big = 0L
        var pixels = 0L
        for (y in 0 until studio.height) {
            for (x in 0 until studio.width) {
                val a = app.getRGB(x, y)
                val b = studio.getRGB(x, y)
                val dr = abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF))
                val dg = abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF))
                val db = abs((a and 0xFF) - (b and 0xFF))
                sum += (dr + dg + db).toLong()
                if (dr > bigDiff || dg > bigDiff || db > bigDiff) big++
                pixels++
            }
        }
        val mean = sum.toDouble() / (pixels * 3)
        val share = big.toDouble() / pixels
        println(
            "GOLDEN BANDS ok bands=${studioBands.size} shifts=${shifts.joinToString(",")} | " +
                "GOLDEN PIXELS mean=%.3f (limit %.1f) share>%d=%s (limit %s)".format(
                    mean, maxMeanAbsolute, bigDiff, "%.4f".format(share), maxShareOfBigDiffs,
                ),
        )
        assertTrue("متوسط الفرق $mean أكبر من السقف $maxMeanAbsolute", mean <= maxMeanAbsolute)
        assertTrue("نسبة البكسلات اللي فرقها > $bigDiff هي ${"%.4f".format(share)}، والسقف $maxShareOfBigDiffs", share <= maxShareOfBigDiffs)
    }

    /**
     * صفوف الحبر: البكسلات اللي تلات قنواتها فوق 170 (الحبر الفاتح على الخلفية الغامقة).
     * اللمسة الذهبية (244,185,66) ما بتتحسبش حبر لأن الأزرق عندها 66.
     */
    private fun bands(img: BufferedImage, threshold: Int = 170, minInk: Int = 2, minHeight: Int = 8): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = -1
        for (y in 0 until img.height) {
            var count = 0
            var x = 0
            while (x < img.width) {
                val rgb = img.getRGB(x, y)
                if ((rgb shr 16 and 0xFF) > threshold && (rgb shr 8 and 0xFF) > threshold && (rgb and 0xFF) > threshold) count++
                x += 2
            }
            if (count > minInk && start < 0) start = y
            else if (count <= minInk && start >= 0) {
                if (y - start > minHeight) out += start until y
                start = -1
            }
        }
        if (start >= 0) out += start until img.height
        return out
    }

    /** Paparazzi بيكتب اللقطة جوه الـsnapshot، بس بنستنى الملف شوية احتياطًا. */
    private fun awaitSnapshot(): BufferedImage {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            val file = snapshots.listFiles { f -> f.isFile && f.name.startsWith("${javaClass.name}_$shot") && f.name.endsWith(".png") }
                ?.maxByOrNull { it.lastModified() }
            if (file != null && file.length() > 0) return ImageIO.read(file)
            Thread.sleep(100)
        }
        throw AssertionError("اللقطة مش اتكتبت في ${snapshots.absolutePath}")
    }
}
