package io.github.zaryob.fumiha.data

import java.security.MessageDigest

/** The hex SHA-256 of this string, as a cache key or a file name. */
fun String.digest(): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(toByteArray())
    val hex = "0123456789abcdef"
    return buildString(bytes.size * 2) {
        for (byte in bytes) {
            val value = byte.toInt() and 0xff
            append(hex[value ushr 4])
            append(hex[value and 15])
        }
    }
}
