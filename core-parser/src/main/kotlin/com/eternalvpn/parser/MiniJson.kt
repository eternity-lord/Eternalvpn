package com.eternalvpn.parser

/**
 * Tiny JSON reader used for VMess share links. Core-parser stays free of
 * external dependencies so it can be unit tested on a plain JVM.
 */
internal object MiniJson {

    /** Distinguishes JSON null from a parser failure. */
    private object JsonNull

    fun parseObject(text: String): Map<String, Any?>? {
        val parser = Parser(text)
        parser.skipWhitespace()
        if (!parser.consume('{')) return null
        val result = parser.objectBody()
        parser.skipWhitespace()
        return if (parser.atEnd()) result else null
    }

    private class Parser(private val text: String) {
        private var index = 0

        fun atEnd(): Boolean = index >= text.length

        fun skipWhitespace() {
            while (index < text.length && text[index].isWhitespace()) index++
        }

        fun consume(marker: Char): Boolean {
            skipWhitespace()
            if (index < text.length && text[index] == marker) {
                index++
                return true
            }
            return false
        }

        fun objectBody(): Map<String, Any?>? {
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (consume('}')) return map
            while (index < text.length) {
                skipWhitespace()
                val key = stringBody() ?: return null
                if (!consume(':')) return null
                val value = valueBody() ?: return null
                map[key] = value
                skipWhitespace()
                if (consume(',')) continue
                if (consume('}')) return map
                return null
            }
            return null
        }

        fun valueBody(): Any? {
            skipWhitespace()
            if (index >= text.length) return null
            return when (text[index]) {
                '{' -> {
                    index++
                    objectBody()
                }
                '[' -> {
                    index++
                    arrayBody()
                }
                '"' -> stringBody()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", MiniJson.JsonNull)
                else -> numberBody()
            }
        }

        fun arrayBody(): List<Any?>? {
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (consume(']')) return list
            while (index < text.length) {
                val value = valueBody() ?: return null
                list.add(value)
                skipWhitespace()
                if (consume(',')) continue
                if (consume(']')) return list
                return null
            }
            return null
        }

        fun stringBody(): String? {
            skipWhitespace()
            if (index >= text.length || text[index] != '"') return null
            index++
            val builder = StringBuilder()
            while (index < text.length) {
                val c = text[index++]
                when (c) {
                    '"' -> return builder.toString()
                    '\\' -> {
                        if (index >= text.length) return null
                        when (val esc = text[index++]) {
                            '"' -> builder.append('"')
                            '\\' -> builder.append('\\')
                            '/' -> builder.append('/')
                            'b' -> builder.append('\b')
                            'f' -> builder.append('')
                            'n' -> builder.append('\n')
                            'r' -> builder.append('\r')
                            't' -> builder.append('\t')
                            'u' -> {
                                if (index + 4 > text.length) return null
                                val hex = text.substring(index, index + 4)
                                val code = hex.toIntOrNull(16) ?: return null
                                builder.append(code.toChar())
                                index += 4
                            }
                            else -> return null
                        }
                    }
                    else -> builder.append(c)
                }
            }
            return null
        }

        fun numberBody(): Any? {
            skipWhitespace()
            val start = index
            if (index < text.length && (text[index] == '-' || text[index] == '+')) index++
            var isDouble = false
            while (index < text.length) {
                val c = text[index]
                when {
                    c.isDigit() -> index++
                    c == '.' || c == 'e' || c == 'E' -> {
                        isDouble = true
                        index++
                    }
                    c == '-' || c == '+' -> index++
                    else -> break
                }
            }
            if (start == index) return null
            val token = text.substring(start, index)
            return if (isDouble) token.toDoubleOrNull() else token.toLongOrNull() ?: token.toDoubleOrNull()
        }

        private fun literal(token: String, value: Any?): Any? {
            if (index + token.length > text.length) return null
            if (text.regionMatches(index, token, 0, token.length, ignoreCase = true)) {
                index += token.length
                return value
            }
            return null
        }
    }
}
