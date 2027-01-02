package com.sajjadamin.bikolpo.core.typing

/**
 * Bounded per-editor-session Undo / Redo manager supporting coalesced typing,
 * voice commits, voice selection replacements, auto-punctuation rewrites,
 * Pick-to-Fix replacements/deletes, clipboard pastes, and smart deletions.
 */
class ImeUndoManager(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    enum class UndoKind {
        TYPING_COALESCED,
        DIRECT_INSERT,
        REPLACE,
        VOICE_COMMIT,
        AUTO_PUNCTUATION,
        PICK_TO_FIX,
        CLIPBOARD_PASTE,
        DELETE
    }

    data class UndoEntry(
        val kind: UndoKind,
        val deletedText: String,
        val insertedText: String,
        val canCoalesce: Boolean = false
    )

    data class EditPlan(
        val deleteBefore: Int,
        val commitText: String,
        val entry: UndoEntry
    )

    private val undoStack = ArrayDeque<UndoEntry>()
    private val redoStack = ArrayDeque<UndoEntry>()

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    val undoCount: Int
        get() = undoStack.size

    val redoCount: Int
        get() = redoStack.size

    fun reset() {
        undoStack.clear()
        redoStack.clear()
    }

    /**
     * Records sequential manual typing, coalescing characters into word chunks
     * bounded by whitespace/newlines or 32 characters.
     */
    fun recordTypingInsert(text: String) {
        if (text.isEmpty()) return
        redoStack.clear()

        val endsWithBoundary = text.last().isWhitespace()
        val startsWithBoundary = text.first().isWhitespace()

        val top = undoStack.lastOrNull()
        if (top != null &&
            top.kind == UndoKind.TYPING_COALESCED &&
            top.canCoalesce &&
            top.deletedText.isEmpty() &&
            !startsWithBoundary &&
            top.insertedText.length + text.length <= MAX_COALESCE_CHARS
        ) {
            undoStack.removeLast()
            undoStack.addLast(
                top.copy(
                    insertedText = top.insertedText + text,
                    canCoalesce = !endsWithBoundary
                )
            )
            return
        }

        // If user just finished a word with a single space, attach it cleanly as end of word chunk.
        if (top != null &&
            top.kind == UndoKind.TYPING_COALESCED &&
            top.canCoalesce &&
            top.deletedText.isEmpty() &&
            text == " " &&
            top.insertedText.length < MAX_COALESCE_CHARS
        ) {
            undoStack.removeLast()
            undoStack.addLast(
                top.copy(
                    insertedText = top.insertedText + text,
                    canCoalesce = false
                )
            )
            return
        }

        pushUndo(
            UndoEntry(
                kind = UndoKind.TYPING_COALESCED,
                deletedText = "",
                insertedText = text,
                canCoalesce = !endsWithBoundary
            )
        )
    }

    /**
     * Records an atomic reversible editor mutation (e.g. voice commit, auto-punctuation rewrite,
     * Pick-to-Fix replacement, clipboard paste, or deletion).
     */
    fun recordMutation(
        kind: UndoKind,
        deletedText: String,
        insertedText: String
    ) {
        if (deletedText.isEmpty() && insertedText.isEmpty()) return
        if (deletedText == insertedText) return
        redoStack.clear()
        pushUndo(
            UndoEntry(
                kind = kind,
                deletedText = deletedText,
                insertedText = insertedText,
                canCoalesce = false
            )
        )
    }

    fun peekUndoExpectedSuffixLength(): Int = undoStack.lastOrNull()?.insertedText?.length ?: 0

    fun peekRedoExpectedSuffixLength(): Int = redoStack.lastOrNull()?.deletedText?.length ?: 0

    /**
     * Plans the exact inverse edit for the top Undo entry after verifying that [beforeCursor]
     * still ends with `entry.insertedText`. On external-edit mismatch, clears stacks safely
     * and returns null so the editor text is never corrupted.
     */
    fun planUndo(beforeCursor: String): EditPlan? {
        val entry = undoStack.lastOrNull() ?: return null
        if (entry.insertedText.isNotEmpty() && !beforeCursor.endsWith(entry.insertedText)) {
            reset()
            return null
        }
        undoStack.removeLast()
        redoStack.addLast(entry)
        return EditPlan(
            deleteBefore = entry.insertedText.length,
            commitText = entry.deletedText,
            entry = entry
        )
    }

    /**
     * Plans the forward replay for the top Redo entry after verifying that [beforeCursor]
     * ends with `entry.deletedText`.
     */
    fun planRedo(beforeCursor: String): EditPlan? {
        val entry = redoStack.lastOrNull() ?: return null
        if (entry.deletedText.isNotEmpty() && !beforeCursor.endsWith(entry.deletedText)) {
            redoStack.clear()
            return null
        }
        redoStack.removeLast()
        pushUndo(entry)
        return EditPlan(
            deleteBefore = entry.deletedText.length,
            commitText = entry.insertedText,
            entry = entry
        )
    }

    private fun pushUndo(entry: UndoEntry) {
        undoStack.addLast(entry)
        while (undoStack.size > maxEntries) {
            undoStack.removeFirst()
        }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 30
        private const val MAX_COALESCE_CHARS = 32
    }
}

/**
 * Formats deliberate post-selection voice replacements so replacing a selected word
 * preserves existing spaces cleanly without introducing double spaces or glued words.
 */
object VoiceSelectionReplacer {
    private val OPENING_CHARS = setOf('(', '[', '{', '"', '\'', '“', '‘', '«', '-')
    private val ATTACHING_CLOSING_PUNCT = setOf(
        '.', ',', ';', ':', '!', '?', '।', '॥', '…', '؟', '،', '۔', ')', ']', '}', '”', '’', '»'
    )

    fun formatReplacement(
        beforeChar: Char?,
        afterChar: Char?,
        spokenText: String
    ): String {
        val core = spokenText.trim()
        if (core.isEmpty()) return ""

        val needsLeadingSpace = beforeChar != null &&
            !beforeChar.isWhitespace() &&
            beforeChar !in OPENING_CHARS
        val endsWithTerminal = core.last() in ATTACHING_CLOSING_PUNCT
        val needsTrailingSpace = afterChar != null &&
            !afterChar.isWhitespace() &&
            afterChar !in ATTACHING_CLOSING_PUNCT &&
            !endsWithTerminal

        val sb = StringBuilder(core.length + 2)
        if (needsLeadingSpace) sb.append(' ')
        sb.append(core)
        if (needsTrailingSpace) sb.append(' ')
        return sb.toString()
    }
}
