package io.github.zaryob.fumiha

internal class InkEditHistory<T> {
    private val undo = ArrayDeque<List<T>>()
    private val redo = ArrayDeque<List<T>>()
    val canRedo: Boolean get() = redo.isNotEmpty()
    val canUndo: Boolean get() = undo.isNotEmpty()

    fun record(before: List<T>) {
        pushUndo(before)
        redo.clear()
    }

    fun undo(current: List<T>): List<T>? {
        val previous = undo.removeLastOrNull() ?: return null
        redo.addLast(current)
        return previous
    }

    fun redo(current: List<T>): List<T>? {
        val next = redo.removeLastOrNull() ?: return null
        pushUndo(current)
        return next
    }

    private fun pushUndo(before: List<T>) {
        if (undo.size == INK_HISTORY_STEPS) undo.removeFirst()
        undo.addLast(before)
    }
}

/** How many steps back a page of handwriting can be taken. */
private const val INK_HISTORY_STEPS = 100
