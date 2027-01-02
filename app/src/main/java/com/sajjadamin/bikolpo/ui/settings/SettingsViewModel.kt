package com.sajjadamin.bikolpo.ui.settings

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.sajjadamin.bikolpo.core.clipboard.ClipboardHistoryStore
import com.sajjadamin.bikolpo.core.prefs.BanglaSetupChoice
import com.sajjadamin.bikolpo.core.prefs.BikolpoLanguageRegistry
import com.sajjadamin.bikolpo.core.prefs.BikolpoPreferences
import com.sajjadamin.bikolpo.core.prefs.KeyboardHeightPreset
import com.sajjadamin.bikolpo.core.prefs.VoiceIsolationMode
import com.sajjadamin.bikolpo.core.prefs.VoicePunctuationLayout
import com.sajjadamin.bikolpo.ui.theme.KeyboardThemeConfig
import com.sajjadamin.bikolpo.ui.theme.KeyboardThemePreset
import com.sajjadamin.bikolpo.core.typing.BanglaTypingEngine
import com.sajjadamin.bikolpo.core.typing.ProfileBackupCodec
import com.sajjadamin.bikolpo.core.typing.TextShortcut
import com.sajjadamin.bikolpo.core.typing.TextShortcutStore
import com.sajjadamin.bikolpo.core.voice.VoiceManifest
import com.sajjadamin.bikolpo.core.voice.VoicePackManager
import com.sajjadamin.bikolpo.core.voice.VoicePackState
import com.sajjadamin.bikolpo.ime.BikolpoImeService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SetupStatus(
    val isKeyboardEnabled: Boolean = false,
    val isKeyboardSelected: Boolean = false,
    val hasMicrophoneAccess: Boolean = false,
    val hasCompletedTypingStyleSetup: Boolean = false
) {
    val isAllReady: Boolean
        get() = isKeyboardEnabled &&
            isKeyboardSelected &&
            hasMicrophoneAccess &&
            hasCompletedTypingStyleSetup
}

