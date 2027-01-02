package com.sajjadamin.bikolpo.ime

import android.Manifest
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sajjadamin.bikolpo.BuildConfig
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.sajjadamin.bikolpo.MainActivity
import com.sajjadamin.bikolpo.core.clipboard.ClipType
import com.sajjadamin.bikolpo.core.clipboard.ClipboardHistoryStore
import com.sajjadamin.bikolpo.core.clipboard.ClipboardItem
import com.sajjadamin.bikolpo.core.emoji.EmojiSuggestionIndex
import com.sajjadamin.bikolpo.core.prefs.BanglaTypingStyle
import com.sajjadamin.bikolpo.core.prefs.BikolpoLanguageRegistry
import com.sajjadamin.bikolpo.core.prefs.BikolpoPreferences
import com.sajjadamin.bikolpo.core.prefs.HindiTypingStyle
import com.sajjadamin.bikolpo.core.prefs.UrduTypingStyle
import com.sajjadamin.bikolpo.core.typing.BanglaTypingEngine
import com.sajjadamin.bikolpo.core.typing.ImeUndoManager
import com.sajjadamin.bikolpo.core.typing.OffensiveWordFilter
import com.sajjadamin.bikolpo.core.typing.PhoneticComposingBuffer
import com.sajjadamin.bikolpo.core.typing.TextShortcutStore
import com.sajjadamin.bikolpo.core.typing.VoiceSelectionReplacer
import com.sajjadamin.bikolpo.core.voice.AudioCaptureStreamer
import com.sajjadamin.bikolpo.core.voice.AutoPunctuationEngine
import com.sajjadamin.bikolpo.core.voice.SimultaneousVoiceCoordinator
import com.sajjadamin.bikolpo.core.voice.VoiceEngine
import com.sajjadamin.bikolpo.core.voice.VoicePackManager
import com.sajjadamin.bikolpo.core.voice.VoiceRecognitionEvent
import com.sajjadamin.bikolpo.ui.theme.BikolpoTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.BreakIterator
import java.util.concurrent.atomic.AtomicLong

