package io.github.zaryob.fumiha.data

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.github.zaryob.fumiha.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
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
/** Where the one file of a sync is kept: the user's Drive in the app, something plainer in a test. */
internal interface SyncStore {
    /** What the file is known by there, or null when there is none. */
    fun find(): String?
    fun read(id: String): String

    /** Whether the file is still the [text] read from it. */
    fun holds(id: String, text: String): Boolean

    /** Writes [json] over the file [id], or as a new file when there is none. */
    fun write(id: String?, json: String)
}

internal class DriveSync(context: Context, private val store: SyncStore? = null, name: String = "drive") {
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val baseFile = context.filesDir.resolve("sync/$name-base.json")

    /** Earlier versions kept a copy of the state before each sync here that nothing ever read. */
    private val unreadCopy = context.filesDir.resolve("sync/before-last-sync.json")

    val available: Boolean get() = CLIENT_ID.isNotEmpty()
    val connected: Boolean get() = available && refreshToken() != null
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
            .remove(REFRESH).putString(REFRESH_SEALED, seal(refresh))
            .putString(ACCESS, answer.optString("access_token"))
            .putLong(EXPIRES, System.currentTimeMillis() + answer.optLong("expires_in", 0L) * 1000)
            .apply()
        baseFile.delete()
        return true
    }

    /** A sync that has written the cloud and waits for this device to take [merged]; see [accept]. */
    class Pending internal constructor(val merged: SyncState, internal val json: String, internal val account: String)

    /**
     * Brings this device and the Drive copy together: reads what is there, merges it with [local] and
     * writes the result back; [held] are the books taken from it last time (see planSync). This device takes [Pending.merged] and then calls [accept]; until it
     * does, the next sync does not count on it. A copy that cannot be read, most often one written by
     * a newer version, stops the sync with [SyncUnreadableException] and nothing is written.
     */
    @Synchronized
    fun sync(local: SyncState, held: Set<String>? = null): Pending {
        val account = refreshToken() ?: throw IOException("Not connected")
        val store = store ?: Google(accessToken())
        unreadCopy.delete()
        repeat(ATTEMPTS) {
            val fileId = store.find()
            val remote = fileId?.let(store::read)
            val plan = planSync(local, listOfNotNull(remote), baseFile.takeIf { it.exists() }?.readText(), held)
            val json = plan.merged.toJson()
            if (plan.write) {
                // Another device may have written since this one read: read again rather than write over it.
                val changed = if (fileId == null) store.find() != null else !store.holds(fileId, remote!!)
                if (changed) return@repeat
                store.write(fileId, json)
            }
            return Pending(plan.merged, json, account)
        }
        throw IOException("The Drive copy kept changing")
    }

    /**
     * Records that this device now holds what [pending] wrote, so the next sync knows what was
     * removed since. Call only once the merged state is taken in full.
     */
    @Synchronized
    fun accept(pending: Pending) {
        if (refreshToken() != pending.account) return
        baseFile.parentFile?.mkdirs()
        baseFile.writeText(pending.json)
        prefs.edit().putLong(LAST_SYNC, System.currentTimeMillis()).apply()
    }

    /** The folder in Google Drive, with the [token] that opens it. */
    private inner class Google(private val token: String) : SyncStore {
        override fun find() = findFile(token)
        override fun read(id: String) = get("$FILES_URL/$id?alt=media", token)
        override fun holds(id: String, text: String) = stillHolds(token, id, text)
        override fun write(id: String?, json: String) = upload(token, id, json)
    }

    /** Whether the Drive copy is still the [text] read from it. */
    private fun stillHolds(token: String, fileId: String, text: String): Boolean {
        val md5 = JSONObject(get("$FILES_URL/$fileId?fields=md5Checksum", token)).optString("md5Checksum")
        if (md5.isEmpty()) return true
        val mine = MessageDigest.getInstance("MD5").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        return md5.equals(mine, ignoreCase = true)
    }

    /** Deletes the Drive copy, takes back the permission and forgets everything about the account. */
    @Synchronized
    fun disconnectAndDelete() {
        runCatching {
            val token = accessToken()
            findFile(token)?.let { request("DELETE", "$FILES_URL/$it", token) }
        }
        refreshToken()?.let { refresh -> runCatching { form(REVOKE_URL, mapOf("token" to refresh)) } }
        prefs.edit().clear().apply()
        baseFile.delete()
    }

    /**
     * The token that keeps this device signed in. It is kept sealed under a key that never leaves
     * the device's own key store; one kept in the clear by an earlier version is sealed when first read.
     */
    private fun refreshToken(): String? {
        prefs.getString(REFRESH, null)?.let { plain ->
            prefs.edit().remove(REFRESH).putString(REFRESH_SEALED, seal(plain)).apply()
            return plain
        }
        val sealed = prefs.getString(REFRESH_SEALED, null) ?: return null
        // A key lost with the device's key store leaves the token unreadable: the user signs in again.
        return runCatching { unseal(sealed) }.getOrNull()
    }

    private fun sealingKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private fun seal(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, sealingKey()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    private fun unseal(sealed: String): String {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, sealingKey(), GCMParameterSpec(128, bytes, 0, GCM_IV))
        return String(cipher.doFinal(bytes, GCM_IV, bytes.size - GCM_IV))
    }

    private fun accessToken(): String {
        val refresh = refreshToken() ?: throw IOException("Not connected")
        prefs.getString(ACCESS, null)?.takeIf { prefs.getLong(EXPIRES, 0L) > System.currentTimeMillis() + 60_000 }?.let { return it }
        val answer = form(TOKEN_URL, mapOf("client_id" to CLIENT_ID, "refresh_token" to refresh, "grant_type" to "refresh_token"))
        val access = answer.optString("access_token").ifEmpty { throw IOException("No access") }
        prefs.edit().putString(ACCESS, access)
            .putLong(EXPIRES, System.currentTimeMillis() + answer.optLong("expires_in", 0L) * 1000).apply()
        return access
    }

    private fun findFile(token: String): String? {
        val query = URLEncoder.encode("name = '$FILE_NAME'", "UTF-8")
        // Two devices that found none at once may each have made one; all take the first made.
        val list = JSONObject(get("$FILES_URL?spaces=appDataFolder&orderBy=createdTime&fields=files(id)&q=$query", token))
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
        private const val REFRESH_SEALED = "refresh.sealed"
        private const val KEY_ALIAS = "fumiha.drive"
        private const val GCM_IV = 12
        private const val ACCESS = "access"
        private const val EXPIRES = "expires"
        private const val VERIFIER = "verifier"
        private const val STATE = "state"
        private const val LAST_SYNC = "lastSync"
        private const val ATTEMPTS = 3
    }
}
