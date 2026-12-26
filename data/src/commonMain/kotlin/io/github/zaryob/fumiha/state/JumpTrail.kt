package io.github.zaryob.fumiha.state

/**
 * The places a reader left by jumping, so they can go back through them and forward again, as a
 * browser does with pages. Turning pages is not a jump: going back returns to the page the jump
 * was made from, and the way forward to the page that was then being read.
 */
class JumpTrail<T : Any> {
    private val behind = ArrayDeque<T>()
    private val ahead = ArrayDeque<T>()
    val canGoBack get() = behind.isNotEmpty()
    val canGoForward get() = ahead.isNotEmpty()

    /** A jump is made away from [from]. What lay ahead is given up, as with a new link in a browser. */
    fun leave(from: T) {
        ahead.clear()
        if (behind.lastOrNull() == from) return
        behind.addLast(from)
        if (behind.size > LIMIT) behind.removeFirst()
    }

    /** The last place left, with [here] kept as the way forward; null when there is none. */
    fun back(here: T): T? = behind.removeLastOrNull()?.also { ahead.addLast(here) }

    fun forward(here: T): T? = ahead.removeLastOrNull()?.also { behind.addLast(here) }

    /** Where back would lead. */
    fun peekBack(): T? = behind.lastOrNull()

    fun clear() {
        behind.clear()
        ahead.clear()
    }

    private companion object { const val LIMIT = 50 }
}

/** How many page turns the foot line goes on offering the way back from a jump. */
const val RETURN_OFFER_TURNS = 3

/**
 * What is left of the offer of the way back, of which [left] turns remained: a jump makes it anew,
 * each page the reader turns brings it one nearer its end, and without a way back there is none.
 */
fun returnOfferAfter(left: Int, jumped: Boolean, turned: Boolean, canReturn: Boolean): Int = when {
    !canReturn -> 0
    jumped -> RETURN_OFFER_TURNS
    turned -> (left - 1).coerceAtLeast(0)
    else -> left
}
