package io.github.zaryob.fumiha.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.provider.OpenableColumns
import io.github.zaryob.fumiha.R
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

internal data class DictionarySource(val id: Long, val name: String)

internal class LocalDictionary(private val context: Context, name: String = "dictionary.db") :
    SQLiteOpenHelper(context, name, null, 2) {
    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE dictionaries (id INTEGER PRIMARY KEY, name TEXT NOT NULL, source TEXT UNIQUE)")
        db.execSQL("""
            CREATE TABLE definitions (
                dictionary INTEGER NOT NULL REFERENCES dictionaries(id) ON DELETE CASCADE,
                term TEXT NOT NULL, definition TEXT NOT NULL, PRIMARY KEY (dictionary, term)
            ) WITHOUT ROWID
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion == 1 && newVersion == 2)
        db.execSQL("ALTER TABLE definitions RENAME TO old_definitions")
        onCreate(db)
        db.execSQL("INSERT INTO dictionaries (id, name) SELECT 1, ? WHERE EXISTS (SELECT 1 FROM old_definitions)",
            arrayOf(context.getString(R.string.tools_dictionary_default_name)))
        db.execSQL("INSERT INTO definitions SELECT 1, term, definition FROM old_definitions")
        db.execSQL("DROP TABLE old_definitions")
    }

    fun sources(): List<DictionarySource> = readableDatabase.rawQuery("SELECT id, name FROM dictionaries ORDER BY id", null).use { rows ->
        buildList { while (rows.moveToNext()) add(DictionarySource(rows.getLong(0), rows.getString(1))) }
    }

    fun definition(word: String, dictionary: Long): String? {
        val turkish = word.key(TURKISH)
        val common = word.key(Locale.ROOT)
        return readableDatabase.rawQuery(
            "SELECT definition FROM definitions WHERE dictionary = ? AND term IN (?, ?) ORDER BY term = ? DESC LIMIT 1",
            arrayOf(dictionary.toString(), turkish, common, turkish),
        ).use { if (it.moveToFirst()) it.getString(0) else null }
    }

    suspend fun importFrom(uri: Uri): Long {
        val name = displayName(uri).substringBeforeLast('.').trim().take(120)
            .ifBlank { context.getString(R.string.tools_dictionary_default_name) }
        val job = coroutineContext
        return dictionaryInput(uri).limited(64L * 1024 * 1024).bufferedReader().use { input ->
            replace(name, uri.toString()) { add ->
                for (line in input.lineSequence()) {
                    job.ensureActive()
                    val separator = line.indexOf('\t')
                    if (separator < 1) continue
                    add(line.substring(0, separator).removePrefix("\uFEFF"), line.substring(separator + 1))
                }
            }
        }
    }

    suspend fun importStarDict(uris: List<Uri>): Long {
        val files = uris.associateBy { displayName(it).lowercase(Locale.ROOT) }
        val ifoName = files.keys.singleOrNull { it.endsWith(".ifo") }
            ?: throw IOException("Select one StarDict .ifo file")
        val ifo = files.getValue(ifoName)
        val base = ifoName.removeSuffix(".ifo")
        val index = files["$base.idx"] ?: files["$base.idx.gz"] ?: throw IOException("Missing StarDict index")
        val definitions = files["$base.dict"] ?: files["$base.dict.dz"] ?: throw IOException("Missing StarDict data")
        val synonyms = files["$base.syn"]
        val info = dictionaryInput(ifo).limited(64 * 1024).bufferedReader().use(StarDictInfo::read)
        val job = coroutineContext
        val temporary = java.io.File.createTempFile("stardict-", ".tmp", context.cacheDir)
        try {
            starDictInput(definitions, files["$base.dict"] == null).limited(MAX_STARDICT_DATA).use { stream ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        job.ensureActive()
                        val count = stream.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                }
            }
            java.io.RandomAccessFile(temporary, "r").use { data ->
                return replace(info.name, ifo.toString()) { add ->
                    starDictInput(index, files["$base.idx"] == null).use { words ->
                        readStarDictEntries(info, words, data, synonyms?.let(::dictionaryInput), job::ensureActive, add)
                    }
                }
            }
        } finally {
            temporary.delete()
        }
    }

    private fun displayName(uri: Uri): String {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0)?.let { name -> return name }
            }
        }
        return uri.lastPathSegment.orEmpty()
    }

    private fun dictionaryInput(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open dictionary")

    private fun starDictInput(uri: Uri, compressed: Boolean): InputStream {
        val stream = dictionaryInput(uri).buffered()
        if (!compressed) return stream
        try {
            return java.util.zip.GZIPInputStream(stream)
        } catch (error: IOException) {
            stream.close()
            throw error
        }
    }

    private fun replace(name: String, source: String, read: ((String, String) -> Unit) -> Unit): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("INSERT OR IGNORE INTO dictionaries (name, source) VALUES (?, ?)", arrayOf(name, source))
            db.execSQL("UPDATE dictionaries SET name = ? WHERE source = ?", arrayOf(name, source))
            val dictionary = db.rawQuery("SELECT id FROM dictionaries WHERE source = ?", arrayOf(source)).use {
                check(it.moveToFirst())
                it.getLong(0)
            }
            db.delete("definitions", "dictionary = ?", arrayOf(dictionary.toString()))
            var entries = 0
            db.compileStatement("INSERT OR REPLACE INTO definitions VALUES (?, ?, ?)").use { insert ->
                insert.bindLong(1, dictionary)
                read { word, raw ->
                    val definition = raw.trim().take(8_000)
                    if (definition.isNotBlank()) {
                        for (term in listOf(word.key(TURKISH), word.key(Locale.ROOT)).distinct()) {
                            if (term.isBlank() || term.length > 160) continue
                            insert.bindString(2, term)
                            insert.bindString(3, definition)
                            insert.executeInsert()
                            entries++
                        }
                    }
                }
            }
            if (entries == 0) throw IOException("No dictionary entries")
            db.setTransactionSuccessful()
            return dictionary
        } finally {
            db.endTransaction()
        }
    }

    private fun String.key(locale: Locale) =
        trim().trim { !it.isLetterOrDigit() }.lowercase(locale)

    private companion object {
        val TURKISH = Locale.forLanguageTag("tr")
    }
}

internal fun InputStream.limited(limit: Long): InputStream = object : FilterInputStream(this) {
    private var scanned = 0L

    override fun read(): Int = super.read().also { if (it != -1) count(1) }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        super.read(buffer, offset, length).also { if (it > 0) count(it) }

    private fun count(bytes: Int) {
        scanned += bytes
        if (scanned > limit) throw IOException("Input exceeds its size limit")
    }
}