class BikolpoImeService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var preferences: BikolpoPreferences
    private lateinit var voicePackManager: VoicePackManager
    private lateinit var typingEngine: BanglaTypingEngine
    private lateinit var phoneticBuffer: PhoneticComposingBuffer
    private lateinit var textShortcutStore: TextShortcutStore
    private lateinit var clipboardStore: ClipboardHistoryStore
    private lateinit var clipboardManager: ClipboardManager
    private val voiceEngine = VoiceEngine()
    private val audioStreamer = AudioCaptureStreamer()
    private val voiceCoordinator = SimultaneousVoiceCoordinator()
    private val autoPunctuationEngine = AutoPunctuationEngine()

    private val uiState = MutableStateFlow(BikolpoKeyboardUiState())

    private var listeningJob: Job? = null
    private var amplitudeJob: Job? = null
    private var idleUnloadJob: Job? = null
    private var punctuationIdleUnloadJob: Job? = null
    private var punctuationJob: Job? = null
    private var punctuationPauseTimerJob: Job? = null
    @Volatile
    private var pendingPunctuationRequested: Boolean = false
    @Volatile
    private var pendingPunctuationFinal: Boolean = false
    private var restartJob: Job? = null
    private var languageSwitchJob: Job? = null
    private var quickPasteTimeoutJob: Job? = null
    private var clipboardNoticeJob: Job? = null
    private var composingLength: Int = 0
    @Volatile
    private var editorSelectionActive: Boolean = false
    private val undoManager = ImeUndoManager()
    private var pendingVoiceReplaceOriginal: String? = null
    private var lastFieldIdentity: String? = null
    private var voiceSessionCommittedChars: Int = 0
    private var lastHandledDataEpoch: Long = 0L
    private var lastHandledShortcutsEpoch: Long = 0L
    private var lastHandledClipboardEpoch: Long = 0L
    private var lastCapturedClipSignature: String? = null
    private var lastShiftTapTimeMs: Long = 0L
    private var lastManualSpaceTapTimeMs: Long = 0L
    private var lastImeEditAtMs: Long = 0L
    private var suppressPickToFixUntilMs: Long = 0L
    private val activeListeningId = AtomicLong(0L)
    private val sessionGeneration = AtomicLong(0L)
    private val pickToFixGen = AtomicLong(0L)

    private val primaryClipListener = ClipboardManager.OnPrimaryClipChangedListener {
        handlePrimaryClipChanged()
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        preferences = BikolpoPreferences(applicationContext)
        voicePackManager = VoicePackManager(applicationContext, preferences)
        typingEngine = BanglaTypingEngine(applicationContext.filesDir.absolutePath)
        phoneticBuffer = PhoneticComposingBuffer(typingEngine).apply {
            setLanguage(preferences.getLanguage())
        }
        textShortcutStore = TextShortcutStore(applicationContext.filesDir.absolutePath)
        clipboardStore = ClipboardHistoryStore(applicationContext.filesDir)
        clipboardManager = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboardManager.addPrimaryClipChangedListener(primaryClipListener)
        lastHandledDataEpoch = preferences.getLearnedDataEpoch()
        lastHandledShortcutsEpoch = preferences.getTextShortcutsEpoch()
        lastHandledClipboardEpoch = preferences.getClipboardEpoch()

        val initialEnabled = preferences.getEnabledLanguages()
        val initialLang = preferences.getLanguage()
        uiState.update {
            it.copy(
                activeLanguage = initialLang,
                enabledLanguages = initialEnabled,
                banglaTypingStyle = preferences.getBanglaTypingStyle(),
                isBanglaScriptShortcutEnabled = preferences.isBanglaScriptShortcutEnabled(),
                isBanglaScriptSuggestionsEnabled = preferences.isBanglaScriptSuggestionsEnabled(),
                hindiTypingStyle = preferences.getHindiTypingStyle(),
                isHindiScriptShortcutEnabled = preferences.isHindiScriptShortcutEnabled(),
                urduTypingStyle = preferences.getUrduTypingStyle(),
                isUrduScriptShortcutEnabled = preferences.isUrduScriptShortcutEnabled(),
                isArabicHarakatBarEnabled = preferences.isArabicHarakatBarEnabled(),
                isShowEmojiInTopBarEnabled = preferences.isShowEmojiInTopBarEnabled(),
                isKeepVoiceActiveWhileTypingEnabled = preferences.isKeepVoiceActiveWhileTypingEnabled(),
                isLongPressSymbolsEnabled = preferences.isLongPressSymbolsEnabled(),
                isVoicePunctuationRowEnabled = preferences.isVoicePunctuationRowEnabled(),
                voicePunctuationLayout = preferences.getVoicePunctuationLayout(),
                themeConfig = preferences.getThemeConfig(),
                isPackReady = voicePackManager.isReady(initialLang)
            )
        }

        // Warm up compact native typing & clipboard stores off the main thread without blocking IME open.
        serviceScope.launch(Dispatchers.Default) {
            typingEngine.ensureLoaded()
        }
        serviceScope.launch(Dispatchers.IO) {
            val loaded = clipboardStore.getItems(preferences.isClipboardAutoExpireEnabled())
            withContext(Dispatchers.Main.immediate) {
                uiState.update { it.copy(clipboardItems = loaded) }
            }
        }

        serviceScope.launch {
            preferences.activeLanguage.collect { lang ->
                phoneticBuffer.setLanguage(lang)
                uiState.update {
                    it.copy(
                        activeLanguage = lang,
                        isPackReady = voicePackManager.isReady(lang)
                    )
                }
            }
        }
        serviceScope.launch {
            preferences.enabledLanguages.collect { enabled ->
                uiState.update { it.copy(enabledLanguages = enabled) }
            }
        }
        serviceScope.launch {
            preferences.hapticEnabled.collect { enabled ->
                uiState.update { it.copy(hapticEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.keyboardHeightPreset.collect { preset ->
                uiState.update { it.copy(keyboardHeightDp = preset.heightDp) }
            }
        }
        serviceScope.launch {
            preferences.banglaTypingStyle.collect { style ->
                uiState.update { it.copy(banglaTypingStyle = style) }
            }
        }
        serviceScope.launch {
            preferences.banglaScriptShortcutEnabled.collect { enabled ->
                uiState.update { it.copy(isBanglaScriptShortcutEnabled = enabled) }
                refreshBanglaScriptSuggestions()
            }
        }
        serviceScope.launch {
            preferences.banglaScriptSuggestionsEnabled.collect { enabled ->
                uiState.update { it.copy(isBanglaScriptSuggestionsEnabled = enabled) }
                refreshBanglaScriptSuggestions()
            }
        }
        serviceScope.launch {
            preferences.hindiTypingStyle.collect { style ->
                uiState.update { it.copy(hindiTypingStyle = style) }
            }
        }
        serviceScope.launch {
            preferences.hindiScriptShortcutEnabled.collect { enabled ->
                uiState.update { it.copy(isHindiScriptShortcutEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.urduTypingStyle.collect { style ->
                uiState.update { it.copy(urduTypingStyle = style) }
            }
        }
        serviceScope.launch {
            preferences.urduScriptShortcutEnabled.collect { enabled ->
                uiState.update { it.copy(isUrduScriptShortcutEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.arabicHarakatBarEnabled.collect { enabled ->
                uiState.update { it.copy(isArabicHarakatBarEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.englishOptionInBanglaEnabled.collect { enabled ->
                uiState.update { it.copy(isEnglishOptionInBanglaEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.nextWordPredictionEnabled.collect { enabled ->
                uiState.update { it.copy(isNextWordPredictionEnabled = enabled) }
                refreshEnglishSuggestions()
                refreshNextWordPredictions()
            }
        }
        serviceScope.launch {
            preferences.pickToFixEnabled.collect { enabled ->
                uiState.update {
                    it.copy(
                        isPickToFixEnabled = enabled,
                        pickToFix = if (enabled) it.pickToFix else null,
                        lastCorrectionUndo = if (enabled) it.lastCorrectionUndo else null
                    )
                }
                if (enabled) {
                    refreshPickToFix()
                } else {
                    pickToFixGen.incrementAndGet()
                }
            }
        }
        serviceScope.launch {
            preferences.learnedDataEpoch.collect { epoch ->
                syncLearnedDataEpoch(epoch)
            }
        }
        serviceScope.launch {
            preferences.autoCapitalizationEnabled.collect {
                evaluateAutoCapitalization()
            }
        }
        serviceScope.launch {
            preferences.blockOffensiveWordsEnabled.collect {
                refreshBanglaScriptSuggestions()
                refreshNextWordPredictions()
            }
        }
        serviceScope.launch {
            preferences.textShortcutsEnabled.collect {
                refreshShortcutSuggestions()
            }
        }
        serviceScope.launch {
            preferences.textShortcutsEpoch.collect { epoch ->
                syncTextShortcutsEpoch(epoch)
            }
        }
        serviceScope.launch {
            preferences.clipboardHistoryEnabled.collect { enabled ->
                uiState.update {
                    it.copy(
                        isClipboardHistoryEnabled = enabled,
                        isClipboardOpen = if (enabled) it.isClipboardOpen else false,
                        hasFreshClipboardDot = if (enabled) it.hasFreshClipboardDot else false,
                        quickPasteItem = if (enabled) it.quickPasteItem else null
                    )
                }
            }
        }
        serviceScope.launch {
            preferences.clipboardAutoExpireEnabled.collect { autoExpire ->
                refreshClipboardItemsAsync(autoExpire)
            }
        }
        serviceScope.launch {
            preferences.clipboardEpoch.collect { epoch ->
                syncClipboardEpoch(epoch)
            }
        }
        serviceScope.launch {
            preferences.terminalKeysEnabled.collect { enabled ->
                uiState.update {
                    it.copy(
                        isTerminalKeysEnabled = enabled,
                        isCtrlArmed = if (enabled) it.isCtrlArmed else false
                    )
                }
            }
        }
        serviceScope.launch {
            preferences.keyPopupEnabled.collect { enabled ->
                uiState.update { it.copy(isKeyPopupEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.keyPopupDurationMs.collect { duration ->
                uiState.update { it.copy(keyPopupDurationMs = duration) }
            }
        }
        serviceScope.launch {
            preferences.voiceIsolationMode.collect { mode ->
                voiceEngine.setIsolationMode(mode)
            }
        }
        serviceScope.launch {
            preferences.emojiKeyEnabled.collect { enabled ->
                uiState.update { it.copy(isEmojiKeyEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.emojiSuggestionsEnabled.collect {
                refreshEmojiSuggestions()
            }
        }
        serviceScope.launch {
            preferences.recentEmojis.collect { recents ->
                uiState.update { it.copy(recentEmojis = recents) }
            }
        }
        serviceScope.launch {
            preferences.showEmojiInTopBar.collect { enabled ->
                uiState.update { it.copy(isShowEmojiInTopBarEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.showNumberRow.collect { enabled ->
                uiState.update { it.copy(isShowNumberRowEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.keepVoiceActiveWhileTyping.collect { enabled ->
                uiState.update { it.copy(isKeepVoiceActiveWhileTypingEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.longPressSymbolsEnabled.collect { enabled ->
                uiState.update { it.copy(isLongPressSymbolsEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.voicePunctuationRowEnabled.collect { enabled ->
                uiState.update { it.copy(isVoicePunctuationRowEnabled = enabled) }
            }
        }
        serviceScope.launch {
            preferences.voicePunctuationLayout.collect { layout ->
                uiState.update { it.copy(voicePunctuationLayout = layout) }
            }
        }
        serviceScope.launch {
            preferences.themeConfig.collect { theme ->
                uiState.update { it.copy(themeConfig = theme) }
            }
        }
        serviceScope.launch {
            preferences.autoPunctuationEnabled.collect { enabled ->
                if (!enabled) {
                    punctuationJob?.cancel()
                    punctuationPauseTimerJob?.cancel()
                    punctuationIdleUnloadJob?.cancel()
                    autoPunctuationEngine.unload()
                }
            }
        }
        serviceScope.launch {
            voicePackManager.packStates.collect {
                val activeLang = preferences.getLanguage()
                uiState.update { state ->
                    state.copy(isPackReady = voicePackManager.isReady(activeLang))
                }
            }
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        configureImeWindowEdgeToEdge()

        val composeView = ComposeView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setViewTreeLifecycleOwner(this@BikolpoImeService)
            setViewTreeViewModelStoreOwner(this@BikolpoImeService)
            setViewTreeSavedStateRegistryOwner(this@BikolpoImeService)
            setContent {
                val state by uiState.collectAsState()
                BikolpoTheme(themeConfig = state.themeConfig) {
                    BikolpoKeyboardUi(
                        state = state,
                        onToggleMode = { handleModeToggle() },
                        onSwitchPreviousKeyboard = { switchToPreviousKeyboard() },
                        onToggleBanglaScript = { handleBanglaScriptToggle() },
                        onToggleHindiScript = { handleHindiScriptToggle() },
                        onToggleUrduScript = { handleUrduScriptToggle() },
                        onSelectLanguage = { code -> handleSelectLanguage(code) },
                        onToggleTalk = { handleTalkToggle() },
                        onKeyText = { text -> commitDirectText(text) },
                        onBackspace = { handleBackspace() },
                        onSpace = { handleSpace() },
                        onActionKey = { handleActionKey() },
                        onOpenSetup = { openSetupScreenForCurrentNeed() },
                        onOpenSettings = { openSettingsFromKeyboard() },
                        onOpenEmoji = { handleOpenEmoji() },
                        onToggleEmoji = { handleToggleEmoji() },
                        onCloseEmoji = { handleCloseEmoji() },
                        onEmojiClick = { emoji -> handleEmojiClick(emoji) },
                        onEmojiSuggestionClick = { emoji -> handleEmojiSuggestionClick(emoji) },
                        onVoicePunctuationClick = { mark -> handleVoicePunctuationClick(mark) },
                        onPickToFixReplace = { word -> handlePickToFixReplace(word) },
                        onPickToFixDelete = { handlePickToFixDelete() },
                        onPickToFixType = { handlePickToFixType() },
                        onPickToFixDismiss = { handlePickToFixDismiss() },
                        onUndoLastCorrection = { handleUndoLastCorrection() },
                        onUndo = { handleUndo() },
                        onRedo = { handleRedo() },
                        onToggleClipboard = { handleToggleClipboard() },
                        onCloseClipboard = { handleCloseClipboard() },
                        onClipboardPasteItem = { item -> handleClipboardPasteItem(item) },
                        onClipboardTogglePin = { item -> handleClipboardTogglePin(item) },
                        onClipboardDeleteItem = { item -> handleClipboardDeleteItem(item) },
                        onClipboardClearRecent = { handleClipboardClearRecent() },
                        resolveClipboardImageFile = { item -> clipboardStore.resolveImageFile(item) },
                        onToggleCtrl = { handleToggleCtrl() },
                        onTerminalDirectKey = { key -> handleTerminalDirectKey(key) },
                        onTypingLetter = { ch -> handleTypingLetter(ch) },
                        onTypingSymbol = { sym -> commitDirectText(sym) },
                        onRawEnglishChipClick = { handleRawEnglishChipSelection() },
                        onShortcutClick = { phrase -> handleShortcutClick(phrase) },
                        onTypingCandidate = { word -> handleTypingCandidateSelection(word) },
                        onNextWordClick = { word -> handleNextWordClick(word) },
                        onTypingQuickSymbol = { sym -> commitDirectText(sym) },
                        onBanglaScriptInsert = { text -> handleBanglaScriptInsert(text) },
                        onBanglaScriptSuggestionClick = { word -> handleBanglaScriptSuggestionClick(word) },
                        onShiftClick = { handleShiftClick() },
                        onShiftLongPress = { handleShiftLongPress() },
                        onChangeSymbolLayer = { layer ->
                            uiState.update { it.copy(symbolLayer = layer) }
                            refreshBanglaScriptSuggestions()
                            refreshShortcutSuggestions()
                            refreshEmojiSuggestions()
                            refreshEnglishSuggestions()
                            refreshNextWordPredictions()
                        },
                        onChangeVoiceSymbolLayer = { layer ->
                            pickToFixGen.incrementAndGet()
                            uiState.update {
                                it.copy(
                                    voiceSymbolLayer = layer,
                                    pickToFix = if (layer == SymbolLayer.ALPHA) it.pickToFix else null,
                                    lastCorrectionUndo = if (layer == SymbolLayer.ALPHA) it.lastCorrectionUndo else null
                                )
                            }
                            if (layer == SymbolLayer.ALPHA) {
                                refreshPickToFix()
                            }
                        }
                    )
                }
            }
        }

        // Capture real navigationBars bottom inset reliably inside InputMethodService on API 24-36.
        ViewCompat.setOnApplyWindowInsetsListener(composeView) { _, insets ->
            updateBottomNavInset(insets)
            insets
        }
        window?.window?.decorView?.let { decor ->
            ViewCompat.getRootWindowInsets(decor)?.let(::updateBottomNavInset)
        }

        return composeView
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        idleUnloadJob?.cancel()
        idleUnloadJob = null

        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        configureImeWindowEdgeToEdge()
        window?.window?.decorView?.let { decor ->
            ViewCompat.requestApplyInsets(decor)
            ViewCompat.getRootWindowInsets(decor)?.let(::updateBottomNavInset)
        }

        preferences.syncFromPreferences()
        voicePackManager.refreshStates()
        val isolationModeOnStart = preferences.getVoiceIsolationMode()
        serviceScope.launch {
            voiceEngine.setIsolationMode(isolationModeOnStart)
        }
        syncLearnedDataEpoch(preferences.getLearnedDataEpoch())
        syncTextShortcutsEpoch(preferences.getTextShortcutsEpoch())
        syncClipboardEpoch(preferences.getClipboardEpoch())
        phoneticBuffer.clear()
        voiceCoordinator.setTypingComposingActive(false)
        val initialSelActive = info != null &&
            info.initialSelStart >= 0 &&
            info.initialSelEnd >= 0 &&
            info.initialSelStart != info.initialSelEnd
        editorSelectionActive = initialSelActive
        voiceCoordinator.setEditorSelectionActive(initialSelActive)
        pendingVoiceReplaceOriginal = null
        val fieldIdentity = "${info?.packageName}:${info?.fieldId}:${info?.inputType}"
        if (!restarting || fieldIdentity != lastFieldIdentity) {
            lastFieldIdentity = fieldIdentity
            undoManager.reset()
        }
        composingLength = 0
        voiceSessionCommittedChars = 0
        punctuationJob?.cancel()
        punctuationPauseTimerJob?.cancel()
        lastManualSpaceTapTimeMs = 0L
        suppressPickToFixUntilMs = 0L
        pickToFixGen.incrementAndGet()
        val enabledLangs = preferences.getEnabledLanguages()
        val lang = preferences.getLanguage()
        phoneticBuffer.setLanguage(lang)
        val imeAction = resolveEffectiveImeAction(info)
        val precedingTail = readPrecedingTail()

        uiState.update {
            it.copy(
                activeLanguage = lang,
                enabledLanguages = enabledLangs,
                banglaTypingStyle = preferences.getBanglaTypingStyle(),
                isBanglaScriptShortcutEnabled = preferences.isBanglaScriptShortcutEnabled(),
                isBanglaScriptSuggestionsEnabled = preferences.isBanglaScriptSuggestionsEnabled(),
                hindiTypingStyle = preferences.getHindiTypingStyle(),
                isHindiScriptShortcutEnabled = preferences.isHindiScriptShortcutEnabled(),
                urduTypingStyle = preferences.getUrduTypingStyle(),
                isUrduScriptShortcutEnabled = preferences.isUrduScriptShortcutEnabled(),
                isArabicHarakatBarEnabled = preferences.isArabicHarakatBarEnabled(),
                isEnglishOptionInBanglaEnabled = preferences.isEnglishOptionInBanglaEnabled(),
                isNextWordPredictionEnabled = preferences.isNextWordPredictionEnabled(),
                isPickToFixEnabled = preferences.isPickToFixEnabled(),
                isClipboardHistoryEnabled = preferences.isClipboardHistoryEnabled(),
                isTerminalKeysEnabled = preferences.isTerminalKeysEnabled(),
                isClipboardOpen = false,
                isEmojiPanelOpen = false,
                isEmojiKeyEnabled = preferences.isEmojiKeyEnabled(),
                isShowEmojiInTopBarEnabled = preferences.isShowEmojiInTopBarEnabled(),
                isShowNumberRowEnabled = preferences.isShowNumberRowEnabled(),
                canUndo = undoManager.canUndo,
                canRedo = undoManager.canRedo,
                isKeepVoiceActiveWhileTypingEnabled = preferences.isKeepVoiceActiveWhileTypingEnabled(),
                isLongPressSymbolsEnabled = preferences.isLongPressSymbolsEnabled(),
                isVoicePunctuationRowEnabled = preferences.isVoicePunctuationRowEnabled(),
                voicePunctuationLayout = preferences.getVoicePunctuationLayout(),
                themeConfig = preferences.getThemeConfig(),
                clipboardNotice = null,
                isCtrlArmed = false,
                isKeyPopupEnabled = preferences.isKeyPopupEnabled(),
                keyPopupDurationMs = preferences.getKeyPopupDurationMs(),
                isPackReady = voicePackManager.isReady(lang),
                hasMicPermission = hasMicrophonePermission(),
                hapticEnabled = preferences.isHapticEnabled(),
                keyboardHeightDp = preferences.getKeyboardHeightPreset().heightDp,
                imeAction = imeAction,
                shiftMode = ShiftMode.OFF,
                rawPhoneticInput = "",
                shortcutSuggestions = emptyList(),
                typingSuggestions = emptyList(),
                emojiSuggestions = emptyList(),
                recentEmojis = preferences.getRecentEmojis(),
                precedingScriptChar = precedingTail.lastOrNull(),
                precedingArabicTail = precedingTail,
                pickToFix = null,
                lastCorrectionUndo = null,
                preparingStatusText = null,
                statusError = null
            )
        }
        refreshBanglaScriptSuggestions()
        refreshShortcutSuggestions()
        refreshNextWordPredictions()
        captureCurrentPrimaryClipIfNew()
        refreshClipboardItemsAsync(preferences.isClipboardAutoExpireEnabled())
        refreshBanglaScriptSuggestions()
        refreshShortcutSuggestions()
        refreshEmojiSuggestions()
        refreshEnglishSuggestions()
        refreshNextWordPredictions()
        evaluateAutoCapitalization()
        refreshPickToFix()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart,
            oldSelEnd,
            newSelStart,
            newSelEnd,
            candidatesStart,
            candidatesEnd
        )
        // Clear phonetic composing state if the user tapped elsewhere in the field or cleared text.
        var jumpedCursor = false
        if (phoneticBuffer.state().isActive) {
            val cursorLeftComposing = (candidatesStart == -1 && candidatesEnd == -1) ||
                (candidatesEnd >= 0 && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd))
            if (cursorLeftComposing) {
                phoneticBuffer.clear()
                voiceCoordinator.setTypingComposingActive(false)
                composingLength = 0
                uiState.update { it.copy(rawPhoneticInput = "", typingSuggestions = emptyList()) }
                jumpedCursor = true
            }
        }
        val hasSelection = newSelStart >= 0 && newSelEnd >= 0 && newSelStart != newSelEnd
        val selectionEntered = hasSelection && !editorSelectionActive
        editorSelectionActive = hasSelection
        voiceCoordinator.setEditorSelectionActive(hasSelection)

        val externalCursorMove = SystemClock.uptimeMillis() - lastImeEditAtMs > EXTERNAL_CURSOR_WINDOW_MS
        if (hasSelection || jumpedCursor || (externalCursorMove && (uiState.value.isListening || uiState.value.isPreparingVoice))) {
            if (hasSelection) {
                // Never call setComposingText over an active selection; just forget local tracking.
                composingLength = 0
                pendingVoiceReplaceOriginal = null
            }
            voiceSessionCommittedChars = 0
            punctuationJob?.cancel()
            punctuationPauseTimerJob?.cancel()
            voiceCoordinator.onManualCursorJump()
            if ((selectionEntered || (!hasSelection && externalCursorMove) || jumpedCursor) && uiState.value.isListening) {
                restartVoiceSegmentIfListening()
            }
        } else if (externalCursorMove) {
            voiceSessionCommittedChars = 0
            punctuationJob?.cancel()
            punctuationPauseTimerJob?.cancel()
        }
        refreshPrecedingScriptChar()
        refreshBanglaScriptSuggestions()
        refreshShortcutSuggestions()
        refreshEmojiSuggestions()
        refreshEnglishSuggestions()
        refreshNextWordPredictions()
        evaluateAutoCapitalization()
        refreshPickToFix()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        configureImeWindowEdgeToEdge()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        commitPhoneticBufferToIc()
        stopListeningAndFlush()
        uiState.update {
            it.copy(
                isClipboardOpen = false,
                isEmojiPanelOpen = false,
                clipboardNotice = null,
                isCtrlArmed = false
            )
        }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onFinishInputView(finishingInput)
    }

    override fun onWindowHidden() {
        commitPhoneticBufferToIc()
        stopListeningAndFlush()
        typingEngine.flush()
        uiState.update {
            it.copy(
                isClipboardOpen = false,
                isEmojiPanelOpen = false,
                clipboardNotice = null,
                isCtrlArmed = false
            )
        }
        scheduleIdleVoiceUnload()
        scheduleIdlePunctuationUnload()
        super.onWindowHidden()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val shouldTrim = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        if (shouldTrim && !uiState.value.isListening && !uiState.value.isPreparingVoice) {
            punctuationJob?.cancel()
            punctuationPauseTimerJob?.cancel()
            serviceScope.launch {
                autoPunctuationEngine.unload()
            }
        }
    }

    override fun onDestroy() {
        clipboardManager.removePrimaryClipChangedListener(primaryClipListener)
        idleUnloadJob?.cancel()
        punctuationIdleUnloadJob?.cancel()
        punctuationJob?.cancel()
        punctuationPauseTimerJob?.cancel()
        restartJob?.cancel()
        languageSwitchJob?.cancel()
        listeningJob?.cancel()
        amplitudeJob?.cancel()
        quickPasteTimeoutJob?.cancel()
        clipboardNoticeJob?.cancel()
        voiceEngine.release()
        autoPunctuationEngine.close()
        typingEngine.close()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun configureImeWindowEdgeToEdge() {
        val win = window?.window ?: return
        val decor = win.decorView
        decor.setViewTreeLifecycleOwner(this)
        decor.setViewTreeViewModelStoreOwner(this)
        decor.setViewTreeSavedStateRegistryOwner(this)

        WindowCompat.setDecorFitsSystemWindows(win, false)
        @Suppress("DEPRECATION")
        win.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            win.isNavigationBarContrastEnforced = false
        }

        val nightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val isDark = nightMask == Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(win, decor).isAppearanceLightNavigationBars = !isDark
    }

    private fun updateBottomNavInset(insets: WindowInsetsCompat) {
        val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
        val gestureBottom = insets.getInsets(WindowInsetsCompat.Type.mandatorySystemGestures()).bottom
        val tappableBottom = insets.getInsets(WindowInsetsCompat.Type.tappableElement()).bottom
        val rawBottomPx = maxOf(navBottom, gestureBottom, tappableBottom)
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val rawBottomDp = rawBottomPx / density
        // Android 11-16 gesture navigation reports ~24-32dp for the pill while rendering
        // the collapse chevron (v) and switcher (globe) inside a 48dp IME nav bar strip.
        val bottomDp = when {
            rawBottomDp > 0f -> maxOf(rawBottomDp, IME_NAV_BAR_MIN_DP).dp
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM -> IME_NAV_BAR_MIN_DP.dp
            else -> 0.dp
        }
        uiState.update { state ->
            if (state.bottomNavInsetDp == bottomDp) state else state.copy(bottomNavInsetDp = bottomDp)
        }
    }

    private fun handleModeToggle() {
        if (uiState.value.mode == KeyboardMode.VOICE) {
            if (preferences.isKeepVoiceActiveWhileTypingEnabled()) {
                val isVoiceLive = uiState.value.isListening || uiState.value.isPreparingVoice
                if (isVoiceLive) {
                    if (voiceCoordinator.isVoicePartialActive()) {
                        recordImeEdit()
                        currentInputConnection?.finishComposingText()
                        composingLength = 0
                    }
                    voiceCoordinator.bumpEpoch()
                    voiceCoordinator.resetSilenceTimer()
                    if (uiState.value.isListening) {
                        restartVoiceSegmentIfListening()
                    }
                }
            } else {
                stopListeningAndFlush()
            }
            pickToFixGen.incrementAndGet()
            val precedingTail = readPrecedingTail()
            uiState.update {
                it.copy(
                    mode = KeyboardMode.TYPING,
                    isClipboardOpen = false,
                    isEmojiPanelOpen = false,
                    clipboardNotice = null,
                    isCtrlArmed = false,
                    voiceSymbolLayer = SymbolLayer.ALPHA,
                    symbolLayer = SymbolLayer.ALPHA,
                    shiftMode = ShiftMode.OFF,
                    precedingScriptChar = precedingTail.lastOrNull(),
                    precedingArabicTail = precedingTail,
                    pickToFix = null,
                    lastCorrectionUndo = null,
                    statusError = null
                )
            }
            refreshBanglaScriptSuggestions()
            refreshShortcutSuggestions()
            refreshEmojiSuggestions()
            refreshEnglishSuggestions()
            refreshNextWordPredictions()
            evaluateAutoCapitalization()
        } else {
            commitPhoneticBufferToIc()
            voiceCoordinator.setTypingComposingActive(false)
            suppressPickToFixUntilMs = 0L
            uiState.update {
                it.copy(
                    mode = KeyboardMode.VOICE,
                    isClipboardOpen = false,
                    isEmojiPanelOpen = false,
                    clipboardNotice = null,
                    isCtrlArmed = false,
                    voiceSymbolLayer = SymbolLayer.ALPHA,
                    rawPhoneticInput = "",
                    shortcutSuggestions = emptyList(),
                    typingSuggestions = emptyList(),
                    banglaScriptSuggestions = emptyList(),
                    emojiSuggestions = emptyList(),
                    nextWordSuggestions = emptyList(),
                    lastCorrectionUndo = null,
                    statusError = null
                )
            }
            refreshPickToFix()
        }
    }

    private fun handleBanglaScriptToggle() {
        commitPhoneticBufferToIc()
        val isCurrentlyScript = uiState.value.activeLanguage == BikolpoPreferences.LANG_BN &&
            uiState.value.banglaTypingStyle == BanglaTypingStyle.BANGLA_SCRIPT
        val nextStyle = if (isCurrentlyScript) {
            BanglaTypingStyle.PHONETIC
        } else {
            BanglaTypingStyle.BANGLA_SCRIPT
        }
        if (preferences.getLanguage() != BikolpoPreferences.LANG_BN) {
            preferences.setLanguage(BikolpoPreferences.LANG_BN)
        }
        preferences.setBanglaTypingStyle(nextStyle)
        val precedingTail = readPrecedingTail()
        uiState.update {
            it.copy(
                activeLanguage = BikolpoPreferences.LANG_BN,
                banglaTypingStyle = nextStyle,
                symbolLayer = SymbolLayer.ALPHA,
                shiftMode = ShiftMode.OFF,
                rawPhoneticInput = "",
                typingSuggestions = emptyList(),
                precedingScriptChar = precedingTail.lastOrNull(),
                precedingArabicTail = precedingTail,
                statusError = null
            )
        }
        refreshBanglaScriptSuggestions()
        refreshShortcutSuggestions()
        refreshEmojiSuggestions()
        refreshNextWordPredictions()
    }

    private fun handleHindiScriptToggle() {
        commitPhoneticBufferToIc()
        val isCurrentlyScript = uiState.value.activeLanguage == BikolpoPreferences.LANG_HI &&
            uiState.value.hindiTypingStyle == HindiTypingStyle.HINDI_SCRIPT
        val nextStyle = if (isCurrentlyScript) {
            HindiTypingStyle.PHONETIC
        } else {
            HindiTypingStyle.HINDI_SCRIPT
        }
        if (preferences.getLanguage() != BikolpoPreferences.LANG_HI) {
            preferences.setLanguage(BikolpoPreferences.LANG_HI)
        }
        phoneticBuffer.setLanguage(BikolpoPreferences.LANG_HI)
        preferences.setHindiTypingStyle(nextStyle)
        val precedingTail = readPrecedingTail()
        uiState.update {
            it.copy(
                activeLanguage = BikolpoPreferences.LANG_HI,
                hindiTypingStyle = nextStyle,
                symbolLayer = SymbolLayer.ALPHA,
                shiftMode = ShiftMode.OFF,
                rawPhoneticInput = "",
                typingSuggestions = emptyList(),
                precedingScriptChar = precedingTail.lastOrNull(),
                precedingArabicTail = precedingTail,
                statusError = null
            )
        }
        refreshShortcutSuggestions()
        refreshEmojiSuggestions()
        refreshNextWordPredictions()
    }

    private fun handleUrduScriptToggle() {
        commitPhoneticBufferToIc()
        val isCurrentlyScript = uiState.value.activeLanguage == BikolpoPreferences.LANG_UR &&
            uiState.value.urduTypingStyle == UrduTypingStyle.URDU_SCRIPT
        val nextStyle = if (isCurrentlyScript) {
            UrduTypingStyle.PHONETIC
        } else {
            UrduTypingStyle.URDU_SCRIPT
        }
        if (preferences.getLanguage() != BikolpoPreferences.LANG_UR) {
            preferences.setLanguage(BikolpoPreferences.LANG_UR)
        }
        phoneticBuffer.setLanguage(BikolpoPreferences.LANG_UR)
        preferences.setUrduTypingStyle(nextStyle)
        val precedingTail = readPrecedingTail()
        uiState.update {
            it.copy(
                activeLanguage = BikolpoPreferences.LANG_UR,
                urduTypingStyle = nextStyle,
                symbolLayer = SymbolLayer.ALPHA,
                shiftMode = ShiftMode.OFF,
                rawPhoneticInput = "",
                typingSuggestions = emptyList(),
                precedingScriptChar = precedingTail.lastOrNull(),
                precedingArabicTail = precedingTail,
                statusError = null
            )
        }
        refreshShortcutSuggestions()
        refreshEmojiSuggestions()
        refreshNextWordPredictions()
    }

    private fun switchToPreviousKeyboard() {
        commitPhoneticBufferToIc()
        stopListeningAndFlush()
        val switched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            switchToPreviousInputMethod()
        } else {
            @Suppress("DEPRECATION")
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            @Suppress("DEPRECATION")
            imm?.switchToLastInputMethod(window?.window?.attributes?.token) ?: false
        }
        if (!switched) {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }
    }

    private fun handleSelectLanguage(targetCode: String) {
        commitPhoneticBufferToIc()
        punctuationJob?.cancel()
        punctuationPauseTimerJob?.cancel()
        voiceSessionCommittedChars = 0

        val wasListening = uiState.value.isListening ||
            uiState.value.isPreparingVoice ||
            languageSwitchJob?.isActive == true

        preferences.setLanguage(targetCode)
        val next = preferences.getLanguage()
        phoneticBuffer.setLanguage(next)
        val packReady = voicePackManager.isReady(next)
        val precedingTail = readPrecedingTail()
        uiState.update {
            it.copy(
                activeLanguage = next,
                isPackReady = packReady,
                shiftMode = ShiftMode.OFF,
                symbolLayer = SymbolLayer.ALPHA,
                rawPhoneticInput = "",
                typingSuggestions = emptyList(),
                precedingScriptChar = precedingTail.lastOrNull(),
                precedingArabicTail = precedingTail,
                statusError = null
            )
        }
        lastManualSpaceTapTimeMs = 0L
        refreshBanglaScriptSuggestions()
        refreshShortcutSuggestions()
        refreshEmojiSuggestions()
        refreshEnglishSuggestions()
        refreshNextWordPredictions()
        evaluateAutoCapitalization()

        if (!wasListening) return

        // Cancel any in-flight switch/listen jobs before transitioning to the new language.
        languageSwitchJob?.cancel()
        restartJob?.cancel()
        restartJob = null
        activeListeningId.incrementAndGet()
        sessionGeneration.incrementAndGet()
        listeningJob?.cancel()
        listeningJob = null
        amplitudeJob?.cancel()
        amplitudeJob = null

        if (!packReady) {
            uiState.update {
                it.copy(
                    isListening = false,
                    isPreparingVoice = false,
                    preparingStatusText = null,
                    amplitude = 0f
                )
            }
            languageSwitchJob = serviceScope.launch {
                flushAndFinishComposing()
                openSetupActivity(MainActivity.SECTION_LANGUAGES)
            }
            return
        }

        val switchLabel = "Switching to ${BikolpoLanguageRegistry.forCode(next).nativeName}..."
        uiState.update {
            it.copy(
                isListening = false,
                isPreparingVoice = true,
                preparingStatusText = switchLabel,
                amplitude = 0f
            )
        }

        languageSwitchJob = serviceScope.launch {
            flushAndFinishComposing()
            if (preferences.getLanguage() == next) {
                startListening(next, preparingLabel = switchLabel)
            }
        }
    }

    private fun handleTalkToggle() {
        if (uiState.value.mode == KeyboardMode.TYPING &&
            (uiState.value.isListening || uiState.value.isPreparingVoice)
        ) {
            stopListeningAndFlush()
            return
        }

        if (uiState.value.mode == KeyboardMode.TYPING) {
            commitPhoneticBufferToIc()
            uiState.update {
                it.copy(
                    mode = KeyboardMode.VOICE,
                    voiceSymbolLayer = SymbolLayer.ALPHA,
                    typingSuggestions = emptyList()
                )
            }
        } else if (uiState.value.voiceSymbolLayer != SymbolLayer.ALPHA) {
            uiState.update { it.copy(voiceSymbolLayer = SymbolLayer.ALPHA) }
        }

        pickToFixGen.incrementAndGet()
        uiState.update {
            it.copy(
                isClipboardOpen = false,
                isEmojiPanelOpen = false,
                clipboardNotice = null,
                isCtrlArmed = false,
                pickToFix = null,
                lastCorrectionUndo = null
            )
        }

        if (uiState.value.isListening || uiState.value.isPreparingVoice) {
            stopListeningAndFlush()
            return
        }

        val lang = preferences.getLanguage()
        if (!voicePackManager.isReady(lang)) {
            openSetupActivity(MainActivity.SECTION_LANGUAGES)
            return
        }
        if (!hasMicrophonePermission()) {
            openSetupActivity(MainActivity.SECTION_SETUP)
            return
        }

        startListening(lang)
    }

    private fun openSetupScreenForCurrentNeed() {
        val lang = preferences.getLanguage()
        val section = if (!voicePackManager.isReady(lang)) {
            MainActivity.SECTION_LANGUAGES
        } else {
            MainActivity.SECTION_SETUP
        }
        openSetupActivity(section)
    }

    private fun openSetupActivity(section: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_HIGHLIGHT_SECTION, section)
        }
        startActivity(intent)
    }

    private fun openSettingsFromKeyboard() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    private fun startListening(lang: String, preparingLabel: String? = null) {
        idleUnloadJob?.cancel()
        idleUnloadJob = null
        punctuationIdleUnloadJob?.cancel()
        punctuationIdleUnloadJob = null
        punctuationJob?.cancel()
        punctuationPauseTimerJob?.cancel()
        voiceSessionCommittedChars = 0
        restartJob?.cancel()
        restartJob = null
        listeningJob?.cancel()
        amplitudeJob?.cancel()

        val listeningId = activeListeningId.incrementAndGet()
        val initialGen = sessionGeneration.incrementAndGet()
        voiceCoordinator.resetForNewSession()
        val zeroDuckScratch = FloatArray(AudioCaptureStreamer.CHUNK_SAMPLES * 2)

        uiState.update {
            it.copy(
                isPreparingVoice = true,
                isListening = false,
                preparingStatusText = preparingLabel,
                statusError = null,
                amplitude = 0f
            )
        }

        amplitudeJob = serviceScope.launch {
            audioStreamer.amplitude.collect { amp ->
                voiceCoordinator.recordAudioFrameAmplitude(amp)
                uiState.update { it.copy(amplitude = amp) }
            }
        }

        listeningJob = serviceScope.launch {
            try {
                val packPath = voicePackManager.getPackFile(lang).absolutePath
                val detectorPath = voicePackManager.getDetectorFile().absolutePath
                val isolationMode = preferences.getVoiceIsolationMode()
                voiceEngine.startSession(
                    language = lang,
                    voicePackPath = packPath,
                    detectorPath = detectorPath,
                    generation = initialGen,
                    isolationMode = isolationMode
                )

                if (listeningId != activeListeningId.get()) return@launch
                voiceCoordinator.resetSilenceTimer()
                uiState.update {
                    it.copy(
                        isPreparingVoice = false,
                        isListening = true,
                        preparingStatusText = null
                    )
                }

                audioStreamer.stream(isolationMode = isolationMode) { pcm, len ->
                    if (listeningId != activeListeningId.get()) return@stream
                    if (voiceCoordinator.shouldAutoSleepForSilence(
                            isListening = uiState.value.isListening,
                            mode = uiState.value.mode
                        )
                    ) {
                        withContext(Dispatchers.Main.immediate) {
                            if (listeningId == activeListeningId.get()) {
                                stopListeningAndFlush()
                            }
                        }
                        return@stream
                    }

                    val currentGen = sessionGeneration.get()
                    val epochAtCapture = voiceCoordinator.currentEpoch()
                    val framePcm = voiceCoordinator.filterPcmForDucking(pcm, len, zeroDuckScratch)
                    val events = voiceEngine.pushAudio(framePcm, len, currentGen)

                    if (events.isNotEmpty() &&
                        listeningId == activeListeningId.get() &&
                        currentGen == sessionGeneration.get()
                    ) {
                        withContext(Dispatchers.Main.immediate) {
                            if (listeningId == activeListeningId.get() &&
                                currentGen == sessionGeneration.get()
                            ) {
                                when (
                                    val result = voiceCoordinator.onIncomingVoiceEvents(
                                        events = events,
                                        capturedEpoch = epochAtCapture
                                    )
                                ) {
                                    SimultaneousVoiceCoordinator.VoiceDispatchResult.DropStale,
                                    SimultaneousVoiceCoordinator.VoiceDispatchResult.Held -> Unit
                                    is SimultaneousVoiceCoordinator.VoiceDispatchResult.Emit -> {
                                        if (result.finalizeTypingBufferFirst && phoneticBuffer.state().isActive) {
                                            commitPhoneticBufferToIc()
                                        }
                                        applyVoiceEventsToInputConnection(
                                            events = result.events,
                                            replaceSelection = result.replaceSelection
                                        )
                                    }
                                }
                            }
                        }
                    } else if (listeningId == activeListeningId.get() &&
                        currentGen == sessionGeneration.get()
                    ) {
                        val drained = voiceCoordinator.drainReleasedHeldEvents()
                        if (drained != null) {
                            withContext(Dispatchers.Main.immediate) {
                                if (listeningId == activeListeningId.get() &&
                                    currentGen == sessionGeneration.get()
                                ) {
                                    if (drained.finalizeTypingBufferFirst && phoneticBuffer.state().isActive) {
                                        commitPhoneticBufferToIc()
                                    }
                                    applyVoiceEventsToInputConnection(
                                        events = drained.events,
                                        replaceSelection = drained.replaceSelection
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                // Normal stop.
            } catch (_: Exception) {
                uiState.update {
                    it.copy(
                        isPreparingVoice = false,
                        isListening = false,
                        preparingStatusText = null,
                        amplitude = 0f,
                        statusError = "Couldn't access microphone. Please try again."
                    )
                }
            }
        }
    }

    private fun stopListeningAndFlush() {
        val wasActive = uiState.value.isListening ||
            uiState.value.isPreparingVoice ||
            languageSwitchJob?.isActive == true
        languageSwitchJob?.cancel()
        languageSwitchJob = null
        activeListeningId.incrementAndGet()
        sessionGeneration.incrementAndGet()
        voiceCoordinator.bumpEpoch()
        restartJob?.cancel()
        restartJob = null
        listeningJob?.cancel()
        listeningJob = null
        amplitudeJob?.cancel()
        amplitudeJob = null

        uiState.update {
            it.copy(
                isListening = false,
                isPreparingVoice = false,
                preparingStatusText = null,
                amplitude = 0f
            )
        }

        if (!wasActive) {
            recordImeEdit()
            currentInputConnection?.finishComposingText()
            composingLength = 0
            return
        }

        serviceScope.launch {
            flushAndFinishComposing()
        }
    }

    private suspend fun flushAndFinishComposing() {
        punctuationPauseTimerJob?.cancel()
        val remaining = try {
            voiceEngine.finishSession()
        } catch (_: Exception) {
            emptyList()
        }
        if (remaining.isNotEmpty() && !hasActiveEditorSelection(currentInputConnection)) {
            applyVoiceEventsToInputConnection(remaining, allowSchedulePunctuation = false)
        }
        recordImeEdit()
        if (!hasActiveEditorSelection(currentInputConnection)) {
            currentInputConnection?.finishComposingText()
        }
        voiceCoordinator.onVoicePartialApplied(false)
        composingLength = 0
        runAutoPunctuationPass(isFinalStopOrPause = true)
        scheduleIdlePunctuationUnload()
        refreshPickToFix()
    }

    private fun hasActiveEditorSelection(ic: InputConnection?): Boolean {
        if (editorSelectionActive) return true
        return ic != null && !ic.getSelectedText(0).isNullOrEmpty()
    }

    private fun applyVoiceEventsToInputConnection(
        events: List<VoiceRecognitionEvent>,
        allowSchedulePunctuation: Boolean = true,
        replaceSelection: Boolean = false
    ) {
        val ic = currentInputConnection ?: return
        var replaceActive = replaceSelection
        if (!replaceActive && hasActiveEditorSelection(ic)) return
        val blockOffensive = preferences.isBlockOffensiveWordsEnabled()
        var committedInBatch = false
        var sawEndOfUtterance = false
        for (event in events) {
            when (event) {
                is VoiceRecognitionEvent.Commit -> {
                    val committedBefore = getCommittedTextBeforeComposing(ic, 120)
                    val safeText = AutoPunctuationEngine.normalizeBasicAsrPunctuation(
                        OffensiveWordFilter.maskPhrase(event.text, blockOffensive)
                    )
                    if (replaceActive) {
                        val selectedOriginal = ic.getSelectedText(0)?.toString().orEmpty()
                        val beforeOne = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
                        val afterOne = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
                        val formatted = VoiceSelectionReplacer.formatReplacement(
                            beforeChar = beforeOne.lastOrNull(),
                            afterChar = afterOne.firstOrNull(),
                            spokenText = safeText
                        )
                        if (formatted.isNotEmpty()) {
                            learnCommittedPhraseTransitions(
                                committedBefore = committedBefore,
                                committedPhrase = event.text,
                                language = preferences.getLanguage()
                            )
                            recordImeEdit()
                            ic.beginBatchEdit()
                            try {
                                ic.commitText(formatted, 1)
                            } finally {
                                ic.endBatchEdit()
                            }
                            undoManager.recordMutation(
                                kind = ImeUndoManager.UndoKind.VOICE_COMMIT,
                                deletedText = selectedOriginal,
                                insertedText = formatted
                            )
                            syncUndoRedoState()
                            voiceSessionCommittedChars =
                                (voiceSessionCommittedChars + formatted.length).coerceAtMost(AUTO_PUNCT_WINDOW_CHARS)
                            committedInBatch = true
                        }
                        pendingVoiceReplaceOriginal = null
                        replaceActive = false
                        composingLength = 0
                        voiceCoordinator.onVoicePartialApplied(false)
                    } else {
                        val replaceOriginal = pendingVoiceReplaceOriginal
                        val prepared = if (replaceOriginal != null && safeText.trim().isNotEmpty()) {
                            val beforeOne = getCommittedTextBeforeComposing(ic, 1)
                            val afterOne = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
                            VoiceSelectionReplacer.formatReplacement(
                                beforeChar = beforeOne.lastOrNull(),
                                afterChar = afterOne.firstOrNull(),
                                spokenText = safeText
                            )
                        } else {
                            prepareVoiceSegment(ic, safeText, event.joinFirst)
                        }
                        if (prepared.isNotEmpty()) {
                            learnCommittedPhraseTransitions(
                                committedBefore = committedBefore,
                                committedPhrase = event.text,
                                language = preferences.getLanguage()
                            )
                            recordImeEdit()
                            ic.commitText(prepared, 1)
                            undoManager.recordMutation(
                                kind = ImeUndoManager.UndoKind.VOICE_COMMIT,
                                deletedText = replaceOriginal.orEmpty(),
                                insertedText = prepared
                            )
                            syncUndoRedoState()
                            voiceSessionCommittedChars =
                                (voiceSessionCommittedChars + prepared.length).coerceAtMost(AUTO_PUNCT_WINDOW_CHARS)
                            committedInBatch = true
                        } else if (composingLength > 0) {
                            recordImeEdit()
                            ic.setComposingText("", 1)
                        }
                        pendingVoiceReplaceOriginal = null
                        composingLength = 0
                        voiceCoordinator.onVoicePartialApplied(false)
                    }
                }
                is VoiceRecognitionEvent.Partial -> {
                    val safeText = AutoPunctuationEngine.normalizeBasicAsrPunctuation(
                        OffensiveWordFilter.maskPhrase(event.text, blockOffensive)
                    )
                    if (replaceActive) {
                        val selectedOriginal = ic.getSelectedText(0)?.toString().orEmpty()
                        val beforeOne = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
                        val afterOne = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
                        val formatted = VoiceSelectionReplacer.formatReplacement(
                            beforeChar = beforeOne.lastOrNull(),
                            afterChar = afterOne.firstOrNull(),
                            spokenText = safeText
                        )
                        if (formatted.isNotEmpty()) {
                            pendingVoiceReplaceOriginal = selectedOriginal
                            punctuationPauseTimerJob?.cancel()
                            recordImeEdit()
                            ic.beginBatchEdit()
                            try {
                                ic.setComposingText(formatted, 1)
                            } finally {
                                ic.endBatchEdit()
                            }
                            composingLength = formatted.length
                            voiceCoordinator.onVoicePartialApplied(true)
                            replaceActive = false
                        }
                    } else {
                        val prepared = prepareVoiceSegment(ic, safeText, event.joinFirst)
                        if (prepared.isNotEmpty()) {
                            punctuationPauseTimerJob?.cancel()
                        }
                        recordImeEdit()
                        ic.setComposingText(prepared, 1)
                        composingLength = prepared.length
                        voiceCoordinator.onVoicePartialApplied(prepared.isNotEmpty())
                    }
                }
                is VoiceRecognitionEvent.EndOfUtterance -> {
                    sawEndOfUtterance = true
                }
            }
        }
        if (allowSchedulePunctuation && (committedInBatch || sawEndOfUtterance)) {
            scheduleAutoPunctuation(isFinalStopOrPause = false)
            schedulePunctuationPauseTimer()
        }
    }

    private fun canRunAutoPunctuationNow(): Boolean {
        val lang = preferences.getLanguage()
        if (!preferences.isAutoPunctuationEnabled()) return false
        if (!AutoPunctuationEngine.isLanguageSupported(lang)) return false
        if (!voicePackManager.isPunctuationReady()) return false
        if (isPersonalizedLearningBlocked(currentInputEditorInfo)) return false
        if (voiceSessionCommittedChars <= 0) return false
        if (editorSelectionActive) return false
        if (phoneticBuffer.state().isActive) return false
        if (uiState.value.pickToFix != null) return false
        return true
    }

    private fun scheduleAutoPunctuation(isFinalStopOrPause: Boolean) {
        if (!canRunAutoPunctuationNow()) return
        pendingPunctuationRequested = true
        if (isFinalStopOrPause) {
            pendingPunctuationFinal = true
        }
        if (punctuationJob?.isActive == true) return
        punctuationJob = serviceScope.launch {
            while (pendingPunctuationRequested) {
                val finalFlag = pendingPunctuationFinal
                pendingPunctuationRequested = false
                pendingPunctuationFinal = false
                runAutoPunctuationPass(isFinalStopOrPause = finalFlag)
            }
        }
    }

    private fun schedulePunctuationPauseTimer() {
        punctuationPauseTimerJob?.cancel()
        if (!uiState.value.isListening ||
            !preferences.isAutoPunctuationEnabled() ||
            !preferences.isAutoPunctuationEndSentenceEnabled()
        ) {
            return
        }
        punctuationPauseTimerJob = serviceScope.launch {
            delay(AUTO_PUNCT_PAUSE_END_MS)
            if (uiState.value.isListening &&
                canRunAutoPunctuationNow() &&
                preferences.isAutoPunctuationEndSentenceEnabled()
            ) {
                scheduleAutoPunctuation(isFinalStopOrPause = true)
            }
        }
    }

    private suspend fun runAutoPunctuationPass(isFinalStopOrPause: Boolean) {
        if (!canRunAutoPunctuationNow()) return
        val ic = currentInputConnection ?: return
        if (!ic.getSelectedText(0).isNullOrEmpty()) return

        val beforeCommitted = getCommittedTextBeforeComposing(ic, AUTO_PUNCT_WINDOW_CHARS)
        val window = AutoPunctuationEngine.extractWindowForPunctuation(
            beforeCursor = beforeCommitted,
            sessionCommittedChars = voiceSessionCommittedChars,
            maxChars = AUTO_PUNCT_WINDOW_CHARS,
            maxWords = AUTO_PUNCT_WINDOW_WORDS
        ) ?: return

        val snapshotEpoch = voiceCoordinator.currentEpoch()
        val lang = preferences.getLanguage()
        val autoEndSentence = preferences.isAutoPunctuationEndSentenceEnabled()

        val startedAtMs = SystemClock.elapsedRealtime()
        val restoredCore = autoPunctuationEngine.punctuate(
            text = window.coreText,
            language = lang,
            onnxModelFile = voicePackManager.getPunctuationModelFile(),
            spmModelFile = voicePackManager.getPunctuationTokenizerFile(),
            autoEndSentence = autoEndSentence,
            isFinalStopOrPause = isFinalStopOrPause,
            startsAtSentenceBoundary = window.startsAtSentenceBoundary
        )
        if (BuildConfig.DEBUG) {
            val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
            Log.d(
                "BikolpoPunct",
                "lang=$lang words=${window.coreText.split(' ').size} final=$isFinalStopOrPause elapsed=${elapsedMs}ms"
            )
        }
        resetPunctuationIdleTimer()

        val replacement = window.leadingWhitespace + restoredCore + window.trailingWhitespace
        if (replacement == window.targetSegment) return

        // Guard retroactive InputConnection updates against manual typing, backspace, or cursor jumps.
        if (!voiceCoordinator.isEpochCurrent(snapshotEpoch)) return
        if (phoneticBuffer.state().isActive) return

        val liveIc = currentInputConnection ?: return
        if (hasActiveEditorSelection(liveIc)) return
        if (uiState.value.pickToFix != null) return

        val liveComposingLen = composingLength.coerceAtLeast(0)
        if (liveComposingLen == 0) {
            val liveBefore = liveIc.getTextBeforeCursor(window.targetSegment.length + 8, 0)
                ?.toString()
                .orEmpty()
            if (!liveBefore.endsWith(window.targetSegment)) return

            recordImeEdit()
            liveIc.beginBatchEdit()
            try {
                liveIc.deleteSurroundingText(window.targetSegment.length, 0)
                liveIc.commitText(replacement, 1)
            } finally {
                liveIc.endBatchEdit()
            }
        } else {
            val fullBefore = liveIc
                .getTextBeforeCursor(liveComposingLen + window.targetSegment.length + 12, 0)
                ?.toString()
                .orEmpty()
            if (fullBefore.length < liveComposingLen) return
            val savedPartial = fullBefore.substring(fullBefore.length - liveComposingLen)
            val committedBeforePartial = fullBefore.substring(0, fullBefore.length - liveComposingLen)
            if (!committedBeforePartial.endsWith(window.targetSegment)) return

            recordImeEdit()
            liveIc.beginBatchEdit()
            try {
                liveIc.setComposingText("", 1)
                liveIc.deleteSurroundingText(window.targetSegment.length, 0)
                liveIc.commitText(replacement, 1)
                liveIc.setComposingText(savedPartial, 1)
            } finally {
                liveIc.endBatchEdit()
            }
        }

        undoManager.recordMutation(
            kind = ImeUndoManager.UndoKind.AUTO_PUNCTUATION,
            deletedText = window.targetSegment,
            insertedText = replacement
        )
        syncUndoRedoState()
        val deltaLen = replacement.length - window.targetSegment.length
        voiceSessionCommittedChars = (voiceSessionCommittedChars + deltaLen)
            .coerceIn(0, AUTO_PUNCT_WINDOW_CHARS)
    }

    private fun resetPunctuationIdleTimer() {
        if (autoPunctuationEngine.isLoaded()) {
            scheduleIdlePunctuationUnload()
        }
    }

    private fun prepareVoiceSegment(
        ic: InputConnection,
        rawText: String,
        joinFirst: Boolean
    ): String {
        val trimmed = rawText.trimStart()
        if (trimmed.isEmpty()) return ""
        val rawBefore = ic.getTextBeforeCursor(composingLength + 2, 0)?.toString().orEmpty()
        val committedBefore = if (composingLength > 0) {
            if (rawBefore.length > composingLength) {
                rawBefore.dropLast(composingLength)
            } else {
                ""
            }
        } else {
            rawBefore
        }
        return formatWithLeadingSpace(committedBefore, trimmed, joinFirst)
    }

    // --- Built-In Typing Keyboard Handlers ---

    private fun handleBanglaScriptInsert(text: String) {
        applyManualKeyAndResetVoiceIfListening { ic ->
            val selected = ic.getSelectedText(0)?.toString().orEmpty()
            ic.commitText(text, 1)
            if (selected.isEmpty()) {
                undoManager.recordTypingInsert(text)
            } else {
                undoManager.recordMutation(ImeUndoManager.UndoKind.REPLACE, selected, text)
            }
            syncUndoRedoState()
        }
        if (uiState.value.shiftMode == ShiftMode.SINGLE) {
            uiState.update { it.copy(shiftMode = ShiftMode.OFF) }
        }
        refreshPrecedingScriptChar()
        refreshBanglaScriptSuggestions()
        refreshShortcutSuggestions()
        refreshNextWordPredictions()
        evaluateAutoCapitalization()
        refreshPickToFix()
    }

    private fun handleBanglaScriptSuggestionClick(chosenWord: String) {
        if (chosenWord.isEmpty()) return
        applyManualKeyAndResetVoiceIfListening { ic ->
            val rawBefore = ic.getTextBeforeCursor(120, 0)?.toString().orEmpty()
            val currentWord = extractTrailingBanglaWord(rawBefore)
            val committedBefore = if (currentWord.isNotEmpty() && rawBefore.length >= currentWord.length) {
                rawBefore.dropLast(currentWord.length)
            } else {
                rawBefore
            }
            if (!isPersonalizedLearningBlocked(currentInputEditorInfo)) {
                if (currentWord.isNotEmpty()) {
                    typingEngine.recordSelection(currentWord, chosenWord)
                }
                learnCommittedWordTransition(committedBefore, chosenWord, BikolpoPreferences.LANG_BN)
            }
            if (currentWord.isNotEmpty()) {
                ic.deleteSurroundingText(currentWord.length, 0)
            }
            val commitWord = "$chosenWord "
            ic.commitText(commitWord, 1)
            undoManager.recordMutation(ImeUndoManager.UndoKind.REPLACE, currentWord, commitWord)
            syncUndoRedoState()
        }
        uiState.update {
            it.copy(
                shiftMode = ShiftMode.OFF,
                shortcutSuggestions = emptyList(),
                banglaScriptSuggestions = emptyList(),
                emojiSuggestions = emptyList()
            )
        }
        refreshPrecedingScriptChar()
        refreshNextWordPredictions()
    }

    private fun readPrecedingTail(): String =
        currentInputConnection?.getTextBeforeCursor(4, 0)?.toString().orEmpty()

    private fun readPrecedingChar(): Char? =
        readPrecedingTail().lastOrNull()

    private fun refreshPrecedingScriptChar() {
        val tail = readPrecedingTail()
        val ch = tail.lastOrNull()
        uiState.update { state ->
            if (state.precedingScriptChar == ch && state.precedingArabicTail == tail) {
                state
            } else {
                state.copy(precedingScriptChar = ch, precedingArabicTail = tail)
            }
        }
    }

    private fun refreshBanglaScriptSuggestions() {
        val state = uiState.value
        val active = state.mode == KeyboardMode.TYPING &&
            state.activeLanguage == BikolpoPreferences.LANG_BN &&
            state.isBanglaScriptShortcutEnabled &&
            state.banglaTypingStyle == BanglaTypingStyle.BANGLA_SCRIPT &&
            state.isBanglaScriptSuggestionsEnabled &&
            state.symbolLayer == SymbolLayer.ALPHA

        if (!active) {
            if (state.banglaScriptSuggestions.isNotEmpty()) {
                uiState.update { it.copy(banglaScriptSuggestions = emptyList()) }
            }
            return
        }

        val currentWord = extractTrailingBanglaWord(
            currentInputConnection?.getTextBeforeCursor(40, 0)?.toString()
        )
        val suggestions = if (currentWord.isEmpty()) {
            emptyList()
        } else {
            OffensiveWordFilter.filterSuggestions(
                typingEngine.predictBanglaWord(currentWord),
                preferences.isBlockOffensiveWordsEnabled()
            )
        }
        uiState.update { cur ->
            if (cur.banglaScriptSuggestions == suggestions) cur
            else cur.copy(banglaScriptSuggestions = suggestions)
        }
    }

    private fun isPhoneticTypingActive(state: BikolpoKeyboardUiState): Boolean {
        val lang = state.activeLanguage
        return (lang == BikolpoPreferences.LANG_BN &&
            !(state.isBanglaScriptShortcutEnabled &&
                state.banglaTypingStyle == BanglaTypingStyle.BANGLA_SCRIPT)) ||
            (lang == BikolpoPreferences.LANG_HI &&
                !(state.isHindiScriptShortcutEnabled &&
                    state.hindiTypingStyle == HindiTypingStyle.HINDI_SCRIPT)) ||
            (lang == BikolpoPreferences.LANG_UR &&
                !(state.isUrduScriptShortcutEnabled &&
                    state.urduTypingStyle == UrduTypingStyle.URDU_SCRIPT))
    }

    private fun handleTypingLetter(ch: Char) {
        val ic = currentInputConnection ?: return
        if (uiState.value.isCtrlArmed && maybeDispatchCtrlChar(ch)) {
            return
        }
        val state = uiState.value
        val lang = state.activeLanguage
        val isPhoneticActive = isPhoneticTypingActive(state)
        val directive = prepareForManualKey(
            becomesTypingComposing = isPhoneticActive,
            isTypingCommit = false
        )

        recordImeEdit()
        if (isPhoneticActive) {
            phoneticBuffer.setLanguage(lang)
            val next = phoneticBuffer.pushChar(ch)
            val filtered = OffensiveWordFilter.filterSuggestions(
                next.candidates,
                preferences.isBlockOffensiveWordsEnabled()
            )
            val top = filtered.firstOrNull().orEmpty()
            if (top.isNotEmpty()) {
                ic.setComposingText(top, 1)
                composingLength = top.length
            } else {
                ic.setComposingText("", 1)
                composingLength = 0
            }
            uiState.update {
                it.copy(
                    rawPhoneticInput = next.asciiBuffer,
                    typingSuggestions = filtered,
                    nextWordSuggestions = emptyList()
                )
            }
        } else {
            if (phoneticBuffer.state().isActive) {
                commitPhoneticBufferToIc()
            }
            ic.finishComposingText()
            composingLength = 0
            val selected = ic.getSelectedText(0)?.toString().orEmpty()
            val typed = ch.toString()
            ic.commitText(typed, 1)
            if (selected.isEmpty()) {
                undoManager.recordTypingInsert(typed)
            } else {
                undoManager.recordMutation(ImeUndoManager.UndoKind.REPLACE, selected, typed)
            }
            syncUndoRedoState()
            uiState.update { it.copy(nextWordSuggestions = emptyList()) }
        }

        if (directive.bumpedEpoch) {
            restartVoiceSegmentIfListening()
        }

        if (uiState.value.shiftMode == ShiftMode.SINGLE) {
            uiState.update { it.copy(shiftMode = ShiftMode.OFF) }
        }
        refreshShortcutSuggestions()
        refreshEmojiSuggestions()
        if (!isPhoneticActive) {
            refreshEnglishSuggestions()
        }
    }

    private fun handleShortcutClick(phrase: String) {
        if (phrase.isEmpty()) return
        val directive = prepareForManualKey(becomesTypingComposing = false, isTypingCommit = true)
        val ic = currentInputConnection ?: return

        val isPhoneticBuffering = isPhoneticTypingActive(uiState.value)

        recordImeEdit()
        if (isPhoneticBuffering && phoneticBuffer.state().isActive) {
            val committedBefore = getCommittedTextBeforeComposing(ic, 120)
            phoneticBuffer.clear()
            val toInsert = if (needsLeadingSpace(committedBefore)) " $phrase " else "$phrase "
            ic.commitText(toInsert, 1)
            undoManager.recordMutation(ImeUndoManager.UndoKind.DIRECT_INSERT, "", toInsert)
        } else {
            val rawBefore = ic.getTextBeforeCursor(40, 0)?.toString().orEmpty()
            val token = extractTrailingNonWhitespaceToken(rawBefore)
            if (token.isNotEmpty()) {
                ic.deleteSurroundingText(token.length, 0)
            }
            val beforeToken = if (token.isNotEmpty() && rawBefore.length >= token.length) {
                rawBefore.dropLast(token.length)
            } else {
                rawBefore
            }
            val toInsert = if (needsLeadingSpace(beforeToken)) " $phrase " else "$phrase "
            ic.commitText(toInsert, 1)
            undoManager.recordMutation(ImeUndoManager.UndoKind.REPLACE, token, toInsert)
        }
        syncUndoRedoState()

        if (directive.bumpedEpoch) {
            restartVoiceSegmentIfListening()
        }
        composingLength = 0
        uiState.update {
            it.copy(
                shiftMode = ShiftMode.OFF,
                rawPhoneticInput = "",
                shortcutSuggestions = emptyList(),
                typingSuggestions = emptyList(),
                banglaScriptSuggestions = emptyList(),
                emojiSuggestions = emptyList()
            )
        }
        refreshPrecedingScriptChar()
        refreshNextWordPredictions()
        evaluateAutoCapitalization()
    }

    private fun syncTextShortcutsEpoch(epoch: Long) {
        if (epoch > lastHandledShortcutsEpoch) {
            lastHandledShortcutsEpoch = epoch
            textShortcutStore.reloadFromDisk()
            refreshShortcutSuggestions()
        }
    }

    private fun refreshShortcutSuggestions() {
        val state = uiState.value
        if (!preferences.isTextShortcutsEnabled() || state.mode != KeyboardMode.TYPING) {
            if (state.shortcutSuggestions.isNotEmpty()) {
                uiState.update { it.copy(shortcutSuggestions = emptyList()) }
            }
            return
        }

        val matches = when {
            isPhoneticTypingActive(state) -> {
                if (phoneticBuffer.state().isActive) {
                    val raw = phoneticBuffer.state().asciiBuffer
                    val rawMatches = textShortcutStore.match(raw)
                    val topPhonetic = state.typingSuggestions.firstOrNull().orEmpty()
                    val phoneticMatches = if (topPhonetic.isNotEmpty()) {
                        textShortcutStore.match(topPhonetic)
                    } else {
                        emptyList()
                    }
                    (rawMatches + phoneticMatches).distinct()
                } else {
                    val token = extractTrailingNonWhitespaceToken(
                        currentInputConnection?.getTextBeforeCursor(40, 0)?.toString()
                    )
                    if (token.isNotEmpty()) textShortcutStore.match(token) else emptyList()
                }
            }

            state.activeLanguage == BikolpoPreferences.LANG_BN &&
                state.isBanglaScriptShortcutEnabled &&
                state.banglaTypingStyle == BanglaTypingStyle.BANGLA_SCRIPT -> {
                val rawBefore = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString()
                val bnWord = extractTrailingBanglaWord(rawBefore)
                val bnMatches = if (bnWord.isNotEmpty()) textShortcutStore.match(bnWord) else emptyList()
                if (bnMatches.isNotEmpty()) {
                    bnMatches
                } else {
                    val token = extractTrailingNonWhitespaceToken(rawBefore)
                    if (token.isNotEmpty()) textShortcutStore.match(token) else emptyList()
                }
            }

            state.symbolLayer == SymbolLayer.ALPHA -> {
                val token = extractTrailingNonWhitespaceToken(
                    currentInputConnection?.getTextBeforeCursor(40, 0)?.toString()
                )
                if (token.isNotEmpty()) textShortcutStore.match(token) else emptyList()
            }

            else -> emptyList()
        }

        uiState.update { cur ->
            if (cur.shortcutSuggestions == matches) cur
            else cur.copy(shortcutSuggestions = matches)
        }
    }

    private fun refreshEmojiSuggestions() {
        val state = uiState.value
        if (!preferences.isEmojiSuggestionsEnabled() ||
            state.mode != KeyboardMode.TYPING ||
            state.symbolLayer != SymbolLayer.ALPHA
        ) {
            if (state.emojiSuggestions.isNotEmpty()) {
                uiState.update { it.copy(emojiSuggestions = emptyList()) }
            }
            return
        }

        val queries = mutableListOf<String>()
        val isPhonetic = isPhoneticTypingActive(state)

        if (isPhonetic && phoneticBuffer.state().isActive) {
            val raw = phoneticBuffer.state().asciiBuffer
            if (raw.isNotEmpty()) queries.add(raw)
            state.typingSuggestions.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { queries.add(it) }
        } else {
            val rawBefore = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString()
            val token = extractTrailingNonWhitespaceToken(rawBefore)
                .trim(*OUTER_PUNCTUATION_CHARS)
            if (token.isNotEmpty()) queries.add(token)
            if (state.activeLanguage == BikolpoPreferences.LANG_BN) {
                val bnWord = extractTrailingBanglaWord(rawBefore)
                if (bnWord.isNotEmpty() && bnWord != token) queries.add(bnWord)
            }
        }

        val matches = if (queries.isEmpty()) {
            emptyList()
        } else {
            EmojiSuggestionIndex.suggest(*queries.toTypedArray(), maxResults = 2)
        }
        uiState.update { cur ->
            if (cur.emojiSuggestions == matches) cur
            else cur.copy(emojiSuggestions = matches)
        }
    }

    private fun handleOpenEmoji() {
        uiState.update {
            it.copy(
                isEmojiPanelOpen = true,
                isClipboardOpen = false,
                clipboardNotice = null,
                isCtrlArmed = false,
                recentEmojis = preferences.getRecentEmojis()
            )
        }
    }

    private fun handleToggleEmoji() {
        if (uiState.value.isEmojiPanelOpen) {
            handleCloseEmoji()
        } else {
            handleOpenEmoji()
        }
    }

    private fun handleCloseEmoji() {
        uiState.update { it.copy(isEmojiPanelOpen = false) }
    }

    private fun handleVoicePunctuationClick(mark: String) {
        val directive = prepareForManualKey(becomesTypingComposing = false, isTypingCommit = true)
        val ic = currentInputConnection ?: return
        recordImeEdit()
        ic.finishComposingText()
        composingLength = 0
        val before = ic.getTextBeforeCursor(16, 0)?.toString()
        val edit = VoicePunctuationHelper.planPunctuationEdit(before, mark)
        val deleted = if (edit.deleteBefore > 0 && before != null) {
            before.takeLast(edit.deleteBefore.coerceAtMost(before.length))
        } else {
            ""
        }
        ic.beginBatchEdit()
        try {
            if (edit.deleteBefore > 0) {
                ic.deleteSurroundingText(edit.deleteBefore, 0)
            }
            ic.commitText(edit.commitText, 1)
        } finally {
            ic.endBatchEdit()
        }
        undoManager.recordMutation(
            kind = if (deleted.isEmpty()) ImeUndoManager.UndoKind.DIRECT_INSERT else ImeUndoManager.UndoKind.REPLACE,
            deletedText = deleted,
            insertedText = edit.commitText
        )
        syncUndoRedoState()
        lastManualSpaceTapTimeMs = 0L
        if (directive.bumpedEpoch) {
            restartVoiceSegmentIfListening()
        }
        refreshPrecedingScriptChar()
    }

    private fun handleEmojiClick(emoji: String) {
        if (emoji.isEmpty()) return
        preferences.recordRecentEmoji(emoji)
        applyManualKeyAndResetVoiceIfListening { ic ->
            val selected = ic.getSelectedText(0)?.toString().orEmpty()
            ic.commitText(emoji, 1)
            undoManager.recordMutation(
                if (selected.isEmpty()) ImeUndoManager.UndoKind.DIRECT_INSERT else ImeUndoManager.UndoKind.REPLACE,
                selected,
                emoji
            )
            syncUndoRedoState()
        }
    }

    private fun handleEmojiSuggestionClick(emoji: String) {
        if (emoji.isEmpty()) return
        val directive = prepareForManualKey(becomesTypingComposing = false, isTypingCommit = true)
        val ic = currentInputConnection ?: return
        preferences.recordRecentEmoji(emoji)

        val isPhoneticBuffering = isPhoneticTypingActive(uiState.value)

        recordImeEdit()
        if (isPhoneticBuffering && phoneticBuffer.state().isActive) {
            val committedBefore = getCommittedTextBeforeComposing(ic, 120)
            phoneticBuffer.clear()
            val toInsert = if (needsLeadingSpace(committedBefore)) " $emoji " else "$emoji "
            ic.commitText(toInsert, 1)
            undoManager.recordMutation(ImeUndoManager.UndoKind.DIRECT_INSERT, "", toInsert)
        } else {
            val rawBefore = ic.getTextBeforeCursor(40, 0)?.toString().orEmpty()
            val token = extractTrailingNonWhitespaceToken(rawBefore)
            if (token.isNotEmpty()) {
                ic.deleteSurroundingText(token.length, 0)
            }
            val beforeToken = if (token.isNotEmpty() && rawBefore.length >= token.length) {
                rawBefore.dropLast(token.length)
            } else {
                rawBefore
            }
            val toInsert = if (needsLeadingSpace(beforeToken)) " $emoji " else "$emoji "
            ic.commitText(toInsert, 1)
            undoManager.recordMutation(
                if (token.isEmpty()) ImeUndoManager.UndoKind.DIRECT_INSERT else ImeUndoManager.UndoKind.REPLACE,
                token,
                toInsert
            )
        }
        syncUndoRedoState()

        if (directive.bumpedEpoch) {
            restartVoiceSegmentIfListening()
        }
        composingLength = 0
        uiState.update {
            it.copy(
                shiftMode = ShiftMode.OFF,
                rawPhoneticInput = "",
                shortcutSuggestions = emptyList(),
                typingSuggestions = emptyList(),
                banglaScriptSuggestions = emptyList(),
                emojiSuggestions = emptyList()
            )
        }
        refreshPrecedingScriptChar()
        refreshNextWordPredictions()
        evaluateAutoCapitalization()
    }

    private fun handleRawEnglishChipSelection() {
        val raw = phoneticBuffer.state().asciiBuffer
        if (raw.isEmpty()) return
        val directive = prepareForManualKey(becomesTypingComposing = false, isTypingCommit = true)
        val ic = currentInputConnection ?: return
        val committedBefore = getCommittedTextBeforeComposing(ic, 120)
        // Never pollute Bangla phonetic rankings when user explicitly chooses the raw English word.
        phoneticBuffer.clear()
        learnCommittedWordTransition(committedBefore, raw, preferences.getLanguage())
        recordImeEdit()
        val rawCommit = "$raw "
        ic.commitText(rawCommit, 1)
        undoManager.recordMutation(ImeUndoManager.UndoKind.DIRECT_INSERT, "", rawCommit)
        syncUndoRedoState()
        if (directive.bumpedEpoch) {
            restartVoiceSegmentIfListening()
        }
        composingLength = 0
        uiState.update {
            it.copy(
                shiftMode = ShiftMode.OFF,
                rawPhoneticInput = "",
                shortcutSuggestions = emptyList(),
                typingSuggestions = emptyList(),
                emojiSuggestions = emptyList()
            )
        }
        refreshPrecedingScriptChar()
        refreshNextWordPredictions()
    }

    private fun handleTypingCandidateSelection(word: String) {
        val directive = prepareForManualKey(becomesTypingComposing = false, isTypingCommit = true)
        val ic = currentInputConnection ?: return
        val activeLang = uiState.value.activeLanguage
        if (activeLang == BikolpoPreferences.LANG_EN) {
            val before = ic.getTextBeforeCursor(120, 0)?.toString()
            val after = ic.getTextAfterCursor(64, 0)?.toString()
            val selected = ic.getSelectedText(0)?.toString()
            val plan = planEnglishWordReplacement(before, after, selected, word)
            val deleted = buildString {
                if (!selected.isNullOrEmpty()) {
                    append(selected)
                } else {
                    if (plan.deleteBefore > 0 && before != null) {
                        append(before.takeLast(plan.deleteBefore.coerceAtMost(before.length)))
                    }
                    if (plan.deleteAfter > 0 && after != null) {
                        append(after.take(plan.deleteAfter.coerceAtMost(after.length)))
                    }
                }
            }

            recordImeEdit()
            ic.beginBatchEdit()
            try {
                if (plan.deleteBefore > 0 || plan.deleteAfter > 0) {
                    ic.deleteSurroundingText(plan.deleteBefore, plan.deleteAfter)
                }
                ic.commitText(plan.commitText, 1)
            } finally {
                ic.endBatchEdit()
            }
            undoManager.recordMutation(
                if (deleted.isEmpty()) ImeUndoManager.UndoKind.DIRECT_INSERT else ImeUndoManager.UndoKind.REPLACE,
                deleted,
                plan.commitText
            )
            syncUndoRedoState()

            if (directive.bumpedEpoch) {
                restartVoiceSegmentIfListening()
            }
            if (!isPersonalizedLearningBlocked(currentInputEditorInfo) &&
                !(preferences.isBlockOffensiveWordsEnabled() && OffensiveWordFilter.isOffensive(word))
            ) {
                learnCommittedWordTransition(plan.committedBefore, word, BikolpoPreferences.LANG_EN)
            }
            composingLength = 0
            uiState.update {
                it.copy(
                    shiftMode = ShiftMode.OFF,
                    rawPhoneticInput = "",
                    shortcutSuggestions = emptyList(),
                    typingSuggestions = emptyList(),
                    emojiSuggestions = emptyList()
                )
            }
            refreshPrecedingScriptChar()
            refreshNextWordPredictions()
            evaluateAutoCapitalization()
            return
        }

        val committedBefore = getCommittedTextBeforeComposing(ic, 120)
        val allowLearn = !isPersonalizedLearningBlocked(currentInputEditorInfo) &&
            !(preferences.isBlockOffensiveWordsEnabled() && OffensiveWordFilter.isOffensive(word))
        val chosen = if (allowLearn) {
            phoneticBuffer.commitCandidate(word)
        } else {
            phoneticBuffer.clear()
            word
        }
        recordImeEdit()
        if (chosen.isNotEmpty()) {
            learnCommittedWordTransition(committedBefore, chosen, preferences.getLanguage())
            val commitText = "$chosen "
            ic.commitText(commitText, 1)
            undoManager.recordMutation(ImeUndoManager.UndoKind.DIRECT_INSERT, "", commitText)
            syncUndoRedoState()
        } else {
            ic.finishComposingText()
        }
        if (directive.bumpedEpoch) {
            restartVoiceSegmentIfListening()
        }
        composingLength = 0
        uiState.update {
            it.copy(
                rawPhoneticInput = "",
                shortcutSuggestions = emptyList(),
                typingSuggestions = emptyList(),
                emojiSuggestions = emptyList()
            )
        }
        refreshPrecedingScriptChar()
        refreshNextWordPredictions()
    }

    private fun handleNextWordClick(word: String) {
        if (word.isEmpty()) return
        val directive = prepareForManualKey(becomesTypingComposing = false, isTypingCommit = true)
        val ic = currentInputConnection ?: return
        val textBefore = ic.getTextBeforeCursor(120, 0)?.toString().orEmpty()
        val (prev3, prev2, prev1) = extractPreviousWordsForPrediction(textBefore)
        if (prev1.isNotEmpty() && !isPersonalizedLearningBlocked(currentInputEditorInfo)) {
            typingEngine.recordNextWord(prev3, prev2, prev1, word, preferences.getLanguage())
        }
        val toInsert = if (needsLeadingSpace(textBefore)) " $word " else "$word "
        recordImeEdit()
        ic.commitText(toInsert, 1)
        undoManager.recordMutation(ImeUndoManager.UndoKind.DIRECT_INSERT, "", toInsert)
        syncUndoRedoState()
        if (directive.bumpedEpoch) {
            restartVoiceSegmentIfListening()
        }
        composingLength = 0
        uiState.update {
            it.copy(
                shiftMode = ShiftMode.OFF,
                shortcutSuggestions = emptyList(),
                banglaScriptSuggestions = emptyList(),
                emojiSuggestions = emptyList()
            )
        }
        refreshPrecedingScriptChar()
        refreshNextWordPredictions()
    }

    private fun syncLearnedDataEpoch(epoch: Long) {
        if (epoch > lastHandledDataEpoch) {
            lastHandledDataEpoch = epoch
            typingEngine.reloadLearned()
            refreshBanglaScriptSuggestions()
            refreshNextWordPredictions()
        }
    }

    private fun getCommittedTextBeforeComposing(ic: InputConnection, maxChars: Int): String {
        val rawBefore = ic.getTextBeforeCursor(composingLength + maxChars, 0)?.toString().orEmpty()
        return if (composingLength > 0) {
            if (rawBefore.length > composingLength) {
                rawBefore.dropLast(composingLength)
            } else {
                ""
            }
        } else {
            rawBefore
        }
    }

    private fun learnCommittedWordTransition(
        committedBefore: String?,
        committedWord: String,
        language: String
    ) {
        if (committedWord.isBlank() || isPersonalizedLearningBlocked(currentInputEditorInfo)) return
        if (preferences.isBlockOffensiveWordsEnabled() && OffensiveWordFilter.isOffensive(committedWord)) {
            return
        }
        val (prev3, prev2, prev1) = extractPreviousWordsForPrediction(committedBefore)
        if (prev1.isNotEmpty()) {
            typingEngine.recordNextWord(prev3, prev2, prev1, committedWord, language)
        }
    }

    private fun learnCommittedPhraseTransitions(
        committedBefore: String?,
        committedPhrase: String,
        language: String
    ) {
        if (isPersonalizedLearningBlocked(currentInputEditorInfo)) return
        val newWords = OffensiveWordFilter.filterNonOffensiveWords(
            splitSentenceWords(committedPhrase),
            preferences.isBlockOffensiveWordsEnabled()
        )
        if (newWords.isEmpty()) return
        var (p3, p2, p1) = extractPreviousWordsForPrediction(committedBefore)
        for (w in newWords) {
            if (p1.isNotEmpty()) {
                typingEngine.recordNextWord(p3, p2, p1, w, language)
            }
            p3 = p2
            p2 = p1
            p1 = w
        }
    }

    private fun evaluateAutoCapitalization() {
        val state = uiState.value
        if (state.shiftMode == ShiftMode.CAPS_LOCK) return
        val textBefore = currentInputConnection?.getTextBeforeCursor(4, 0)?.toString()
        val shouldCap = shouldAutoCapitalize(
            enabled = preferences.isAutoCapitalizationEnabled(),
            activeLanguage = state.activeLanguage,
            mode = state.mode,
            symbolLayer = state.symbolLayer,
            info = currentInputEditorInfo,
            textBeforeCursor = textBefore
        )
        val targetShift = if (shouldCap) ShiftMode.SINGLE else ShiftMode.OFF
        if (state.shiftMode != targetShift) {
            uiState.update { it.copy(shiftMode = targetShift) }
        }
    }

    private fun refreshEnglishSuggestions() {
        val state = uiState.value
        val info = currentInputEditorInfo
        val allowed = shouldShowEnglishSuggestions(
            wordSuggestionsEnabled = preferences.isNextWordPredictionEnabled(),
            activeLanguage = state.activeLanguage,
            mode = state.mode,
            symbolLayer = state.symbolLayer,
            imeOptions = info?.imeOptions ?: 0,
            inputType = info?.inputType ?: 0
        )
        if (!allowed) {
            if (!isPhoneticTypingActive(state) && state.typingSuggestions.isNotEmpty()) {
                uiState.update { it.copy(typingSuggestions = emptyList()) }
            }
            return
        }

        val ic = currentInputConnection
        val before = ic?.getTextBeforeCursor(120, 0)?.toString()
        val after = ic?.getTextAfterCursor(64, 0)?.toString()
        val selected = ic?.getSelectedText(0)?.toString()
        val span = extractWordAtCursor(before, after, selected)
        val isEnglishWord = span != null &&
            span.word.any { it in 'a'..'z' || it in 'A'..'Z' } &&
            span.word.all { it.code < 128 || it == '’' }

        if (!isEnglishWord) {
            if (state.typingSuggestions.isNotEmpty()) {
                uiState.update { it.copy(typingSuggestions = emptyList()) }
            }
            return
        }

        val prefixBeforeWord = if (!span!!.isSelection && before != null) {
            before.dropLast(span.beforeCount.coerceAtMost(before.length))
        } else {
            before.orEmpty()
        }
        val prevWords = splitSentenceWords(prefixBeforeWord).takeLast(3)
        val raw = typingEngine.suggestEnglish(span.word, prevWords)
        val filtered = OffensiveWordFilter.filterSuggestions(
            raw,
            preferences.isBlockOffensiveWordsEnabled()
        )
        uiState.update { cur ->
            if (cur.typingSuggestions == filtered && cur.nextWordSuggestions.isEmpty()) cur
            else cur.copy(typingSuggestions = filtered, nextWordSuggestions = emptyList())
        }
    }

    private fun refreshNextWordPredictions() {
        val state = uiState.value
        val inScriptMode = state.activeLanguage == BikolpoPreferences.LANG_BN &&
            state.isBanglaScriptShortcutEnabled &&
            state.banglaTypingStyle == BanglaTypingStyle.BANGLA_SCRIPT

        val active = state.mode == KeyboardMode.TYPING &&
            state.isNextWordPredictionEnabled &&
            state.symbolLayer == SymbolLayer.ALPHA &&
            !isPersonalizedLearningBlocked(currentInputEditorInfo) &&
            !phoneticBuffer.state().isActive &&
            (!inScriptMode || state.isBanglaScriptSuggestionsEnabled)

        if (!active) {
            if (state.nextWordSuggestions.isNotEmpty()) {
                uiState.update { it.copy(nextWordSuggestions = emptyList()) }
            }
            return
        }

        val textBefore = currentInputConnection?.getTextBeforeCursor(120, 0)?.toString()
        if (inScriptMode && extractTrailingBanglaWord(textBefore).isNotEmpty()) {
            if (state.nextWordSuggestions.isNotEmpty()) {
                uiState.update { it.copy(nextWordSuggestions = emptyList()) }
            }
            return
        }

        val (prev3, prev2, prev1) = extractPreviousWordsForPrediction(textBefore)
        val predictions = if (prev1.isEmpty()) {
            emptyList()
        } else {
            OffensiveWordFilter.filterSuggestions(
                typingEngine.predictNextWord(prev3, prev2, prev1, state.activeLanguage),
                preferences.isBlockOffensiveWordsEnabled()
            )
        }
        uiState.update { cur ->
            if (cur.nextWordSuggestions == predictions) cur
            else cur.copy(nextWordSuggestions = predictions)
        }
    }

    private fun handleShiftClick() {
        val now = System.currentTimeMillis()
        val nextShift = when (uiState.value.shiftMode) {
            ShiftMode.OFF -> ShiftMode.SINGLE
            ShiftMode.SINGLE -> if (now - lastShiftTapTimeMs <= DOUBLE_TAP_WINDOW_MS) {
                ShiftMode.CAPS_LOCK
            } else {
                ShiftMode.OFF
            }
            ShiftMode.CAPS_LOCK -> ShiftMode.OFF
        }
        lastShiftTapTimeMs = now
        uiState.update { it.copy(shiftMode = nextShift) }
    }

    private fun handleShiftLongPress() {
        val nextShift = if (uiState.value.shiftMode == ShiftMode.CAPS_LOCK) {
            ShiftMode.OFF
        } else {
            ShiftMode.CAPS_LOCK
        }
        uiState.update { it.copy(shiftMode = nextShift) }
    }

    private fun commitPhoneticBufferToIc() {
        val committed = phoneticBuffer.commitTopOrClear()
        voiceCoordinator.setTypingComposingActive(false)
        val ic = currentInputConnection
        if (ic != null) {
            recordImeEdit()
            if (!committed.isNullOrEmpty()) {
                ic.commitText(committed, 1)
                undoManager.recordMutation(ImeUndoManager.UndoKind.DIRECT_INSERT, "", committed)
                syncUndoRedoState()
            } else {
                ic.finishComposingText()
            }
        }
        composingLength = 0
        uiState.update {
            it.copy(
                rawPhoneticInput = "",
                shortcutSuggestions = emptyList(),
                typingSuggestions = emptyList()
            )
        }
        refreshNextWordPredictions()
    }

    private fun handleSpace() {
        if (uiState.value.mode == KeyboardMode.TYPING &&
            uiState.value.isCtrlArmed &&
            maybeDispatchCtrlChar(' ')
        ) {
            return
        }
        val now = System.currentTimeMillis()
        if (preferences.isDoubleSpacePunctuationEnabled() &&
            !phoneticBuffer.state().isActive &&
            (now - lastManualSpaceTapTimeMs) <= DOUBLE_SPACE_WINDOW_MS
        ) {
            val textBefore = currentInputConnection?.getTextBeforeCursor(4, 0)?.toString()
            if (canTriggerDoubleSpacePunctuation(textBefore)) {
                val punct = BikolpoLanguageRegistry.forCode(preferences.getLanguage()).primaryPeriod + " "
                applyManualKeyAndResetVoiceIfListening { ic ->
                    ic.deleteSurroundingText(1, 0)
                    ic.commitText(punct, 1)
                    undoManager.recordMutation(ImeUndoManager.UndoKind.REPLACE, " ", punct)
                    syncUndoRedoState()
                }
                lastManualSpaceTapTimeMs = 0L
                evaluateAutoCapitalization()
                return
            }
        }
        lastManualSpaceTapTimeMs = now
        commitDirectText(" ")
        evaluateAutoCapitalization()
    }

    private fun commitDirectText(text: String) {
        if (uiState.value.mode == KeyboardMode.TYPING &&
            uiState.value.isCtrlArmed &&
            text.length == 1 &&
            maybeDispatchCtrlChar(text[0])
        ) {
            return
        }
        applyManualKeyAndResetVoiceIfListening { ic ->
            val selected = ic.getSelectedText(0)?.toString().orEmpty()
            ic.commitText(text, 1)
            if (selected.isEmpty()) {
                undoManager.recordTypingInsert(text)
            } else {
                undoManager.recordMutation(ImeUndoManager.UndoKind.REPLACE, selected, text)
            }
            syncUndoRedoState()
        }
    }

    private fun handleBackspace() {
        if (uiState.value.mode == KeyboardMode.TYPING &&
            isPhoneticTypingActive(uiState.value) &&
            phoneticBuffer.state().isActive
        ) {
            val ic = currentInputConnection ?: return
            val next = phoneticBuffer.popChar()
            val directive = prepareForManualKey(
                becomesTypingComposing = next.isActive,
                isTypingCommit = !next.isActive
            )
            recordImeEdit()
            if (next.isActive) {
                val filtered = OffensiveWordFilter.filterSuggestions(
                    next.candidates,
                    preferences.isBlockOffensiveWordsEnabled()
                )
                val top = filtered.firstOrNull().orEmpty()
                if (top.isNotEmpty()) {
                    ic.setComposingText(top, 1)
                    composingLength = top.length
                } else {
                    ic.setComposingText("", 1)
                    composingLength = 0
                }
                uiState.update {
                    it.copy(
                        rawPhoneticInput = next.asciiBuffer,
                        typingSuggestions = filtered,
                        nextWordSuggestions = emptyList()
                    )
                }
            } else {
                ic.setComposingText("", 1)
                ic.finishComposingText()
                composingLength = 0
                uiState.update {
                    it.copy(
                        rawPhoneticInput = "",
                        shortcutSuggestions = emptyList(),
                        typingSuggestions = emptyList(),
                        emojiSuggestions = emptyList()
                    )
                }
                refreshNextWordPredictions()
            }
            if (directive.bumpedEpoch) {
                restartVoiceSegmentIfListening()
            }
            refreshShortcutSuggestions()
            refreshEmojiSuggestions()
            return
        }

        applyManualKeyAndResetVoiceIfListening { ic ->
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                val deleted = selected.toString()
                ic.commitText("", 1)
                undoManager.recordMutation(ImeUndoManager.UndoKind.DELETE, deleted, "")
                syncUndoRedoState()
            } else {
                val beforeText = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
                val deleteLen = computeSmartBackspaceCount(beforeText)
                val deleted = beforeText.takeLast(deleteLen.coerceAtMost(beforeText.length))
                ic.deleteSurroundingText(deleteLen, 0)
                if (deleted.isNotEmpty()) {
                    undoManager.recordMutation(ImeUndoManager.UndoKind.DELETE, deleted, "")
                    syncUndoRedoState()
                }
            }
        }
    }

    private fun handleActionKey() {
        applyManualKeyAndResetVoiceIfListening { ic ->
            val info = currentInputEditorInfo
            val effectiveAction = resolveEffectiveImeAction(info)
            val isMultiline = ((info?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

            if (effectiveAction != EditorInfo.IME_ACTION_NONE &&
                effectiveAction != EditorInfo.IME_ACTION_UNSPECIFIED
            ) {
                ic.performEditorAction(effectiveAction)
            } else if (isMultiline) {
                ic.commitText("\n", 1)
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
        }
    }

    private fun recordImeEdit() {
        lastImeEditAtMs = SystemClock.uptimeMillis()
    }

    private fun prepareForManualKey(
        becomesTypingComposing: Boolean,
        isTypingCommit: Boolean
    ): SimultaneousVoiceCoordinator.HandoverDirective {
        punctuationJob?.cancel()
        punctuationPauseTimerJob?.cancel()
        voiceSessionCommittedChars = 0
        val isVoiceLive = uiState.value.isListening || uiState.value.isPreparingVoice
        val directive = voiceCoordinator.onManualKeyPreDispatch(
            isVoiceActive = isVoiceLive,
            becomesTypingComposing = becomesTypingComposing,
            isTypingCommit = isTypingCommit
        )
        if (directive.finalizeVoicePartialBeforeKey) {
            recordImeEdit()
            currentInputConnection?.finishComposingText()
            composingLength = 0
        }
        return directive
    }

    private fun restartVoiceSegmentIfListening() {
        if (!uiState.value.isListening) return
        val listeningId = activeListeningId.get()
        val newGen = sessionGeneration.incrementAndGet()
        val lang = preferences.getLanguage()
        restartJob?.cancel()
        restartJob = serviceScope.launch {
            try {
                val packPath = voicePackManager.getPackFile(lang).absolutePath
                val detectorPath = voicePackManager.getDetectorFile().absolutePath
                if (listeningId == activeListeningId.get() && newGen == sessionGeneration.get()) {
                    voiceEngine.restartSession(lang, packPath, detectorPath, newGen)
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun applyManualKeyAndResetVoiceIfListening(applyKey: (InputConnection) -> Unit) {
        val ic = currentInputConnection ?: return
        val directive = prepareForManualKey(becomesTypingComposing = false, isTypingCommit = true)
        val activeLang = preferences.getLanguage()
        recordImeEdit()
        if (phoneticBuffer.state().isActive) {
            val committedBefore = getCommittedTextBeforeComposing(ic, 120)
            val rawAscii = phoneticBuffer.state().asciiBuffer
            val committed = phoneticBuffer.commitTopOrClear()
            if (!committed.isNullOrEmpty()) {
                val allowLearn = !isPersonalizedLearningBlocked(currentInputEditorInfo) &&
                    !(preferences.isBlockOffensiveWordsEnabled() && OffensiveWordFilter.isOffensive(committed))
                if (activeLang == BikolpoPreferences.LANG_UR && rawAscii.isNotEmpty() && allowLearn) {
                    typingEngine.recordUrduSelection(rawAscii, committed)
                }
                learnCommittedWordTransition(committedBefore, committed, activeLang)
                ic.commitText(committed, 1)
                undoManager.recordMutation(ImeUndoManager.UndoKind.DIRECT_INSERT, "", committed)
                syncUndoRedoState()
            } else {
                ic.finishComposingText()
            }
            uiState.update { it.copy(rawPhoneticInput = "", typingSuggestions = emptyList()) }
        } else {
            val textBefore = ic.getTextBeforeCursor(120, 0)?.toString().orEmpty()
            if (textBefore.isNotEmpty() &&
                !textBefore.last().isWhitespace() &&
                !isPersonalizedLearningBlocked(currentInputEditorInfo)
            ) {
                val words = splitSentenceWords(textBefore)
                if (words.size >= 2) {
                    val justFinished = words.last()
                    val prev1 = words[words.size - 2]
                    val prev2 = if (words.size >= 3) words[words.size - 3] else ""
                    val prev3 = if (words.size >= 4) words[words.size - 4] else ""
                    typingEngine.recordNextWord(prev3, prev2, prev1, justFinished, activeLang)
                }
            }
            ic.finishComposingText()
        }
        if (uiState.value.mode == KeyboardMode.VOICE) {
            suppressPickToFixUntilMs = SystemClock.uptimeMillis() + PICK_TO_FIX_SUPPRESS_MS
            pickToFixGen.incrementAndGet()
            uiState.update { it.copy(pickToFix = null, lastCorrectionUndo = null) }
        }
        composingLength = 0
        applyKey(ic)
        refreshPrecedingScriptChar()
        refreshBanglaScriptSuggestions()
        refreshShortcutSuggestions()
        refreshEmojiSuggestions()
        refreshEnglishSuggestions()
        refreshNextWordPredictions()
        evaluateAutoCapitalization()

        if (directive.bumpedEpoch || uiState.value.isListening) {
            restartVoiceSegmentIfListening()
        }
    }

    private fun refreshPickToFix() {
        val state = uiState.value
        if (!preferences.isPickToFixEnabled() ||
            state.mode != KeyboardMode.VOICE ||
            state.voiceSymbolLayer != SymbolLayer.ALPHA ||
            state.isListening ||
            state.isPreparingVoice
        ) {
            pickToFixGen.incrementAndGet()
            if (state.pickToFix != null) {
                uiState.update { it.copy(pickToFix = null) }
            }
            return
        }

        if (SystemClock.uptimeMillis() < suppressPickToFixUntilMs) {
            return
        }

        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(120, 0)?.toString()
        val after = ic.getTextAfterCursor(64, 0)?.toString()
        val selected = ic.getSelectedText(0)?.toString()
        val span = extractWordAtCursor(before, after, selected)
        if (span == null) {
            pickToFixGen.incrementAndGet()
            uiState.update { it.copy(pickToFix = null, lastCorrectionUndo = null) }
            return
        }

        val prefixBeforeWord = if (!span.isSelection && before != null) {
            val cut = (before.length - span.beforeCount).coerceAtLeast(0)
            before.substring(0, cut)
        } else {
            before.orEmpty()
        }
        val prevWords = splitSentenceWords(prefixBeforeWord)
        val prev1 = prevWords.lastOrNull().orEmpty()
        val prev2 = if (prevWords.size >= 2) prevWords[prevWords.size - 2] else ""
        val prev3 = if (prevWords.size >= 3) prevWords[prevWords.size - 3] else ""
        val activeLang = preferences.getLanguage()
        val blockOffensive = preferences.isBlockOffensiveWordsEnabled()
        val gen = pickToFixGen.incrementAndGet()

        serviceScope.launch(Dispatchers.Default) {
            val raw = typingEngine.suggestCorrections(
                word = span.word,
                prev3 = prev3,
                prev2 = prev2,
                prev1 = prev1,
                language = activeLang
            )
            val filtered = OffensiveWordFilter.filterSuggestions(raw, blockOffensive)
            withContext(Dispatchers.Main.immediate) {
                val latest = uiState.value
                if (gen == pickToFixGen.get() &&
                    preferences.isPickToFixEnabled() &&
                    latest.mode == KeyboardMode.VOICE &&
                    latest.voiceSymbolLayer == SymbolLayer.ALPHA &&
                    !latest.isListening &&
                    !latest.isPreparingVoice
                ) {
                    uiState.update {
                        it.copy(
                            lastCorrectionUndo = null,
                            pickToFix = PickToFixState(
                                originalWord = span.word,
                                beforeCount = span.beforeCount,
                                afterCount = span.afterCount,
                                isSelection = span.isSelection,
                                prev3 = prev3,
                                prev2 = prev2,
                                prev1 = prev1,
                                suggestions = filtered
                            )
                        )
                    }
                }
            }
        }
    }

    private fun handlePickToFixReplace(replacement: String) {
        val current = uiState.value.pickToFix ?: return
        val ic = currentInputConnection ?: return
        if (replacement.isEmpty()) return

        pickToFixGen.incrementAndGet()
        suppressPickToFixUntilMs = SystemClock.uptimeMillis() + PICK_TO_FIX_SUPPRESS_MS
        if (uiState.value.isListening || uiState.value.isPreparingVoice) {
            voiceCoordinator.bumpEpoch()
        }
        punctuationJob?.cancel()
        punctuationPauseTimerJob?.cancel()

        val originalWord = current.originalWord
        ic.beginBatchEdit()
        try {
            if (current.isSelection) {
                ic.commitText(replacement, 1)
            } else {
                ic.deleteSurroundingText(current.beforeCount, current.afterCount)
                ic.commitText(replacement, 1)
            }
        } finally {
            ic.endBatchEdit()
        }
        undoManager.recordMutation(
            kind = ImeUndoManager.UndoKind.PICK_TO_FIX,
            deletedText = originalWord,
            insertedText = replacement
        )
        syncUndoRedoState()

        if (!isPersonalizedLearningBlocked(currentInputEditorInfo) &&
            !OffensiveWordFilter.isOffensive(replacement)
        ) {
            val learnLang = preferences.getLanguage()
            serviceScope.launch(Dispatchers.Default) {
                typingEngine.learnCorrection(
                    originalWord = current.originalWord,
                    chosenWord = replacement,
                    prev3 = current.prev3,
                    prev2 = current.prev2,
                    prev1 = current.prev1,
                    language = learnLang
                )
            }
        }

        uiState.update {
            it.copy(
                pickToFix = null,
                lastCorrectionUndo = LastCorrectionUndo(
                    originalWord = current.originalWord,
                    replacementWord = replacement
                )
            )
        }
    }

    private fun handleUndoLastCorrection() {
        val undo = uiState.value.lastCorrectionUndo ?: return
        val ic = currentInputConnection ?: return

        pickToFixGen.incrementAndGet()
        suppressPickToFixUntilMs = SystemClock.uptimeMillis() + PICK_TO_FIX_SUPPRESS_MS

        val before = ic.getTextBeforeCursor(undo.replacementWord.length + 2, 0)?.toString().orEmpty()
        if (before.endsWith(undo.replacementWord)) {
            ic.beginBatchEdit()
            try {
                ic.deleteSurroundingText(undo.replacementWord.length, 0)
                ic.commitText(undo.originalWord, 1)
            } finally {
                ic.endBatchEdit()
            }
            undoManager.recordMutation(
                kind = ImeUndoManager.UndoKind.PICK_TO_FIX,
                deletedText = undo.replacementWord,
                insertedText = undo.originalWord
            )
            syncUndoRedoState()
        }
        uiState.update { it.copy(lastCorrectionUndo = null, pickToFix = null) }
    }

    private fun handlePickToFixDelete() {
        val current = uiState.value.pickToFix ?: return
        val ic = currentInputConnection ?: return

        pickToFixGen.incrementAndGet()
        suppressPickToFixUntilMs = SystemClock.uptimeMillis() + PICK_TO_FIX_SUPPRESS_MS
        if (uiState.value.isListening || uiState.value.isPreparingVoice) {
            voiceCoordinator.bumpEpoch()
        }
        punctuationJob?.cancel()
        punctuationPauseTimerJob?.cancel()

        var deletedForUndo = ""
        ic.beginBatchEdit()
        try {
            if (current.isSelection) {
                deletedForUndo = ic.getSelectedText(0)?.toString().orEmpty()
                ic.commitText("", 1)
            } else {
                val beforeAll = ic.getTextBeforeCursor(current.beforeCount + 1, 0)?.toString().orEmpty()
                val afterAll = ic.getTextAfterCursor(current.afterCount + 1, 0)?.toString().orEmpty()
                val charBeforeWord = if (beforeAll.length > current.beforeCount) {
                    beforeAll[beforeAll.length - current.beforeCount - 1]
                } else {
                    null
                }
                val charAfterWord = if (afterAll.length > current.afterCount) {
                    afterAll[current.afterCount]
                } else {
                    null
                }
                val extraBefore = if (charBeforeWord == ' ' &&
                    (charAfterWord == null || charAfterWord == ' ' || charAfterWord in OUTER_PUNCTUATION_CHARS)
                ) {
                    1
                } else {
                    0
                }
                val extraAfter = if (extraBefore == 0 &&
                    (charBeforeWord == null || charBeforeWord == '\n') &&
                    charAfterWord == ' '
                ) {
                    1
                } else {
                    0
                }
                val delBeforeCount = current.beforeCount + extraBefore
                val delAfterCount = current.afterCount + extraAfter
                val exactBefore = if (delBeforeCount > 0) {
                    ic.getTextBeforeCursor(delBeforeCount, 0)?.toString().orEmpty()
                } else {
                    ""
                }
                val exactAfter = if (delAfterCount > 0) {
                    ic.getTextAfterCursor(delAfterCount, 0)?.toString().orEmpty()
                } else {
                    ""
                }
                deletedForUndo = exactBefore + exactAfter
                ic.deleteSurroundingText(delBeforeCount, delAfterCount)
            }
        } finally {
            ic.endBatchEdit()
        }
        if (deletedForUndo.isNotEmpty()) {
            undoManager.recordMutation(
                kind = ImeUndoManager.UndoKind.DELETE,
                deletedText = deletedForUndo,
                insertedText = ""
            )
            syncUndoRedoState()
        }
        uiState.update { it.copy(pickToFix = null, lastCorrectionUndo = null) }
    }

    private fun handlePickToFixType() {
        val current = uiState.value.pickToFix ?: return
        pickToFixGen.incrementAndGet()
        if (uiState.value.isListening || uiState.value.isPreparingVoice) {
            voiceCoordinator.bumpEpoch()
        }
        punctuationJob?.cancel()
        punctuationPauseTimerJob?.cancel()

        val wordHasBangla = current.originalWord.any { isBanglaWordChar(it) }
        val wordHasAsciiLetter = current.originalWord.any { it in 'a'..'z' || it in 'A'..'Z' }
        val wordHasArabicOrUrdu = current.originalWord.any { isArabicOrUrduWordChar(it) }
        val wordHasDevanagari = current.originalWord.any { isDevanagariWordChar(it) }
        val enabled = preferences.getEnabledLanguages()
        val candidateLang = when {
            wordHasBangla && BikolpoPreferences.LANG_BN in enabled -> BikolpoPreferences.LANG_BN
            wordHasArabicOrUrdu -> {
                val cur = preferences.getLanguage()
                if (cur == BikolpoPreferences.LANG_AR || cur == BikolpoPreferences.LANG_UR) {
                    cur
                } else {
                    enabled.firstOrNull {
                        it == BikolpoPreferences.LANG_AR || it == BikolpoPreferences.LANG_UR
                    } ?: cur
                }
            }
            wordHasDevanagari && BikolpoPreferences.LANG_HI in enabled -> BikolpoPreferences.LANG_HI
            wordHasAsciiLetter && BikolpoPreferences.LANG_EN in enabled -> BikolpoPreferences.LANG_EN
            else -> preferences.getLanguage()
        }
        val targetLang = candidateLang
        if (preferences.getLanguage() != targetLang) {
            preferences.setLanguage(targetLang)
        }
        phoneticBuffer.setLanguage(targetLang)

        val precedingTail = readPrecedingTail()
        uiState.update {
            it.copy(
                mode = KeyboardMode.TYPING,
                voiceSymbolLayer = SymbolLayer.ALPHA,
                symbolLayer = SymbolLayer.ALPHA,
                activeLanguage = targetLang,
                isPackReady = voicePackManager.isReady(targetLang),
                shiftMode = ShiftMode.OFF,
                precedingScriptChar = precedingTail.lastOrNull(),
                precedingArabicTail = precedingTail,
                pickToFix = null,
                lastCorrectionUndo = null,
                statusError = null
            )
        }
        refreshBanglaScriptSuggestions()
        refreshShortcutSuggestions()
        refreshEmojiSuggestions()
        refreshNextWordPredictions()
        evaluateAutoCapitalization()
    }

    private fun handleToggleCtrl() {
        uiState.update { it.copy(isCtrlArmed = !it.isCtrlArmed) }
    }

    private fun handleTerminalDirectKey(key: TerminalDirectKey) {
        val ic = currentInputConnection ?: return
        if (phoneticBuffer.state().isActive) {
            commitPhoneticBufferToIc()
        }
        val (down, up) = TerminalKeyMapper.createDirectKeyEventPair(key, SystemClock.uptimeMillis())
        ic.sendKeyEvent(down)
        ic.sendKeyEvent(up)
        if (uiState.value.isCtrlArmed) {
            uiState.update { it.copy(isCtrlArmed = false) }
        }
    }

    private fun maybeDispatchCtrlChar(ch: Char): Boolean {
        val ic = currentInputConnection ?: return false
        val keyCode = TerminalKeyMapper.resolveCtrlKeyCode(ch) ?: return false
        if (phoneticBuffer.state().isActive) {
            commitPhoneticBufferToIc()
        }
        ic.finishComposingText()
        composingLength = 0
        val (down, up) = TerminalKeyMapper.createCtrlKeyEventPair(keyCode, SystemClock.uptimeMillis())
        ic.sendKeyEvent(down)
        ic.sendKeyEvent(up)
        uiState.update {
            it.copy(
                isCtrlArmed = false,
                shiftMode = if (it.shiftMode == ShiftMode.SINGLE) ShiftMode.OFF else it.shiftMode
            )
        }
        return true
    }

    private fun handleToggleClipboard() {
        if (!preferences.isClipboardHistoryEnabled()) return
        val nextOpen = !uiState.value.isClipboardOpen
        if (nextOpen) {
            captureCurrentPrimaryClipIfNew()
            refreshClipboardItemsAsync(preferences.isClipboardAutoExpireEnabled())
        }
        uiState.update {
            it.copy(
                isClipboardOpen = nextOpen,
                isEmojiPanelOpen = if (nextOpen) false else it.isEmojiPanelOpen,
                hasFreshClipboardDot = if (nextOpen) false else it.hasFreshClipboardDot,
                clipboardNotice = null,
                isCtrlArmed = false
            )
        }
    }

    private fun handleCloseClipboard() {
        uiState.update { it.copy(isClipboardOpen = false, clipboardNotice = null) }
    }

    private fun handleClipboardPasteItem(item: ClipboardItem) {
        val ic = currentInputConnection ?: return
        if (uiState.value.quickPasteItem?.id == item.id) {
            quickPasteTimeoutJob?.cancel()
            uiState.update { it.copy(quickPasteItem = null) }
        }
        uiState.update { it.copy(hasFreshClipboardDot = false) }

        if (item.type == ClipType.IMAGE) {
            val file = clipboardStore.resolveImageFile(item)
            if (file == null || !file.exists()) {
                refreshClipboardItemsAsync(preferences.isClipboardAutoExpireEnabled())
                showClipboardNotice("Image is no longer available")
                return
            }
            val mime = item.mimeType ?: "image/jpeg"
            val editorInfo = currentInputEditorInfo
            val acceptedMimes = if (editorInfo != null) {
                EditorInfoCompat.getContentMimeTypes(editorInfo)
            } else {
                emptyArray()
            }
            val supported = acceptedMimes.any { pattern ->
                ClipDescription.compareMimeTypes(mime, pattern)
            }
            if (!supported || editorInfo == null) {
                showClipboardNotice("This text box doesn't support images")
                return
            }
            val committed = try {
                val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
                val infoCompat = InputContentInfoCompat(
                    uri,
                    ClipDescription("Copied image", arrayOf(mime)),
                    null
                )
                InputConnectionCompat.commitContent(
                    ic,
                    editorInfo,
                    infoCompat,
                    InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                    null
                )
            } catch (_: Exception) {
                false
            }
            if (!committed) {
                showClipboardNotice("This text box doesn't support images")
            }
            return
        }

        applyManualKeyAndResetVoiceIfListening { targetIc ->
            val selected = targetIc.getSelectedText(0)?.toString().orEmpty()
            targetIc.commitText(item.text, 1)
            undoManager.recordMutation(
                kind = ImeUndoManager.UndoKind.CLIPBOARD_PASTE,
                deletedText = selected,
                insertedText = item.text
            )
            syncUndoRedoState()
        }
    }

    private fun handleUndo() {
        executeUndoRedo(isRedo = false)
    }

    private fun handleRedo() {
        executeUndoRedo(isRedo = true)
    }

    private fun executeUndoRedo(isRedo: Boolean) {
        val ic = currentInputConnection ?: return
        if (phoneticBuffer.state().isActive) {
            commitPhoneticBufferToIc()
        }
        if (uiState.value.isListening || uiState.value.isPreparingVoice) {
            voiceCoordinator.bumpEpoch()
        }
        punctuationJob?.cancel()
        punctuationPauseTimerJob?.cancel()
        voiceSessionCommittedChars = 0

        if (composingLength > 0) {
            recordImeEdit()
            ic.setComposingText("", 1)
            composingLength = 0
        }
        val expectedSuffixLen = if (isRedo) {
            undoManager.peekRedoExpectedSuffixLength()
        } else {
            undoManager.peekUndoExpectedSuffixLength()
        }
        val maxNeed = (expectedSuffixLen + 16).coerceAtLeast(32)
        val beforeCursor = ic.getTextBeforeCursor(maxNeed, 0)?.toString().orEmpty()
        val plan = if (isRedo) undoManager.planRedo(beforeCursor) else undoManager.planUndo(beforeCursor)
        syncUndoRedoState()
        if (plan == null) return

        recordImeEdit()
        ic.beginBatchEdit()
        try {
            ic.finishComposingText()
            if (plan.deleteBefore > 0) {
                ic.deleteSurroundingText(plan.deleteBefore, 0)
            }
            if (plan.commitText.isNotEmpty()) {
                ic.commitText(plan.commitText, 1)
            }
        } finally {
            ic.endBatchEdit()
        }
        refreshAfterUndoRedo()
    }

    private fun refreshAfterUndoRedo() {
        if (uiState.value.mode == KeyboardMode.VOICE) {
            suppressPickToFixUntilMs = SystemClock.uptimeMillis() + PICK_TO_FIX_SUPPRESS_MS
            pickToFixGen.incrementAndGet()
            uiState.update { it.copy(pickToFix = null, lastCorrectionUndo = null) }
        }
        refreshPrecedingScriptChar()
        refreshBanglaScriptSuggestions()
        refreshShortcutSuggestions()
        refreshEmojiSuggestions()
        refreshEnglishSuggestions()
        refreshNextWordPredictions()
        evaluateAutoCapitalization()
        if (uiState.value.isListening) {
            restartVoiceSegmentIfListening()
        }
    }

    private fun syncUndoRedoState() {
        uiState.update { cur ->
            if (cur.canUndo == undoManager.canUndo && cur.canRedo == undoManager.canRedo) {
                cur
            } else {
                cur.copy(canUndo = undoManager.canUndo, canRedo = undoManager.canRedo)
            }
        }
    }

    private fun handleClipboardTogglePin(item: ClipboardItem) {
        val autoExpire = preferences.isClipboardAutoExpireEnabled()
        serviceScope.launch(Dispatchers.IO) {
            val updated = clipboardStore.togglePin(item.id, autoExpire)
            withContext(Dispatchers.Main.immediate) {
                uiState.update { it.copy(clipboardItems = updated) }
            }
        }
    }

    private fun handleClipboardDeleteItem(item: ClipboardItem) {
        serviceScope.launch(Dispatchers.IO) {
            val updated = clipboardStore.deleteItem(item.id)
            withContext(Dispatchers.Main.immediate) {
                uiState.update { cur ->
                    cur.copy(
                        clipboardItems = updated,
                        quickPasteItem = if (cur.quickPasteItem?.id == item.id) null else cur.quickPasteItem
                    )
                }
            }
        }
    }

    private fun handleClipboardClearRecent() {
        serviceScope.launch(Dispatchers.IO) {
            val updated = clipboardStore.clearRecent()
            withContext(Dispatchers.Main.immediate) {
                uiState.update { cur ->
                    cur.copy(
                        clipboardItems = updated,
                        quickPasteItem = if (cur.quickPasteItem?.isPinned == true) cur.quickPasteItem else null
                    )
                }
            }
        }
    }

    private fun showClipboardNotice(message: String) {
        clipboardNoticeJob?.cancel()
        uiState.update { it.copy(clipboardNotice = message) }
        clipboardNoticeJob = serviceScope.launch {
            delay(2_500L)
            uiState.update { it.copy(clipboardNotice = null) }
        }
    }

    private fun syncClipboardEpoch(epoch: Long) {
        if (epoch > lastHandledClipboardEpoch) {
            lastHandledClipboardEpoch = epoch
            serviceScope.launch(Dispatchers.IO) {
                val reloaded = clipboardStore.reloadFromDisk(preferences.isClipboardAutoExpireEnabled())
                withContext(Dispatchers.Main.immediate) {
                    uiState.update { cur ->
                        cur.copy(
                            clipboardItems = reloaded,
                            quickPasteItem = if (reloaded.any { it.id == cur.quickPasteItem?.id }) {
                                cur.quickPasteItem
                            } else {
                                null
                            }
                        )
                    }
                }
            }
        }
    }

    private fun refreshClipboardItemsAsync(autoExpire: Boolean) {
        serviceScope.launch(Dispatchers.IO) {
            val items = clipboardStore.getItems(autoExpire)
            withContext(Dispatchers.Main.immediate) {
                uiState.update { it.copy(clipboardItems = items) }
            }
        }
    }

    private fun handlePrimaryClipChanged() {
        captureCurrentPrimaryClipIfNew()
    }

    private fun captureCurrentPrimaryClipIfNew() {
        if (!preferences.isClipboardHistoryEnabled()) return
        val clip = try {
            clipboardManager.primaryClip
        } catch (_: Exception) {
            null
        } ?: return
        if (clip.itemCount <= 0) return
        if (ClipboardHistoryStore.isSensitiveClip(clip.description, Build.VERSION.SDK_INT)) {
            return
        }

        val clipItem = clip.getItemAt(0)
        val desc = clip.description
        val itemUri = clipItem.uri
        val hasImageMime = desc.hasMimeType("image/*") ||
            (itemUri != null && contentResolver.getType(itemUri)?.startsWith("image/") == true)

        if (hasImageMime && itemUri != null && preferences.isClipboardImagesEnabled()) {
            val mime = desc.getMimeType(0)?.takeIf { it.startsWith("image/") }
                ?: contentResolver.getType(itemUri)
                ?: "image/jpeg"
            val signature = "img:$itemUri"
            if (signature == lastCapturedClipSignature) return
            lastCapturedClipSignature = signature

            val autoExpire = preferences.isClipboardAutoExpireEnabled()
            serviceScope.launch(Dispatchers.IO) {
                val added = clipboardStore.saveImageFromUri(
                    contentResolver = contentResolver,
                    uri = itemUri,
                    rawMimeType = mime,
                    autoExpireEnabled = autoExpire
                )
                val updated = clipboardStore.getItems(autoExpire)
                withContext(Dispatchers.Main.immediate) {
                    if (added != null) {
                        uiState.update {
                            it.copy(
                                clipboardItems = updated,
                                hasFreshClipboardDot = !it.isClipboardOpen
                            )
                        }
                    }
                }
            }
            return
        }

        val rawText = clipItem.text?.toString()
            ?: clipItem.coerceToText(this)?.toString()
            ?: return
        if (rawText.isBlank()) return
        val signature = "txt:${rawText.hashCode()}:${rawText.length}"
        if (signature == lastCapturedClipSignature) return
        lastCapturedClipSignature = signature

        val autoExpire = preferences.isClipboardAutoExpireEnabled()
        serviceScope.launch(Dispatchers.IO) {
            val added = clipboardStore.addTextClip(rawText, autoExpire)
            val updated = clipboardStore.getItems(autoExpire)
            withContext(Dispatchers.Main.immediate) {
                if (added != null) {
                    scheduleQuickPasteChip(added)
                    uiState.update {
                        it.copy(
                            clipboardItems = updated,
                            hasFreshClipboardDot = !it.isClipboardOpen
                        )
                    }
                }
            }
        }
    }

    private fun scheduleQuickPasteChip(item: ClipboardItem) {
        quickPasteTimeoutJob?.cancel()
        uiState.update { it.copy(quickPasteItem = item) }
        quickPasteTimeoutJob = serviceScope.launch {
            delay(QUICK_PASTE_WINDOW_MS)
            uiState.update { cur ->
                if (cur.quickPasteItem?.id == item.id) cur.copy(quickPasteItem = null) else cur
            }
        }
    }

    private fun handlePickToFixDismiss() {
        pickToFixGen.incrementAndGet()
        uiState.update { it.copy(pickToFix = null) }
    }

    private fun scheduleIdleVoiceUnload() {
        idleUnloadJob?.cancel()
        idleUnloadJob = serviceScope.launch {
            delay(IDLE_UNLOAD_TIMEOUT_MS)
            if (!uiState.value.isListening && !uiState.value.isPreparingVoice) {
                voiceEngine.unload()
            }
        }
    }

    private fun scheduleIdlePunctuationUnload() {
        punctuationIdleUnloadJob?.cancel()
        punctuationIdleUnloadJob = serviceScope.launch {
            delay(AutoPunctuationEngine.IDLE_UNLOAD_TIMEOUT_MS)
            if (!uiState.value.isListening && !uiState.value.isPreparingVoice) {
                autoPunctuationEngine.unload()
            }
        }
    }

    private fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val IDLE_UNLOAD_TIMEOUT_MS = 60_000L
        private const val AUTO_PUNCT_WINDOW_CHARS = 450
        private const val AUTO_PUNCT_WINDOW_WORDS = 55
        private const val AUTO_PUNCT_PAUSE_END_MS = 1_800L
        private const val DOUBLE_TAP_WINDOW_MS = 350L
        private const val DOUBLE_SPACE_WINDOW_MS = 350L
        private const val EXTERNAL_CURSOR_WINDOW_MS = 140L
        private const val PICK_TO_FIX_SUPPRESS_MS = 300L
        private const val QUICK_PASTE_WINDOW_MS = 60_000L
        private const val IME_NAV_BAR_MIN_DP = 48f
        private val OPENING_CHARS = charArrayOf('(', '[', '{', '"', '\'', '“', '‘', '«', '-')
        private val DOUBLE_SPACE_BLOCKED_PREV_CHARS = charArrayOf('.', '?', '!', '।', '॥', ',', ';', ':')

        fun isAutoCapitalizationBlockedField(info: EditorInfo?): Boolean {
            if (info == null) return false
            return isAutoCapitalizationBlockedField(info.inputType)
        }

        fun isAutoCapitalizationBlockedField(inputType: Int): Boolean {
            val inputClass = inputType and InputType.TYPE_MASK_CLASS
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            if (inputClass == InputType.TYPE_CLASS_TEXT) {
                return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_URI ||
                    variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            }
            return inputClass == InputType.TYPE_CLASS_NUMBER &&
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }

        fun shouldAutoCapitalize(
            enabled: Boolean,
            activeLanguage: String,
            mode: KeyboardMode,
            symbolLayer: SymbolLayer,
            info: EditorInfo?,
            textBeforeCursor: String?
        ): Boolean = shouldAutoCapitalize(
            enabled = enabled,
            activeLanguage = activeLanguage,
            mode = mode,
            symbolLayer = symbolLayer,
            inputType = info?.inputType ?: 0,
            textBeforeCursor = textBeforeCursor
        )

        fun shouldAutoCapitalize(
            enabled: Boolean,
            activeLanguage: String,
            mode: KeyboardMode,
            symbolLayer: SymbolLayer,
            inputType: Int,
            textBeforeCursor: String?
        ): Boolean {
            if (!enabled) return false
            // Never auto-shift in Bangla mode (Phonetic uses uppercase ASCII for ট/ড/ণ/ষ/ও).
            if (activeLanguage != BikolpoPreferences.LANG_EN) return false
            if (mode != KeyboardMode.TYPING || symbolLayer != SymbolLayer.ALPHA) return false
            if (isAutoCapitalizationBlockedField(inputType)) return false

            if (textBeforeCursor.isNullOrEmpty()) return true
            if (textBeforeCursor.last() == '\n') return true
            if (!textBeforeCursor.last().isWhitespace()) return false
            val withoutSpaces = textBeforeCursor.trimEnd { it == ' ' || it == '\t' || it == '\u00A0' }
            if (withoutSpaces.isEmpty()) return true
            val prev = withoutSpaces.last()
            return prev == '.' || prev == '?' || prev == '!'
        }

        fun canTriggerDoubleSpacePunctuation(textBeforeCursor: String?): Boolean {
            if (textBeforeCursor.isNullOrEmpty() || textBeforeCursor.length < 2) return false
            if (textBeforeCursor.last() != ' ') return false
            val prev = textBeforeCursor[textBeforeCursor.length - 2]
            if (prev.isWhitespace()) return false
            return prev !in DOUBLE_SPACE_BLOCKED_PREV_CHARS
        }

        fun resolveEffectiveImeAction(info: EditorInfo?): Int {
            if (info == null) return EditorInfo.IME_ACTION_UNSPECIFIED
            return resolveEffectiveImeAction(info.imeOptions, info.inputType)
        }

        fun resolveEffectiveImeAction(imeOptions: Int, inputType: Int): Int {
            val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
            val isMultiline = (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
            val maskedAction = imeOptions and EditorInfo.IME_MASK_ACTION

            if (noEnterAction) return EditorInfo.IME_ACTION_NONE
            if (isMultiline && (
                    maskedAction == EditorInfo.IME_ACTION_NONE ||
                        maskedAction == EditorInfo.IME_ACTION_UNSPECIFIED ||
                        maskedAction == EditorInfo.IME_ACTION_DONE
                    )
            ) {
                return EditorInfo.IME_ACTION_NONE
            }
            return maskedAction
        }

        fun needsLeadingSpace(committedBefore: String?, joinFirst: Boolean = false): Boolean {
            if (joinFirst || committedBefore.isNullOrEmpty()) return false
            val last = committedBefore.last()
            if (last.isWhitespace() || last == '\u00A0') return false
            return last !in OPENING_CHARS
        }

        fun formatWithLeadingSpace(
            committedBefore: String?,
            incomingText: String,
            joinFirst: Boolean = false
        ): String {
            val trimmed = incomingText.trimStart()
            if (trimmed.isEmpty()) return ""
            return if (needsLeadingSpace(committedBefore, joinFirst)) " $trimmed" else trimmed
        }

        fun isBanglaWordChar(ch: Char): Boolean =
            ch in '\u0981'..'\u09DF' || ch in '\u09E0'..'\u09E3' || ch == '\u200C'

        fun extractTrailingBanglaWord(textBeforeCursor: String?): String {
            if (textBeforeCursor.isNullOrEmpty()) return ""
            var start = textBeforeCursor.length
            while (start > 0 && isBanglaWordChar(textBeforeCursor[start - 1])) {
                start--
            }
            return if (start == textBeforeCursor.length) "" else textBeforeCursor.substring(start)
        }

        fun extractTrailingNonWhitespaceToken(
            textBeforeCursor: String?,
            maxLen: Int = 32
        ): String {
            if (textBeforeCursor.isNullOrEmpty()) return ""
            var start = textBeforeCursor.length
            val minIdx = (textBeforeCursor.length - maxLen).coerceAtLeast(0)
            while (start > minIdx && !textBeforeCursor[start - 1].isWhitespace()) {
                start--
            }
            return if (start == textBeforeCursor.length) "" else textBeforeCursor.substring(start)
        }

        private val SENTENCE_BREAK_CHARS = charArrayOf('.', '?', '!', '।', '॥', '\n', '\r', ';', '۔', '؟')
        private val OUTER_PUNCTUATION_CHARS = charArrayOf(
            '.', ',', '?', '!', '।', '॥', ';', ':', '"', '\'', '(', ')', '[', ']', '{', '}',
            '“', '”', '‘', '’', '«', '»', '—', '–', '-', '/', '\\', '۔', '؟', '،', '؛'
        )

        fun isPersonalizedLearningBlocked(info: EditorInfo?): Boolean {
            if (info == null) return false
            return isPersonalizedLearningBlocked(info.imeOptions, info.inputType)
        }

        fun isPersonalizedLearningBlocked(imeOptions: Int, inputType: Int): Boolean {
            if ((imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) return true
            val inputClass = inputType and InputType.TYPE_MASK_CLASS
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            if (inputClass == InputType.TYPE_CLASS_TEXT && (
                    variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                    )
            ) {
                return true
            }
            return inputClass == InputType.TYPE_CLASS_NUMBER &&
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }

        fun shouldShowEnglishSuggestions(
            wordSuggestionsEnabled: Boolean,
            activeLanguage: String,
            mode: KeyboardMode,
            symbolLayer: SymbolLayer,
            imeOptions: Int,
            inputType: Int
        ): Boolean {
            if (!wordSuggestionsEnabled) return false
            if (activeLanguage != BikolpoPreferences.LANG_EN) return false
            if (mode != KeyboardMode.TYPING || symbolLayer != SymbolLayer.ALPHA) return false
            if (isPersonalizedLearningBlocked(imeOptions, inputType)) return false
            if (isAutoCapitalizationBlockedField(inputType)) return false
            return (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0
        }

        data class EnglishWordReplacementPlan(
            val deleteBefore: Int,
            val deleteAfter: Int,
            val commitText: String,
            val committedBefore: String
        )

        fun planEnglishWordReplacement(
            beforeCursor: String?,
            afterCursor: String?,
            selectedText: String?,
            chosenWord: String
        ): EnglishWordReplacementPlan {
            val span = extractWordAtCursor(beforeCursor, afterCursor, selectedText)
            if (span != null && !span.isSelection) {
                val before = beforeCursor.orEmpty()
                val afterTail = afterCursor.orEmpty().drop(span.afterCount)
                val commit = if (afterTail.startsWith(" ")) chosenWord else "$chosenWord "
                val committedBefore = before.dropLast(span.beforeCount.coerceAtMost(before.length))
                return EnglishWordReplacementPlan(
                    deleteBefore = span.beforeCount,
                    deleteAfter = span.afterCount,
                    commitText = commit,
                    committedBefore = committedBefore
                )
            }
            if (span != null && span.isSelection) {
                val afterTail = afterCursor.orEmpty()
                val commit = if (afterTail.startsWith(" ")) chosenWord else "$chosenWord "
                return EnglishWordReplacementPlan(
                    deleteBefore = 0,
                    deleteAfter = 0,
                    commitText = commit,
                    committedBefore = beforeCursor.orEmpty()
                )
            }
            val commit = if (needsLeadingSpace(beforeCursor)) " $chosenWord " else "$chosenWord "
            return EnglishWordReplacementPlan(
                deleteBefore = 0,
                deleteAfter = 0,
                commitText = commit,
                committedBefore = beforeCursor.orEmpty()
            )
        }

        fun isAnyScriptDigit(ch: Char): Boolean =
            ch.isDigit() ||
                ch in '\u09E6'..'\u09EF' ||
                ch in '\u0660'..'\u0669' ||
                ch in '\u06F0'..'\u06F9' ||
                ch in '\u0966'..'\u096F'

        fun splitSentenceWords(text: String?): List<String> {
            if (text.isNullOrBlank()) return emptyList()
            val lastBreak = text.lastIndexOfAny(SENTENCE_BREAK_CHARS)
            val slice = if (lastBreak >= 0) text.substring(lastBreak + 1) else text
            if (slice.isBlank()) return emptyList()
            return slice.trim()
                .split(Regex("\\s+"))
                .map { it.trim(*OUTER_PUNCTUATION_CHARS) }
                .filter { token ->
                    token.isNotEmpty() && !token.all(::isAnyScriptDigit)
                }
        }

        fun extractPreviousWordsForPrediction(
            textBeforeCursor: String?
        ): Triple<String, String, String> {
            if (textBeforeCursor.isNullOrEmpty() || !textBeforeCursor.last().isWhitespace()) {
                return Triple("", "", "")
            }
            val trimmed = textBeforeCursor.trimEnd { it == ' ' || it == '\t' || it == '\u00A0' }
            if (trimmed.isEmpty() || trimmed.last() in SENTENCE_BREAK_CHARS) {
                return Triple("", "", "")
            }
            val words = splitSentenceWords(trimmed)
            return when (words.size) {
                0 -> Triple("", "", "")
                1 -> Triple("", "", words[0])
                2 -> Triple("", words[0], words[1])
                else -> Triple(words[words.size - 3], words[words.size - 2], words[words.size - 1])
            }
        }

        data class ExtractedWordSpan(
            val word: String,
            val beforeCount: Int,
            val afterCount: Int,
            val isSelection: Boolean = false
        )

        fun isSingleUnitCombiningMark(ch: Char): Boolean =
            ch in '\u064B'..'\u065F' || // Arabic harakat & combining marks
                ch == '\u0670' || // Arabic superscript alef
                ch in '\u06D6'..'\u06ED' || // Quranic/Arabic annotation marks
                ch in '\u0981'..'\u0983' || // Bangla signs
                ch == '\u09BC' || // Bangla nukta
                ch in '\u09BE'..'\u09CD' || // Bangla matras & hasanta
                ch == '\u09D7' ||
                ch in '\u09E2'..'\u09E3' ||
                ch in '\u0900'..'\u0903' || // Devanagari signs
                ch in '\u093A'..'\u094F' || // Devanagari matras & halant
                ch in '\u0951'..'\u0957' ||
                ch in '\u0962'..'\u0963'

        private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

        private fun isEmojiGraphemeExtender(cp: Int): Boolean =
            cp == 0xFE0E ||
                cp == 0xFE0F ||
                cp == 0x20E3 ||
                cp in 0x1F3FB..0x1F3FF ||
                cp in 0xE0020..0xE007F

        fun computeSmartBackspaceCount(textBeforeCursor: String?): Int {
            if (textBeforeCursor.isNullOrEmpty()) return 1
            val last = textBeforeCursor.last()
            if (isSingleUnitCombiningMark(last)) {
                return 1
            }

            val len = textBeforeCursor.length
            val lastCp = Character.codePointBefore(textBeforeCursor, len)
            if (isRegionalIndicator(lastCp)) {
                var idx = len
                var riCount = 0
                while (idx > 0) {
                    val cp = Character.codePointBefore(textBeforeCursor, idx)
                    if (!isRegionalIndicator(cp)) break
                    riCount++
                    idx -= Character.charCount(cp)
                }
                val pairCount = if (riCount % 2 == 0) 2 else 1
                var deleteLen = 0
                var pos = len
                repeat(pairCount) {
                    val cp = Character.codePointBefore(textBeforeCursor, pos)
                    val charCount = Character.charCount(cp)
                    deleteLen += charCount
                    pos -= charCount
                }
                return deleteLen.coerceAtLeast(1)
            }

            // Walk backward across ZWJ (U+200D), skin tones, variation selectors, and keycaps.
            var pos = len
            var sawEmojiCluster = false
            while (pos > 0) {
                var cp = Character.codePointBefore(textBeforeCursor, pos)
                pos -= Character.charCount(cp)
                while (pos > 0 && isEmojiGraphemeExtender(cp)) {
                    sawEmojiCluster = true
                    cp = Character.codePointBefore(textBeforeCursor, pos)
                    pos -= Character.charCount(cp)
                }
                if (pos > 0 && Character.codePointBefore(textBeforeCursor, pos) == 0x200D) {
                    sawEmojiCluster = true
                    pos -= 1 // consume ZWJ U+200D and continue to preceding joined glyph
                    continue
                }
                break
            }
            val emojiDeleteLen = len - pos
            if (sawEmojiCluster || emojiDeleteLen > 1) {
                return emojiDeleteLen.coerceAtLeast(1)
            }

            val iterator = BreakIterator.getCharacterInstance()
            iterator.setText(textBeforeCursor)
            val end = iterator.last()
            val start = iterator.previous()
            if (end != BreakIterator.DONE && start != BreakIterator.DONE) {
                return (end - start).coerceAtLeast(1)
            }
            return 1
        }

        fun isArabicOrUrduWordChar(ch: Char): Boolean =
            ch in '\u0621'..'\u064A' ||
                ch in '\u066E'..'\u06D3' ||
                ch == '\u06D5' ||
                ch in '\u064B'..'\u065F' ||
                ch == '\u0670' ||
                ch == '\u200C'

        fun isDevanagariWordChar(ch: Char): Boolean =
            ch in '\u0900'..'\u0963' ||
                ch in '\u0971'..'\u097F' ||
                ch == '\u200C' ||
                ch == '\u200D'

        private fun isWordCoreChar(ch: Char): Boolean =
            isBanglaWordChar(ch) ||
                isArabicOrUrduWordChar(ch) ||
                isDevanagariWordChar(ch) ||
                ch in 'a'..'z' ||
                ch in 'A'..'Z'

        private fun isApostropheChar(ch: Char): Boolean = ch == '\'' || ch == '’'

        fun extractWordAtCursor(
            beforeCursor: String?,
            afterCursor: String?,
            selectedText: String? = null
        ): ExtractedWordSpan? {
            if (!selectedText.isNullOrEmpty()) {
                if (selectedText.any { it.isWhitespace() }) return null
                val trimmed = selectedText.trim(*OUTER_PUNCTUATION_CHARS)
                if (trimmed.length != selectedText.length) return null
                if (!trimmed.any(::isWordCoreChar)) return null
                return ExtractedWordSpan(
                    word = trimmed,
                    beforeCount = 0,
                    afterCount = 0,
                    isSelection = true
                )
            }

            val before = beforeCursor.orEmpty()
            val after = afterCursor.orEmpty()
            var start = before.length
            while (start > 0) {
                val ch = before[start - 1]
                val validApostrophe = isApostropheChar(ch) &&
                    start >= 2 &&
                    isWordCoreChar(before[start - 2]) &&
                    (start < before.length || (after.isNotEmpty() && isWordCoreChar(after[0])))
                if (isWordCoreChar(ch) || validApostrophe) {
                    start--
                } else {
                    break
                }
            }

            var end = 0
            while (end < after.length) {
                val ch = after[end]
                val validApostrophe = isApostropheChar(ch) &&
                    end + 1 < after.length &&
                    isWordCoreChar(after[end + 1]) &&
                    (end > 0 || (before.isNotEmpty() && isWordCoreChar(before.last())))
                if (isWordCoreChar(ch) || validApostrophe) {
                    end++
                } else {
                    break
                }
            }

            val beforeCount = before.length - start
            val afterCount = end
            if (beforeCount == 0 && afterCount == 0) return null
            val rawWord = before.substring(start) + after.substring(0, end)
            val cleaned = rawWord.trim(*OUTER_PUNCTUATION_CHARS)
            if (cleaned.isEmpty() || !cleaned.any(::isWordCoreChar)) return null
            return ExtractedWordSpan(
                word = cleaned,
                beforeCount = beforeCount,
                afterCount = afterCount,
                isSelection = false
            )
        }
    }
}
