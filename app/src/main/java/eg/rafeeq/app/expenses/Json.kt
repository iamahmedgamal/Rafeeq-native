package eg.rafeeq.app.expenses

/**
 * A small JSON reader/writer for the shapes the legacy app keeps in localStorage
 * (expense rows, vault journals, the wird resume). It exists so the pure logic can be
 * tested with kotlinc alone; if the foundation kit ships a JSON facility this is the
 * single place to swap.
 */
object Json {
    fun parse(text: String?): Any? = Reader(text ?: "").let {
        val value = it.readValue()
        it.skipSpace()
        value
    }

    fun obj(vararg pairs: Pair<String, Any?>): Map<String, Any?> = linkedMapOf(*pairs)

    @Suppress("UNCHECKED_CAST")
    fun asObject(value: Any?): Map<String, Any?>? = value as? Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    fun asArray(value: Any?): List<Any?>? = value as? List<Any?>

    fun string(value: Any?): String? = value as? String
    fun number(value: Any?): Double? = (value as? Number)?.toDouble()
    fun bool(value: Any?): Boolean? = value as? Boolean

    fun write(value: Any?): String = buildString { writeValue(value, this) }

    private fun writeValue(value: Any?, out: StringBuilder) {
        when (value) {
            null -> out.append("null")
            is String -> out.append('"').append(escape(value)).append('"')
            is Boolean -> out.append(value)
            is Int -> out.append(value)
            is Long -> out.append(value)
            is Double -> out.append(if (value == Math.floor(value) && !value.isInfinite()) value.toLong().toString() else value.toString())
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) out.append(',')
                    first = false
                    out.append('"').append(escape(k.toString())).append('"').append(':')
                    writeValue(v, out)
                }
                out.append('}')
            }
            is List<*> -> {
                out.append('[')
                value.forEachIndexed { i, v ->
                    if (i > 0) out.append(',')
                    writeValue(v, out)
                }
                out.append(']')
            }
            else -> out.append('"').append(escape(value.toString())).append('"')
        }
    }

    private fun escape(text: String): String = buildString {
        for (ch in text) when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch < ' ') append(String.format("\\u%04x", ch.code)) else append(ch)
        }
    }

    private class Reader(private val text: String) {
        private var i = 0

        fun skipSpace() {
            while (i < text.length && text[i].isWhitespace()) i++
        }

        fun readValue(): Any? {
            skipSpace()
            if (i >= text.length) return null
            return when (text[i]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> readNumber()
            }
        }

        private fun expect(word: String) {
            if (text.startsWith(word, i)) i += word.length else i = text.length
        }

        private fun readObject(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            i++ // {
            skipSpace()
            if (i < text.length && text[i] == '}') { i++; return out }
            while (i < text.length) {
                skipSpace()
                if (i >= text.length || text[i] != '"') break
                val key = readString()
                skipSpace()
                if (i < text.length && text[i] == ':') i++
                out[key] = readValue()
                skipSpace()
                if (i < text.length && text[i] == ',') { i++; continue }
                if (i < text.length && text[i] == '}') { i++; break }
                break
            }
            return out
        }

        private fun readArray(): List<Any?> {
            val out = ArrayList<Any?>()
            i++ // [
            skipSpace()
            if (i < text.length && text[i] == ']') { i++; return out }
            while (i < text.length) {
                out.add(readValue())
                skipSpace()
                if (i < text.length && text[i] == ',') { i++; continue }
                if (i < text.length && text[i] == ']') { i++; break }
                break
            }
            return out
        }

        private fun readString(): String {
            val sb = StringBuilder()
            i++ // opening quote
            while (i < text.length) {
                val ch = text[i++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= text.length) break
                        when (val esc = text[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = text.substring(i, minOf(i + 4, text.length))
                                i += hex.length
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun readNumber(): Double? {
            val start = i
            if (i < text.length && (text[i] == '-' || text[i] == '+')) i++
            while (i < text.length && (text[i].isDigit() || text[i] == '.' || text[i] == 'e' || text[i] == 'E' || text[i] == '-' || text[i] == '+')) i++
            return text.substring(start, i).toDoubleOrNull()
        }
    }
}
