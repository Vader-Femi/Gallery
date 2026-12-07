package com.femi.gallery.domain.edit

/**
 * Undo and Redo for the whole editor. An [EditState] is immutable, so a step is just the state to go back to. The
 * editor records the state from before a change (one step for a whole drag of a slider or of the crop box, not one
 * per movement), and a new change drops the steps that were undone, as in every editor.
 */
class EditHistory(private val limit: Int = DEFAULT_LIMIT) {
    private val undoStack = ArrayDeque<EditState>()
    private val redoStack = ArrayDeque<EditState>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Remembers [before], the state from before a change, as the one Undo goes back to. */
    fun record(before: EditState) {
        if (undoStack.lastOrNull() == before) return
        undoStack.addLast(before)
        while (undoStack.size > limit) undoStack.removeFirst()
        redoStack.clear()
    }

    /** The state to show after Undo (and [current] becomes the one Redo returns to), or null when there is none. */
    fun undo(current: EditState): EditState? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        return previous
    }

    /** The state to show after Redo (and [current] becomes the one Undo returns to), or null when there is none. */
    fun redo(current: EditState): EditState? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    companion object {
        const val DEFAULT_LIMIT = 100
    }
}
