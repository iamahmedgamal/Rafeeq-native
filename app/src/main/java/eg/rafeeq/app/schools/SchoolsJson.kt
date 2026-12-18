package eg.rafeeq.app.schools

/**
 * Small JSON reader/writer for the schools cache payload. Lane F keeps its own copy on purpose:
 * the cache shape is `{ "items": [ {..}, .. ], "syncedAt": "..." }` and lane F must not depend on
 * another lane's utility to read it back.
 */
object SchoolsJson {

    fun parse(text: String?): Any? = runCatching { Reader(text ?: "").readValue() }.getOrNull()

    @Suppress("UNCHECKED_CAST")
    fun asObject(value: Any?): Map<String, Any?>? = value as? Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    fun asArray(value: Any?): List<Any?>? = value as? List<Any?>

    fun write(value: Any?): String = buildString { writeValue(value, this) }

    private fun writeValue(value: Any?, out: StringBuilder) {
        when (value) {
            null -> out.append("null")
            is Boolean -> out.append(if (value) "true" else "false")
            is Number -> out.append(if (value.toDouble() == Math.floor(value.toDouble()) && !value.toString().contains('.')) value.toLong().toString() else value.toString())
            is String -> writeString(value, out)
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) out.append(',')
                    first = false
                    writeString(k.toString(), out)
                    out.append(':')
                    writeValue(v, out)
                }
                out.append('}')
            }
            is List<*> -> {
                out.append('[')
                value.forEachIndexed { index, item ->
                    if (index > 0) out.append(',')
                    writeValue(item, out)
                }
                out.append(']')
            }
            else -> writeString(value.toString(), out)
        }
    }

    private fun writeString(text: String, out: StringBuilder) {
        out.append('"')
        for (ch in text) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch < ' ') out.append("\\u%04x".format(ch.code)) else out.append(ch)
            }
        }
        out.append('"')
    }

    private class Reader(private val text: String) {
        private var index = 0

        fun readValue(): Any? {
            skipSpace()
            if (index >= text.length) return null
            return when (val ch = text[index]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readWord("true", true)
                'f' -> readWord("false", false)
                'n' -> readWord("null", null)
                else -> if (ch == '-' || ch.isDigit()) readNumber() else error("unexpected '$ch' at $index")
            }
        }

        private fun readWord(word: String, value: Any?): Any? {
            require(text.startsWith(word, index)) { "expected $word at $index" }
            index += word.length
            return value
        }

        private fun readObject(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            index++ // {
            skipSpace()
            if (index < text.length && text[index] == '}') { index++; return out }
            while (index < text.length) {
                skipSpace()
                val key = readString()
                skipSpace()
                require(index < text.length && text[index] == ':') { "expected : at $index" }
                index++
                out[key] = readValue()
                skipSpace()
                when {
                    index >= text.length -> error("unterminated object")
                    text[index] == ',' -> index++
                    text[index] == '}' -> { index++; return out }
                    else -> error("expected , or } at $index")
                }
            }
            error("unterminated object")
        }

        private fun readArray(): List<Any?> {
            val out = ArrayList<Any?>()
            index++ // [
            skipSpace()
            if (index < text.length && text[index] == ']') { index++; return out }
            while (index < text.length) {
                out.add(readValue())
                skipSpace()
                when {
                    index >= text.length -> error("unterminated array")
                    text[index] == ',' -> index++
                    text[index] == ']' -> { index++; return out }
                    else -> error("expected , or ] at $index")
                }
            }
            error("unterminated array")
        }

        private fun readString(): String {
            require(index < text.length && text[index] == '"') { "expected \" at $index" }
            index++
            val out = StringBuilder()
            while (index < text.length) {
                val ch = text[index++]
                when {
                    ch == '"' -> return out.toString()
                    ch == '\\' -> {
                        val esc = text[index++]
                        when (esc) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                require(index + 4 <= text.length) { "bad unicode escape at $index" }
                                out.append(text.substring(index, index + 4).toInt(16).toChar())
                                index += 4
                            }
                            else -> error("bad escape at $index")
                        }
                    }
                    else -> out.append(ch)
                }
            }
            error("unterminated string")
        }

        private fun readNumber(): Double {
            val start = index
            if (text[index] == '-') index++
            while (index < text.length && (text[index].isDigit() || text[index] == '.' || text[index] == 'e' || text[index] == 'E' || text[index] == '+' || text[index] == '-')) index++
            return text.substring(start, index).toDouble()
        }

        private fun skipSpace() {
            while (index < text.length && text[index].isWhitespace()) index++
        }
    }
}
