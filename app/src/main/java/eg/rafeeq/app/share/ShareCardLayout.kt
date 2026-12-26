package eg.rafeeq.app.share

/** Pure bounded geometry, shared by real renderer and unit tests. All units are bitmap px. */
object ShareCardLayout {
    const val WIDTH = 1080
    const val MAX_HEIGHT = 4800
    const val PAD = 72
    const val ROW_PAD = 30
    const val GAP = 24
    const val NUMBER_WIDTH = 84
    const val CONTENT_WIDTH = WIDTH - PAD * 2 - ROW_PAD * 2

    data class Columns(val labelX: Int, val labelWidth: Int, val valueX: Int, val valueWidth: Int)

    /**
     * Values always receive a bounded column; even a long measured value wraps instead of squeezing the label
     * below zero or painting outside the card. Arabic/English mirror the geometry, not the words.
     */
    fun columns(measuredValueWidth: Float, hasValue: Boolean, numbered: Boolean, english: Boolean): Columns {
        val valueW = when {
            !hasValue -> 0
            numbered -> NUMBER_WIDTH
            else -> measuredValueWidth.toInt().coerceIn(148, (CONTENT_WIDTH * .43f).toInt())
        }
        val labelW = CONTENT_WIDTH - valueW - if (hasValue) GAP else 0
        val labelStarts = !numbered
        val labelLeft = if (english) labelStarts else !labelStarts
        return if (!hasValue || labelLeft) Columns(PAD + ROW_PAD, labelW,
            PAD + ROW_PAD + labelW + if (hasValue) GAP else 0, valueW)
        else Columns(PAD + ROW_PAD + valueW + GAP, labelW, PAD + ROW_PAD, valueW)
    }

    fun rowHeight(labelHeight: Int, valueHeight: Int): Int = maxOf(78, maxOf(labelHeight, valueHeight) + 38)
    fun renderableHeight(height: Int): Boolean = height in 300..MAX_HEIGHT
}
