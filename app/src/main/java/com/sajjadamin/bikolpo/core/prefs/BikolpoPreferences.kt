package com.sajjadamin.bikolpo.core.prefs

import android.content.Context
import android.content.SharedPreferences
import com.sajjadamin.bikolpo.ui.theme.KeyboardThemeConfig
import com.sajjadamin.bikolpo.ui.theme.KeyboardThemePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class KeyboardHeightPreset(
    val key: String,
    val label: String,
    val heightDp: Int
) {
    EXTRA_SHORT("extra_short", "Extra Short", 270),
    SHORT("short", "Short", 295),
    NORMAL("normal", "Normal", 325),
    TALL("tall", "Tall", 355),
    EXTRA_TALL("extra_tall", "Extra Tall", 385);

    companion object {
        fun fromKey(key: String?): KeyboardHeightPreset =
            entries.find { it.key == key } ?: NORMAL
    }
}

enum class BanglaTypingStyle(val key: String) {
    PHONETIC("phonetic"),
    BANGLA_SCRIPT("bangla_script");

    companion object {
        fun fromKey(key: String?): BanglaTypingStyle =
            entries.find { it.key == key } ?: PHONETIC
    }
}

enum class HindiTypingStyle(val key: String) {
    PHONETIC("phonetic"),
    HINDI_SCRIPT("hindi_script");

    companion object {
        fun fromKey(key: String?): HindiTypingStyle =
            entries.find { it.key == key } ?: PHONETIC
    }
}

enum class UrduTypingStyle(val key: String) {
    PHONETIC("phonetic"),
    URDU_SCRIPT("urdu_script");

    companion object {
        fun fromKey(key: String?): UrduTypingStyle =
            entries.find { it.key == key } ?: PHONETIC
    }
}

enum class VoiceIsolationMode(
    val value: Int,
    val label: String,
    val subtitle: String
) {
    OFF(0, "Off", "Use raw microphone audio with no filtering"),
    BALANCED(1, "Balanced", "Reduces fan and speaker noise while keeping soft speech clear"),
    STRONG(2, "Strong", "Blocks distant voices and busy room noise; speak closer to the mic");

    companion object {
        fun fromValue(value: Int): VoiceIsolationMode =
            entries.find { it.value == value } ?: BALANCED
    }
}

enum class VoicePunctuationLayout(
    val key: String,
    val label: String,
    val subtitle: String
) {
    EXPANDED("expanded", "Expanded", "Increase keyboard height"),
    COMPACT("compact", "Compact", "Share Pick-to-Fix space");

    companion object {
        fun fromKey(key: String?): VoicePunctuationLayout =
            entries.find { it.key == key } ?: EXPANDED
    }
}

enum class BanglaSetupChoice {
    ENGLISH_TO_BANGLA,
    BANGLA_LETTERS,
    BOTH
}

interface VoiceVersionStore {
    fun getInstalledPackVersion(langCode: String): Int
    fun setInstalledPackVersion(langCode: String, version: Int)
    fun clearInstalledPackVersion(langCode: String)
    fun getInstalledDetectorVersion(): Int
    fun setInstalledDetectorVersion(version: Int)
    fun clearInstalledDetectorVersion()
    fun getInstalledPunctuationPackVersion(): Int = 0
    fun setInstalledPunctuationPackVersion(version: Int) {}
    fun clearInstalledPunctuationPackVersion() {}
}

