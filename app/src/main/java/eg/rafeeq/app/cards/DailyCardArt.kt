package eg.rafeeq.app.cards

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.Alexandria
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * بطاقة اليوم كصورة تصميم جوه التطبيق (أحمد، 2026-12-23): «الكارت نفسه اللي هيتعمل له
 * يطلع صورة يبقى ظاهر جوه الأبليكيشن عشان الشخص يبقى عارف شكل الديزاين عامل ازاي، مش
 * بس كلام مكتوب». النيتف كان بيرسم النص كلام عادي، والويب كان بيرسم الـPNG.
 *
 * الرسم هنا مرآة لريندرر الاستوديو (`studioCardImage.js` + `cardLayout.js` في الويب):
 * نفس التدرّج والألوان والهوامش وقاعدة ملء المساحة (fit-to-fill) ونفس كسر العنوان
 * المتوازن. المصدر واحد: حقول الكارت المنشورة في `settings/cardTemplates`. مفيش صورة
 * بتتحمّل من الشبكة، ومفيش مكتبة تحميل صور، والكارت شغال أوفلاين.
 *
 * الكارت القرآني (kind = devotional) بيرسم بالخط القرآني المرفق (Amiri Quran) لأن
 * Alexandria ناقصها علامات الوقف والسكون الصغيرة، والآية بالرسم العثماني كانت بتطلع
 * مربعات فاضية — نفس السبب اللي خلّى الاستوديو يستخدم الخط القرآني لبطاقات الآيات بس.
 */
object DailyCardArt {

    // ثوابت الريندرر — أرقام التصميم الأصلية على كانفس ١٠٨٠، منسوخة من cardLayout.js.
    const val DESIGN = 1080f
    const val TEXT_TOP = 88f
    const val FOOTER_RESERVE = 170f
    const val TEXT_FILL = .78f
    const val MAX_TYPE_FILL = 2.4f
    const val TITLE_MAX = 62f
    const val BODY_MAX = 44f
    const val DEVOTIONAL_BODY_MAX = 86f
    const val LINE_HEIGHT = 1.58f
    const val TITLE_GAP = 24f
    const val MARGIN_RATIO = .12f

    /** ألوان التصنيف — نفس جدول `kindColors` في الاستوديو: بداية، نهاية، حبر، لمسة. */
    private data class Palette(val start: Color, val end: Color, val ink: Color, val accent: Color)

    private val DEVOTIONAL = Palette(Color(0xFF092E2D), Color(0xFF176457), Color(0xFFFFF9E9), Color(0xFFD9BC7F))
    // The light palettes, for the dark theme (main, 25 Dec, from the 48-shot review): an art drawn in #F9FCF9 inside
    // a night card was a white block punched into a dark screen - it read as a piece of the light theme left behind.
    // Same identity, same accent family, stepped for a dark surface, and the ink moves with them. DEVOTIONAL is
    // already dark and is not listed.
    private val DARK_INFORMATION = Palette(Color(0xFF0B2A26), Color(0xFF145246), Color(0xFFEAF6F1), Color(0xFF5EEAD4))
    private val DARK_PRODUCT = Palette(Color(0xFF10251F), Color(0xFF1B4034), Color(0xFFE8F3EC), Color(0xFF86C7A8))
    private val DARK_FAMILY = Palette(Color(0xFF2A2113), Color(0xFF4A3820), Color(0xFFF6ECDA), Color(0xFFD8B27A))
    private val INFORMATION = Palette(Color(0xFFF9FCF9), Color(0xFFD4ECE1), Color(0xFF123F46), Color(0xFF168B78))
    private val FAMILY = Palette(Color(0xFFFFF9EB), Color(0xFFEDDCC2), Color(0xFF263D37), Color(0xFF85613D))
    private val COMMUNITY = Palette(Color(0xFF183A45), Color(0xFF27576A), Color(0xFFF5FBFA), Color(0xFFA9E1D0))
    private val PRODUCT = Palette(Color(0xFFF8FBF7), Color(0xFFE1EFE6), Color(0xFF123F46), Color(0xFF4B7965))
    private val PROMO = Palette(Color(0xFF0B2529), Color(0xFF095D53), Color(0xFFF7F8F4), Color(0xFFF4B942))

    private val Quran = FontFamily(Font(R.font.amiri_quran, FontWeight.Normal), Font(R.font.amiri_quran, FontWeight.Bold))

