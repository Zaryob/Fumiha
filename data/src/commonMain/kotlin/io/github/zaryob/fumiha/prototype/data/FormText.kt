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
