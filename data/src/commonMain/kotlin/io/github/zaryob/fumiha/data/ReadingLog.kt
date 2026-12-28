package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.normalizeUnicodeNfc

/**
 * A book's file, by which two devices know they hold the same book: its name, form and size. The
 * title and the author are read out of the file by each system in its own way and may come out
 * different, so they only count where the size was never learned and the name alone says too little.
 */
data class BookFile(
    val filename: String,
    val format: String,
    val size: Long,
    val title: String = "",
    val author: String = "",
)

/** A name that has been through a Mac holds its accents as marks of their own; it is the same name. */
val BackupBookKey.file: BookFile
    get() {
        val name = normalizeUnicodeNfc(filename)
        return if (size > 0) BookFile(name, format.name, size) else BookFile(name, format.name, 0, title, author)
    }

/** A stretch of reading, from [start] up to [end], in milliseconds since 1970. */
data class ReadSpan(val start: Long, val end: Long) {
    val millis: Long get() = end - start
}

/** On how many days a book was read, and for how long in all. */
data class BookRead(val days: Int, val millis: Long)

/** When one book was read on one device: stretches in order, none touching the next. */
data class ReadTime(val device: String, val book: BookFile, val spans: List<ReadSpan>)

/**
 * All the reading time the devices know of, each stretch under the device it was read on.
 *
 * Two logs are joined by laying their stretches over each other, book by book and device by device.
 * What both hold falls on itself, so joining the same logs again, in any order and through any
 * number of clouds, always comes to the same log; nothing in it is ever taken away.
 */
class ReadingLog private constructor(val times: List<ReadTime>) {
    val isEmpty: Boolean get() = times.isEmpty()

    operator fun plus(other: ReadingLog): ReadingLog =
        if (other.isEmpty) this else if (isEmpty) other else of(times + other.times)

    override fun equals(other: Any?): Boolean = other is ReadingLog && other.times == times
    override fun hashCode(): Int = times.hashCode()

    /** Everything read, on whichever device: a minute read on two of them at once is one minute. */
    private val whole: List<ReadSpan> by lazy { joinSpans(times.flatMap { it.spans }) }

    private val byBook: Map<BookFile, List<ReadSpan>> by lazy {
        times.groupBy({ it.book }, { it.spans }).mapValues { (_, spans) -> joinSpans(spans.flatten()) }
    }

    fun totalMillis(): Long = whole.sumOf { it.millis }

    /** Time read on each of the days that [boundaries] stand between; what runs past midnight is shared out. */
    fun daysMillis(boundaries: List<Long>): List<Long> {
        val days = LongArray((boundaries.size - 1).coerceAtLeast(0))
        if (days.isEmpty()) return emptyList()
        var day = 0
        for (span in whole) {
            while (day < days.size && boundaries[day + 1] <= span.start) day++
            var index = day
            while (index < days.size && boundaries[index] < span.end) {
                days[index] += (minOf(span.end, boundaries[index + 1]) - maxOf(span.start, boundaries[index])).coerceAtLeast(0)
                index++
            }
        }
        return days.toList()
    }

    /** What was read of [book] on every device; [dayOf] tells the day a moment lies in where the reader is. */
    fun bookRead(book: BookFile, dayOf: (Long) -> Long): BookRead {
        val spans = byBook[book].orEmpty()
        return BookRead(spans.map { dayOf(it.start) }.distinct().size, spans.sumOf { it.millis })
    }

    /** Time read in each book, ever. */
    fun booksMillis(): Map<BookFile, Long> = byBook.mapValues { (_, spans) -> spans.sumOf { it.millis } }

    /** Time read in each book from [from] up to [to]; a book not read then is left out. */
    fun booksMillis(from: Long, to: Long): Map<BookFile, Long> = byBook.mapValues { (_, spans) ->
        spans.sumOf { (minOf(it.end, to) - maxOf(it.start, from)).coerceAtLeast(0) }
    }.filterValues { it > 0 }

