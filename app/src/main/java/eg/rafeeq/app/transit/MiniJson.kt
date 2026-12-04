package eg.rafeeq.app.transit

/** Dependency-free JSON reader so the pure logic runs on plain JVM tests and on Android. */
object MiniJson {
    /** JSON.stringify-compatible writer (non-ASCII left as is). Doubles that are whole numbers are written without a fraction. */
    fun write(v: Any?): String { val sb = StringBuilder(); w(v, sb); return sb.toString() }
    private fun w(v: Any?, sb: StringBuilder) {
        when (v) {
            null -> sb.append("null"); is Boolean -> sb.append(v)
            is Double -> sb.append(if (v == Math.floor(v) && Math.abs(v) < 1e15) v.toLong().toString() else v.toString())
            is Int -> sb.append(v); is Long -> sb.append(v)
            is String -> { sb.append('"'); for (c in v) when {
                c == '"' -> sb.append("\\\""); c == '\\' -> sb.append("\\\\"); c == '\n' -> sb.append("\\n"); c == '\r' -> sb.append("\\r"); c == '\t' -> sb.append("\\t")
                c < ' ' -> sb.append(String.format("\\u%04x", c.code)); else -> sb.append(c) }; sb.append('"') }
            is Map<*, *> -> { sb.append('{'); var f = true; for ((k, x) in v) { if (!f) sb.append(','); f = false; w(k.toString(), sb); sb.append(':'); w(x, sb) }; sb.append('}') }
            is List<*> -> { sb.append('['); var f = true; for (x in v) { if (!f) sb.append(','); f = false; w(x, sb) }; sb.append(']') }
            else -> w(v.toString(), sb)
        }
    }
    fun parse(text: String): Any? { val p = P(text); p.ws(); val v = p.value(); p.ws(); require(p.i == text.length) { "trailing json" }; return v }
    private class P(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            ws()
            return when (val c = s[i]) {
                '{' -> obj(); '[' -> arr(); '"' -> str()
                't' -> { i += 4; true }; 'f' -> { i += 5; false }; 'n' -> { i += 4; null }
                else -> num(c)
            }
        }
        fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>(); i++; ws()
            if (s[i] == '}') { i++; return m }
            while (true) { ws(); val k = str(); ws(); i++; m[k] = value(); ws(); if (s[i] == ',') i++ else { i++; return m } }
        }
        fun arr(): List<Any?> {
            val l = ArrayList<Any?>(); i++; ws()
            if (s[i] == ']') { i++; return l }
            while (true) { l.add(value()); ws(); if (s[i] == ',') i++ else { i++; return l } }
        }
        fun str(): String {
            val sb = StringBuilder(); i++
            while (s[i] != '"') {
                if (s[i] == '\\') {
                    i++
                    when (val e = s[i]) {
                        'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r'); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000c')
                        'u' -> { sb.append(s.substring(i + 1, i + 5).toInt(16).toChar()); i += 4 }
                        else -> sb.append(e)
                    }
                } else sb.append(s[i])
                i++
            }
            i++; return sb.toString()
        }
        fun num(c: Char): Double { val st = i; while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++; require(i > st) { "bad json at $st" }; return s.substring(st, i).toDouble() }
    }
}
