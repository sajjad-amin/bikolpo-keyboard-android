package com.sajjadamin.bikolpo.ime

import androidx.compose.ui.graphics.Color
import com.sajjadamin.bikolpo.core.prefs.BikolpoPreferences
import com.sajjadamin.bikolpo.ui.theme.KeyboardThemeConfig
import com.sajjadamin.bikolpo.ui.theme.KeyboardThemePreset
import com.sajjadamin.bikolpo.ui.theme.ThemeContrastEngine
import com.sajjadamin.bikolpo.ui.theme.buildKeyboardPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase8UiFeaturesTest {

    @Test
    fun longPressSymbolsCoverExpectedHighFrequencyMarks() {
        assertEquals("@", TypingLongPressSymbols.symbolForLetter('a'))
        assertEquals("#", TypingLongPressSymbols.symbolForLetter('s'))
        assertEquals("$", TypingLongPressSymbols.symbolForLetter('d'))
        assertEquals("%", TypingLongPressSymbols.symbolForLetter('f'))
        assertEquals("&", TypingLongPressSymbols.symbolForLetter('g'))
        assertEquals("-", TypingLongPressSymbols.symbolForLetter('h'))
        assertEquals("+", TypingLongPressSymbols.symbolForLetter('j'))
        assertEquals("(", TypingLongPressSymbols.symbolForLetter('k'))
        assertEquals(")", TypingLongPressSymbols.symbolForLetter('l'))

        assertEquals("!", TypingLongPressSymbols.symbolForLetter('z'))
        assertEquals("\"", TypingLongPressSymbols.symbolForLetter('x'))
        assertEquals("'", TypingLongPressSymbols.symbolForLetter('c'))
        assertEquals(":", TypingLongPressSymbols.symbolForLetter('v'))
        assertEquals(";", TypingLongPressSymbols.symbolForLetter('b'))
        assertEquals("/", TypingLongPressSymbols.symbolForLetter('n'))
        assertEquals("?", TypingLongPressSymbols.symbolForLetter('m'))

        // Uppercase key labels resolve cleanly to the same symbols.
        assertEquals("?", TypingLongPressSymbols.symbolForLetter('M'))
        assertEquals("@", TypingLongPressSymbols.symbolForLetter('A'))
    }

    @Test
    fun voicePunctuationMarksAndSmartSpacingWorkAcrossLanguages() {
        val bnHiEnExpected = listOf("(", ")", "\"", ";", "/", "-", ":", "!", "?")
        val urArExpected = listOf("(", ")", "\"", "؛", "/", "-", ":", "!", "؟")

        assertEquals(bnHiEnExpected, VoicePunctuationHelper.marksForLanguage(BikolpoPreferences.LANG_BN))
        assertEquals(bnHiEnExpected, VoicePunctuationHelper.marksForLanguage(BikolpoPreferences.LANG_HI))
        assertEquals(bnHiEnExpected, VoicePunctuationHelper.marksForLanguage(BikolpoPreferences.LANG_EN))
        assertEquals(urArExpected, VoicePunctuationHelper.marksForLanguage(BikolpoPreferences.LANG_UR))
        assertEquals(urArExpected, VoicePunctuationHelper.marksForLanguage(BikolpoPreferences.LANG_AR))

        // Ensure no duplicate primary sentence-end or comma marks from VoiceBottomActionRow.
        listOf(
            BikolpoPreferences.LANG_BN,
            BikolpoPreferences.LANG_HI,
            BikolpoPreferences.LANG_EN,
            BikolpoPreferences.LANG_UR,
            BikolpoPreferences.LANG_AR
        ).forEach { lang ->
            val marks = VoicePunctuationHelper.marksForLanguage(lang)
            assertFalse(marks.contains("।"))
            assertFalse(marks.contains("."))
            assertFalse(marks.contains("۔"))
            assertFalse(marks.contains(","))
            assertFalse(marks.contains("،"))
        }

        // Attaching sentence/clause marks trim trailing spaces and add trailing separator space.
        val bnExcl = VoicePunctuationHelper.planPunctuationEdit("আমি ", "!")
        assertEquals(1, bnExcl.deleteBefore)
        assertEquals("! ", bnExcl.commitText)

        val enColon = VoicePunctuationHelper.planPunctuationEdit("hello  ", ":")
        assertEquals(2, enColon.deleteBefore)
        assertEquals(": ", enColon.commitText)

        val closingParen = VoicePunctuationHelper.planPunctuationEdit("(word ", ")")
        assertEquals(1, closingParen.deleteBefore)
        assertEquals(") ", closingParen.commitText)

        // Opening bracket & quote keep surrounding spacing intact without forcing a space after.
        val openParen = VoicePunctuationHelper.planPunctuationEdit("hello ", "(")
        assertEquals(0, openParen.deleteBefore)
        assertEquals("(", openParen.commitText)
    }

    @Test
    fun builtInPresetsAndWcagAutoContrastGuaranteeReadableForegrounds() {
        // AMOLED Black uses exact #000000 background, #141414 keys, #242424 function keys.
        val amoled = buildKeyboardPalette(
            config = KeyboardThemeConfig(preset = KeyboardThemePreset.AMOLED_BLACK),
            isSystemDark = false
        )
        assertEquals(Color(0xFF000000), amoled.backdrop)
        assertEquals(Color(0xFF141414), amoled.keySurface)
        assertEquals(Color(0xFF242424), amoled.functionKeySurface)
        assertTrue(amoled.showKeyBorders)

        // Bikolpo Warm uses #FFF8F5 warm key surface and #E84A3C coral-red accent.
        val warm = buildKeyboardPalette(
            config = KeyboardThemeConfig(preset = KeyboardThemePreset.BIKOLPO_WARM, keyBordersEnabled = false),
            isSystemDark = false
        )
        assertEquals(Color(0xFFFFF8F5), warm.keySurface)
        assertEquals(Color(0xFFE84A3C), warm.accent)
        assertFalse(warm.showKeyBorders)

        // All 8 built-in presets construct cleanly without fallback errors.
        KeyboardThemePreset.entries.forEach { preset ->
            val palette = buildKeyboardPalette(
                config = KeyboardThemeConfig(preset = preset),
                isSystemDark = true
            )
            assertTrue(palette.accent.alpha > 0.99f)
        }

        // WCAG auto-contrast picks light text on black/navy and dark text on white/bright yellow.
        assertEquals(
            ThemeContrastEngine.LIGHT_FOREGROUND_ARGB,
            ThemeContrastEngine.bestForegroundArgb(0xFF000000.toInt())
        )
        assertEquals(
            ThemeContrastEngine.DARK_FOREGROUND_ARGB,
            ThemeContrastEngine.bestForegroundArgb(0xFFFFFFFF.toInt())
        )
        assertEquals(
            ThemeContrastEngine.DARK_FOREGROUND_ARGB,
            ThemeContrastEngine.bestForegroundArgb(0xFFFFFF00.toInt())
        )
        assertEquals(
            ThemeContrastEngine.LIGHT_FOREGROUND_ARGB,
            ThemeContrastEngine.bestForegroundArgb(0xFF0C1424.toInt())
        )
        assertEquals("#E84A3C", ThemeContrastEngine.formatHex(0xFFE84A3C.toInt()))
        assertEquals(0xFFE84A3C.toInt(), ThemeContrastEngine.parseHexColor("#e84a3c"))
    }
}
