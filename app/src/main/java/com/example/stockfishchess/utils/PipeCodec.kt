package com.example.stockfishchess.utils

/**
 * Shared pure-Kotlin escaping helpers for pipe-delimited serialization formats
 * (used by both NearbyProtocol and SavedGamesCodec).
 */
internal object PipeCodec {
    fun escape(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '|' -> sb.append("\\|")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun unescape(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    '\\' -> sb.append('\\')
                    '|' -> sb.append('|')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    else -> sb.append(value[i + 1])
                }
                i += 2
            } else {
                sb.append(ch)
                i += 1
            }
        }
        return sb.toString()
    }

    fun splitEscaped(input: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var escaping = false
        for (ch in input) {
            if (escaping) {
                current.append('\\').append(ch)
                escaping = false
            } else if (ch == '\\') {
                escaping = true
            } else if (ch == '|') {
                result.add(current.toString())
                current.clear()
            } else {
                current.append(ch)
            }
        }
        if (escaping) {
            current.append('\\')
        }
        result.add(current.toString())
        return result
    }

    /**
     * Strips ISO control characters (including CR/LF/NUL), collapses whitespace,
     * trims, and caps length for untrusted display names and PGN tags.
     */
    fun sanitizeLabel(raw: String, maxLength: Int, fallback: String = ""): String {
        val cleaned = buildString(raw.length.coerceAtMost(maxLength)) {
            var lastWasSpace = false
            for (ch in raw) {
                if (ch.isISOControl()) {
                    if ((ch == '\n' || ch == '\r' || ch == '\t') && !lastWasSpace && isNotEmpty()) {
                        append(' ')
                        lastWasSpace = true
                    }
                    continue
                }
                if (ch.isWhitespace()) {
                    if (!lastWasSpace && isNotEmpty()) {
                        append(' ')
                        lastWasSpace = true
                    }
                } else {
                    append(ch)
                    lastWasSpace = false
                }
                if (length >= maxLength) break
            }
        }.trim()
        return cleaned.ifBlank { fallback }
    }
}
