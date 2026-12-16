package io.github.zaryob.fumiha.prototype.data

/**
 * Reads text written as a form field (the reader sends a text box's words this way): a plus is a
 * space and %XX is a byte of UTF-8. A % without two hex digits after it is an error, as it is to
 * Java's URLDecoder, which did this before the module was shared with iOS.
 */
fun decodeFormText(encoded: String): String {
    if ('%' !in encoded && '+' !in encoded) return encoded
    val out = StringBuilder(encoded.length)
    var i = 0
    while (i < encoded.length) {
        val c = encoded[i]
        when (c) {
            '+' -> { out.append(' '); i++ }
            '%' -> {
                val bytes = ArrayList<Byte>()
                while (i < encoded.length && encoded[i] == '%') {
                    require(i + 2 <= encoded.lastIndex) { "Incomplete escape at $i" }
                    val hi = encoded[i + 1].digitToIntOrNull(16)
                    val lo = encoded[i + 2].digitToIntOrNull(16)
                    require(hi != null && lo != null) { "Bad escape at $i" }
                    bytes += (hi * 16 + lo).toByte()
                    i += 3
                }
                out.append(bytes.toByteArray().decodeToString())
            }
            else -> { out.append(c); i++ }
        }
    }
    return out.toString()
}

private const val HEX_DIGITS = "0123456789ABCDEF"

/**
 * Encodes text in the form format [decodeFormText] reads (matching `URLEncoder.encode(text, "UTF-8")`).
 */
fun encodeFormText(text: String): String {
    if (text.isEmpty()) return ""
    val bytes = text.encodeToByteArray()
    val out = StringBuilder(bytes.size)
    for (byte in bytes) {
        val code = byte.toInt() and 0xff
        when {
            code in 'a'.code..'z'.code ||
                code in 'A'.code..'Z'.code ||
                code in '0'.code..'9'.code ||
                code == '.'.code ||
                code == '_'.code ||
                code == '-'.code ||
                code == '*'.code -> out.append(code.toChar())
            code == ' '.code -> out.append('+')
            else -> {
                out.append('%')
                out.append(HEX_DIGITS[code ushr 4])
                out.append(HEX_DIGITS[code and 0x0f])
            }
        }
    }
    return out.toString()
}
