package io.github.zaryob.fumiha.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.provider.OpenableColumns
import io.github.zaryob.fumiha.R
import io.github.zaryob.fumiha.state.DictionarySource
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

internal class MissingStarDictFiles : IOException("Missing StarDict information, index or data file")
internal class UnsupportedDictionary : IOException("No supported dictionary found in archive")

internal class LocalDictionary(private val context: Context, name: String = "dictionary.db") :
    SQLiteOpenHelper(context, name, null, 3) {
    init { setWriteAheadLoggingEnabled(true) }

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE dictionaries (
                id INTEGER PRIMARY KEY, name TEXT NOT NULL, source TEXT UNIQUE, html INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE definitions (
                dictionary INTEGER NOT NULL REFERENCES dictionaries(id) ON DELETE CASCADE,
                term TEXT NOT NULL, definition TEXT NOT NULL, PRIMARY KEY (dictionary, term)
            ) WITHOUT ROWID
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion in 1..2 && newVersion == 3)
        if (oldVersion == 2) {
            db.execSQL("ALTER TABLE dictionaries ADD COLUMN html INTEGER NOT NULL DEFAULT 0")
            return
        }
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

    fun remove(id: Long): Boolean = writableDatabase.delete("dictionaries", "id = ?", arrayOf(id.toString())) > 0

    fun definition(word: String, dictionary: Long): String? {
        val turkish = word.key(TURKISH)
        val common = word.key(Locale.ROOT)
        return readableDatabase.rawQuery(
            """
                SELECT definition, html FROM definitions JOIN dictionaries ON dictionaries.id = definitions.dictionary
                WHERE dictionary = ? AND term IN (?, ?) ORDER BY term = ? DESC
            """.trimIndent(),
            arrayOf(dictionary.toString(), turkish, common, turkish),
        ).use { rows ->
            while (rows.moveToNext()) {
                val stored = rows.getString(0)
                val definition = if (rows.getInt(1) == 0) stored else starDictMarkupText(stored).take(MAX_DEFINITION_CHARS)
                if (definition.isNotBlank()) return@use definition
            }
            null
        }
    }

    suspend fun importFrom(uris: List<Uri>, onProgress: (Int) -> Unit = {}): Long {
        val selected = uris.distinct().map { it to displayName(it) }
        if (selected.isEmpty()) throw IOException("No dictionary selected")
        if (selected.size == 1) {
            val (uri, name) = selected.single()
            val key = name.lowercase(Locale.ROOT)
            if (isDictionaryArchive(key)) return importArchive(uri, key, onProgress)
            if (!starDictSuffixes.any(key::endsWith)) {
                return importText(dictionaryInput(uri), name, uri.toString())
            }
        }
        val files = selected.associate { (uri, name) -> name.lowercase(Locale.ROOT) to uri }.toMutableMap()
        if (files.size != selected.size) throw IOException("Duplicate dictionary filenames")
        val ifoName = files.keys.singleOrNull { it.endsWith(".ifo") } ?: throw MissingStarDictFiles()
        val ifo = files.getValue(ifoName)
        if (selected.size == 1 && ifo.scheme == "file") {
            val base = ifoName.removeSuffix(".ifo")
            ifo.path?.let(::File)?.parentFile?.listFiles()?.forEach { file ->
                val name = file.name.lowercase(Locale.ROOT)
                if (file.isFile && starDictSuffixes.any { "$base$it" == name }) {
                    files.putIfAbsent(name, Uri.fromFile(file))
                }
            }
        }
        return importStarDict(ifoName, files.keys, ifo.toString(), onProgress) { dictionaryInput(files.getValue(it)) }
    }

    private suspend fun importText(stream: InputStream, filename: String, source: String): Long {
        val compressed = filename.endsWith(".gz", ignoreCase = true)
        val name = filename.let { if (compressed) it.dropLast(3) else it }.substringBeforeLast('.').trim().take(120)
            .ifBlank { context.getString(R.string.tools_dictionary_default_name) }
        val job = coroutineContext
        return stream.decompress(compressed).limited(64L * 1024 * 1024).bufferedReader().use { input ->
            replace(name, source) { add ->
                for (line in input.lineSequence()) {
                    job.ensureActive()
                    val separator = line.indexOf('\t')
                    if (separator < 1) continue
                    add(line.substring(0, separator).removePrefix("\uFEFF"), line.substring(separator + 1))
                }
            }
        }
    }

    private suspend fun importArchive(uri: Uri, name: String, onProgress: (Int) -> Unit): Long {
        val job = coroutineContext
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "dictionary-").toFile()
        try {
            val files = dictionaryInput(uri).buffered().use { unpackDictionary(it, name, directory, job::ensureActive) }
            val source = uri.toString()
            val information = files.keys.filter { it.endsWith(".ifo") }
            if (information.isNotEmpty()) {
                val ifo = information.singleOrNull() ?: throw MissingStarDictFiles()
                return importStarDict(ifo, files.keys, source, onProgress) { files.getValue(it).inputStream() }
            }
            val gcide = files.keys.filter(::isGcideVolume).sorted()
            if (gcide.isNotEmpty()) {
                val folder = gcide.first().substringBeforeLast('/', "").substringAfterLast('/')
                val version = folder.substringAfter("gcide-", "").takeIf { it.length < 20 && it.firstOrNull()?.isDigit() == true }
                return replace(if (version == null) "GCIDE" else "GCIDE $version", source) { add ->
                    for ((index, volume) in gcide.withIndex()) {
                        files.getValue(volume).bufferedReader(Charsets.ISO_8859_1).use { readGcide(it, job::ensureActive, add) }
                        if (index < gcide.lastIndex) onProgress((index + 1) * 100 / gcide.size)
                    }
                }
            }
            val banks = files.keys.filter(::isYomitanTermBank).sortedBy(::yomitanBankNumber)
            if (banks.isNotEmpty()) {
                val title = files.entries.firstOrNull { it.key.substringAfterLast('/') == "index.json" }
                    ?.let { index -> runCatching { index.value.bufferedReader().use(::yomitanTitle) }.getOrNull() }
                    ?: name.substringAfterLast('/').substringBeforeLast('.')
                return replace(title, source, merge = true) { add ->
                    val terms = YomitanTerms(add)
                    for ((index, bank) in banks.withIndex()) {
                        files.getValue(bank).bufferedReader().use { terms.read(it, job::ensureActive) }
                        if (index < banks.lastIndex) onProgress((index + 1) * 100 / banks.size)
                    }
                    terms.finish()
                }
            }
            val text = files.keys.singleOrNull { it.endsWith(".tsv") || it.endsWith(".tsv.gz") }
                ?: throw UnsupportedDictionary()
            return importText(files.getValue(text).inputStream(), text.substringAfterLast('/'), source)
        } finally {
            directory.deleteRecursively()
        }
    }

    private suspend fun importStarDict(
        ifoName: String, names: Set<String>, source: String, onProgress: (Int) -> Unit, open: (String) -> InputStream,
    ): Long {
        val base = ifoName.removeSuffix(".ifo")
        val index = listOf("$base.idx", "$base.idx.gz").firstOrNull(names::contains) ?: throw MissingStarDictFiles()
        val definitions = listOf("$base.dict", "$base.dict.dz", "$base.dict.gz").firstOrNull(names::contains)
            ?: throw MissingStarDictFiles()
        val synonyms = "$base.syn".takeIf(names::contains)
        val info = open(ifoName).limited(64 * 1024).bufferedReader().use(StarDictInfo::read)
        val job = coroutineContext
        val temporary = File.createTempFile("stardict-", ".tmp", context.cacheDir)
        try {
            open(definitions).decompress(!definitions.endsWith(".dict")).limited(MAX_STARDICT_DATA).use { stream ->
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
            RandomAccessFile(temporary, "r").use { data ->
                return replace(info.name, source, html = info.htmlDefinitions) { add ->
                    open(index).decompress(index.endsWith(".gz")).use { words ->
                        readStarDictEntries(info, words, data, synonyms?.let(open), job::ensureActive, onProgress, add)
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
                if (it.moveToFirst()) it.getString(0)?.takeIf(String::isNotBlank)?.let { name -> return name }
            }
        }
        return uri.lastPathSegment.orEmpty()
    }

    private fun dictionaryInput(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open dictionary")

    private fun InputStream.decompress(compressed: Boolean): InputStream {
        val stream = buffered()
        if (!compressed) return stream
        try {
            return GZIPInputStream(stream, 32 * 1024)
        } catch (error: IOException) {
            stream.close()
            throw error
        }
    }

    /**
     * Fills the dictionary named [name] anew with what [read] adds. With [merge], words added more than
     * once keep all their entries, as words that are written or read alike need; otherwise the last wins.
     */
    private fun replace(
        name: String,
        source: String,
        html: Boolean = false,
        merge: Boolean = false,
        read: ((String, String) -> Unit) -> Unit,
    ): Long {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            db.execSQL("INSERT OR IGNORE INTO dictionaries (name, source) VALUES (?, ?)", arrayOf(name, source))
            db.execSQL("UPDATE dictionaries SET name = ?, html = ? WHERE source = ?", arrayOf<Any>(name, if (html) 1 else 0, source))
            val dictionary = db.rawQuery("SELECT id FROM dictionaries WHERE source = ?", arrayOf(source)).use {
                check(it.moveToFirst())
                it.getLong(0)
            }
            db.delete("definitions", "dictionary = ?", arrayOf(dictionary.toString()))
            var entries = 0
            val append = if (merge) db.compileStatement(MERGE_DEFINITION).also { it.bindLong(2, dictionary) } else null
            db.compileStatement("INSERT OR REPLACE INTO definitions VALUES (?, ?, ?)").use { insert ->
                insert.bindLong(1, dictionary)
                read { word, raw ->
                    val definition = if (html) raw.trim() else raw.trim().take(MAX_DEFINITION_CHARS)
                    if (definition.isNotBlank()) {
                        for (term in listOf(word.key(TURKISH), word.key(Locale.ROOT)).distinct()) {
                            if (term.isBlank() || term.length > 160) continue
                            entries++
                            if (append != null) {
                                append.bindString(1, definition)
                                append.bindString(3, term)
                                if (append.executeUpdateDelete() > 0) continue
                            }
                            insert.bindString(2, term)
                            insert.bindString(3, definition)
                            insert.execute()
                        }
                    }
                }
            }
            append?.close()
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
        const val MAX_DEFINITION_CHARS = 8_000
        // An entry that has grown long takes no more: the panel is no place for pages of homophones.
        const val MERGE_DEFINITION = "UPDATE definitions SET definition = CASE WHEN length(definition) < 6000 " +
            "THEN definition || char(10) || char(10) || ?1 ELSE definition END WHERE dictionary = ?2 AND term = ?3"
        val TURKISH = Locale.forLanguageTag("tr")
        val starDictSuffixes = listOf(".ifo", ".idx", ".idx.gz", ".dict", ".dict.dz", ".dict.gz", ".syn")
    }
}

/** What a dictionary is called while it is being added: its file without the ending, of several files the one that describes the rest. */
internal fun dictionaryFileName(files: List<String>): String {
    val named = files.filter { it.isNotBlank() }
    val file = named.firstOrNull { it.endsWith(".ifo", ignoreCase = true) } ?: named.firstOrNull() ?: return ""
    val ending = Regex("(\\.(tar|ifo|idx|dict|syn|tsv|txt|zip|gz|dz|xz|bz2|tgz))+$", RegexOption.IGNORE_CASE)
    return file.replace(ending, "").ifBlank { file }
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