class BikolpoPreferences internal constructor(
    private val prefs: SharedPreferences
) : VoiceVersionStore {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private val _activeLanguage = MutableStateFlow(readLanguage())
    val activeLanguage: StateFlow<String> = _activeLanguage.asStateFlow()

    private val _enabledLanguages = MutableStateFlow(readEnabledLanguages())
    val enabledLanguages: StateFlow<List<String>> = _enabledLanguages.asStateFlow()

    private val _hapticEnabled = MutableStateFlow(readHaptic())
    val hapticEnabled: StateFlow<Boolean> = _hapticEnabled.asStateFlow()

    private val _keyboardHeightPreset = MutableStateFlow(readKeyboardHeight())
    val keyboardHeightPreset: StateFlow<KeyboardHeightPreset> = _keyboardHeightPreset.asStateFlow()

    private val _banglaTypingStyle = MutableStateFlow(readBanglaTypingStyle())
    val banglaTypingStyle: StateFlow<BanglaTypingStyle> = _banglaTypingStyle.asStateFlow()

    private val _banglaScriptShortcutEnabled = MutableStateFlow(readBanglaScriptShortcutEnabled())
    val banglaScriptShortcutEnabled: StateFlow<Boolean> = _banglaScriptShortcutEnabled.asStateFlow()

    private val _banglaScriptSuggestionsEnabled = MutableStateFlow(readBanglaScriptSuggestionsEnabled())
    val banglaScriptSuggestionsEnabled: StateFlow<Boolean> = _banglaScriptSuggestionsEnabled.asStateFlow()

    private val _arabicHarakatBarEnabled = MutableStateFlow(readArabicHarakatBarEnabled())
    val arabicHarakatBarEnabled: StateFlow<Boolean> = _arabicHarakatBarEnabled.asStateFlow()

    private val _hindiTypingStyle = MutableStateFlow(readHindiTypingStyle())
    val hindiTypingStyle: StateFlow<HindiTypingStyle> = _hindiTypingStyle.asStateFlow()

    private val _hindiScriptShortcutEnabled = MutableStateFlow(readHindiScriptShortcutEnabled())
    val hindiScriptShortcutEnabled: StateFlow<Boolean> = _hindiScriptShortcutEnabled.asStateFlow()

    private val _urduTypingStyle = MutableStateFlow(readUrduTypingStyle())
    val urduTypingStyle: StateFlow<UrduTypingStyle> = _urduTypingStyle.asStateFlow()

    private val _urduScriptShortcutEnabled = MutableStateFlow(readUrduScriptShortcutEnabled())
    val urduScriptShortcutEnabled: StateFlow<Boolean> = _urduScriptShortcutEnabled.asStateFlow()

    private val _englishOptionInBanglaEnabled = MutableStateFlow(readEnglishOptionInBanglaEnabled())
    val englishOptionInBanglaEnabled: StateFlow<Boolean> = _englishOptionInBanglaEnabled.asStateFlow()

    private val _nextWordPredictionEnabled = MutableStateFlow(readNextWordPredictionEnabled())
    val nextWordPredictionEnabled: StateFlow<Boolean> = _nextWordPredictionEnabled.asStateFlow()

    private val _autoCapitalizationEnabled = MutableStateFlow(readAutoCapitalizationEnabled())
    val autoCapitalizationEnabled: StateFlow<Boolean> = _autoCapitalizationEnabled.asStateFlow()

    private val _doubleSpacePunctuationEnabled = MutableStateFlow(readDoubleSpacePunctuationEnabled())
    val doubleSpacePunctuationEnabled: StateFlow<Boolean> = _doubleSpacePunctuationEnabled.asStateFlow()

    private val _blockOffensiveWordsEnabled = MutableStateFlow(readBlockOffensiveWordsEnabled())
    val blockOffensiveWordsEnabled: StateFlow<Boolean> = _blockOffensiveWordsEnabled.asStateFlow()

    private val _textShortcutsEnabled = MutableStateFlow(readTextShortcutsEnabled())
    val textShortcutsEnabled: StateFlow<Boolean> = _textShortcutsEnabled.asStateFlow()

    private val _pickToFixEnabled = MutableStateFlow(readPickToFixEnabled())
    val pickToFixEnabled: StateFlow<Boolean> = _pickToFixEnabled.asStateFlow()

    private val _clipboardHistoryEnabled = MutableStateFlow(readClipboardHistoryEnabled())
    val clipboardHistoryEnabled: StateFlow<Boolean> = _clipboardHistoryEnabled.asStateFlow()

    private val _clipboardImagesEnabled = MutableStateFlow(readClipboardImagesEnabled())
    val clipboardImagesEnabled: StateFlow<Boolean> = _clipboardImagesEnabled.asStateFlow()

    private val _clipboardAutoExpireEnabled = MutableStateFlow(readClipboardAutoExpireEnabled())
    val clipboardAutoExpireEnabled: StateFlow<Boolean> = _clipboardAutoExpireEnabled.asStateFlow()

    private val _clipboardEpoch = MutableStateFlow(readClipboardEpoch())
    val clipboardEpoch: StateFlow<Long> = _clipboardEpoch.asStateFlow()

    private val _terminalKeysEnabled = MutableStateFlow(readTerminalKeysEnabled())
    val terminalKeysEnabled: StateFlow<Boolean> = _terminalKeysEnabled.asStateFlow()

    private val _textShortcutsEpoch = MutableStateFlow(readTextShortcutsEpoch())
    val textShortcutsEpoch: StateFlow<Long> = _textShortcutsEpoch.asStateFlow()

    private val _learnedDataEpoch = MutableStateFlow(readLearnedDataEpoch())
    val learnedDataEpoch: StateFlow<Long> = _learnedDataEpoch.asStateFlow()

    private val _hasCompletedTypingStyleSetup = MutableStateFlow(readHasCompletedTypingStyleSetup())
    val hasCompletedTypingStyleSetup: StateFlow<Boolean> = _hasCompletedTypingStyleSetup.asStateFlow()

    private val _keyPopupEnabled = MutableStateFlow(readKeyPopupEnabled())
    val keyPopupEnabled: StateFlow<Boolean> = _keyPopupEnabled.asStateFlow()

    private val _keyPopupDurationMs = MutableStateFlow(readKeyPopupDurationMs())
    val keyPopupDurationMs: StateFlow<Int> = _keyPopupDurationMs.asStateFlow()

    private val _voiceIsolationMode = MutableStateFlow(readVoiceIsolationMode())
    val voiceIsolationMode: StateFlow<VoiceIsolationMode> = _voiceIsolationMode.asStateFlow()

    private val _emojiKeyEnabled = MutableStateFlow(readEmojiKeyEnabled())
    val emojiKeyEnabled: StateFlow<Boolean> = _emojiKeyEnabled.asStateFlow()

    private val _emojiSuggestionsEnabled = MutableStateFlow(readEmojiSuggestionsEnabled())
    val emojiSuggestionsEnabled: StateFlow<Boolean> = _emojiSuggestionsEnabled.asStateFlow()

    private val _recentEmojis = MutableStateFlow(readRecentEmojis())
    val recentEmojis: StateFlow<List<String>> = _recentEmojis.asStateFlow()

    private val _showEmojiInTopBar = MutableStateFlow(readShowEmojiInTopBar())
    val showEmojiInTopBar: StateFlow<Boolean> = _showEmojiInTopBar.asStateFlow()

    private val _keepVoiceActiveWhileTyping = MutableStateFlow(readKeepVoiceActiveWhileTyping())
    val keepVoiceActiveWhileTyping: StateFlow<Boolean> = _keepVoiceActiveWhileTyping.asStateFlow()

    private val _longPressSymbolsEnabled = MutableStateFlow(readLongPressSymbolsEnabled())
    val longPressSymbolsEnabled: StateFlow<Boolean> = _longPressSymbolsEnabled.asStateFlow()

    private val _showNumberRow = MutableStateFlow(readShowNumberRow())
    val showNumberRow: StateFlow<Boolean> = _showNumberRow.asStateFlow()

    private val _voicePunctuationRowEnabled = MutableStateFlow(readVoicePunctuationRowEnabled())
    val voicePunctuationRowEnabled: StateFlow<Boolean> = _voicePunctuationRowEnabled.asStateFlow()

    private val _voicePunctuationLayout = MutableStateFlow(readVoicePunctuationLayout())
    val voicePunctuationLayout: StateFlow<VoicePunctuationLayout> = _voicePunctuationLayout.asStateFlow()

    private val _themeConfig = MutableStateFlow(readThemeConfig())
    val themeConfig: StateFlow<KeyboardThemeConfig> = _themeConfig.asStateFlow()

    private val _autoPunctuationEnabled = MutableStateFlow(readAutoPunctuationEnabled())
    val autoPunctuationEnabled: StateFlow<Boolean> = _autoPunctuationEnabled.asStateFlow()

    private val _autoPunctuationEndSentence = MutableStateFlow(readAutoPunctuationEndSentence())
    val autoPunctuationEndSentence: StateFlow<Boolean> = _autoPunctuationEndSentence.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            KEY_LANGUAGE -> _activeLanguage.value = readLanguage()
            KEY_ENABLED_LANGUAGES -> _enabledLanguages.value = readEnabledLanguages()
            KEY_HAPTIC -> _hapticEnabled.value = readHaptic()
            KEY_KEYBOARD_HEIGHT -> _keyboardHeightPreset.value = readKeyboardHeight()
            KEY_BANGLA_TYPING_STYLE -> _banglaTypingStyle.value = readBanglaTypingStyle()
            KEY_BANGLA_SCRIPT_SHORTCUT -> _banglaScriptShortcutEnabled.value = readBanglaScriptShortcutEnabled()
            KEY_BANGLA_SCRIPT_SUGGESTIONS -> {
                _banglaScriptSuggestionsEnabled.value = readBanglaScriptSuggestionsEnabled()
            }
            KEY_ARABIC_HARAKAT_BAR -> _arabicHarakatBarEnabled.value = readArabicHarakatBarEnabled()
            KEY_HINDI_TYPING_STYLE -> _hindiTypingStyle.value = readHindiTypingStyle()
            KEY_HINDI_SCRIPT_SHORTCUT -> _hindiScriptShortcutEnabled.value = readHindiScriptShortcutEnabled()
            KEY_URDU_TYPING_STYLE -> _urduTypingStyle.value = readUrduTypingStyle()
            KEY_URDU_SCRIPT_SHORTCUT -> _urduScriptShortcutEnabled.value = readUrduScriptShortcutEnabled()
            KEY_ENGLISH_OPTION_IN_BANGLA -> {
                _englishOptionInBanglaEnabled.value = readEnglishOptionInBanglaEnabled()
            }
            KEY_NEXT_WORD_PREDICTION -> {
                _nextWordPredictionEnabled.value = readNextWordPredictionEnabled()
            }
            KEY_AUTO_CAPITALIZATION -> {
                _autoCapitalizationEnabled.value = readAutoCapitalizationEnabled()
            }
            KEY_DOUBLE_SPACE_PUNCTUATION -> {
                _doubleSpacePunctuationEnabled.value = readDoubleSpacePunctuationEnabled()
            }
            KEY_BLOCK_OFFENSIVE_WORDS -> {
                _blockOffensiveWordsEnabled.value = readBlockOffensiveWordsEnabled()
            }
            KEY_TEXT_SHORTCUTS_ENABLED -> {
                _textShortcutsEnabled.value = readTextShortcutsEnabled()
            }
            KEY_PICK_TO_FIX_ENABLED -> {
                _pickToFixEnabled.value = readPickToFixEnabled()
            }
            KEY_CLIPBOARD_HISTORY_ENABLED -> {
                _clipboardHistoryEnabled.value = readClipboardHistoryEnabled()
            }
            KEY_CLIPBOARD_IMAGES_ENABLED -> {
                _clipboardImagesEnabled.value = readClipboardImagesEnabled()
            }
            KEY_CLIPBOARD_AUTO_EXPIRE_ENABLED -> {
                _clipboardAutoExpireEnabled.value = readClipboardAutoExpireEnabled()
            }
            KEY_CLIPBOARD_EPOCH -> {
                _clipboardEpoch.value = readClipboardEpoch()
            }
            KEY_TERMINAL_KEYS_ENABLED -> {
                _terminalKeysEnabled.value = readTerminalKeysEnabled()
            }
            KEY_TEXT_SHORTCUTS_EPOCH -> {
                _textShortcutsEpoch.value = readTextShortcutsEpoch()
            }
            KEY_LEARNED_DATA_EPOCH -> {
                _learnedDataEpoch.value = readLearnedDataEpoch()
            }
            KEY_TYPING_STYLE_SETUP_DONE -> {
                _hasCompletedTypingStyleSetup.value = readHasCompletedTypingStyleSetup()
            }
            KEY_KEY_POPUP_ENABLED -> _keyPopupEnabled.value = readKeyPopupEnabled()
            KEY_KEY_POPUP_DURATION_MS -> _keyPopupDurationMs.value = readKeyPopupDurationMs()
            KEY_VOICE_ISOLATION_MODE -> _voiceIsolationMode.value = readVoiceIsolationMode()
            KEY_EMOJI_KEY_ENABLED -> _emojiKeyEnabled.value = readEmojiKeyEnabled()
            KEY_EMOJI_SUGGESTIONS_ENABLED -> _emojiSuggestionsEnabled.value = readEmojiSuggestionsEnabled()
            KEY_RECENT_EMOJIS -> _recentEmojis.value = readRecentEmojis()
            KEY_SHOW_EMOJI_IN_TOP_BAR -> _showEmojiInTopBar.value = readShowEmojiInTopBar()
            KEY_KEEP_VOICE_ACTIVE_WHILE_TYPING -> {
                _keepVoiceActiveWhileTyping.value = readKeepVoiceActiveWhileTyping()
            }
            KEY_LONG_PRESS_SYMBOLS -> _longPressSymbolsEnabled.value = readLongPressSymbolsEnabled()
            KEY_SHOW_NUMBER_ROW -> _showNumberRow.value = readShowNumberRow()
            KEY_VOICE_PUNCTUATION_ROW -> _voicePunctuationRowEnabled.value = readVoicePunctuationRowEnabled()
            KEY_VOICE_PUNCTUATION_LAYOUT -> _voicePunctuationLayout.value = readVoicePunctuationLayout()
            KEY_THEME_PRESET,
            KEY_KEY_BORDERS_ENABLED,
            KEY_CUSTOM_BG_COLOR,
            KEY_CUSTOM_KEY_COLOR,
            KEY_CUSTOM_ACCENT_COLOR -> _themeConfig.value = readThemeConfig()
            KEY_AUTO_PUNCTUATION_ENABLED -> {
                _autoPunctuationEnabled.value = readAutoPunctuationEnabled()
            }
            KEY_AUTO_PUNCTUATION_END_SENTENCE -> {
                _autoPunctuationEndSentence.value = readAutoPunctuationEndSentence()
            }
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun getLanguage(): String = readLanguage()

    fun setLanguage(langCode: String) {
        val normalized = BikolpoLanguageRegistry.forCode(langCode).code
        prefs.edit().putString(KEY_LANGUAGE, normalized).apply()
        _activeLanguage.value = normalized
    }

    fun toggleLanguage(): String {
        val enabled = readEnabledLanguages()
        val next = BikolpoLanguageRegistry.cycleLanguage(enabled, readLanguage(), step = 1)
        setLanguage(next)
        return next
    }

    fun syncFromPreferences() {
        val enabled = readEnabledLanguages()
        _enabledLanguages.value = enabled
        val lang = readLanguage()
        _activeLanguage.value = lang
        _hapticEnabled.value = readHaptic()
        _keyboardHeightPreset.value = readKeyboardHeight()
        _banglaTypingStyle.value = readBanglaTypingStyle()
        _banglaScriptShortcutEnabled.value = readBanglaScriptShortcutEnabled()
        _banglaScriptSuggestionsEnabled.value = readBanglaScriptSuggestionsEnabled()
        _arabicHarakatBarEnabled.value = readArabicHarakatBarEnabled()
        _hindiTypingStyle.value = readHindiTypingStyle()
        _hindiScriptShortcutEnabled.value = readHindiScriptShortcutEnabled()
        _urduTypingStyle.value = readUrduTypingStyle()
        _urduScriptShortcutEnabled.value = readUrduScriptShortcutEnabled()
        _englishOptionInBanglaEnabled.value = readEnglishOptionInBanglaEnabled()
        _nextWordPredictionEnabled.value = readNextWordPredictionEnabled()
        _voiceIsolationMode.value = readVoiceIsolationMode()
        _emojiKeyEnabled.value = readEmojiKeyEnabled()
        _emojiSuggestionsEnabled.value = readEmojiSuggestionsEnabled()
        _recentEmojis.value = readRecentEmojis()
        _showEmojiInTopBar.value = readShowEmojiInTopBar()
        _keepVoiceActiveWhileTyping.value = readKeepVoiceActiveWhileTyping()
        _longPressSymbolsEnabled.value = readLongPressSymbolsEnabled()
        _showNumberRow.value = readShowNumberRow()
        _voicePunctuationRowEnabled.value = readVoicePunctuationRowEnabled()
        _voicePunctuationLayout.value = readVoicePunctuationLayout()
        _themeConfig.value = readThemeConfig()
        _autoPunctuationEnabled.value = readAutoPunctuationEnabled()
        _autoPunctuationEndSentence.value = readAutoPunctuationEndSentence()
    }

    fun getEnabledLanguages(): List<String> = readEnabledLanguages()

    fun setEnabledLanguages(codes: List<String>) {
        val clean = BikolpoLanguageRegistry.sanitizeEnabledList(codes)
        prefs.edit().putString(KEY_ENABLED_LANGUAGES, clean.joinToString(",")).apply()
        _enabledLanguages.value = clean
        if (readLanguage() !in clean) {
            setLanguage(clean.first())
        }
    }

    fun enableLanguage(langCode: String) {
        val norm = BikolpoLanguageRegistry.forCode(langCode).code
        val cur = readEnabledLanguages()
        if (norm !in cur) {
            setEnabledLanguages(cur + norm)
        }
    }

    fun disableLanguage(langCode: String) {
        val norm = langCode.trim().lowercase()
        val cur = readEnabledLanguages()
        if (cur.size > 1 && norm in cur) {
            setEnabledLanguages(cur.filter { it != norm })
        }
    }

    fun reorderEnabledLanguages(newOrder: List<String>) {
        setEnabledLanguages(newOrder)
    }

    fun moveLanguage(langCode: String, delta: Int) {
        val norm = langCode.trim().lowercase()
        val cur = readEnabledLanguages().toMutableList()
        val idx = cur.indexOf(norm)
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, cur.lastIndex)
        if (target == idx) return
        val removed = cur.removeAt(idx)
        cur.add(target, removed)
        setEnabledLanguages(cur)
    }

    fun isHapticEnabled(): Boolean = readHaptic()

    fun setHapticEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTIC, enabled).apply()
        _hapticEnabled.value = enabled
    }

    fun getKeyboardHeightPreset(): KeyboardHeightPreset = readKeyboardHeight()

    fun setKeyboardHeightPreset(preset: KeyboardHeightPreset) {
        prefs.edit().putString(KEY_KEYBOARD_HEIGHT, preset.key).apply()
        _keyboardHeightPreset.value = preset
    }

    fun getBanglaTypingStyle(): BanglaTypingStyle = readBanglaTypingStyle()

    fun setBanglaTypingStyle(style: BanglaTypingStyle) {
        prefs.edit().putString(KEY_BANGLA_TYPING_STYLE, style.key).apply()
        _banglaTypingStyle.value = style
    }

    fun isBanglaScriptShortcutEnabled(): Boolean = readBanglaScriptShortcutEnabled()

    fun setBanglaScriptShortcutEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_BANGLA_SCRIPT_SHORTCUT, enabled)
            .putBoolean(KEY_TYPING_STYLE_SETUP_DONE, true)
            .apply()
        _banglaScriptShortcutEnabled.value = enabled
        _hasCompletedTypingStyleSetup.value = true
        if (!enabled && readBanglaTypingStyle() == BanglaTypingStyle.BANGLA_SCRIPT) {
            setBanglaTypingStyle(BanglaTypingStyle.PHONETIC)
        }
    }

    fun isBanglaScriptSuggestionsEnabled(): Boolean = readBanglaScriptSuggestionsEnabled()

    fun setBanglaScriptSuggestionsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BANGLA_SCRIPT_SUGGESTIONS, enabled).apply()
        _banglaScriptSuggestionsEnabled.value = enabled
    }

    fun isArabicHarakatBarEnabled(): Boolean = readArabicHarakatBarEnabled()

    fun setArabicHarakatBarEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ARABIC_HARAKAT_BAR, enabled).apply()
        _arabicHarakatBarEnabled.value = enabled
    }

    fun getHindiTypingStyle(): HindiTypingStyle = readHindiTypingStyle()

    fun setHindiTypingStyle(style: HindiTypingStyle) {
        prefs.edit().putString(KEY_HINDI_TYPING_STYLE, style.key).apply()
        _hindiTypingStyle.value = style
    }

    fun isHindiScriptShortcutEnabled(): Boolean = readHindiScriptShortcutEnabled()

    fun setHindiScriptShortcutEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HINDI_SCRIPT_SHORTCUT, enabled).apply()
        _hindiScriptShortcutEnabled.value = enabled
        if (!enabled && readHindiTypingStyle() == HindiTypingStyle.HINDI_SCRIPT) {
            setHindiTypingStyle(HindiTypingStyle.PHONETIC)
        }
    }

    fun getUrduTypingStyle(): UrduTypingStyle = readUrduTypingStyle()

    fun setUrduTypingStyle(style: UrduTypingStyle) {
        prefs.edit().putString(KEY_URDU_TYPING_STYLE, style.key).apply()
        _urduTypingStyle.value = style
    }

    fun isUrduScriptShortcutEnabled(): Boolean = readUrduScriptShortcutEnabled()

    fun setUrduScriptShortcutEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_URDU_SCRIPT_SHORTCUT, enabled).apply()
        _urduScriptShortcutEnabled.value = enabled
        if (!enabled && readUrduTypingStyle() == UrduTypingStyle.URDU_SCRIPT) {
            setUrduTypingStyle(UrduTypingStyle.PHONETIC)
        }
    }

    fun isEnglishOptionInBanglaEnabled(): Boolean = readEnglishOptionInBanglaEnabled()

    fun setEnglishOptionInBanglaEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENGLISH_OPTION_IN_BANGLA, enabled).apply()
        _englishOptionInBanglaEnabled.value = enabled
    }

    fun isNextWordPredictionEnabled(): Boolean = readNextWordPredictionEnabled()

    fun setNextWordPredictionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NEXT_WORD_PREDICTION, enabled).apply()
        _nextWordPredictionEnabled.value = enabled
    }

    fun isAutoCapitalizationEnabled(): Boolean = readAutoCapitalizationEnabled()

    fun setAutoCapitalizationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CAPITALIZATION, enabled).apply()
        _autoCapitalizationEnabled.value = enabled
    }

    fun isDoubleSpacePunctuationEnabled(): Boolean = readDoubleSpacePunctuationEnabled()

    fun setDoubleSpacePunctuationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DOUBLE_SPACE_PUNCTUATION, enabled).apply()
        _doubleSpacePunctuationEnabled.value = enabled
    }

    fun isBlockOffensiveWordsEnabled(): Boolean = readBlockOffensiveWordsEnabled()

    fun setBlockOffensiveWordsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK_OFFENSIVE_WORDS, enabled).apply()
        _blockOffensiveWordsEnabled.value = enabled
    }

    fun isTextShortcutsEnabled(): Boolean = readTextShortcutsEnabled()

    fun setTextShortcutsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TEXT_SHORTCUTS_ENABLED, enabled).apply()
        _textShortcutsEnabled.value = enabled
    }

    fun isPickToFixEnabled(): Boolean = readPickToFixEnabled()

    fun setPickToFixEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PICK_TO_FIX_ENABLED, enabled).apply()
        _pickToFixEnabled.value = enabled
    }

    fun getVoiceIsolationMode(): VoiceIsolationMode = readVoiceIsolationMode()

    fun setVoiceIsolationMode(mode: VoiceIsolationMode) {
        prefs.edit().putInt(KEY_VOICE_ISOLATION_MODE, mode.value).apply()
        _voiceIsolationMode.value = mode
    }

    fun isEmojiKeyEnabled(): Boolean = readEmojiKeyEnabled()

    fun setEmojiKeyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EMOJI_KEY_ENABLED, enabled).apply()
        _emojiKeyEnabled.value = enabled
    }

    fun isEmojiSuggestionsEnabled(): Boolean = readEmojiSuggestionsEnabled()

    fun setEmojiSuggestionsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EMOJI_SUGGESTIONS_ENABLED, enabled).apply()
        _emojiSuggestionsEnabled.value = enabled
    }

    fun isShowEmojiInTopBarEnabled(): Boolean = readShowEmojiInTopBar()

    fun setShowEmojiInTopBarEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_EMOJI_IN_TOP_BAR, enabled).apply()
        _showEmojiInTopBar.value = enabled
    }

    fun isKeepVoiceActiveWhileTypingEnabled(): Boolean = readKeepVoiceActiveWhileTyping()

    fun setKeepVoiceActiveWhileTypingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_VOICE_ACTIVE_WHILE_TYPING, enabled).apply()
        _keepVoiceActiveWhileTyping.value = enabled
    }

    fun isLongPressSymbolsEnabled(): Boolean = readLongPressSymbolsEnabled()

    fun setLongPressSymbolsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LONG_PRESS_SYMBOLS, enabled).apply()
        _longPressSymbolsEnabled.value = enabled
    }

    fun isShowNumberRowEnabled(): Boolean = readShowNumberRow()

    fun setShowNumberRowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_NUMBER_ROW, enabled).apply()
        _showNumberRow.value = enabled
    }

    fun isVoicePunctuationRowEnabled(): Boolean = readVoicePunctuationRowEnabled()

    fun setVoicePunctuationRowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE_PUNCTUATION_ROW, enabled).apply()
        _voicePunctuationRowEnabled.value = enabled
    }

    fun getVoicePunctuationLayout(): VoicePunctuationLayout = readVoicePunctuationLayout()

    fun setVoicePunctuationLayout(layout: VoicePunctuationLayout) {
        prefs.edit().putString(KEY_VOICE_PUNCTUATION_LAYOUT, layout.key).apply()
        _voicePunctuationLayout.value = layout
    }

    fun getThemeConfig(): KeyboardThemeConfig = readThemeConfig()

    fun setThemePreset(preset: KeyboardThemePreset) {
        prefs.edit().putString(KEY_THEME_PRESET, preset.key).apply()
        _themeConfig.value = readThemeConfig()
    }

    fun setKeyBordersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEY_BORDERS_ENABLED, enabled).apply()
        _themeConfig.value = readThemeConfig()
    }

    fun setCustomThemeColors(
        backgroundArgb: Int? = null,
        keyArgb: Int? = null,
        accentArgb: Int? = null
    ) {
        val editor = prefs.edit()
        backgroundArgb?.let { editor.putInt(KEY_CUSTOM_BG_COLOR, it) }
        keyArgb?.let { editor.putInt(KEY_CUSTOM_KEY_COLOR, it) }
        accentArgb?.let { editor.putInt(KEY_CUSTOM_ACCENT_COLOR, it) }
        editor.apply()
        _themeConfig.value = readThemeConfig()
    }

    fun resetCustomThemeColors() {
        prefs.edit()
            .putInt(KEY_CUSTOM_BG_COLOR, KeyboardThemeConfig.DEFAULT_CUSTOM_BG_ARGB)
            .putInt(KEY_CUSTOM_KEY_COLOR, KeyboardThemeConfig.DEFAULT_CUSTOM_KEY_ARGB)
            .putInt(KEY_CUSTOM_ACCENT_COLOR, KeyboardThemeConfig.DEFAULT_CUSTOM_ACCENT_ARGB)
            .apply()
        _themeConfig.value = readThemeConfig()
    }

    fun isAutoPunctuationEnabled(): Boolean = readAutoPunctuationEnabled()

    fun setAutoPunctuationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_PUNCTUATION_ENABLED, enabled).apply()
        _autoPunctuationEnabled.value = enabled
    }

    fun isAutoPunctuationEndSentenceEnabled(): Boolean = readAutoPunctuationEndSentence()

    fun setAutoPunctuationEndSentenceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_PUNCTUATION_END_SENTENCE, enabled).apply()
        _autoPunctuationEndSentence.value = enabled
    }

    fun getRecentEmojis(): List<String> = readRecentEmojis()

    fun recordRecentEmoji(emoji: String) {
        val clean = emoji.trim()
        if (clean.isEmpty()) return
        val next = (listOf(clean) + readRecentEmojis().filter { it != clean })
            .take(MAX_RECENT_EMOJIS)
        prefs.edit().putString(KEY_RECENT_EMOJIS, next.joinToString("\u001F")).apply()
        _recentEmojis.value = next
    }

    fun isClipboardHistoryEnabled(): Boolean = readClipboardHistoryEnabled()

    fun setClipboardHistoryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLIPBOARD_HISTORY_ENABLED, enabled).apply()
        _clipboardHistoryEnabled.value = enabled
    }

    fun isClipboardImagesEnabled(): Boolean = readClipboardImagesEnabled()

    fun setClipboardImagesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLIPBOARD_IMAGES_ENABLED, enabled).apply()
        _clipboardImagesEnabled.value = enabled
    }

    fun isClipboardAutoExpireEnabled(): Boolean = readClipboardAutoExpireEnabled()

    fun setClipboardAutoExpireEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CLIPBOARD_AUTO_EXPIRE_ENABLED, enabled).apply()
        _clipboardAutoExpireEnabled.value = enabled
    }

    fun getClipboardEpoch(): Long = readClipboardEpoch()

    fun bumpClipboardEpoch() {
        val next = readClipboardEpoch() + 1L
        prefs.edit().putLong(KEY_CLIPBOARD_EPOCH, next).apply()
        _clipboardEpoch.value = next
    }

    fun isTerminalKeysEnabled(): Boolean = readTerminalKeysEnabled()

    fun setTerminalKeysEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TERMINAL_KEYS_ENABLED, enabled).apply()
        _terminalKeysEnabled.value = enabled
    }

    fun getTextShortcutsEpoch(): Long = readTextShortcutsEpoch()

    fun bumpTextShortcutsEpoch() {
        val nextEpoch = readTextShortcutsEpoch() + 1L
        prefs.edit().putLong(KEY_TEXT_SHORTCUTS_EPOCH, nextEpoch).apply()
        _textShortcutsEpoch.value = nextEpoch
    }

    fun getLearnedDataEpoch(): Long = readLearnedDataEpoch()

    fun bumpLearnedDataEpoch() {
        val nextEpoch = readLearnedDataEpoch() + 1L
        prefs.edit().putLong(KEY_LEARNED_DATA_EPOCH, nextEpoch).apply()
        _learnedDataEpoch.value = nextEpoch
    }

    fun hasCompletedTypingStyleSetup(): Boolean = readHasCompletedTypingStyleSetup()

    fun applyTypingStyleChoice(choice: BanglaSetupChoice) {
        val (shortcutEnabled, style) = when (choice) {
            BanglaSetupChoice.ENGLISH_TO_BANGLA -> false to BanglaTypingStyle.PHONETIC
            BanglaSetupChoice.BANGLA_LETTERS -> true to BanglaTypingStyle.BANGLA_SCRIPT
            BanglaSetupChoice.BOTH -> true to BanglaTypingStyle.PHONETIC
        }
        prefs.edit()
            .putBoolean(KEY_BANGLA_SCRIPT_SHORTCUT, shortcutEnabled)
            .putString(KEY_BANGLA_TYPING_STYLE, style.key)
            .putBoolean(KEY_TYPING_STYLE_SETUP_DONE, true)
            .apply()
        _banglaScriptShortcutEnabled.value = shortcutEnabled
        _banglaTypingStyle.value = style
        _hasCompletedTypingStyleSetup.value = true
    }

    fun isKeyPopupEnabled(): Boolean = readKeyPopupEnabled()

    fun setKeyPopupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEY_POPUP_ENABLED, enabled).apply()
        _keyPopupEnabled.value = enabled
    }

    fun getKeyPopupDurationMs(): Int = readKeyPopupDurationMs()

    fun setKeyPopupDurationMs(durationMs: Int) {
        val clamped = durationMs.coerceIn(0, MAX_KEY_POPUP_DURATION_MS)
        prefs.edit().putInt(KEY_KEY_POPUP_DURATION_MS, clamped).apply()
        _keyPopupDurationMs.value = clamped
    }

    override fun getInstalledPackVersion(langCode: String): Int =
        prefs.getInt("$KEY_PACK_VER_PREFIX$langCode", 0)

    override fun setInstalledPackVersion(langCode: String, version: Int) {
        prefs.edit().putInt("$KEY_PACK_VER_PREFIX$langCode", version).apply()
    }

    override fun clearInstalledPackVersion(langCode: String) {
        prefs.edit().remove("$KEY_PACK_VER_PREFIX$langCode").apply()
    }

    override fun getInstalledDetectorVersion(): Int =
        prefs.getInt(KEY_DETECTOR_VER, 0)

    override fun setInstalledDetectorVersion(version: Int) {
        prefs.edit().putInt(KEY_DETECTOR_VER, version).apply()
    }

    override fun clearInstalledDetectorVersion() {
        prefs.edit().remove(KEY_DETECTOR_VER).apply()
    }

    override fun getInstalledPunctuationPackVersion(): Int =
        prefs.getInt(KEY_PUNCT_PACK_VER, 0)

    override fun setInstalledPunctuationPackVersion(version: Int) {
        prefs.edit().putInt(KEY_PUNCT_PACK_VER, version).apply()
    }

    override fun clearInstalledPunctuationPackVersion() {
        prefs.edit().remove(KEY_PUNCT_PACK_VER).apply()
    }

    private fun readLanguage(): String {
        val saved = prefs.getString(KEY_LANGUAGE, LANG_BN)
        val candidate = if (BikolpoLanguageRegistry.isSupported(saved)) saved!! else LANG_BN
        val enabled = readEnabledLanguages()
        return if (candidate in enabled) candidate else enabled.first()
    }

    private fun readEnabledLanguages(): List<String> {
        val raw = prefs.getString(KEY_ENABLED_LANGUAGES, null).orEmpty()
        if (raw.isBlank()) return BikolpoLanguageRegistry.DEFAULT_ENABLED
        return BikolpoLanguageRegistry.sanitizeEnabledList(raw.split(","))
    }

    private fun readHaptic(): Boolean = prefs.getBoolean(KEY_HAPTIC, true)

    private fun readKeyboardHeight(): KeyboardHeightPreset =
        KeyboardHeightPreset.fromKey(prefs.getString(KEY_KEYBOARD_HEIGHT, KeyboardHeightPreset.NORMAL.key))

    private fun readBanglaTypingStyle(): BanglaTypingStyle =
        BanglaTypingStyle.fromKey(prefs.getString(KEY_BANGLA_TYPING_STYLE, BanglaTypingStyle.PHONETIC.key))

    private fun readBanglaScriptShortcutEnabled(): Boolean =
        prefs.getBoolean(KEY_BANGLA_SCRIPT_SHORTCUT, false)

    private fun readBanglaScriptSuggestionsEnabled(): Boolean =
        prefs.getBoolean(KEY_BANGLA_SCRIPT_SUGGESTIONS, true)

    private fun readArabicHarakatBarEnabled(): Boolean =
        prefs.getBoolean(KEY_ARABIC_HARAKAT_BAR, true)

    private fun readHindiTypingStyle(): HindiTypingStyle =
        HindiTypingStyle.fromKey(prefs.getString(KEY_HINDI_TYPING_STYLE, HindiTypingStyle.PHONETIC.key))

    private fun readHindiScriptShortcutEnabled(): Boolean =
        prefs.getBoolean(KEY_HINDI_SCRIPT_SHORTCUT, true)

    private fun readUrduTypingStyle(): UrduTypingStyle =
        UrduTypingStyle.fromKey(prefs.getString(KEY_URDU_TYPING_STYLE, UrduTypingStyle.PHONETIC.key))

    private fun readUrduScriptShortcutEnabled(): Boolean =
        prefs.getBoolean(KEY_URDU_SCRIPT_SHORTCUT, true)

    private fun readEnglishOptionInBanglaEnabled(): Boolean =
        prefs.getBoolean(KEY_ENGLISH_OPTION_IN_BANGLA, true)

    private fun readNextWordPredictionEnabled(): Boolean =
        prefs.getBoolean(KEY_NEXT_WORD_PREDICTION, true)

    private fun readAutoCapitalizationEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_CAPITALIZATION, false)

    private fun readDoubleSpacePunctuationEnabled(): Boolean =
        prefs.getBoolean(KEY_DOUBLE_SPACE_PUNCTUATION, false)

    private fun readBlockOffensiveWordsEnabled(): Boolean =
        prefs.getBoolean(KEY_BLOCK_OFFENSIVE_WORDS, false)

    private fun readTextShortcutsEnabled(): Boolean =
        prefs.getBoolean(KEY_TEXT_SHORTCUTS_ENABLED, true)

    private fun readPickToFixEnabled(): Boolean =
        prefs.getBoolean(KEY_PICK_TO_FIX_ENABLED, true)

    private fun readClipboardHistoryEnabled(): Boolean =
        prefs.getBoolean(KEY_CLIPBOARD_HISTORY_ENABLED, true)

    private fun readClipboardImagesEnabled(): Boolean =
        prefs.getBoolean(KEY_CLIPBOARD_IMAGES_ENABLED, true)

    private fun readClipboardAutoExpireEnabled(): Boolean =
        prefs.getBoolean(KEY_CLIPBOARD_AUTO_EXPIRE_ENABLED, false)

    private fun readClipboardEpoch(): Long =
        prefs.getLong(KEY_CLIPBOARD_EPOCH, 0L)

    private fun readTerminalKeysEnabled(): Boolean =
        prefs.getBoolean(KEY_TERMINAL_KEYS_ENABLED, false)

    private fun readTextShortcutsEpoch(): Long =
        prefs.getLong(KEY_TEXT_SHORTCUTS_EPOCH, 0L)

    private fun readLearnedDataEpoch(): Long =
        prefs.getLong(KEY_LEARNED_DATA_EPOCH, 0L)

    private fun readHasCompletedTypingStyleSetup(): Boolean =
        prefs.getBoolean(KEY_TYPING_STYLE_SETUP_DONE, false)

    private fun readKeyPopupEnabled(): Boolean =
        prefs.getBoolean(KEY_KEY_POPUP_ENABLED, true)

    private fun readKeyPopupDurationMs(): Int =
        prefs.getInt(KEY_KEY_POPUP_DURATION_MS, DEFAULT_KEY_POPUP_DURATION_MS)
            .coerceIn(0, MAX_KEY_POPUP_DURATION_MS)

    private fun readVoiceIsolationMode(): VoiceIsolationMode =
        VoiceIsolationMode.fromValue(prefs.getInt(KEY_VOICE_ISOLATION_MODE, VoiceIsolationMode.BALANCED.value))

    private fun readEmojiKeyEnabled(): Boolean =
        prefs.getBoolean(KEY_EMOJI_KEY_ENABLED, true)

    private fun readEmojiSuggestionsEnabled(): Boolean =
        prefs.getBoolean(KEY_EMOJI_SUGGESTIONS_ENABLED, true)

    private fun readShowEmojiInTopBar(): Boolean =
        prefs.getBoolean(KEY_SHOW_EMOJI_IN_TOP_BAR, false)

    private fun readKeepVoiceActiveWhileTyping(): Boolean =
        prefs.getBoolean(KEY_KEEP_VOICE_ACTIVE_WHILE_TYPING, true)

    private fun readLongPressSymbolsEnabled(): Boolean =
        prefs.getBoolean(KEY_LONG_PRESS_SYMBOLS, true)

    private fun readShowNumberRow(): Boolean =
        prefs.getBoolean(KEY_SHOW_NUMBER_ROW, false)

    private fun readVoicePunctuationRowEnabled(): Boolean =
        prefs.getBoolean(KEY_VOICE_PUNCTUATION_ROW, false)

    private fun readVoicePunctuationLayout(): VoicePunctuationLayout =
        VoicePunctuationLayout.fromKey(
            prefs.getString(KEY_VOICE_PUNCTUATION_LAYOUT, VoicePunctuationLayout.EXPANDED.key)
        )

    private fun readAutoPunctuationEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_PUNCTUATION_ENABLED, false)

    private fun readAutoPunctuationEndSentence(): Boolean =
        prefs.getBoolean(KEY_AUTO_PUNCTUATION_END_SENTENCE, false)

    private fun readThemeConfig(): KeyboardThemeConfig = KeyboardThemeConfig(
        preset = KeyboardThemePreset.fromKey(
            prefs.getString(KEY_THEME_PRESET, KeyboardThemePreset.SYSTEM_AUTO.key)
        ),
        keyBordersEnabled = prefs.getBoolean(KEY_KEY_BORDERS_ENABLED, true),
        customBackgroundArgb = prefs.getInt(
            KEY_CUSTOM_BG_COLOR,
            KeyboardThemeConfig.DEFAULT_CUSTOM_BG_ARGB
        ),
        customKeyArgb = prefs.getInt(
            KEY_CUSTOM_KEY_COLOR,
            KeyboardThemeConfig.DEFAULT_CUSTOM_KEY_ARGB
        ),
        customAccentArgb = prefs.getInt(
            KEY_CUSTOM_ACCENT_COLOR,
            KeyboardThemeConfig.DEFAULT_CUSTOM_ACCENT_ARGB
        )
    )

    private fun readRecentEmojis(): List<String> {
        val raw = prefs.getString(KEY_RECENT_EMOJIS, null).orEmpty()
        if (raw.isBlank()) {
            return com.sajjadamin.bikolpo.core.emoji.EmojiCatalog.STARTER_RECENT
        }
        val parsed = raw.split('\u001F').filter { it.isNotEmpty() }.take(MAX_RECENT_EMOJIS)
        return parsed.ifEmpty { com.sajjadamin.bikolpo.core.emoji.EmojiCatalog.STARTER_RECENT }
    }

    companion object {
        private const val PREFS_NAME = "bikolpo_prefs"
        private const val KEY_LANGUAGE = "active_language"
        private const val KEY_ENABLED_LANGUAGES = "enabled_languages"
        private const val KEY_HAPTIC = "haptic_feedback"
        private const val KEY_KEYBOARD_HEIGHT = "keyboard_height"
        private const val KEY_BANGLA_TYPING_STYLE = "bangla_typing_style"
        private const val KEY_BANGLA_SCRIPT_SHORTCUT = "bangla_script_shortcut"
        private const val KEY_BANGLA_SCRIPT_SUGGESTIONS = "bangla_script_suggestions"
        private const val KEY_ARABIC_HARAKAT_BAR = "arabic_harakat_bar"
        private const val KEY_HINDI_TYPING_STYLE = "hindi_typing_style"
        private const val KEY_HINDI_SCRIPT_SHORTCUT = "hindi_script_shortcut"
        private const val KEY_URDU_TYPING_STYLE = "urdu_typing_style"
        private const val KEY_URDU_SCRIPT_SHORTCUT = "urdu_script_shortcut"
        private const val KEY_ENGLISH_OPTION_IN_BANGLA = "english_option_in_bangla"
        private const val KEY_NEXT_WORD_PREDICTION = "next_word_prediction"
        private const val KEY_AUTO_CAPITALIZATION = "auto_capitalization"
        private const val KEY_DOUBLE_SPACE_PUNCTUATION = "double_space_punctuation"
        private const val KEY_BLOCK_OFFENSIVE_WORDS = "block_offensive_words"
        private const val KEY_TEXT_SHORTCUTS_ENABLED = "text_shortcuts_enabled"
        private const val KEY_PICK_TO_FIX_ENABLED = "pick_to_fix_enabled"
        private const val KEY_CLIPBOARD_HISTORY_ENABLED = "clipboard_history_enabled"
        private const val KEY_CLIPBOARD_IMAGES_ENABLED = "clipboard_images_enabled"
        private const val KEY_CLIPBOARD_AUTO_EXPIRE_ENABLED = "clipboard_auto_expire_enabled"
        private const val KEY_CLIPBOARD_EPOCH = "clipboard_epoch"
        private const val KEY_TERMINAL_KEYS_ENABLED = "terminal_keys_enabled"
        private const val KEY_TEXT_SHORTCUTS_EPOCH = "text_shortcuts_epoch"
        private const val KEY_LEARNED_DATA_EPOCH = "learned_data_epoch"
        private const val KEY_TYPING_STYLE_SETUP_DONE = "typing_style_setup_done"
        private const val KEY_KEY_POPUP_ENABLED = "key_popup_enabled"
        private const val KEY_KEY_POPUP_DURATION_MS = "key_popup_duration_ms"
        private const val KEY_VOICE_ISOLATION_MODE = "voice_isolation_mode"
        private const val KEY_EMOJI_KEY_ENABLED = "emoji_key_enabled"
        private const val KEY_EMOJI_SUGGESTIONS_ENABLED = "emoji_suggestions_enabled"
        private const val KEY_RECENT_EMOJIS = "recent_emojis"
        private const val KEY_SHOW_EMOJI_IN_TOP_BAR = "show_emoji_in_top_bar"
        private const val KEY_KEEP_VOICE_ACTIVE_WHILE_TYPING = "keep_voice_active_while_typing"
        private const val KEY_LONG_PRESS_SYMBOLS = "long_press_symbols_enabled"
        private const val KEY_SHOW_NUMBER_ROW = "show_number_row"
        private const val KEY_VOICE_PUNCTUATION_ROW = "voice_punctuation_row_enabled"
        private const val KEY_VOICE_PUNCTUATION_LAYOUT = "voice_punctuation_layout"
        private const val KEY_THEME_PRESET = "keyboard_theme_preset"
        private const val KEY_KEY_BORDERS_ENABLED = "keyboard_key_borders_enabled"
        private const val KEY_CUSTOM_BG_COLOR = "custom_theme_bg_color"
        private const val KEY_CUSTOM_KEY_COLOR = "custom_theme_key_color"
        private const val KEY_CUSTOM_ACCENT_COLOR = "custom_theme_accent_color"
        private const val KEY_PACK_VER_PREFIX = "voice_pack_version_"
        private const val KEY_DETECTOR_VER = "voice_detector_version"
        private const val KEY_PUNCT_PACK_VER = "punctuation_pack_version"
        private const val KEY_AUTO_PUNCTUATION_ENABLED = "auto_punctuation_enabled"
        private const val KEY_AUTO_PUNCTUATION_END_SENTENCE = "auto_punctuation_end_sentence"

        const val MAX_RECENT_EMOJIS = 30
        const val DEFAULT_KEY_POPUP_DURATION_MS = 60
        const val MAX_KEY_POPUP_DURATION_MS = 200
        const val LANG_BN = "bn"
        const val LANG_EN = "en"
        const val LANG_AR = "ar"
        const val LANG_UR = "ur"
        const val LANG_HI = "hi"
    }
}
