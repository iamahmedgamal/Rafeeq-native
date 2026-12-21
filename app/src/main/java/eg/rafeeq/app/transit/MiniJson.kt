package eg.rafeeq.app.transit

/**
 * Minimal JSON parser producing the value shapes the live-seats parsers
 * already assume (see LiveSeats.kt: "MiniJson values:
 * Map/List/Double/String/Boolean"): objects -> Map<String, Any?>,
 * arrays -> List<Any?>, numbers -> Double, strings -> String,
 * true/false -> Boolean, null -> null.
 *
 * TransitLiveWiring imports this; no implementation existed anywhere in
 * the tree, so the branch could not compile. Malformed input returns
 * null (callers treat null as "no data", never as an invented value).
 */
object MiniJson {

    fun parse(text: String): Any? {
        val p = Parser(text)
        return try {
            p.skipWs()
            val v = p.value()
            p.skipWs()
            if (p.atEnd()) v else null
        } catch (e: Exception) {
            null
        }
    }


    /** Serialises Map/List/String/Number/Boolean/null (and nested) to JSON text. */
    fun write(value: Any?): String {
        val sb = StringBuilder()
        writeInto(sb, value)
        return sb.toString()
    }

    private fun writeInto(sb: StringBuilder, value: Any?) {
        when (value) {
            null -> sb.append("null")
            is String -> writeString(sb, value)
            is Boolean -> sb.append(if (value) "true" else "false")
            is Number -> {
                val d = value.toDouble()
                if (d.isNaN() || d.isInfinite()) sb.append("null")
                else if (d == d.toLong().toDouble()) sb.append(d.toLong().toString())
                else sb.append(d.toString())
            }
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) sb.append(',')
                    first = false
                    writeString(sb, k.toString())
                    sb.append(':')
                    writeInto(sb, v)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var first = true
                for (v in value) {
                    if (!first) sb.append(',')
                    first = false
                    writeInto(sb, v)
                }
                sb.append(']')
            }
            is Array<*> -> writeInto(sb, value.toList())
            else -> writeString(sb, value.toString())
        }
    }

    private fun writeString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }

    private const val MAX_DEPTH = 64

    private class Parser(private val s: String) {
        private var i = 0
        private var depth = 0
        fun atEnd(): Boolean = i >= s.length
        fun skipWs() { while (i < s.length && s[i].isWhitespace()) i++ }

        fun value(): Any? {
            if (i >= s.length) throw IllegalArgumentException("eof")
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> num()
            }
        }

        private fun lit(word: String, v: Any?): Any? {
            if (!s.startsWith(word, i)) throw IllegalArgumentException("bad literal")
            i += word.length
            return v
        }

        private fun obj(): Map<String, Any?> {
            if (++depth > MAX_DEPTH) throw IllegalArgumentException("max depth")
            try {
            i++ // {
            val out = LinkedHashMap<String, Any?>()
            skipWs()
            if (i < s.length && s[i] == '}') { i++; return out }
            while (true) {
                skipWs()
                val key = str()
                skipWs()
                expect(':')
                skipWs()
                out[key] = value()
                skipWs()
                if (i < s.length && s[i] == ',') { i++; continue }
                expect('}')
                return out
            }
            } finally { depth-- }
        }

        private fun arr(): List<Any?> {
            if (++depth > MAX_DEPTH) throw IllegalArgumentException("max depth")
            try {
            i++ // [
            val out = ArrayList<Any?>()
            skipWs()
            if (i < s.length && s[i] == ']') { i++; return out }
            while (true) {
                skipWs()
                out.add(value())
                skipWs()
                if (i < s.length && s[i] == ',') { i++; continue }
                expect(']')
                return out
            }
            } finally { depth-- }
        }

        private fun str(): String {
            expect('"')
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) throw IllegalArgumentException("bad escape")
                        when (val e = s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) throw IllegalArgumentException("bad \\u")
                                sb.append(s.substring(i, i + 4).toInt(16).toChar())
                                i += 4
                            }
                            else -> throw IllegalArgumentException("bad escape $e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("unterminated string")
        }

        private fun num(): Double {
            val start = i
            if (i < s.length && s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            if (start == i) throw IllegalArgumentException("bad value")
            return s.substring(start, i).toDouble()
        }

        private fun expect(c: Char) {
            if (i >= s.length || s[i] != c) throw IllegalArgumentException("expected $c")
            i++
        }
    }
}