    /**
     * The log as it stands in the sync file. A book is written once and then known by its number; a
     * stretch is two short numbers, the pause before it and its length, so a session read costs
     * about a dozen bytes and a year of them some tens of kilobytes.
     */
    fun toJson(): String = buildString {
        val books = times.map { it.book }.distinct()
        val number = books.withIndex().associate { (index, book) -> book to index }
        append("{\"books\":[")
        books.forEachIndexed { index, book ->
            if (index > 0) append(',')
            append('[')
            appendQuoted(book.filename)
            append(',')
            appendQuoted(book.format)
            append(',').append(book.size)
            if (book.title.isNotEmpty() || book.author.isNotEmpty()) {
                append(',')
                appendQuoted(book.title)
                append(',')
                appendQuoted(book.author)
            }
            append(']')
        }
        append("],\"read\":{")
        times.groupBy { it.device }.entries.forEachIndexed { index, (device, read) ->
            if (index > 0) append(',')
            appendQuoted(device)
            append(":{")
            read.forEachIndexed { at, time ->
                if (at > 0) append(',')
                append('"').append(number.getValue(time.book)).append("\":\"").append(writeSpans(time.spans)).append('"')
            }
            append('}')
        }
        append("}}")
    }

    companion object {
        val EMPTY = ReadingLog(emptyList())

        /** A log of [times], which may name one book on one device more than once. */
        fun of(times: List<ReadTime>): ReadingLog = ReadingLog(
            times.groupBy { it.device to it.book }
                .mapNotNull { (key, read) ->
                    val spans = joinSpans(read.flatMap { it.spans })
                    if (spans.isEmpty()) null else ReadTime(key.first, key.second, spans)
                }
                .sortedWith(
                    compareBy({ it.device }, { it.book.filename }, { it.book.format }, { it.book.size }, { it.book.title }, { it.book.author }),
                ),
        )

        /** Reads what [toJson] wrote; throws when it cannot, since a log half read must not be taken for a whole one. */
        internal fun read(fields: Map<*, *>): ReadingLog {
            val books = (fields["books"] as List<*>).map { entry ->
                val book = entry as List<*>
                BookFile(
                    book[0] as String, book[1] as String, (book[2] as Number).toLong(),
                    book.getOrNull(3) as String? ?: "", book.getOrNull(4) as String? ?: "",
                )
            }
            return of(
                (fields["read"] as Map<*, *>).flatMap { (device, read) ->
                    (read as Map<*, *>).map { (number, spans) ->
                        ReadTime(device as String, books[(number as String).toInt()], readSpans(spans as String))
                    }
                },
            )
        }
    }
}

/** Puts stretches in order and makes one of those that overlap or touch; an empty one goes. */
fun joinSpans(spans: List<ReadSpan>): List<ReadSpan> {
    val out = ArrayList<ReadSpan>()
    for (span in spans.filter { it.end > it.start }.sortedBy { it.start }) {
        val last = out.lastOrNull()
        if (last == null || span.start > last.end) out += span
        else if (span.end > last.end) out[out.lastIndex] = ReadSpan(last.start, span.end)
    }
    return out
}

private const val SPAN_RADIX = 36

/** Stretches in order as numbers in turn: the pause since the last one ended (at first, since 1970) and the length. */
fun writeSpans(spans: List<ReadSpan>): String = buildString {
    var at = 0L
    for (span in spans) {
        if (isNotEmpty()) append(' ')
        append((span.start - at).toString(SPAN_RADIX)).append(' ').append(span.millis.toString(SPAN_RADIX))
        at = span.end
    }
}

/** Reads what [writeSpans] wrote. */
@Throws(IllegalArgumentException::class)
fun readSpans(raw: String): List<ReadSpan> {
    if (raw.isEmpty()) return emptyList()
    val numbers = raw.split(' ').map { it.toLong(SPAN_RADIX) }
    require(numbers.size % 2 == 0) { "A stretch without its length" }
    var at = 0L
    return numbers.chunked(2) { (pause, length) ->
        val start = at + pause
        at = start + length
        ReadSpan(start, at)
    }
}
