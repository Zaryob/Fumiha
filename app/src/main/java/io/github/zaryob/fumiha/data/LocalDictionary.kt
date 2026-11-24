package io.github.zaryob.fumiha.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.provider.OpenableColumns
import io.github.zaryob.fumiha.R
import java.io.FilterInputStream
import java.io.IOException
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
        val resolver = context.contentResolver
        val displayName = if (uri.scheme == "content") {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } else uri.lastPathSegment
        val name = displayName.orEmpty().substringBeforeLast('.').trim().take(120)
            .ifBlank { context.getString(R.string.tools_dictionary_default_name) }
        val raw = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open dictionary")
        val bounded = object : FilterInputStream(raw) {
            private var scanned = 0L
            override fun read(): Int = super.read().also { if (it != -1) count(1) }
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                super.read(buffer, offset, length).also { if (it > 0) count(it) }

            private fun count(bytes: Int) {
                scanned += bytes
                if (scanned > 64L * 1024 * 1024) throw IOException("Dictionary exceeds 64 MiB")
            }
        }
        return bounded.bufferedReader().use { input ->
            val db = writableDatabase
            db.beginTransaction()
            try {
                val source = uri.toString()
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
                    for (line in input.lineSequence()) {
                        coroutineContext.ensureActive()
                        val separator = line.indexOf('\t')
                        if (separator < 1) continue
                        val word = line.substring(0, separator).removePrefix("\uFEFF")
                        val terms = listOf(word.key(TURKISH), word.key(Locale.ROOT)).distinct()
                        val definition = line.substring(separator + 1).trim().take(8_000)
                        if (definition.isBlank()) continue
                        for (term in terms) {
                            if (term.isBlank() || term.length > 160) continue
                            insert.bindString(2, term)
                            insert.bindString(3, definition)
                            insert.executeInsert()
                            entries++
                        }
                    }
                }
                if (entries == 0) throw IOException("No tab-separated entries")
                db.setTransactionSuccessful()
                dictionary
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun String.key(locale: Locale) =
        trim().trim { !it.isLetterOrDigit() }.lowercase(locale)

    private companion object {
        val TURKISH = Locale.forLanguageTag("tr")
    }
}
