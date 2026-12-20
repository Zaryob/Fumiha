package io.github.zaryob.fumiha

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import io.github.zaryob.fumiha.data.digest
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.PositionsService

/**
 * The reading positions of one book as they were worked out before.
 *
 * Counting a book's positions reads it through on every opening. The list only changes when the
 * file does, so each book keeps its own in the cache, keyed by the file's size and time and by the
 * app's version, and the EPUB engine takes it from its positions service instead of counting again.
 */
internal class EpubPositionsCache private constructor(
    private val file: File,
    private val readingOrder: List<String>,
) {
    /** The positions saved for this book, or null when there are none for this exact file. */
    fun read(): List<List<Locator>>? = runCatching {
        val root = JSONObject(file.readText())
        if (root.optInt(VERSION_KEY) != VERSION) return@runCatching null
        val order = root.optJSONArray(ORDER_KEY) ?: return@runCatching null
        if (order.length() != readingOrder.size) return@runCatching null
        for (index in readingOrder.indices) {
            if (order.optString(index) != readingOrder[index]) return@runCatching null
        }
        val positions = root.optJSONArray(POSITIONS_KEY) ?: return@runCatching null
        if (positions.length() == 0) return@runCatching null
        val resources = ArrayList<List<Locator>>(positions.length())
        for (index in 0 until positions.length()) {
            val resource = positions.optJSONArray(index) ?: return@runCatching null
            val locators = ArrayList<Locator>(resource.length())
            for (position in 0 until resource.length()) {
                val locator = resource.optJSONObject(position) ?: return@runCatching null
                val parsed = Locator.fromJSON(locator) ?: return@runCatching null
                locators.add(parsed)
            }
            resources.add(locators)
        }
        resources
    }.getOrNull()

    /** Keeps [positions] for the next opening, leaving the old ones in place if they cannot be written. */
    fun write(positions: List<List<Locator>>) {
        try {
            val root = JSONObject()
                .put(VERSION_KEY, VERSION)
                .put(ORDER_KEY, JSONArray(readingOrder))
                .put(POSITIONS_KEY, JSONArray().apply {
                    for (resource in positions) {
                        put(JSONArray().apply { for (position in resource) put(position.toJSON()) })
                    }
                })
            file.parentFile?.mkdirs()
            val temporary = File(file.parentFile, file.name + ".tmp")
            temporary.writeText(root.toString())
            if (!temporary.renameTo(file)) temporary.delete()
        } catch (_: Exception) {
            // A full or unwritable cache only costs the next opening its work.
        }
    }

    companion object {
        /** A change in how the reader lays positions out changes this, so old lists are not read. */
        private const val VERSION = 1
        private const val VERSION_KEY = "version"
        private const val ORDER_KEY = "order"
        private const val POSITIONS_KEY = "positions"

        /**
         * Where [uri]'s positions are kept, or null when there is no stable stamp for the file.
         *
         * The count is worked out on the pages as the reader serves them, hyphenation script and
         * all, so the key carries the app's version code as well as the file's own stamp. This
         * cache outlives an update, and one that changes the script or any other page transform
         * would leave the old, differently counted positions to be read as if they still held.
         */
        fun forBook(context: Context, uri: Uri, readingOrder: List<String>): EpubPositionsCache? {
            val (size, modified) = stamp(context, uri) ?: return null
            val key = "$VERSION:${BuildConfig.VERSION_CODE}:$uri:$size:$modified".digest()
            return EpubPositionsCache(File(context.cacheDir, "epub-positions/$key.json"), readingOrder)
        }

        private fun stamp(context: Context, uri: Uri): Pair<Long, Long>? {
            if (uri.scheme == "file") {
                val file = uri.path?.let(::File) ?: return null
                if (!file.isFile) return null
                val size = file.length()
                val modified = file.lastModified()
                return if (size > 0 && modified > 0) size to modified else null
            }
            // A provider that does not say when the file changed gives no safe key, so nothing is kept.
            val size = queryLong(context, uri, OpenableColumns.SIZE) ?: return null
            val modified = queryLong(context, uri, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                ?: queryLong(context, uri, MediaStore.MediaColumns.DATE_MODIFIED) ?: return null
            return if (size > 0 && modified > 0) size to modified else null
        }

        private fun queryLong(context: Context, uri: Uri, column: String): Long? = runCatching {
            context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
            }
        }.getOrNull()
    }
}

/** The engine's positions service, answering from [cached] or working the positions out and keeping them. */
internal class CachedPositionsService(
    private val engine: PositionsService?,
    private val cached: List<List<Locator>>?,
    private val keep: (List<List<Locator>>) -> Unit,
) : PositionsService {
    private var positions = cached

    override suspend fun positionsByReadingOrder(): List<List<Locator>> {
        positions?.let { return it }
        return (engine?.positionsByReadingOrder() ?: emptyList()).also {
            positions = it
            keep(it)
        }
    }

    override fun close() = engine?.close() ?: Unit
}
