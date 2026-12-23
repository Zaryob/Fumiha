package io.github.zaryob.fumiha.ink

class InkEditHistory<T> {
    private val undo = ArrayDeque<List<T>>()
    private val redo = ArrayDeque<List<T>>()
    val canRedo: Boolean get() = redo.isNotEmpty()
    val canUndo: Boolean get() = undo.isNotEmpty()

    /** How many steps can be taken back now. */
    val undoSteps: Int get() = undo.size

    /** The list a step back would lead to, without taking it. */
    fun peekUndo(): List<T>? = undo.lastOrNull()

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

    /**
     * The same steps for a sheet whose strokes are now kept in another list: every list a step
     * leads to is passed through [rewrite]. Null when one of them cannot be told in the new list;
     * then none of the steps leads back to it.
     */
    fun rewritten(rewrite: (List<T>) -> List<T>?): InkEditHistory<T>? {
        val moved = InkEditHistory<T>()
        for (step in undo) moved.undo.addLast(rewrite(step) ?: return null)
        for (step in redo) moved.redo.addLast(rewrite(step) ?: return null)
        return moved
    }

    /** Takes the steps of [later] after its own: they were made after these, on the same list. */
    fun append(later: InkEditHistory<T>) {
        for (step in later.undo) pushUndo(step)
        redo.clear()
        redo.addAll(later.redo)
    }

    private fun pushUndo(before: List<T>) {
        if (undo.size == INK_HISTORY_STEPS) undo.removeFirst()
        undo.addLast(before)
    }
}

/** How many steps back a page of handwriting can be taken. */
private const val INK_HISTORY_STEPS = 100
