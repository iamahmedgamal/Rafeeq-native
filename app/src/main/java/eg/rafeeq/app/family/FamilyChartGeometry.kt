package eg.rafeeq.app.family

/**
 * Shared geometry for Compose charts in بيتك. The Canvas and its labels always use physical LTR order:
 * point zero is leftmost and the last point is rightmost, regardless of the screen's RTL direction.
 */
object FamilyChartGeometry {
    data class Domain(val min: Double, val max: Double) {
        val span: Double get() = max - min
    }

    fun parseReportNumber(raw: String): Double? {
        val mapped = raw.trim().map { char ->
            when (char) {
                in '٠'..'٩' -> ('0'.code + (char - '٠')).toChar()
                in '۰'..'۹' -> ('0'.code + (char - '۰')).toChar()
                else -> char
            }
        }.joinToString("").replace("٫", ".").replace(" ", "")
        val westernGrouping = Regex("^[+-]?\\d{1,3}(,\\d{3})+(\\.\\d+)?$")
        val arabicGrouping = Regex("^[+-]?\\d{1,3}(٬\\d{3})+(\\.\\d+)?$")
        val normalized = when {
            mapped.contains(',') && westernGrouping.matches(mapped) -> mapped.replace(",", "")
            mapped.contains('٬') && arabicGrouping.matches(mapped) -> mapped.replace("٬", "")
            mapped.contains(',') || mapped.contains('٬') -> return null // ambiguous separators are not guessed
            else -> mapped
        }
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun domain(values: List<Double>, minimumSpan: Double, paddingFraction: Double = 0.08): Domain? {
        if (!minimumSpan.isFinite() || minimumSpan < 0.0 || !paddingFraction.isFinite() || paddingFraction < 0.0) return null
        val finite = values.filter { it.isFinite() }
        if (finite.isEmpty()) return null
        val low = finite.minOrNull() ?: return null
        val high = finite.maxOrNull() ?: return null
        val center = (low + high) / 2.0
        val span = maxOf(high - low, minimumSpan)
        if (span <= 0.0 || !span.isFinite()) return null
        val padded = span * paddingFraction
        return Domain(center - span / 2.0 - padded, center + span / 2.0 + padded)
    }

    fun fraction(value: Double, domain: Domain): Float? {
        if (!value.isFinite() || domain.span <= 0.0 || !domain.span.isFinite()) return null
        val result = ((value - domain.min) / domain.span).toFloat()
        return result.takeIf { it.isFinite() }
    }

    fun xFraction(index: Int, count: Int): Float = when {
        count <= 1 -> 0.5f
        else -> index.coerceIn(0, count - 1).toFloat() / (count - 1).toFloat()
    }
}

