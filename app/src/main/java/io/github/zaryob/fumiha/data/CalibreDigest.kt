package io.github.zaryob.fumiha.data

import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

private val digestParameter = Regex("""([a-z][a-z0-9_-]*)\s*=\s*(?:"((?:[^"\\]|\\.)*)"|([^,\s]+))""", RegexOption.IGNORE_CASE)

internal fun calibreDigestHeader(challenge: String, uri: URI, username: String, password: String): String? {
    if (!challenge.startsWith("Digest ", ignoreCase = true) || username.isBlank()) return null
    val parameters = digestParameter.findAll(challenge.substringAfter(' ')).associate { match ->
        val value = match.groups[2]?.value?.replace(Regex("""\\(.)"""), "$1") ?: match.groupValues[3]
        match.groupValues[1].lowercase(Locale.ROOT) to value
    }
    val realm = parameters["realm"] ?: return null
    val nonce = parameters["nonce"] ?: return null
    val algorithm = parameters["algorithm"]?.uppercase(Locale.ROOT) ?: "MD5"
    // Calibre's HTTP Digest server implements MD5. This is the wire format, not password storage.
    if (algorithm != "MD5" && algorithm != "MD5-SESS") return null
    val qop = parameters["qop"]?.split(',')?.firstOrNull { it.trim().equals("auth", ignoreCase = true) }
    if (parameters["qop"] != null && qop == null) return null
    if (qop == null && algorithm == "MD5-SESS") return null
    val nonceCount = "00000001"
    val clientNonce = UUID.randomUUID().toString().replace("-", "")
    val path = uri.rawPath + (uri.rawQuery?.let { "?$it" } ?: "")
    fun hash(value: String) = MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 0xff) }
    fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    var userHash = hash("$username:$realm:$password")
    if (algorithm == "MD5-SESS") userHash = hash("$userHash:$nonce:$clientNonce")
    val requestHash = hash("GET:$path")
    val response = hash(if (qop == null) "$userHash:$nonce:$requestHash"
        else "$userHash:$nonce:$nonceCount:$clientNonce:auth:$requestHash")
    return buildList {
        add("username=${quoted(username)}")
        add("realm=${quoted(realm)}")
        add("nonce=${quoted(nonce)}")
        add("uri=${quoted(path)}")
        add("response=${quoted(response)}")
        add("algorithm=$algorithm")
        parameters["opaque"]?.let { add("opaque=${quoted(it)}") }
        if (qop != null) {
            add("qop=auth")
            add("nc=$nonceCount")
            add("cnonce=${quoted(clientNonce)}")
        }
    }.joinToString(", ", prefix = "Digest ")
}
