package com.sajjadamin.bikolpo.core.typing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImeUndoManagerTest {

    private fun applyPlan(editor: StringBuilder, plan: ImeUndoManager.EditPlan) {
        if (plan.deleteBefore > 0) {
            val start = (editor.length - plan.deleteBefore).coerceAtLeast(0)
            editor.delete(start, editor.length)
        }
        if (plan.commitText.isNotEmpty()) {
            editor.append(plan.commitText)
        }
    }

    @Test
    fun coalescesTypingByWordAndSupportsMultiStepUndoRedo() {
        val undo = ImeUndoManager()
        val editor = StringBuilder()

        "hello ".forEach { ch ->
            val s = ch.toString()
            editor.append(s)
            undo.recordTypingInsert(s)
        }
        "world".forEach { ch ->
            val s = ch.toString()
            editor.append(s)
            undo.recordTypingInsert(s)
        }
        assertEquals(2, undo.undoCount)
        assertTrue(undo.canUndo)
        assertFalse(undo.canRedo)

        // Undo "world"
        val u1 = undo.planUndo(editor.toString())!!
        applyPlan(editor, u1)
        assertEquals("hello ", editor.toString())
        assertTrue(undo.canRedo)

        // Undo "hello "
        val u2 = undo.planUndo(editor.toString())!!
        applyPlan(editor, u2)
        assertEquals("", editor.toString())
        assertFalse(undo.canUndo)

        // Redo both
        val r1 = undo.planRedo(editor.toString())!!
        applyPlan(editor, r1)
        assertEquals("hello ", editor.toString())

        val r2 = undo.planRedo(editor.toString())!!
        applyPlan(editor, r2)
        assertEquals("hello world", editor.toString())
        assertFalse(undo.canRedo)
    }

    @Test
    fun supportsVoiceCommitSelectionReplaceAutoPunctPickToFixPasteAndDelete() {
        val undo = ImeUndoManager()
        val editor = StringBuilder()

        // 1. Voice commit
        editor.append("আমার ")
        undo.recordMutation(ImeUndoManager.UndoKind.VOICE_COMMIT, "", "আমার ")

        // 2. Voice selection replace ("সনার" -> "সোনার")
        editor.append("সোনার")
        undo.recordMutation(ImeUndoManager.UndoKind.VOICE_COMMIT, "সনার", "সোনার")

        // 3. Auto-punctuation rewrite ("সোনার" -> "সোনার,")
        editor.delete(editor.length - 5, editor.length)
        editor.append("সোনার,")
        undo.recordMutation(ImeUndoManager.UndoKind.AUTO_PUNCTUATION, "সোনার", "সোনার,")

        // 4. Pick-to-Fix ("সোনার," -> "বাংলা")
        editor.delete(editor.length - 6, editor.length)
        editor.append("বাংলা")
        undo.recordMutation(ImeUndoManager.UndoKind.PICK_TO_FIX, "সোনার,", "বাংলা")

        // 5. Clipboard paste
        editor.append(" দেশ")
        undo.recordMutation(ImeUndoManager.UndoKind.CLIPBOARD_PASTE, "", " দেশ")

        // 6. Deletion
        editor.delete(editor.length - 4, editor.length)
        undo.recordMutation(ImeUndoManager.UndoKind.DELETE, " দেশ", "")

        assertEquals("আমার বাংলা", editor.toString())

        // Undo deletion -> restores " দেশ"
        applyPlan(editor, undo.planUndo(editor.toString())!!)
        assertEquals("আমার বাংলা দেশ", editor.toString())

        // Undo paste -> removes " দেশ"
        applyPlan(editor, undo.planUndo(editor.toString())!!)
        assertEquals("আমার বাংলা", editor.toString())

        // Undo Pick-to-Fix -> restores "সোনার,"
        applyPlan(editor, undo.planUndo(editor.toString())!!)
        assertEquals("আমার সোনার,", editor.toString())

        // Undo Auto-Punctuation -> restores "সোনার"
        applyPlan(editor, undo.planUndo(editor.toString())!!)
        assertEquals("আমার সোনার", editor.toString())

        // Undo voice selection replace -> restores "সনার"
        applyPlan(editor, undo.planUndo(editor.toString())!!)
        assertEquals("আমার সনার", editor.toString())

        // Redo all the way back to "আমার সোনার"
        applyPlan(editor, undo.planRedo(editor.toString())!!)
        assertEquals("আমার সোনার", editor.toString())
    }

    @Test
    fun capsHistoryAt30ResetsCleanlyAndAbortsSafelyOnExternalEditMismatch() {
        val undo = ImeUndoManager(maxEntries = 30)
        val editor = StringBuilder()

        repeat(35) { idx ->
            val chunk = "$idx "
            editor.append(chunk)
            undo.recordMutation(ImeUndoManager.UndoKind.DIRECT_INSERT, "", chunk)
        }
        assertEquals(30, undo.undoCount)

        // New edit clears redo stack.
        val u = undo.planUndo(editor.toString())!!
        applyPlan(editor, u)
        assertTrue(undo.canRedo)
        editor.append("x")
        undo.recordTypingInsert("x")
        assertFalse(undo.canRedo)

        // External text edit mismatch: return null and reset stacks without corrupting text.
        assertNull(undo.planUndo("totally different text"))
        assertFalse(undo.canUndo)
        assertFalse(undo.canRedo)

        // Explicit reset clears everything.
        undo.recordTypingInsert("abc")
        assertTrue(undo.canUndo)
        undo.reset()
        assertFalse(undo.canUndo)
        assertFalse(undo.canRedo)
    }

    @Test
    fun voiceSelectionReplacerPreservesSpacesWithoutDoubling() {
        // "আমার সনার বাংলা" with "সনার" selected -> before=' ', after=' '
        assertEquals(
            "সোনার",
            VoiceSelectionReplacer.formatReplacement(beforeChar = ' ', afterChar = ' ', spokenText = "সোনার")
        )
        // Selected without leading space next to a word: needs leading space, not extra trailing space
        assertEquals(
            " সোনার",
            VoiceSelectionReplacer.formatReplacement(beforeChar = 'র', afterChar = ' ', spokenText = "সোনার")
        )
        // Selected with trailing space before 'ব': restores trailing space cleanly
        assertEquals(
            "সোনার ",
            VoiceSelectionReplacer.formatReplacement(beforeChar = ' ', afterChar = 'ব', spokenText = "সোনার")
        )
        // Inside quotes or parens before punctuation
        assertEquals(
            "hello",
            VoiceSelectionReplacer.formatReplacement(beforeChar = '"', afterChar = ',', spokenText = "hello")
        )
        // Blank speech never replaces selection
        assertEquals(
            "",
            VoiceSelectionReplacer.formatReplacement(beforeChar = ' ', afterChar = ' ', spokenText = "   ")
        )
        // Valid undo/redo after selection replacement
        val undo = ImeUndoManager()
        val plan = undo.also {
            it.recordMutation(ImeUndoManager.UndoKind.VOICE_COMMIT, "সনার", "সোনার")
        }.planUndo("আমার সোনার")
        assertNotNull(plan)
        assertEquals(5, plan!!.deleteBefore)
        assertEquals("সনার", plan.commitText)
    }
}
