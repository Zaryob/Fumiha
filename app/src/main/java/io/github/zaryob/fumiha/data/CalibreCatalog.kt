package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat

import android.util.Base64
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

internal data class CalibreDownload(val url: URI, val format: BookFormat)
internal data class CalibreEntry(
    val title: String,
    val author: String,
    val catalog: URI?,
    val downloads: List<CalibreDownload>,
)
internal data class CalibreFeed(
    val url: URI,
    val title: String,
    val entries: List<CalibreEntry>,
    val next: URI?,
    val previous: URI?,
    val searchTemplate: String?,
)

internal class CalibreAuthentication : IOException()
internal class CalibreCatalog(val root: URI, private val username: String, private val password: String) {
    suspend fun feed(uri: URI): CalibreFeed = request(uri, "application/atom+xml") { response, finalUrl ->
        response.inputStream.limited(4L * 1024 * 1024).use { parseCalibreFeed(it, finalUrl, root) }
    }

    fun search(feed: CalibreFeed, query: String): URI? =
        feed.searchTemplate?.replace("{searchTerms}", URLEncoder.encode(query, Charsets.UTF_8.name()))
            ?.let { sameCalibreOrigin(root, feed.url, it) }

    suspend fun download(book: CalibreDownload, output: OutputStream) {
        request(book.url, book.format.mime) { response, _ ->
            val type = response.contentType.orEmpty().substringBefore(';').lowercase(Locale.ROOT)
            if (type in setOf("text/html", "application/json", "application/atom+xml")) {
                throw IOException("The download did not contain a book")
            }
            val buffer = ByteArray(64 * 1024)
            response.inputStream.limited(512L * 1024 * 1024).use { input ->
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
            }
        }
    }

    private suspend fun <T> request(
        uri: URI,
        accept: String,
        consume: suspend (HttpURLConnection, URI) -> T,
    ): T {
        var url = sameCalibreOrigin(root, root, uri.toString()) ?: throw IOException("Invalid catalog link")
        var authorization: String? = null
        repeat(6) {
            coroutineContext.ensureActive()
            val connection = url.toURL().openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 8_000
                connection.readTimeout = 12_000
                connection.setRequestProperty("Accept", accept)
                authorization?.let { connection.setRequestProperty("Authorization", it) }
                when (val status = connection.responseCode) {
                    200 -> return consume(connection, url)
                    401 -> {
                        if (authorization != null || username.isBlank()) throw CalibreAuthentication()
                        val challenges = connection.headerFields.entries
                            .filter { it.key?.equals("WWW-Authenticate", ignoreCase = true) == true }
                            .flatMap { it.value }
                        authorization = challenges.firstNotNullOfOrNull { calibreDigestHeader(it, url, username, password) }
                            ?: if (url.scheme.equals("https", ignoreCase = true) &&
                                challenges.any { it.startsWith("Basic ", ignoreCase = true) }) {
                                val credentials = Base64.encodeToString("$username:$password".toByteArray(), Base64.NO_WRAP)
                                "Basic $credentials"
                            } else throw CalibreAuthentication()
                    }
                    403 -> throw CalibreAuthentication()
                    301, 302, 303, 307, 308 -> {
                        url = connection.getHeaderField("Location")?.let { sameCalibreOrigin(root, url, it) }
                            ?: throw IOException("Invalid catalog redirect")
                        authorization = null
                    }
                    else -> throw IOException("Calibre returned HTTP $status")
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many Calibre redirects")
    }
}

internal fun calibreRoot(input: String): URI {
    val uri = URI(input.trim()).normalize()
    require(uri.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") && uri.host != null &&
        uri.userInfo == null && uri.query == null && uri.fragment == null)
    val path = uri.rawPath.trimEnd('/')
    return if (path.endsWith("/opds")) URI("${uri.scheme}://${uri.rawAuthority}$path")
    else URI("${uri.scheme}://${uri.rawAuthority}$path/opds")
}

internal fun sameCalibreOrigin(root: URI, base: URI, href: String): URI? = runCatching {
    val url = if (href.startsWith('?')) URI(base.toString().substringBefore('?') + href).normalize()
    else base.resolve(href).normalize()
    fun port(uri: URI) = if (uri.port != -1) uri.port else if (uri.scheme.equals("https", true)) 443 else 80
    url.takeIf { it.host != null && it.host.equals(root.host, true) && it.scheme.equals(root.scheme, true) &&
        port(it) == port(root) && it.userInfo == null && it.fragment == null }
}.getOrNull()

internal fun parseCalibreFeed(input: InputStream, page: URI, root: URI): CalibreFeed {
    val atom = "http://www.w3.org/2005/Atom"
    val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
    parser.setInput(input, null)
    if (parser.nextTag() != XmlPullParser.START_TAG || parser.name != "feed" || parser.namespace != atom) {
        throw IOException("Expected an OPDS Atom feed")
    }
    var title = ""
    var next: URI? = null
    var previous: URI? = null
    var search: String? = null
    val entries = mutableListOf<CalibreEntry>()
    var listing: MutableCalibreEntry? = null
    while (parser.next() != XmlPullParser.END_DOCUMENT) {
        if (parser.eventType == XmlPullParser.END_TAG && parser.depth == 2 && parser.name == "entry") {
            listing?.build()?.let(entries::add)
            listing = null
        }
        if (parser.eventType != XmlPullParser.START_TAG || parser.namespace != atom) continue
        when {
            parser.depth == 2 && parser.name == "entry" -> listing = MutableCalibreEntry()
            parser.depth == 2 && parser.name == "title" -> title = parser.nextText().trim().take(180)
            parser.depth == 3 && parser.name == "title" -> listing?.title = parser.nextText().trim().take(300)
            parser.depth == 4 && parser.name == "name" -> listing?.authors?.add(parser.nextText().trim().take(180))
            parser.name == "link" && parser.depth in 2..3 -> {
                val href = parser.getAttributeValue(null, "href") ?: continue
                val rel = parser.getAttributeValue(null, "rel").orEmpty()
                val type = parser.getAttributeValue(null, "type").orEmpty().substringBefore(';')
                if (parser.depth == 2 && rel == "search" && "{searchTerms}" in href) {
                    if (sameCalibreOrigin(root, page, href.replace("{searchTerms}", "fumiha")) != null) search = href
                    continue
                }
                val url = sameCalibreOrigin(root, page, href) ?: continue
                if (parser.depth == 2) {
                    if (rel == "next") next = url
                    if (rel == "previous") previous = url
                } else if (rel == "http://opds-spec.org/acquisition" || rel == "http://opds-spec.org/acquisition/open-access") {
                    val format = BookFormat.entries.firstOrNull { it.mime.equals(type, ignoreCase = true) }
                        ?: BookFormat.detect(url.path.substringAfterLast('/'), type)
                    if (format != null) listing?.downloads?.add(CalibreDownload(url, format))
                } else if (type == "application/atom+xml" && rel in setOf("", "subsection", "http://opds-spec.org/subsection")) {
                    listing?.catalog = url
                }
            }
        }
    }
    return CalibreFeed(page, title, entries, next, previous, search)
}

private class MutableCalibreEntry {
    var title = ""
    val authors = mutableListOf<String>()
    var catalog: URI? = null
    val downloads = mutableListOf<CalibreDownload>()

    fun build(): CalibreEntry? = title.takeIf { it.isNotBlank() && (catalog != null || downloads.isNotEmpty()) }?.let {
        CalibreEntry(it, authors.filter(String::isNotBlank).joinToString(", "), catalog, downloads.distinctBy { link -> link.format })
    }
}
