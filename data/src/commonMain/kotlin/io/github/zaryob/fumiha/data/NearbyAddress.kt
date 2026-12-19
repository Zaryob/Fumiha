package io.github.zaryob.fumiha.data

/**
 * Whether [host] is the written address of a device on the same network: a private or link-local
 * address, or this device itself. A name, or an address out on the internet, is not: a link that
 * asks the reader to fetch a book from one did not come from a device held beside this one.
 */
fun isNearbyAddress(host: String): Boolean {
    val text = host.trim().removePrefix("[").substringBefore(']').substringBefore('%').lowercase()
    if (':' in text) {
        if (text == "::1") return true
        val first = text.substringBefore(':').toIntOrNull(16) ?: return false
        // fe80::/10 is link-local, fc00::/7 is a network's own.
        return first and 0xffc0 == 0xfe80 || first and 0xfe00 == 0xfc00
    }
    val parts = text.split('.')
    if (parts.size != 4) return false
    val bytes = parts.map { part ->
        part.takeIf { it.isNotEmpty() && it.length <= 3 && it.all(Char::isDigit) }?.toInt()?.takeIf { it <= 255 } ?: return false
    }
    return when (bytes[0]) {
        10, 127 -> true
        172 -> bytes[1] in 16..31
        192 -> bytes[1] == 168
        169 -> bytes[1] == 254
        else -> false
    }
}

/** No book taken from a nearby device may be larger than this, whatever the sender says. */
const val NEARBY_BOOK_LIMIT_BYTES = 2L * 1024 * 1024 * 1024