    /** تصنيف الكارت زي ما الاستوديو بيفهمه: devotional | information | family | community | product | promo. */
    fun studioKind(card: DailyCard): String = when (card.kind) {
        "devotional" -> "devotional"
        // The studio mapping for a dua stays "information" - DailyCardArtLayoutTest pins it, and the studio's own
        // kind list has no dua. What a dua is DRAWN with is decided in drawArt from the card's kind, because the
        // information look (light #F9FCF9, the one non-centered block) made a dua's text sit on the left edge while
        // its own rule and mark sat on the right, and made it a white sheet in dark4.
        "dua" -> "information"
        // A hadith is drawn like a dua: a sourced religious text, not a one-line tip. Without this
        // branch it fell through to "information", the look reserved for the non-centered block.
        "hadith" -> "information"
        "advice", "promo" -> "promo"
        "information", "family", "community", "product" -> card.kind
        else -> if (card.source.startsWith("https://quran.com/")) "devotional" else "information"
    }

    private fun paletteOf(kind: String): Palette = when (kind) {
        "devotional" -> DEVOTIONAL
        "family" -> FAMILY
        "community" -> COMMUNITY
        "product" -> PRODUCT
        "promo" -> PROMO
        else -> INFORMATION
    }

    /** بطاقة الآيات عنوانها فاضي (الآية هي النص)، والكارت اللي عنوانه هو نصه ما بيتكررش. */
    private fun titleOf(card: DailyCard, kind: String): String {
        if (kind == "devotional") return ""
        return if (card.title.trim() == card.body.trim()) "" else card.title
    }

    /** سطر المصدر: نص المصدر المنشور لو موجود، وإلا قاعدة التطبيق في DailyCardLabel. */
    fun footerOf(card: DailyCard): String =
        card.attribution?.takeIf { it.isNotBlank() } ?: DailyCardLabel.attribution(card)

    // ── التخطيط (pure، بيتجرّب من غير ريندرر) ─────────────────────────────────────────────

    data class Block(val lines: List<String>, val sizePx: Float, val height: Float)

    data class Layout(val title: Block?, val body: Block, val top: Float, val gap: Float) {
        val titleHeight: Float get() = title?.height ?: 0f
        val totalHeight: Float get() = titleHeight + gap + body.height
    }

    /** مساحة النص وهدف ملئها، زي `cardTextBox` في cardLayout.js. */
    fun textBox(): Pair<Float, Float> {
        val available = DESIGN - TEXT_TOP - FOOTER_RESERVE
        return available to (available * TEXT_FILL).roundToInt().toFloat()
    }

    fun width(): Float = DESIGN - 2 * (DESIGN * MARGIN_RATIO)

