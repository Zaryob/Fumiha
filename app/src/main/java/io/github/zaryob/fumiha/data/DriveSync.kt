package io.github.zaryob.fumiha.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import io.github.zaryob.fumiha.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import org.json.JSONObject

/**
 * The reader's own folder in the user's Google Drive (appDataFolder), which only Fumiha can see and
 * which counts against the user's own storage. Fumiha keeps no account and runs no server: the phone
 * talks to Google alone, with the user's permission for that one folder (drive.appdata).
 *
 * One file is kept there, [FILE_NAME], holding a [SyncState]. Signing in goes through the browser
 * with PKCE; the client is the one named by [BuildConfig.GOOGLE_CLIENT_ID], and without one the build
 * offers no sync at all.
 */
internal class DriveSync(context: Context) {
    private val prefs = context.getSharedPreferences("drive", Context.MODE_PRIVATE)
    private val baseFile = context.filesDir.resolve("sync/drive-base.json")
    private val beforeFile = context.filesDir.resolve("sync/before-last-sync.json")

    val available: Boolean get() = CLIENT_ID.isNotEmpty()
    val connected: Boolean get() = available && prefs.getString(REFRESH, null) != null
    val lastSync: Long get() = prefs.getLong(LAST_SYNC, 0L)

    /** Where the browser takes the user to allow the folder; the answer comes back to [finishSignIn]. */
    fun signInUri(): Uri {
        val verifier = randomToken()
        val state = randomToken()
        prefs.edit().putString(VERIFIER, verifier).putString(STATE, state).apply()
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )
        return Uri.parse("https://accounts.google.com/o/oauth2/v2/auth").buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("redirect_uri", REDIRECT)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", SCOPE)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .build()
    }

    fun isSignInAnswer(uri: Uri?): Boolean = available && uri?.scheme == REDIRECT_SCHEME

    /** Takes the browser's answer; false when the user said no or the answer is not ours. */
    fun finishSignIn(uri: Uri): Boolean {
        val code = uri.getQueryParameter("code") ?: return false
        if (uri.getQueryParameter("state") != prefs.getString(STATE, null)) return false
        val verifier = prefs.getString(VERIFIER, null) ?: return false
        val answer = form(TOKEN_URL, mapOf(
            "client_id" to CLIENT_ID,
            "code" to code,
            "code_verifier" to verifier,
            "redirect_uri" to REDIRECT,
            "grant_type" to "authorization_code",
        ))
        val refresh = answer.optString("refresh_token").ifEmpty { return false }
        prefs.edit()
            .remove(VERIFIER).remove(STATE)
            .putString(REFRESH, refresh)
            .putString(ACCESS, answer.optString("access_token"))
            .putLong(EXPIRES, System.currentTimeMillis() + answer.optLong("expires_in", 0L) * 1000)
            .apply()
        baseFile.delete()
        return true
    }

    /**
     * Brings this device and the Drive copy together: reads what is there, merges it with [local],
     * writes the result back and returns it for this device to take. The state both agreed on is kept
     * so the next sync knows what was removed since. Before taking anything, this device's state is
     * written aside, so a sync that went wrong can still be undone from a backup.
     */
    fun sync(local: SyncState): SyncState {
        val token = accessToken()
        val fileId = findFile(token)
        val remote = fileId?.let { id -> SyncState.fromJson(get("$FILES_URL/$id?alt=media", token)) }
        val base = baseFile.takeIf { it.exists() }?.let { SyncState.fromJson(it.readText()) }
        val merged = if (remote == null) local else mergeSync(local, remote, base)
        val json = merged.toJson()
        if (remote == null || merged != remote) upload(token, fileId, json)
        baseFile.parentFile?.mkdirs()
        beforeFile.writeText(local.toJson())
        baseFile.writeText(json)
        prefs.edit().putLong(LAST_SYNC, System.currentTimeMillis()).apply()
        return merged
    }

    /** Deletes the Drive copy, takes back the permission and forgets everything about the account. */
    fun disconnectAndDelete() {
        runCatching {
            val token = accessToken()
            findFile(token)?.let { request("DELETE", "$FILES_URL/$it", token) }
        }
        prefs.getString(REFRESH, null)?.let { refresh -> runCatching { form(REVOKE_URL, mapOf("token" to refresh)) } }
        prefs.edit().clear().apply()
        baseFile.delete()
    }

    private fun accessToken(): String {
        val refresh = prefs.getString(REFRESH, null) ?: throw IOException("Not connected")
        prefs.getString(ACCESS, null)?.takeIf { prefs.getLong(EXPIRES, 0L) > System.currentTimeMillis() + 60_000 }?.let { return it }
        val answer = form(TOKEN_URL, mapOf("client_id" to CLIENT_ID, "refresh_token" to refresh, "grant_type" to "refresh_token"))
        val access = answer.optString("access_token").ifEmpty { throw IOException("No access") }
        prefs.edit().putString(ACCESS, access)
            .putLong(EXPIRES, System.currentTimeMillis() + answer.optLong("expires_in", 0L) * 1000).apply()
        return access
    }

    private fun findFile(token: String): String? {
        val query = URLEncoder.encode("name = '$FILE_NAME'", "UTF-8")
        val list = JSONObject(get("$FILES_URL?spaces=appDataFolder&fields=files(id)&q=$query", token))
        return list.optJSONArray("files")?.optJSONObject(0)?.optString("id")?.ifEmpty { null }
    }

    private fun upload(token: String, fileId: String?, json: String) {
        if (fileId != null) {
            request("PATCH", "$UPLOAD_URL/$fileId?uploadType=media", token, json, "application/json")
            return
        }
        val boundary = "fumiha${randomToken()}"
        val metadata = JSONObject().put("name", FILE_NAME).put("parents", org.json.JSONArray().put("appDataFolder"))
        val body = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n" +
            "--$boundary\r\nContent-Type: application/json\r\n\r\n$json\r\n--$boundary--"
        request("POST", "$UPLOAD_URL?uploadType=multipart", token, body, "multipart/related; boundary=$boundary")
    }

    private fun get(url: String, token: String): String = request("GET", url, token)

    private fun request(method: String, url: String, token: String, body: String? = null, type: String? = null): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            // HttpURLConnection has no PATCH; Google's APIs take it as an override.
            connection.requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") connection.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.connectTimeout = 20_000
            connection.readTimeout = 60_000
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", type)
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("Drive answered $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun form(url: String, fields: Map<String, String>): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 20_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val body = fields.entries.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
            connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IOException("Google answered $code")
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun randomToken(): String = ByteArray(32).also(SecureRandom()::nextBytes)
        .let { Base64.encodeToString(it, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP) }

    companion object {
        const val FILE_NAME = "fumiha-sync.json"
        private val CLIENT_ID = BuildConfig.GOOGLE_CLIENT_ID

        /** An installed-app client answers at its own reversed id. */
        val REDIRECT_SCHEME: String = CLIENT_ID.split('.').reversed().joinToString(".")
        private val REDIRECT = "$REDIRECT_SCHEME:/oauth2redirect"
        private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val TOKEN_URL = "https://oauth2.googleapis.com/token"
        private const val REVOKE_URL = "https://oauth2.googleapis.com/revoke"
        private const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val REFRESH = "refresh"
        private const val ACCESS = "access"
        private const val EXPIRES = "expires"
        private const val VERIFIER = "verifier"
        private const val STATE = "state"
        private const val LAST_SYNC = "lastSync"
    }
}
