package com.localify.app.domain.theme

/**
 * JSON minimal (murni, tanpa org.json/dependensi baru, dapat dites JVM): objek, array, string, angka, boolean, null.
 * Nilai hasil parse: Map<String, Any?>, List<Any?>, String, Double, Boolean, null. Gagal parse -> null (tidak pernah melempar).
 */
object MiniJson {
    fun parse(text: String?): Any? {
        if (text.isNullOrBlank()) return null
        return try {
            val p = Parser(text)
            val v = p.value()
            p.skipWs()
            if (p.i != text.length) null else v
        } catch (e: Exception) { null }
    }

    fun write(value: Any?): String = StringBuilder().also { writeTo(it, value) }.toString()

    private fun writeTo(sb: StringBuilder, v: Any?) {
        when (v) {
            null -> sb.append("null")
            is Boolean -> sb.append(v)
            is Int -> sb.append(v)
            is Long -> sb.append(v)
            is Float -> sb.append(trimNum(v.toDouble()))
            is Double -> sb.append(trimNum(v))
            is String -> quote(sb, v)
            is Map<*, *> -> {
                sb.append('{'); var first = true
                for ((k, x) in v) { if (!first) sb.append(','); first = false; quote(sb, k.toString()); sb.append(':'); writeTo(sb, x) }
                sb.append('}')
            }
            is List<*> -> { sb.append('['); v.forEachIndexed { i, x -> if (i > 0) sb.append(','); writeTo(sb, x) }; sb.append(']') }
            else -> quote(sb, v.toString())
        }
    }

    private fun trimNum(d: Double): String = if (d.isNaN() || d.isInfinite()) "0" else if (d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()

    private fun quote(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) when (c) {
            '"' -> sb.append("\\\""); '\\' -> sb.append("\\\\"); '\n' -> sb.append("\\n"); '\r' -> sb.append("\\r"); '\t' -> sb.append("\\t")
            else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
        }
        sb.append('"')
    }

    private class Parser(val s: String) {
        var i = 0
        fun skipWs() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            skipWs()
            if (i >= s.length) throw IllegalStateException()
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) num() else throw IllegalStateException()
            }
        }
        fun lit(w: String, v: Any?): Any? { if (!s.startsWith(w, i)) throw IllegalStateException(); i += w.length; return v }
        fun num(): Double {
            val st = i
            if (s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            return s.substring(st, i).toDouble()
        }
        fun str(): String {
            i++ // "
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) throw IllegalStateException()
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val e = s[i++]
                        when (e) {
                            'n' -> sb.append('\n'); 'r' -> sb.append('\r'); 't' -> sb.append('\t'); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000c')
                            'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }
        fun arr(): List<Any?> {
            i++; val out = ArrayList<Any?>()
            skipWs()
            if (s[i] == ']') { i++; return out }
            while (true) {
                out += value(); skipWs()
                when (s[i++]) { ',' -> continue; ']' -> return out; else -> throw IllegalStateException() }
            }
        }
        fun obj(): Map<String, Any?> {
            i++; val out = LinkedHashMap<String, Any?>()
            skipWs()
            if (s[i] == '}') { i++; return out }
            while (true) {
                skipWs()
                if (s[i] != '"') throw IllegalStateException()
                val k = str(); skipWs()
                if (s[i++] != ':') throw IllegalStateException()
                out[k] = value(); skipWs()
                when (s[i++]) { ',' -> continue; '}' -> return out; else -> throw IllegalStateException() }
            }
        }
    }
}
