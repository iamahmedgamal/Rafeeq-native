package eg.rafeeq.app.mushaf

/**
 * The smallest JSON reader the mp3quran v4 client needs.
 *
 * Why not org.json: the Mushaf module keeps its parsers dependency-free so
 * they run on a plain JVM in unit tests ([MushafAyahinfo.parsePageAyahs] and
 * [MushafTafsirRepository] hand-scan the same way). org.json is an Android
 * stub under `testDebugUnitTest`, so a parser built on it cannot be tested
 * without Robolectric — a dependency this repo does not take.
 *
 * Only the read side exists, and it is strict: a malformed document parses
 * to null instead of a half-filled object, so a caller can tell "no answer"
 * from "an empty answer". Numbers keep their raw text, because the API sends
 * ids as numbers and codes as strings and the two must not be confused.
 */
sealed interface JsonValue {
    data class Obj(val fields: Map<String, JsonValue>) : JsonValue
    data class Arr(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue
    data class Num(val raw: String) : JsonValue
    data class Bool(val value: Boolean) : JsonValue
    data object Null : JsonValue
}

/** Accessors: every one answers null/empty rather than throwing on a shape mismatch. */
fun JsonValue?.asObj(): JsonValue.Obj? = this as? JsonValue.Obj

fun JsonValue?.asArr(): List<JsonValue> = (this as? JsonValue.Arr)?.items ?: emptyList()

fun JsonValue?.asString(): String? = (this as? JsonValue.Str)?.value

fun JsonValue?.asLong(): Long? = when (this) {
    is JsonValue.Num -> raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong()
    is JsonValue.Str -> value.toLongOrNull()
    else -> null
}

fun JsonValue?.asInt(): Int? = this?.asLong()?.toInt()

fun JsonValue?.asBool(): Boolean? = when (this) {
    is JsonValue.Bool -> value
    else -> null
}

/** Field [name] of an object, or null when this is not an object or the key is absent. */
fun JsonValue?.field(name: String): JsonValue? = (this as? JsonValue.Obj)?.fields?.get(name)

/** [name] resolved through a chain of object keys: `root.path("data", "reciter", "code")`. */
fun JsonValue?.path(vararg names: String): JsonValue? {
    var cur: JsonValue? = this
    for (n in names) {
        cur = cur.field(n) ?: return null
    }
    return cur
}

object Mp3QuranJson {

    /** Parses [text], or returns null when it is not one complete JSON document. */
    fun parse(text: String): JsonValue? {
        val reader = Reader(text)
        return try {
            val value = reader.readValue()
            reader.skipWhitespace()
            if (reader.done()) value else null
        } catch (_: Malformed) {
            null
        } catch (_: IndexOutOfBoundsException) {
            null
        }
    }

    private class Malformed : Exception()

    private class Reader(private val s: String) {
        private var i = 0

        fun done(): Boolean = i >= s.length

        fun skipWhitespace() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\t' || s[i] == '\n' || s[i] == '\r')) i++
        }

        fun readValue(): JsonValue {
            skipWhitespace()
            if (i >= s.length) throw Malformed()
            return when (val c = s[i]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> JsonValue.Str(readString())
                't' -> readLiteral("true", JsonValue.Bool(true))
                'f' -> readLiteral("false", JsonValue.Bool(false))
                'n' -> readLiteral("null", JsonValue.Null)
                else -> if (c == '-' || c in '0'..'9') readNumber() else throw Malformed()
            }
        }

        private fun readObject(): JsonValue.Obj {
            expect('{')
            val fields = LinkedHashMap<String, JsonValue>()
            skipWhitespace()
            if (peek() == '}') { i++; return JsonValue.Obj(fields) }
            while (true) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                expect(':')
                fields[key] = readValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> i++
                    '}' -> { i++; return JsonValue.Obj(fields) }
                    else -> throw Malformed()
                }
            }
        }

        private fun readArray(): JsonValue.Arr {
            expect('[')
            val items = ArrayList<JsonValue>()
            skipWhitespace()
            if (peek() == ']') { i++; return JsonValue.Arr(items) }
            while (true) {
                items += readValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> i++
                    ']' -> { i++; return JsonValue.Arr(items) }
                    else -> throw Malformed()
                }
            }
        }

        private fun readString(): String {
            expect('"')
            val out = StringBuilder()
            while (true) {
                if (i >= s.length) throw Malformed()
                when (val c = s[i++]) {
                    '"' -> return out.toString()
                    '\\' -> {
                        if (i >= s.length) throw Malformed()
                        when (val e = s[i++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) throw Malformed()
                                val hex = s.substring(i, i + 4)
                                i += 4
                                out.append(hex.toIntOrNull(16)?.toChar() ?: throw Malformed())
                            }
                            else -> throw Malformed()
                        }
                    }
                    else -> out.append(c)
                }
            }
        }

        private fun readNumber(): JsonValue.Num {
            val start = i
            if (peek() == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) i++
            if (i == start) throw Malformed()
            val raw = s.substring(start, i)
            if (raw.toDoubleOrNull() == null) throw Malformed()
            return JsonValue.Num(raw)
        }

        private fun readLiteral(word: String, value: JsonValue): JsonValue {
            if (!s.startsWith(word, i)) throw Malformed()
            i += word.length
            return value
        }

        private fun peek(): Char = if (i < s.length) s[i] else throw Malformed()

        private fun expect(c: Char) {
            if (i >= s.length || s[i] != c) throw Malformed()
            i++
        }
    }
}