data class LearnedWordsPreviewState(
    val isLoading: Boolean = false,
    val selectedLanguageFilter: String = FILTER_ALL,
    val availableLanguages: List<String> = emptyList(),
    val hasAnySavedData: Boolean = false,
    val wordChoicesCount: Int = 0,
    val phrasesCount: Int = 0,
    val shortcutsCount: Int = 0,
    val sizeBytes: Int = 0,
    val prettyLines: List<String> = emptyList(),
    val prettyText: String = ""
) {
    val isEmpty: Boolean get() = wordChoicesCount == 0 && phrasesCount == 0 && shortcutsCount == 0

    companion object {
        const val FILTER_ALL = "all"
    }
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val preferences = BikolpoPreferences(appContext)
    private val voicePackManager = VoicePackManager(appContext, preferences)
    private val textShortcutStore = TextShortcutStore(appContext.filesDir.absolutePath)
    private val clipboardStore = ClipboardHistoryStore(appContext.filesDir)

    val activeLanguage: StateFlow<String> = preferences.activeLanguage
    val enabledLanguages: StateFlow<List<String>> = preferences.enabledLanguages
    val hapticEnabled: StateFlow<Boolean> = preferences.hapticEnabled
    val keyboardHeightPreset: StateFlow<KeyboardHeightPreset> = preferences.keyboardHeightPreset
    val banglaScriptShortcutEnabled: StateFlow<Boolean> = preferences.banglaScriptShortcutEnabled
    val banglaScriptSuggestionsEnabled: StateFlow<Boolean> = preferences.banglaScriptSuggestionsEnabled
    val hindiScriptShortcutEnabled: StateFlow<Boolean> = preferences.hindiScriptShortcutEnabled
    val urduScriptShortcutEnabled: StateFlow<Boolean> = preferences.urduScriptShortcutEnabled
    val arabicHarakatBarEnabled: StateFlow<Boolean> = preferences.arabicHarakatBarEnabled
    val englishOptionInBanglaEnabled: StateFlow<Boolean> = preferences.englishOptionInBanglaEnabled
    val nextWordPredictionEnabled: StateFlow<Boolean> = preferences.nextWordPredictionEnabled
    val pickToFixEnabled: StateFlow<Boolean> = preferences.pickToFixEnabled
    val clipboardHistoryEnabled: StateFlow<Boolean> = preferences.clipboardHistoryEnabled
    val clipboardImagesEnabled: StateFlow<Boolean> = preferences.clipboardImagesEnabled
    val clipboardAutoExpireEnabled: StateFlow<Boolean> = preferences.clipboardAutoExpireEnabled
    val terminalKeysEnabled: StateFlow<Boolean> = preferences.terminalKeysEnabled
    val autoCapitalizationEnabled: StateFlow<Boolean> = preferences.autoCapitalizationEnabled
    val doubleSpacePunctuationEnabled: StateFlow<Boolean> = preferences.doubleSpacePunctuationEnabled
    val blockOffensiveWordsEnabled: StateFlow<Boolean> = preferences.blockOffensiveWordsEnabled
    val textShortcutsEnabled: StateFlow<Boolean> = preferences.textShortcutsEnabled
    val keyPopupEnabled: StateFlow<Boolean> = preferences.keyPopupEnabled
    val voiceIsolationMode: StateFlow<VoiceIsolationMode> = preferences.voiceIsolationMode
    val emojiKeyEnabled: StateFlow<Boolean> = preferences.emojiKeyEnabled
    val emojiSuggestionsEnabled: StateFlow<Boolean> = preferences.emojiSuggestionsEnabled
    val showEmojiInTopBar: StateFlow<Boolean> = preferences.showEmojiInTopBar
    val keepVoiceActiveWhileTyping: StateFlow<Boolean> = preferences.keepVoiceActiveWhileTyping
    val longPressSymbolsEnabled: StateFlow<Boolean> = preferences.longPressSymbolsEnabled
    val showNumberRow: StateFlow<Boolean> = preferences.showNumberRow
    val voicePunctuationRowEnabled: StateFlow<Boolean> = preferences.voicePunctuationRowEnabled
    val voicePunctuationLayout: StateFlow<VoicePunctuationLayout> = preferences.voicePunctuationLayout
    val themeConfig: StateFlow<KeyboardThemeConfig> = preferences.themeConfig
    val autoPunctuationEnabled: StateFlow<Boolean> = preferences.autoPunctuationEnabled
    val autoPunctuationEndSentence: StateFlow<Boolean> = preferences.autoPunctuationEndSentence

    private val _textShortcuts = MutableStateFlow(textShortcutStore.getAll())
    val textShortcuts: StateFlow<List<TextShortcut>> = _textShortcuts.asStateFlow()
    val keyPopupDurationMs: StateFlow<Int> = preferences.keyPopupDurationMs
    val manifest: StateFlow<VoiceManifest> = voicePackManager.manifest
    val packStates: StateFlow<Map<String, VoicePackState>> = voicePackManager.packStates
    val punctuationPackState: StateFlow<VoicePackState> = voicePackManager.punctuationPackState

    private val _setupStatus = MutableStateFlow(SetupStatus())
    val setupStatus: StateFlow<SetupStatus> = _setupStatus.asStateFlow()

    private val _profileStatusMessage = MutableStateFlow<String?>(null)
    val profileStatusMessage: StateFlow<String?> = _profileStatusMessage.asStateFlow()

    private val _learnedWordsPreview = MutableStateFlow(LearnedWordsPreviewState())
    val learnedWordsPreview: StateFlow<LearnedWordsPreviewState> = _learnedWordsPreview.asStateFlow()
    private var cachedLearnedProfile: JsonObject? = null
    private var cachedLearnedShortcuts: List<TextShortcut> = emptyList()

    private val _clipboardItemCount = MutableStateFlow(0)
    val clipboardItemCount: StateFlow<Int> = _clipboardItemCount.asStateFlow()

    init {
        refreshStatus()
        refreshVoiceCatalog()
    }

    fun refreshStatus() {
        val imm = appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val bikolpoComponent = ComponentName(appContext, BikolpoImeService::class.java)
        val enabled = imm?.enabledInputMethodList?.any { info ->
            info.component == bikolpoComponent || info.packageName == appContext.packageName
        } == true

        val defaultMethod = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ).orEmpty()
        val selected = defaultMethod == bikolpoComponent.flattenToShortString() ||
            defaultMethod == bikolpoComponent.flattenToString()

        val micGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        _setupStatus.value = SetupStatus(
            isKeyboardEnabled = enabled,
            isKeyboardSelected = selected,
            hasMicrophoneAccess = micGranted,
            hasCompletedTypingStyleSetup = preferences.hasCompletedTypingStyleSetup()
        )
        voicePackManager.refreshStates()
        refreshClipboardCount()
    }

    fun refreshClipboardCount() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = clipboardStore.getItems(preferences.isClipboardAutoExpireEnabled()).size
            _clipboardItemCount.value = count
        }
    }

    fun refreshVoiceCatalog() {
        viewModelScope.launch {
            voicePackManager.refreshManifest()
        }
    }

    fun setLanguage(langCode: String) {
        preferences.setLanguage(langCode)
    }

    fun enableLanguage(langCode: String) {
        preferences.enableLanguage(langCode)
    }

    fun disableLanguage(langCode: String) {
        preferences.disableLanguage(langCode)
    }

    fun moveLanguage(langCode: String, delta: Int) {
        preferences.moveLanguage(langCode, delta)
    }

    fun reorderEnabledLanguages(orderedCodes: List<String>) {
        preferences.reorderEnabledLanguages(orderedCodes)
    }

    fun sharedVoiceLanguagesFor(langCode: String) = voicePackManager.sharedLanguageSpecs(langCode)

    fun setHapticEnabled(enabled: Boolean) {
        preferences.setHapticEnabled(enabled)
    }

    fun setKeyboardHeightPreset(preset: KeyboardHeightPreset) {
        preferences.setKeyboardHeightPreset(preset)
    }

    fun setBanglaScriptShortcutEnabled(enabled: Boolean) {
        preferences.setBanglaScriptShortcutEnabled(enabled)
        refreshStatus()
    }

    fun setBanglaScriptSuggestionsEnabled(enabled: Boolean) {
        preferences.setBanglaScriptSuggestionsEnabled(enabled)
    }

    fun setHindiScriptShortcutEnabled(enabled: Boolean) {
        preferences.setHindiScriptShortcutEnabled(enabled)
    }

    fun setUrduScriptShortcutEnabled(enabled: Boolean) {
        preferences.setUrduScriptShortcutEnabled(enabled)
    }

    fun setArabicHarakatBarEnabled(enabled: Boolean) {
        preferences.setArabicHarakatBarEnabled(enabled)
    }

    fun setEnglishOptionInBanglaEnabled(enabled: Boolean) {
        preferences.setEnglishOptionInBanglaEnabled(enabled)
    }

    fun setNextWordPredictionEnabled(enabled: Boolean) {
        preferences.setNextWordPredictionEnabled(enabled)
    }

    fun setPickToFixEnabled(enabled: Boolean) {
        preferences.setPickToFixEnabled(enabled)
    }

    fun setClipboardHistoryEnabled(enabled: Boolean) {
        preferences.setClipboardHistoryEnabled(enabled)
    }

    fun setClipboardImagesEnabled(enabled: Boolean) {
        preferences.setClipboardImagesEnabled(enabled)
    }

    fun setClipboardAutoExpireEnabled(enabled: Boolean) {
        preferences.setClipboardAutoExpireEnabled(enabled)
        refreshClipboardCount()
    }

    fun clearClipboardRecent() {
        viewModelScope.launch(Dispatchers.IO) {
            val remaining = clipboardStore.clearRecent()
            _clipboardItemCount.value = remaining.size
            preferences.bumpClipboardEpoch()
        }
    }

    fun clearClipboardAll() {
        viewModelScope.launch(Dispatchers.IO) {
            clipboardStore.clearAll()
            _clipboardItemCount.value = 0
            preferences.bumpClipboardEpoch()
        }
    }

    fun setTerminalKeysEnabled(enabled: Boolean) {
        preferences.setTerminalKeysEnabled(enabled)
    }

    fun setVoiceIsolationMode(mode: VoiceIsolationMode) {
        preferences.setVoiceIsolationMode(mode)
    }

    fun setEmojiKeyEnabled(enabled: Boolean) {
        preferences.setEmojiKeyEnabled(enabled)
    }

    fun setEmojiSuggestionsEnabled(enabled: Boolean) {
        preferences.setEmojiSuggestionsEnabled(enabled)
    }

    fun setShowEmojiInTopBarEnabled(enabled: Boolean) {
        preferences.setShowEmojiInTopBarEnabled(enabled)
    }

    fun setKeepVoiceActiveWhileTypingEnabled(enabled: Boolean) {
        preferences.setKeepVoiceActiveWhileTypingEnabled(enabled)
    }

    fun setLongPressSymbolsEnabled(enabled: Boolean) {
        preferences.setLongPressSymbolsEnabled(enabled)
    }

    fun setShowNumberRowEnabled(enabled: Boolean) {
        preferences.setShowNumberRowEnabled(enabled)
    }

    fun setVoicePunctuationRowEnabled(enabled: Boolean) {
        preferences.setVoicePunctuationRowEnabled(enabled)
    }

    fun setVoicePunctuationLayout(layout: VoicePunctuationLayout) {
        preferences.setVoicePunctuationLayout(layout)
    }

    fun setThemePreset(preset: KeyboardThemePreset) {
        preferences.setThemePreset(preset)
    }

    fun setKeyBordersEnabled(enabled: Boolean) {
        preferences.setKeyBordersEnabled(enabled)
    }

    fun setCustomThemeColors(
        backgroundArgb: Int? = null,
        keyArgb: Int? = null,
        accentArgb: Int? = null
    ) {
        preferences.setCustomThemeColors(
            backgroundArgb = backgroundArgb,
            keyArgb = keyArgb,
            accentArgb = accentArgb
        )
    }

    fun resetCustomThemeColors() {
        preferences.resetCustomThemeColors()
    }

    fun setAutoCapitalizationEnabled(enabled: Boolean) {
        preferences.setAutoCapitalizationEnabled(enabled)
    }

    fun setDoubleSpacePunctuationEnabled(enabled: Boolean) {
        preferences.setDoubleSpacePunctuationEnabled(enabled)
    }

    fun setBlockOffensiveWordsEnabled(enabled: Boolean) {
        preferences.setBlockOffensiveWordsEnabled(enabled)
    }

    fun setTextShortcutsEnabled(enabled: Boolean) {
        preferences.setTextShortcutsEnabled(enabled)
    }

    fun saveTextShortcut(
        originalTrigger: String?,
        trigger: String,
        phrases: List<String>
    ): Boolean {
        val normNew = TextShortcutStore.normalizeTrigger(trigger) ?: return false
        val saved = textShortcutStore.upsert(normNew, phrases)
        if (!saved) return false
        val normOld = originalTrigger?.let { TextShortcutStore.normalizeTrigger(it) }
        if (normOld != null && normOld != normNew) {
            textShortcutStore.delete(normOld)
        }
        _textShortcuts.value = textShortcutStore.getAll()
        preferences.bumpTextShortcutsEpoch()
        return true
    }

    fun deleteTextShortcut(trigger: String) {
        if (textShortcutStore.delete(trigger)) {
            _textShortcuts.value = textShortcutStore.getAll()
            preferences.bumpTextShortcutsEpoch()
        }
    }

    fun loadLearnedWordsPreview(initialFilter: String = LearnedWordsPreviewState.FILTER_ALL) {
        _learnedWordsPreview.value = _learnedWordsPreview.value.copy(isLoading = true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val raw = BanglaTypingEngine(appContext.filesDir.absolutePath).use { engine ->
                    engine.exportProfile()
                }
                val parsed = JsonParser.parseString(raw).asJsonObject
                val shortcuts = textShortcutStore.exportList()
                parsed.add("text_shortcuts", TextShortcutStore.toJsonArray(shortcuts))
                cachedLearnedProfile = parsed
                cachedLearnedShortcuts = shortcuts
                _learnedWordsPreview.value = buildLearnedWordsPreview(parsed, shortcuts, initialFilter)
            } catch (_: Exception) {
                cachedLearnedProfile = null
                cachedLearnedShortcuts = emptyList()
                _learnedWordsPreview.value = LearnedWordsPreviewState(isLoading = false)
            }
        }
    }

    fun selectLearnedWordsLanguageFilter(filterLang: String) {
        val parsed = cachedLearnedProfile ?: run {
            loadLearnedWordsPreview(filterLang)
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            _learnedWordsPreview.value = buildLearnedWordsPreview(
                parsed = parsed,
                shortcuts = cachedLearnedShortcuts,
                filterLang = filterLang
            )
        }
    }

    private fun buildLearnedWordsPreview(
        parsed: JsonObject,
        shortcuts: List<TextShortcut>,
        filterLang: String
    ): LearnedWordsPreviewState {
        val byLang = parsed.getAsJsonObject("next_word_by_language")
        val legacyNext = parsed.getAsJsonObject("next_word_preferences")
        val typingObj = parsed.getAsJsonObject("typing_preferences")
        val correctionsObj = parsed.getAsJsonObject("correction_preferences")
        val urduObj = parsed.getAsJsonObject("urdu_typing_preferences")
            ?: typingObj?.getAsJsonObject("urdu_typing_preferences")

        val availableCodes = (
            preferences.getEnabledLanguages() +
                (byLang?.keySet()?.toList().orEmpty()) +
                listOf(BikolpoPreferences.LANG_BN, BikolpoPreferences.LANG_EN)
            ).distinct()
            .filter { code -> BikolpoLanguageRegistry.isSupported(code) }

        val effectiveFilter = if (
            filterLang == LearnedWordsPreviewState.FILTER_ALL || filterLang in availableCodes
        ) {
            filterLang
        } else {
            LearnedWordsPreviewState.FILTER_ALL
        }

        val totalChoices = countTypingChoices(typingObj, correctionsObj, urduObj)
        val totalPhrases = if (byLang != null) {
            byLang.keySet().sumOf { code -> countLanguagePhrases(byLang.getAsJsonObject(code)) }
        } else {
            countLanguagePhrases(legacyNext)
        }
        val hasAny = totalChoices > 0 || totalPhrases > 0 || shortcuts.isNotEmpty()

        val displayObj = JsonObject()
        val shownChoices: Int
        val shownPhrases: Int
        val shownShortcuts: Int

        if (effectiveFilter == LearnedWordsPreviewState.FILTER_ALL) {
            for (entry in parsed.entrySet()) {
                displayObj.add(entry.key, entry.value)
            }
            shownChoices = totalChoices
            shownPhrases = totalPhrases
            shownShortcuts = shortcuts.size
        } else {
            displayObj.addProperty("language", effectiveFilter)
            shownChoices = when (effectiveFilter) {
                BikolpoPreferences.LANG_BN -> {
                    if (typingObj != null) displayObj.add("typing_preferences", typingObj)
                    if (correctionsObj != null) displayObj.add("correction_preferences", correctionsObj)
                    countTypingChoices(typingObj, correctionsObj, null)
                }
                BikolpoPreferences.LANG_UR -> {
                    if (urduObj != null) displayObj.add("urdu_typing_preferences", urduObj)
                    urduObj?.size() ?: 0
                }
                BikolpoPreferences.LANG_HI -> {
                    val hindiObj = typingObj?.getAsJsonObject("hindi_selections")
                    if (hindiObj != null) displayObj.add("hindi_typing_preferences", hindiObj)
                    hindiObj?.size() ?: 0
                }
                else -> 0
            }
            val langBucket = byLang?.getAsJsonObject(effectiveFilter)
            if (langBucket != null) {
                displayObj.add("learned_phrases", langBucket)
                shownPhrases = countLanguagePhrases(langBucket)
            } else {
                shownPhrases = 0
            }
            shownShortcuts = 0
        }

        val pretty = GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create()
            .toJson(displayObj)

        return LearnedWordsPreviewState(
            isLoading = false,
            selectedLanguageFilter = effectiveFilter,
            availableLanguages = availableCodes,
            hasAnySavedData = hasAny,
            wordChoicesCount = shownChoices,
            phrasesCount = shownPhrases,
            shortcutsCount = shownShortcuts,
            sizeBytes = pretty.toByteArray(Charsets.UTF_8).size,
            prettyLines = pretty.lines(),
            prettyText = pretty
        )
    }

    private fun countTypingChoices(
        typingObj: JsonObject?,
        correctionsObj: JsonObject?,
        urduObj: JsonObject?
    ): Int {
        val selectionsCount = typingObj?.getAsJsonObject("selections")?.size() ?: 0
        val prefixCount = typingObj?.getAsJsonObject("prefix_counts")?.size() ?: 0
        val hindiCount = typingObj?.getAsJsonObject("hindi_selections")?.size() ?: 0
        val correctionCount = correctionsObj?.getAsJsonObject("fixes")?.size() ?: 0
        val urduCount = urduObj?.size() ?: 0
        return selectionsCount + prefixCount + hindiCount + correctionCount + urduCount
    }

    private fun countLanguagePhrases(langObj: JsonObject?): Int {
        if (langObj == null) return 0
        val bigrams = langObj.getAsJsonObject("bigrams")?.size() ?: 0
        val trigrams = langObj.getAsJsonObject("trigrams")?.size() ?: 0
        val fourgrams = langObj.getAsJsonObject("fourgrams")?.size() ?: 0
        return bigrams + trigrams + fourgrams
    }

    fun clearLearnedWords() {
        viewModelScope.launch(Dispatchers.IO) {
            BanglaTypingEngine(appContext.filesDir.absolutePath).use { engine ->
                engine.clearLearnedWords()
            }
            cachedLearnedProfile = null
            preferences.bumpLearnedDataEpoch()
            _profileStatusMessage.value = "Learned words cleared"
        }
    }

    fun exportLearnedWordsToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val rawRust = BanglaTypingEngine(appContext.filesDir.absolutePath).use { engine ->
                    engine.exportProfile()
                }
                val rootObj = JsonParser.parseString(rawRust).asJsonObject
                rootObj.add("text_shortcuts", TextShortcutStore.toJsonArray(textShortcutStore.exportList()))
                val payload = GsonBuilder().disableHtmlEscaping().create().toJson(rootObj)

                val outputStream = appContext.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Cannot open backup destination")
                outputStream.use { stream ->
                    ProfileBackupCodec.writeCompressedZip(stream, payload)
                }
                _profileStatusMessage.value = "Backup saved successfully"
            } catch (_: Exception) {
                _profileStatusMessage.value = "Could not save backup file"
            }
        }
    }

    fun importLearnedWordsFromUri(uri: Uri, merge: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val inputStream = appContext.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot open backup file")
                val payload = inputStream.use { stream ->
                    ProfileBackupCodec.readBackupPayload(stream)
                }
                val rootObj = JsonParser.parseString(payload).asJsonObject
                val shortcutsElement = rootObj.remove("text_shortcuts")
                val rustPayload = GsonBuilder().disableHtmlEscaping().create().toJson(rootObj)

                val result = BanglaTypingEngine(appContext.filesDir.absolutePath).use { engine ->
                    engine.importProfile(rustPayload, merge)
                }
                if (result.ok) {
                    if (shortcutsElement != null && shortcutsElement.isJsonArray) {
                        val importedShortcuts = TextShortcutStore.parseShortcutsJsonArray(
                            shortcutsElement.asJsonArray
                        )
                        textShortcutStore.importList(importedShortcuts, merge)
                        _textShortcuts.value = textShortcutStore.getAll()
                        preferences.bumpTextShortcutsEpoch()
                    } else if (!merge) {
                        textShortcutStore.importList(emptyList(), merge = false)
                        _textShortcuts.value = textShortcutStore.getAll()
                        preferences.bumpTextShortcutsEpoch()
                    }
                    cachedLearnedProfile = null
                    preferences.bumpLearnedDataEpoch()
                    _profileStatusMessage.value = "Learned words restored"
                } else {
                    _profileStatusMessage.value = "Could not read this backup file"
                }
            } catch (_: Exception) {
                _profileStatusMessage.value = "Could not read this backup file"
            }
        }
    }

    fun clearProfileStatusMessage() {
        _profileStatusMessage.value = null
    }

    fun applyTypingStyleChoice(choice: BanglaSetupChoice) {
        preferences.applyTypingStyleChoice(choice)
        refreshStatus()
    }

    fun setKeyPopupEnabled(enabled: Boolean) {
        preferences.setKeyPopupEnabled(enabled)
    }

    fun setKeyPopupDurationMs(durationMs: Int) {
        preferences.setKeyPopupDurationMs(durationMs)
    }

    fun downloadLanguage(langCode: String) {
        voicePackManager.downloadLanguage(langCode)
    }

    fun cancelDownload(langCode: String) {
        voicePackManager.cancelDownload(langCode)
    }

    fun deleteLanguage(langCode: String) {
        voicePackManager.deleteLanguage(langCode)
    }

    fun setAutoPunctuationEnabled(enabled: Boolean) {
        preferences.setAutoPunctuationEnabled(enabled)
    }

    fun setAutoPunctuationEndSentenceEnabled(enabled: Boolean) {
        preferences.setAutoPunctuationEndSentenceEnabled(enabled)
    }

    fun downloadPunctuationPack() {
        voicePackManager.downloadPunctuationPack()
    }

    fun cancelPunctuationDownload() {
        voicePackManager.cancelPunctuationDownload()
    }

    fun deletePunctuationPack() {
        voicePackManager.deletePunctuationPack()
    }
}
