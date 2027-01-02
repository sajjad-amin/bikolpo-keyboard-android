package com.sajjadamin.bikolpo.core.prefs

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BikolpoPreferencesTest {

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()
        private val listeners = mutableSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            defValues
        override fun getInt(key: String?, defValue: Int): Int =
            (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long =
            (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float =
            (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = this
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = null
            }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) data.clear()
                val changedKeys = pending.keys.toList()
                for ((k, v) in pending) {
                    if (v == null) data.remove(k) else data[k] = v
                }
                changedKeys.forEach { k ->
                    listeners.forEach { it.onSharedPreferenceChanged(this@InMemorySharedPreferences, k) }
                }
            }
        }

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {
            if (listener != null) listeners.add(listener)
        }

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {
            if (listener != null) listeners.remove(listener)
        }
    }

    @Test
    fun defaultsAndApplyTypingStyleChoicesBehaveAsExpected() {
        val prefs = BikolpoPreferences(InMemorySharedPreferences())

        // Fresh install defaults
        assertFalse(prefs.isBanglaScriptShortcutEnabled())
        assertTrue(prefs.isBanglaScriptSuggestionsEnabled())
        assertTrue(prefs.isEnglishOptionInBanglaEnabled())
        assertTrue(prefs.isNextWordPredictionEnabled())
        assertFalse(prefs.isAutoCapitalizationEnabled())
        assertFalse(prefs.isDoubleSpacePunctuationEnabled())
        assertFalse(prefs.isBlockOffensiveWordsEnabled())
        assertTrue(prefs.isTextShortcutsEnabled())
        assertTrue(prefs.isPickToFixEnabled())
        assertTrue(prefs.isClipboardHistoryEnabled())
        assertTrue(prefs.isClipboardImagesEnabled())
        assertFalse(prefs.isClipboardAutoExpireEnabled())
        assertFalse(prefs.isTerminalKeysEnabled())
        assertFalse(prefs.hasCompletedTypingStyleSetup())
        assertEquals(BanglaTypingStyle.PHONETIC, prefs.getBanglaTypingStyle())

        // Clipboard & Terminal toggles
        prefs.setClipboardHistoryEnabled(false)
        assertFalse(prefs.isClipboardHistoryEnabled())
        prefs.setClipboardImagesEnabled(false)
        assertFalse(prefs.isClipboardImagesEnabled())
        prefs.setClipboardAutoExpireEnabled(true)
        assertTrue(prefs.isClipboardAutoExpireEnabled())
        prefs.setTerminalKeysEnabled(true)
        assertTrue(prefs.isTerminalKeysEnabled())
        val prevClipboardEpoch = prefs.getClipboardEpoch()
        prefs.bumpClipboardEpoch()
        assertEquals(prevClipboardEpoch + 1L, prefs.getClipboardEpoch())

        // Pick-to-fix toggle
        prefs.setPickToFixEnabled(false)
        assertFalse(prefs.isPickToFixEnabled())
        prefs.setPickToFixEnabled(true)
        assertTrue(prefs.isPickToFixEnabled())

        // Text shortcuts toggle & epoch
        prefs.setTextShortcutsEnabled(false)
        assertFalse(prefs.isTextShortcutsEnabled())
        val initialEpoch = prefs.getTextShortcutsEpoch()
        prefs.bumpTextShortcutsEpoch()
        assertEquals(initialEpoch + 1L, prefs.getTextShortcutsEpoch())

        // Opt-in Smart Typing toggles
        prefs.setAutoCapitalizationEnabled(true)
        assertTrue(prefs.isAutoCapitalizationEnabled())
        prefs.setDoubleSpacePunctuationEnabled(true)
        assertTrue(prefs.isDoubleSpacePunctuationEnabled())
        prefs.setBlockOffensiveWordsEnabled(true)
        assertTrue(prefs.isBlockOffensiveWordsEnabled())

        // Individual toggles for Phase 2A.7 options
        prefs.setEnglishOptionInBanglaEnabled(false)
        assertFalse(prefs.isEnglishOptionInBanglaEnabled())
        assertTrue(prefs.isNextWordPredictionEnabled())
        prefs.setNextWordPredictionEnabled(false)
        assertFalse(prefs.isNextWordPredictionEnabled())
        prefs.setEnglishOptionInBanglaEnabled(true)
        assertTrue(prefs.isEnglishOptionInBanglaEnabled())

        // Choice 1: English letters -> Bangla
        prefs.applyTypingStyleChoice(BanglaSetupChoice.ENGLISH_TO_BANGLA)
        assertFalse(prefs.isBanglaScriptShortcutEnabled())
        assertEquals(BanglaTypingStyle.PHONETIC, prefs.getBanglaTypingStyle())
        assertTrue(prefs.hasCompletedTypingStyleSetup())

        // Choice 2: Bangla letters (ক খ গ)
        prefs.applyTypingStyleChoice(BanglaSetupChoice.BANGLA_LETTERS)
        assertTrue(prefs.isBanglaScriptShortcutEnabled())
        assertEquals(BanglaTypingStyle.BANGLA_SCRIPT, prefs.getBanglaTypingStyle())
        assertTrue(prefs.hasCompletedTypingStyleSetup())

        // Choice 3: Use both
        prefs.applyTypingStyleChoice(BanglaSetupChoice.BOTH)
        assertTrue(prefs.isBanglaScriptShortcutEnabled())
        assertEquals(BanglaTypingStyle.PHONETIC, prefs.getBanglaTypingStyle())
        assertTrue(prefs.hasCompletedTypingStyleSetup())

        // Manual Settings toggle also completes setup
        val freshPrefs = BikolpoPreferences(InMemorySharedPreferences())
        assertFalse(freshPrefs.hasCompletedTypingStyleSetup())
        freshPrefs.setBanglaScriptShortcutEnabled(true)
        assertTrue(freshPrefs.isBanglaScriptShortcutEnabled())
        assertTrue(freshPrefs.hasCompletedTypingStyleSetup())
    }

    @Test
    fun enabledLanguagesMaintainOrderMinOneAndActiveFallback() {
        val prefs = BikolpoPreferences(InMemorySharedPreferences())

        // Default ordered languages
        assertEquals(listOf("bn", "en"), prefs.getEnabledLanguages())
        assertEquals("bn", prefs.getLanguage())

        // Enable more languages & reorder
        prefs.enableLanguage("ar")
        prefs.enableLanguage("ur")
        prefs.enableLanguage("hi")
        assertEquals(listOf("bn", "en", "ar", "ur", "hi"), prefs.getEnabledLanguages())

        prefs.moveLanguage("ar", -1)
        assertEquals(listOf("bn", "ar", "en", "ur", "hi"), prefs.getEnabledLanguages())

        // Disabling active language falls back cleanly to first enabled
        prefs.setLanguage("ar")
        assertEquals("ar", prefs.getLanguage())
        prefs.disableLanguage("ar")
        assertEquals(listOf("bn", "en", "ur", "hi"), prefs.getEnabledLanguages())
        assertEquals("bn", prefs.getLanguage())

        // Minimum 1 enabled language cannot be disabled
        prefs.disableLanguage("en")
        prefs.disableLanguage("ur")
        prefs.disableLanguage("hi")
        assertEquals(listOf("bn"), prefs.getEnabledLanguages())
        prefs.disableLanguage("bn")
        assertEquals(listOf("bn"), prefs.getEnabledLanguages())

        // Visible slot pinning keeps active language visible even when ranked late
        val slots = BikolpoLanguageRegistry.computeVisibleSlots(
            enabledLanguages = listOf("bn", "en", "ar", "ur", "hi"),
            activeLanguage = "hi",
            maxSlots = 3
        )
        assertEquals(listOf("bn", "en", "hi"), slots)
    }

    @Test
    fun arabicHarakatAndHindiLayoutPreferencesBehaveAsExpected() {
        val prefs = BikolpoPreferences(InMemorySharedPreferences())

        assertTrue(prefs.isArabicHarakatBarEnabled())
        assertTrue(prefs.isHindiScriptShortcutEnabled())
        assertEquals(HindiTypingStyle.PHONETIC, prefs.getHindiTypingStyle())

        prefs.setArabicHarakatBarEnabled(false)
        assertFalse(prefs.isArabicHarakatBarEnabled())

        prefs.setHindiTypingStyle(HindiTypingStyle.HINDI_SCRIPT)
        assertEquals(HindiTypingStyle.HINDI_SCRIPT, prefs.getHindiTypingStyle())

        // Turning off Hindi script shortcut resets layout back to Phonetic
        prefs.setHindiScriptShortcutEnabled(false)
        assertFalse(prefs.isHindiScriptShortcutEnabled())
        assertEquals(HindiTypingStyle.PHONETIC, prefs.getHindiTypingStyle())

        // Urdu dual-mode defaults & persistence
        assertTrue(prefs.isUrduScriptShortcutEnabled())
        assertEquals(UrduTypingStyle.PHONETIC, prefs.getUrduTypingStyle())

        prefs.setUrduTypingStyle(UrduTypingStyle.URDU_SCRIPT)
        assertEquals(UrduTypingStyle.URDU_SCRIPT, prefs.getUrduTypingStyle())

        // Turning off Urdu script shortcut resets layout back to Phonetic
        prefs.setUrduScriptShortcutEnabled(false)
        assertFalse(prefs.isUrduScriptShortcutEnabled())
        assertEquals(UrduTypingStyle.PHONETIC, prefs.getUrduTypingStyle())
    }

    @Test
    fun cyclingAcrossThreeFourAndFivePrioritizedLanguagesReachesEveryLanguageCleanly() {
        val backing = InMemorySharedPreferences()
        val settingsPrefs = BikolpoPreferences(backing)
        val imePrefs = BikolpoPreferences(backing)

        // 3 languages (active starts as bn -> cycles ar -> en -> bn in priority order)
        settingsPrefs.setEnabledLanguages(listOf("ar", "en", "bn"))
        imePrefs.syncFromPreferences()
        assertEquals(listOf("ar", "en", "bn"), imePrefs.enabledLanguages.value)
        assertEquals("ar", imePrefs.toggleLanguage())
        assertEquals("en", imePrefs.toggleLanguage())
        assertEquals("bn", imePrefs.toggleLanguage())

        // 4 languages in custom order
        settingsPrefs.setEnabledLanguages(listOf("bn", "ar", "ur", "en"))
        imePrefs.syncFromPreferences()
        val fourVisited = mutableListOf(imePrefs.getLanguage())
        repeat(3) { fourVisited.add(imePrefs.toggleLanguage()) }
        assertEquals(listOf("bn", "ar", "ur", "en"), fourVisited)

        // 5 languages forward + reverse step via BikolpoLanguageRegistry.cycleLanguage
        val allFive = listOf("ur", "hi", "ar", "bn", "en")
        settingsPrefs.setEnabledLanguages(allFive)
        imePrefs.syncFromPreferences()
        assertEquals(allFive, imePrefs.enabledLanguages.value)
        val fiveVisited = mutableListOf<String>()
        var cur = "ur"
        repeat(5) {
            fiveVisited.add(cur)
            cur = BikolpoLanguageRegistry.cycleLanguage(allFive, cur, step = 1)
        }
        assertEquals(allFive, fiveVisited)
        assertEquals("en", BikolpoLanguageRegistry.cycleLanguage(allFive, "ur", step = -1))
        assertEquals(listOf("ur", "hi", "ar"), BikolpoLanguageRegistry.computeVisibleSlots(allFive, "ur", 3))

        // Disabling active language in Settings updates active resolution on sync
        settingsPrefs.setLanguage("ur")
        settingsPrefs.disableLanguage("ur")
        imePrefs.syncFromPreferences()
        assertEquals(listOf("hi", "ar", "bn", "en"), imePrefs.enabledLanguages.value)
        assertEquals("hi", imePrefs.getLanguage())
    }

    @Test
    fun phase8DefaultsAndThemePersistenceBehaveAsExpected() {
        val prefs = BikolpoPreferences(InMemorySharedPreferences())

        // Exact Phase 8 defaults
        assertFalse(prefs.isShowEmojiInTopBarEnabled())
        assertTrue(prefs.isKeepVoiceActiveWhileTypingEnabled())
        assertTrue(prefs.isLongPressSymbolsEnabled())
        assertFalse(prefs.isVoicePunctuationRowEnabled())
        assertEquals(VoicePunctuationLayout.EXPANDED, prefs.getVoicePunctuationLayout())
        assertEquals(com.sajjadamin.bikolpo.ui.theme.KeyboardThemePreset.SYSTEM_AUTO, prefs.getThemeConfig().preset)
        assertTrue(prefs.getThemeConfig().keyBordersEnabled)

        // Toggle persistence
        prefs.setShowEmojiInTopBarEnabled(true)
        assertTrue(prefs.isShowEmojiInTopBarEnabled())

        prefs.setKeepVoiceActiveWhileTypingEnabled(false)
        assertFalse(prefs.isKeepVoiceActiveWhileTypingEnabled())

        prefs.setLongPressSymbolsEnabled(false)
        assertFalse(prefs.isLongPressSymbolsEnabled())

        prefs.setVoicePunctuationRowEnabled(true)
        assertTrue(prefs.isVoicePunctuationRowEnabled())
        prefs.setVoicePunctuationLayout(VoicePunctuationLayout.COMPACT)
        assertEquals(VoicePunctuationLayout.COMPACT, prefs.getVoicePunctuationLayout())

        // Theme preset, key borders & custom colors
        prefs.setThemePreset(com.sajjadamin.bikolpo.ui.theme.KeyboardThemePreset.AMOLED_BLACK)
        prefs.setKeyBordersEnabled(false)
        assertEquals(com.sajjadamin.bikolpo.ui.theme.KeyboardThemePreset.AMOLED_BLACK, prefs.getThemeConfig().preset)
        assertFalse(prefs.getThemeConfig().keyBordersEnabled)

        prefs.setThemePreset(com.sajjadamin.bikolpo.ui.theme.KeyboardThemePreset.CUSTOM)
        prefs.setCustomThemeColors(
            backgroundArgb = 0xFF102030.toInt(),
            keyArgb = 0xFF203040.toInt(),
            accentArgb = 0xFFE84A3C.toInt()
        )
        val custom = prefs.getThemeConfig()
        assertEquals(0xFF102030.toInt(), custom.customBackgroundArgb)
        assertEquals(0xFF203040.toInt(), custom.customKeyArgb)
        assertEquals(0xFFE84A3C.toInt(), custom.customAccentArgb)

        prefs.resetCustomThemeColors()
        val reset = prefs.getThemeConfig()
        assertEquals(com.sajjadamin.bikolpo.ui.theme.KeyboardThemeConfig.DEFAULT_CUSTOM_BG_ARGB, reset.customBackgroundArgb)
        assertEquals(com.sajjadamin.bikolpo.ui.theme.KeyboardThemeConfig.DEFAULT_CUSTOM_KEY_ARGB, reset.customKeyArgb)
        assertEquals(com.sajjadamin.bikolpo.ui.theme.KeyboardThemeConfig.DEFAULT_CUSTOM_ACCENT_ARGB, reset.customAccentArgb)

        // Phase 9 auto-punctuation defaults & persistence
        assertFalse(prefs.isAutoPunctuationEnabled())
        assertFalse(prefs.isAutoPunctuationEndSentenceEnabled())

        prefs.setAutoPunctuationEnabled(true)
        assertTrue(prefs.isAutoPunctuationEnabled())
        prefs.setAutoPunctuationEndSentenceEnabled(true)
        assertTrue(prefs.isAutoPunctuationEndSentenceEnabled())

        // v1.1.1 defaults & persistence
        assertFalse(prefs.isShowNumberRowEnabled())
        prefs.setShowNumberRowEnabled(true)
        assertTrue(prefs.isShowNumberRowEnabled())
        assertTrue(prefs.showNumberRow.value)
        prefs.setShowNumberRowEnabled(false)
        assertFalse(prefs.isShowNumberRowEnabled())
    }
}
