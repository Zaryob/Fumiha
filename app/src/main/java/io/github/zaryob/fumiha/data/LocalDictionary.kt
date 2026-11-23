package io.github.zaryob.fumiha.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import java.io.FilterInputStream
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

internal class LocalDictionary(private val context: Context, name: String = "dictionary.db") :
    SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE definitions (term TEXT PRIMARY KEY NOT NULL, definition TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun definition(word: String): String? {
        val turkish = word.key(TURKISH)
        val common = word.key(Locale.ROOT)
        return readableDatabase.rawQuery(
            "SELECT definition FROM definitions WHERE term IN (?, ?) ORDER BY term = ? DESC LIMIT 1",
            arrayOf(turkish, common, turkish),
        ).use { if (it.moveToFirst()) it.getString(0) else null }
    }

    suspend fun replaceFrom(uri: Uri) {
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
        bounded.bufferedReader().use { input ->
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.delete("definitions", null, null)
                var entries = 0
                db.compileStatement("INSERT OR REPLACE INTO definitions VALUES (?, ?)").use { insert ->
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
                            insert.bindString(1, term)
                            insert.bindString(2, definition)
                            insert.executeInsert()
                            entries++
                        }
                    }
                }
                if (entries == 0) throw IOException("No tab-separated entries")
                db.setTransactionSuccessful()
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