    /** greedy wrap: يملأ السطر لآخره. نفس `linesAtWidth` في cardLayout.js. */
    fun greedyLines(measure: (String) -> Float, text: String, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        for (paragraph in text.split('\n')) {
            val words = words(paragraph)
            if (words.isEmpty()) continue
            var line = ""
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (line.isNotEmpty() && measure(candidate) > maxWidth) {
                    lines += line
                    line = word
                } else line = candidate
            }
            if (line.isNotEmpty()) lines += line
        }
        return lines
    }

    /**
     * كسر العنوان المتوازن (قرار الـmain، ٢٠ ديسمبر): لما الكسر الجشع يطلع عيب — آخر سطر
     * كلمة واحدة، أو سطر أقصر من تلت أطول سطر — بنختار التوزيع اللي أطول سطر فيه أقصر
     * بنفس عدد الأسطر. كسر سليم ما بنلمسوش. نفس `balancedLines` في cardLayout.js.
     */
    fun balancedLines(measure: (String) -> Float, text: String, maxWidth: Float, ratio: Float = 1f / 3f): List<String> {
        val out = mutableListOf<String>()
        for (paragraph in text.split('\n')) {
            val words = words(paragraph)
            if (words.isEmpty()) continue
            out += balanceParagraph(measure, words, maxWidth, ratio)
        }
        return out
    }

    private fun words(text: String): List<String> = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    private fun dangling(lines: List<String>): Boolean = lines.size > 1 && words(lines.last()).size == 1

    private fun shortLine(measure: (String) -> Float, lines: List<String>, ratio: Float): Boolean {
        val longest = lines.maxOfOrNull { measure(it) } ?: 0f
        return lines.any { measure(it) < ratio * longest }
    }

    private fun linesAt(measure: (String) -> Float, words: List<String>, limit: Float): List<String> {
        val lines = mutableListOf<String>()
        var line = ""
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && measure(candidate) > limit) {
                lines += line
                line = word
            } else line = candidate
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }

    private fun narrowestForCount(measure: (String) -> Float, words: List<String>, count: Int, maxWidth: Float): Float {
        var low = words.maxOfOrNull { measure(it) } ?: 0f
        var high = maxWidth
        var step = 0
        while (step < 24 && high - low > 0.25f) {
            val mid = (low + high) / 2f
            if (linesAt(measure, words, mid).size <= count) high = mid else low = mid
            step++
        }
        return high
    }

    private fun balanceParagraph(measure: (String) -> Float, words: List<String>, maxWidth: Float, ratio: Float): List<String> {
        val greedy = linesAt(measure, words, maxWidth)
        if (greedy.size < 2 || (!dangling(greedy) && !shortLine(measure, greedy, ratio))) return greedy
        var count = greedy.size
        while (count <= words.size) {
            val lines = linesAt(measure, words, narrowestForCount(measure, words, count, maxWidth))
            if (lines.size == count && !dangling(lines) && !shortLine(measure, lines, ratio)) return lines
            count++
        }
        return greedy
    }

    /** block(): يصغّر الخط خطوتين لحد ما النص يدخل في المساحة. نفس `block` في الاستوديو. */
    fun block(
        measureAt: (String, Float) -> Float,
        text: String,
        width: Float,
        height: Float,
        maxSize: Float,
        balanced: Boolean,
    ): Block? {
        if (text.isBlank() || maxSize <= 0f) return null
        var size = maxSize
        var last: Block? = null
        while (size >= 18f) {
            val measure: (String) -> Float = { measureAt(it, size) }
            val lines = if (balanced) balancedLines(measure, text, width) else greedyLines(measure, text, width)
            val block = Block(lines, size, lines.size * size * LINE_HEIGHT)
            if (block.height <= height) return block
            last = block
            size -= 2f
        }
        return last
    }

    /** التخطيط الكامل — نفس ترتيب `generateStudioCardPng` سطر بسطر، بقياسين للوزنين. */
    fun layoutWith(
        titleMeasureAt: (String, Float) -> Float,
        bodyMeasureAt: (String, Float) -> Float,
        card: DailyCard,
    ): Layout {
        val kind = studioKind(card)
        val devotional = kind == "devotional"
        val title = titleOf(card, kind)
        val (available, target) = textBox()
        val width = width()
        val titleMax = if (devotional) 0f else TITLE_MAX
        val bodyMax = if (devotional) DEVOTIONAL_BODY_MAX else BODY_MAX

        val naturalTitle = if (title.isNotEmpty()) block(titleMeasureAt, title, width, target, titleMax, true) else null
        val naturalGap = if (naturalTitle != null) TITLE_GAP else 0f
        val naturalBody = block(
            bodyMeasureAt, card.body, width,
            target - (naturalTitle?.height ?: 0f) - naturalGap,
            bodyMax, false,
        ) ?: Block(listOf(card.body), bodyMax, bodyMax * LINE_HEIGHT)
        val natural = (naturalTitle?.height ?: 0f) + naturalGap + naturalBody.height
        val fill = min(MAX_TYPE_FILL, max(1f, target / max(1f, natural)))

        val heading = if (title.isNotEmpty()) {
            block(
                titleMeasureAt, title, width,
                (target * .5f).roundToInt().toFloat(),
                (titleMax * fill).roundToInt().toFloat(),
                true,
            )
        } else null
        val gap = if (heading != null) TITLE_GAP else 0f
        val body = block(
            bodyMeasureAt, card.body, width,
            target - (heading?.height ?: 0f) - gap,
            (bodyMax * fill).roundToInt().toFloat(), false,
        ) ?: naturalBody

        val height = (heading?.height ?: 0f) + gap + body.height
        val top = TEXT_TOP + max(0f, (available - height) / 2f).roundToInt()
        return Layout(heading, body, top, gap)
    }

    // ── الرسم ──────────────────────────────────────────────────────────────────────────────

    @Composable
    fun CardArt(card: DailyCard, modifier: Modifier = Modifier) {
        val logo = painterResource(R.drawable.ic_rafeeq_logo)
        // كل الحساب بوحدات التصميم (١٠٨٠): كثافة ١ وfontScale ١ معناها إن الـsp = البكسل =
        // وحدة التصميم، والرسم نفسه بيتكبّر بـscale على مقاس الكارت. كده إعداد خط المستخدم
        // ما بيكسرش التصميم، والقياس والرسم بيتكلموا نفس الوحدة.
        CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 1f)) {
            // الـmeasurer لازم يتولد **جوه** الـprovider: `rememberTextMeasurer` بياخد الكثافة
            // من الـcomposition وقت الإنشاء. لما كان بره، كان بيقيس بكثافة الجهاز (٢.٥ مثلًا)
            // والـstyleFor بيقسّم على ١، فالنص كان بيتقاس/يترسم ٢.٥× والمسافة بين السطور
            // محسوبة بالحجم التصميمي — سطور راكبة فوق بعض وطالعة بره الكارت (عيب b6-5).
            val measurer = rememberTextMeasurer(cacheSize = 64)
            val dark = eg.rafeeq.app.ui.theme.LocalIsDark.current
            Canvas(modifier) {
                val s = size.minDimension / DESIGN
                scale(s, s, pivot = Offset.Zero) {
                    drawArt(card, measurer, logo, density = 1f, dark = dark)
                }
            }
        }
    }

    private fun DrawScope.drawArt(card: DailyCard, measurer: TextMeasurer, logo: Painter, density: Float, dark: Boolean = false) {
        val kind = studioKind(card)
        val devotional = kind == "devotional"
        // A dua takes the devotional card's calm dark palette and its centering, but keeps its title and its own
        // font: an ayah is the text and has no title, a dua is named and quoted.
        val isDua = card.kind == "dua"
        val palette = if (isDua) DEVOTIONAL else paletteOf(kind).let { base ->
            if (!dark) base else when (base) {
                INFORMATION -> DARK_INFORMATION
                PRODUCT -> DARK_PRODUCT
                FAMILY -> DARK_FAMILY
                else -> base
            }
        }
        val w = DESIGN
        val h = DESIGN
        val margin = w * MARGIN_RATIO
        val centered = devotional || isDua || kind == "family" || kind == "promo"
        val family = if (devotional) Quran else Alexandria

        drawRect(
            brush = Brush.linearGradient(listOf(palette.start, palette.end), Offset.Zero, Offset(w, h)),
            size = Size(w, h),
        )

        // زخرفة التصنيف — نفس أشكال الاستوديو.
        if (devotional) {
            drawRect(palette.accent, Offset(36f, 36f), Size(w - 72f, h - 72f), alpha = .32f, style = Stroke(2f))
            drawRect(palette.accent, Offset(47f, 47f), Size(w - 94f, h - 94f), alpha = .32f, style = Stroke(2f))
            for (x in listOf(95f, w - 95f)) {
                for (y in listOf(95f, h - 95f)) {
                    translate(x, y) {
                        for (quarter in 1..2) {
                            rotate(45f * quarter, pivot = Offset.Zero) {
                                drawRect(palette.accent, Offset(-22f, -22f), Size(44f, 44f), alpha = .32f, style = Stroke(2f))
                            }
                        }
                    }
                }
            }
        } else {
            when (kind) {
                "information" -> drawRect(palette.accent, Offset(w - 60f, 64f), Size(10f, h - 164f))
                "family" -> drawRect(palette.accent, Offset(42f, 42f), Size(w - 84f, h - 84f), style = Stroke(2f))
                "product" -> drawRect(palette.accent, Offset(60f, 60f), Size(w - 120f, h - 180f), style = Stroke(2f))
                "promo" -> drawRect(palette.accent, Offset(w * .38f, 63f), Size(w * .24f, 7f))
                "community" -> {
                    drawRect(palette.accent, Offset(54f, 52f), Size(92f, 6f))
                    drawRect(palette.accent, Offset(54f, 69f), Size(54f, 6f))
                }
            }
        }

        val titleWeight = FontWeight.Bold
        val bodyWeight = if (devotional) FontWeight.Bold else FontWeight.Medium
        val measureAt: (String, Float, FontWeight) -> Float = { text, sizePx, weight ->
            measurer.measure(
                AnnotatedString(text),
                style = styleFor(sizePx, weight, family, palette.ink, density),
                softWrap = false,
                maxLines = 1,
            ).size.width.toFloat()
        }
        val titleMeasure: (String, Float) -> Float = { text, sizePx -> measureAt(text, sizePx, titleWeight) }
        val bodyMeasure: (String, Float) -> Float = { text, sizePx -> measureAt(text, sizePx, bodyWeight) }

        val plan = layoutWith(titleMeasure, bodyMeasure, card)
        val x = if (centered) w / 2f else margin
        val titleStyle = plan.title?.let { styleFor(it.sizePx, titleWeight, family, palette.ink, density) }
        val bodyStyle = styleFor(plan.body.sizePx, bodyWeight, family, palette.ink, density)
        val titleLayouts = plan.title?.lines?.map {
            measurer.measure(AnnotatedString(it), titleStyle!!, softWrap = false, maxLines = 1)
        } ?: emptyList()
        val bodyLayouts = plan.body.lines.map {
            measurer.measure(AnnotatedString(it), bodyStyle, softWrap = false, maxLines = 1)
        }

        // المواضع حرفيًا زي الاستوديو: أعلى البلوك من cardTextTop، والسطر بيتنزل بمسافة
        // size × 1.58. أي فرق حقيقي هيبقى من مقاييس محرك النص في كومبوز، والاختبار الذهبي
        // (DailyCardArtGoldenDiffTest) هو اللي بيقيسه برقم.
        val titlePitch = (plan.title?.sizePx ?: 0f) * LINE_HEIGHT
        val bodyPitch = plan.body.sizePx * LINE_HEIGHT
        val top = plan.top

        titleLayouts.forEachIndexed { index, layout ->
            val left = if (centered) x - layout.size.width / 2f else x
            drawText(layout, topLeft = Offset(left, top + index * titlePitch))
        }
        val bodyTop = top + plan.titleHeight + plan.gap
        bodyLayouts.forEachIndexed { index, layout ->
            val left = if (centered) x - layout.size.width / 2f else x
            drawText(layout, topLeft = Offset(left, bodyTop + index * bodyPitch))
        }

        // سطر المصدر، الخط الفاصل، اللوجو، واسم رفيق — نفس مواضع الاستوديو.
        val footer = footerOf(card)
        if (footer.isNotBlank()) {
            val style = styleFor(22f, FontWeight.Medium, Alexandria, palette.ink, density)
            val measured = measurer.measure(AnnotatedString(footer), style, softWrap = false, maxLines = 1)
            val left = if (centered) x - measured.size.width / 2f else x
            drawText(measured, topLeft = Offset(left, h - 134f - measured.size.height))
        }
        drawLine(palette.accent, Offset(margin, h - 105f), Offset(w - margin, h - 105f), strokeWidth = 2f, alpha = .48f)
        // اللوك-أب زي الاستوديو: العلامة الأول، بعدها فاصل، وبعدها الاسمين مع بعض على
        // ناحية واحدة. الفاصل بيفصل العلامة عن الاسمين، مش العربي عن اللاتيني، فالعين
        // بتقرا: علامة، فاصل، اسم — بنفس الترتيب في أي لغة.
        val markLeft = w - margin - 42f
        translate(markLeft, h - 87f) {
            // `Painter.draw` هو member-extension جوه Painter (DrawScope هو الـreceiver التاني)،
            // فمينفعش يتندّه كـ`logo.draw(...)`: لازم الـdispatch يكون هو الـ`this`، وده اللي
            // `with` بتعمله. اتأكدت بالكومبايلر: `logo.draw(...)` = unresolved reference.
            with(logo) { draw(size = Size(42f, 42f)) }
        }
        drawLine(palette.accent, Offset(markLeft - 14f, h - 78f), Offset(markLeft - 14f, h - 54f), strokeWidth = 2f, alpha = .48f)
        val brand = styleFor(24f, FontWeight.Bold, Alexandria, palette.ink, density)
        val brandText = measurer.measure(AnnotatedString("رفيق Rafeeq"), brand, softWrap = false, maxLines = 1)
        drawText(
            brandText,
            topLeft = Offset(markLeft - 26f - brandText.size.width, h - 66f - brandText.size.height / 2f),
        )
    }

    private fun styleFor(sizePx: Float, weight: FontWeight, family: FontFamily, ink: Color, density: Float): TextStyle =
        TextStyle(color = ink, fontFamily = family, fontWeight = weight, fontSize = (sizePx / density).sp)
}
