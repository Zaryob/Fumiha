package io.github.zaryob.fumiha.state

import kotlin.math.roundToInt

/**
 * How many screens each file of a flowing book is laid out in, for numbering its pages by what the
 * person turns. A file's screens are known once it has been shown; until then they are reckoned from
 * its length ([starts] are the positions the files begin at, [total] how many the book has) and from
 * those that are known.
 *
 * A reckoned file that lies before the one being read keeps its number of screens, so that the pages
 * count on by one as they are turned. Shown at last, going back, it may turn out longer or shorter;
 * the difference is then taken up by those before it that are still reckoned.
 */
class BookScreens(private val starts: List<Int>, total: Int, saved: String = "") {
    private val lengths = starts.mapIndexed { index, start -> ((starts.getOrNull(index + 1) ?: (total + 1)) - start).coerceAtLeast(0) }
    private val known = IntArray(starts.size)
    private val given = IntArray(starts.size)

    init {
        for (pair in saved.split(',')) {
            val file = pair.substringBefore(':').toIntOrNull() ?: continue
            val count = pair.substringAfter(':', "").toIntOrNull() ?: continue
            if (file in known.indices && count in 1..MOST) known[file] = count
        }
    }

    /** [file] has been laid out in [count] screens. */
    fun measured(file: Int, count: Int) {
        if (file !in known.indices || count !in 1..MOST || known[file] == count) return
        val reckoned = given[file]
        val first = known[file] == 0
        known[file] = count
        given[file] = 0
        if (!first || reckoned == 0) return
        var over = reckoned - count
        for (before in file - 1 downTo 0) {
            if (over == 0) break
            if (known[before] > 0 || given[before] == 0) continue
            val next = (given[before] + over).coerceIn(1, MOST)
            over -= next - given[before]
            given[before] = next
        }
    }

    /** The screens of every file while [file] is being read. */
    fun counts(file: Int): List<Int> {
        val seen = known.indices.filter { known[it] > 0 && lengths[it] > 0 }
        val screens = seen.sumOf { known[it] }
        val length = seen.sumOf { lengths[it] }
        return known.indices.map { index ->
            when {
                known[index] > 0 -> known[index]
                given[index] > 0 -> given[index]
                lengths[index] == 0 -> 0
                else -> {
                    val reckoned = if (length == 0) lengths[index] else (lengths[index].toDouble() * screens / length).roundToInt()
                    reckoned.coerceIn(1, MOST).also { if (index < file) given[index] = it }
                }
            }
        }
    }

    /** What is known, for the next time the book is opened in this layout. */
    fun saved(): String = known.indices.filter { known[it] > 0 }.joinToString(",") { "$it:${known[it]}" }

    private companion object {
        const val MOST = 100_000
    }
}
