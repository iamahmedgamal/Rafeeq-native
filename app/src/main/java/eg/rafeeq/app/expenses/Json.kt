package eg.rafeeq.app.expenses

/**
 * A small JSON reader/writer for the shapes the legacy app keeps in localStorage
 * (expense rows, vault journals, the wird resume). It exists so the pure logic can be
 * tested with kotlinc alone; if the foundation kit ships a JSON facility this is the
 * single place to swap.
 */
object Json {
    fun parse(text: String?): Any? = Reader(text ?: "").let {
        val value = it.readValue(0)
        it.skipSpace()
        value
    }

    /** Unlike the legacy tolerant reader, this requires a complete JSON document.
     * Use for stored documents that are about to be replaced, so damage is not mistaken for an empty list. */
    fun parseComplete(text: String): Any? = Reader(text, true).let {
        val value = it.readValue(0)
        it.skipSpace()
        it.requireEnd()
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
            // NaN/Infinity are not JSON: writing them verbatim corrupts the whole
            // stored document. A huge integral double must not saturate toLong().
            is Double -> out.append(when {
                !value.isFinite() -> "null"
                value == Math.floor(value) && Math.abs(value) < 1e15 -> value.toLong().toString()
                else -> value.toString()
            })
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

    private class Reader(private val text: String, private val strict: Boolean = false) {
        private var i = 0

        fun skipSpace() {
            while (i < text.length && text[i].isWhitespace()) i++
        }

        fun requireEnd() { require(i == text.length) { "trailing JSON data" } }
        private fun malformed(): Nothing = throw IllegalArgumentException("incomplete JSON")

        fun readValue(depth: Int): Any? {
            // Stored text is not trusted input: "[[[[…" must fail as data, not as a
            // StackOverflowError that takes the screen down with it.
            if (depth > 100) throw IllegalArgumentException("json nested too deep")
            skipSpace()
            if (i >= text.length) { if (strict) malformed(); return null }
            return when (text[i]) {
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                '"' -> readString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> readNumber()
            }
        }

        private fun expect(word: String) {
            if (text.startsWith(word, i)) i += word.length else if (strict) malformed() else i = text.length
        }

        private fun readObject(depth: Int): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            i++ // {
            skipSpace()
            if (i < text.length && text[i] == '}') { i++; return out }
            while (i < text.length) {
                skipSpace()
                if (i >= text.length || text[i] != '"') break
                val key = readString()
                skipSpace()
                if (i < text.length && text[i] == ':') i++ else if (strict) malformed()
                if (strict && out.containsKey(key)) malformed()
                out[key] = readValue(depth + 1)
                skipSpace()
                if (i < text.length && text[i] == ',') { i++; continue }
                if (i < text.length && text[i] == '}') { i++; return out }
                break
            }
            if (strict) malformed()
            return out
        }

        private fun readArray(depth: Int): List<Any?> {
            val out = ArrayList<Any?>()
            i++ // [
            skipSpace()
            if (i < text.length && text[i] == ']') { i++; return out }
            while (i < text.length) {
                out.add(readValue(depth + 1))
                skipSpace()
                if (i < text.length && text[i] == ',') { i++; continue }
                if (i < text.length && text[i] == ']') { i++; return out }
                break
            }
            if (strict) malformed()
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
                        if (i >= text.length) { if (strict) malformed(); break }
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
                                // A bad \u escape is corrupt data, not a crash.
                                if (strict && (hex.length != 4 || hex.toIntOrNull(16) == null)) malformed()
                                sb.append((hex.toIntOrNull(16) ?: 0xFFFD).toChar())
                            }
                            else -> { if (strict) malformed(); sb.append(esc) }
                        }
                    }
                    else -> { if (strict && ch < ' ') malformed(); sb.append(ch) }
                }
            }
            if (strict) malformed()
            return sb.toString()
        }

        private fun readNumber(): Double? {
            val start = i
            if (i < text.length && (text[i] == '-' || text[i] == '+')) i++
            while (i < text.length && (text[i].isDigit() || text[i] == '.' || text[i] == 'e' || text[i] == 'E' || text[i] == '-' || text[i] == '+')) i++
            val number = text.substring(start, i)
            if (strict && !Regex("""-?(0|[1-9][0-9]*)(\.[0-9]+)?([eE][+-]?[0-9]+)?""").matches(number)) malformed()
            return number.toDoubleOrNull()
        }
    }
}
