package com.sajjadamin.bikolpo.ime

import android.view.HapticFeedbackConstants
import android.view.inputmethod.EditorInfo
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajjadamin.bikolpo.core.clipboard.ClipboardItem
import com.sajjadamin.bikolpo.core.prefs.BanglaTypingStyle
import com.sajjadamin.bikolpo.core.prefs.BikolpoLanguageRegistry
import com.sajjadamin.bikolpo.core.prefs.BikolpoLanguageSpec
import com.sajjadamin.bikolpo.core.prefs.BikolpoPreferences
import com.sajjadamin.bikolpo.core.prefs.HindiTypingStyle
import com.sajjadamin.bikolpo.core.prefs.KeyboardHeightPreset
import com.sajjadamin.bikolpo.core.prefs.UrduTypingStyle
import com.sajjadamin.bikolpo.core.prefs.VoicePunctuationLayout
import com.sajjadamin.bikolpo.ui.theme.KeyboardThemeConfig
import com.sajjadamin.bikolpo.ui.theme.LocalKeyboardPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class KeyboardMode {
    VOICE,
    TYPING
}

@Immutable
data class KeyPreviewState(
    val label: String,
    val leftPx: Float,
    val topPx: Float,
    val widthPx: Float,
    val heightPx: Float
)

class KeyPreviewController(
    private val scope: CoroutineScope,
    var enabled: Boolean,
    var durationMs: Int
) {
    var rootCoordinates: LayoutCoordinates? = null
    var rootWidthPx: Int = 0
    var currentPreview by mutableStateOf<KeyPreviewState?>(null)
        private set
    private var dismissJob: Job? = null

    fun show(label: String, keyCoords: LayoutCoordinates?) {
        if (!enabled || label.isEmpty()) return
        val root = rootCoordinates ?: return
        val coords = keyCoords ?: return
        if (!root.isAttached || !coords.isAttached) return

        dismissJob?.cancel()
        dismissJob = null
        val pos = root.localPositionOf(coords, Offset.Zero)
        currentPreview = KeyPreviewState(
            label = label,
            leftPx = pos.x,
            topPx = pos.y,
            widthPx = coords.size.width.toFloat(),
            heightPx = coords.size.height.toFloat()
        )
    }

    fun updateLabel(label: String) {
        if (!enabled || label.isEmpty()) return
        val cur = currentPreview ?: return
        currentPreview = cur.copy(label = label)
    }

    fun scheduleDismiss() {
        dismissJob?.cancel()
        val delayMs = durationMs.toLong()
        if (delayMs <= 0L) {
            currentPreview = null
            return
        }
        dismissJob = scope.launch {
            delay(delayMs)
            currentPreview = null
        }
    }

    fun clearImmediately() {
        dismissJob?.cancel()
        dismissJob = null
        currentPreview = null
    }
}

val LocalKeyPreviewController = staticCompositionLocalOf<KeyPreviewController?> { null }

@Immutable
data class PickToFixState(
    val originalWord: String,
    val beforeCount: Int,
    val afterCount: Int,
    val isSelection: Boolean,
    val prev3: String,
    val prev2: String,
    val prev1: String,
    val suggestions: List<String>
)

@Immutable
data class LastCorrectionUndo(
    val originalWord: String,
    val replacementWord: String
)

@Immutable
data class VoicePunctuationEdit(
    val deleteBefore: Int,
    val commitText: String
)

object VoicePunctuationHelper {
    // Right-hand ergonomic ordering: less-frequent/paired marks on left, high-frequency on right.
    // Omit ।/. /۔ and ,/، since they already live on VoiceBottomActionRow.
    private val BANGLA_HINDI_ENGLISH_MARKS = listOf("(", ")", "\"", ";", "/", "-", ":", "!", "?")
    private val URDU_ARABIC_MARKS = listOf("(", ")", "\"", "؛", "/", "-", ":", "!", "؟")

    private val ATTACHING_AND_SPACING_MARKS = setOf(
        "।", ".", "۔", ",", "،", "?", "؟", "!", ":", ";", "؛", ")"
    )

    fun marksForLanguage(langCode: String): List<String> = when (langCode.trim().lowercase()) {
        BikolpoPreferences.LANG_UR,
        BikolpoPreferences.LANG_AR -> URDU_ARABIC_MARKS
        else -> BANGLA_HINDI_ENGLISH_MARKS
    }

    fun planPunctuationEdit(beforeCursor: String?, mark: String): VoicePunctuationEdit {
        if (mark !in ATTACHING_AND_SPACING_MARKS) {
            return VoicePunctuationEdit(deleteBefore = 0, commitText = mark)
        }
        val before = beforeCursor.orEmpty()
        var trailingSpaces = 0
        var idx = before.length - 1
        while (idx >= 0 && (before[idx] == ' ' || before[idx] == '\u00A0')) {
            trailingSpaces++
            idx--
        }
        return VoicePunctuationEdit(
            deleteBefore = trailingSpaces,
            commitText = "$mark "
        )
    }
}

object TopBarUndoPopupSpec {
    const val TOP_BAR_HAS_SETTINGS_BUTTON = false
    const val POPUP_HAS_SETTINGS_BUTTON = false
    val LEFT_UTILITY_SLOTS = listOf("Clipboard", "UndoRedo", "EmojiOptional")
    val POPUP_ACTIONS = listOf("Undo", "Redo")
}

data class BikolpoKeyboardUiState(
    val mode: KeyboardMode = KeyboardMode.VOICE,
    val voiceSymbolLayer: SymbolLayer = SymbolLayer.ALPHA,
    val activeLanguage: String = BikolpoPreferences.LANG_BN,
    val enabledLanguages: List<String> = BikolpoLanguageRegistry.DEFAULT_ENABLED,
    val banglaTypingStyle: BanglaTypingStyle = BanglaTypingStyle.PHONETIC,
    val isBanglaScriptShortcutEnabled: Boolean = false,
    val isBanglaScriptSuggestionsEnabled: Boolean = true,
    val hindiTypingStyle: HindiTypingStyle = HindiTypingStyle.PHONETIC,
    val isHindiScriptShortcutEnabled: Boolean = true,
    val urduTypingStyle: UrduTypingStyle = UrduTypingStyle.PHONETIC,
    val isUrduScriptShortcutEnabled: Boolean = true,
    val isArabicHarakatBarEnabled: Boolean = true,
    val isEnglishOptionInBanglaEnabled: Boolean = true,
    val isNextWordPredictionEnabled: Boolean = true,
    val isPickToFixEnabled: Boolean = true,
    val isClipboardHistoryEnabled: Boolean = true,
    val isShowEmojiInTopBarEnabled: Boolean = false,
    val isKeepVoiceActiveWhileTypingEnabled: Boolean = true,
    val isLongPressSymbolsEnabled: Boolean = true,
    val isShowNumberRowEnabled: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isVoicePunctuationRowEnabled: Boolean = false,
    val voicePunctuationLayout: VoicePunctuationLayout = VoicePunctuationLayout.EXPANDED,
    val themeConfig: KeyboardThemeConfig = KeyboardThemeConfig(),
    val isClipboardOpen: Boolean = false,
    val isEmojiPanelOpen: Boolean = false,
    val isEmojiKeyEnabled: Boolean = true,
    val hasFreshClipboardDot: Boolean = false,
    val clipboardItems: List<ClipboardItem> = emptyList(),
    val quickPasteItem: ClipboardItem? = null,
    val clipboardNotice: String? = null,
    val emojiSuggestions: List<String> = emptyList(),
    val recentEmojis: List<String> = emptyList(),
    val isTerminalKeysEnabled: Boolean = false,
    val isCtrlArmed: Boolean = false,
    val isKeyPopupEnabled: Boolean = true,
    val keyPopupDurationMs: Int = BikolpoPreferences.DEFAULT_KEY_POPUP_DURATION_MS,
    val isListening: Boolean = false,
    val isPreparingVoice: Boolean = false,
    val preparingStatusText: String? = null,
    val isPackReady: Boolean = false,
    val hasMicPermission: Boolean = false,
    val amplitude: Float = 0f,
    val statusError: String? = null,
    val hapticEnabled: Boolean = true,
    val keyboardHeightDp: Int = KeyboardHeightPreset.NORMAL.heightDp,
    val bottomNavInsetDp: Dp = 0.dp,
    val imeAction: Int = EditorInfo.IME_ACTION_UNSPECIFIED,
    val shiftMode: ShiftMode = ShiftMode.OFF,
    val symbolLayer: SymbolLayer = SymbolLayer.ALPHA,
    val rawPhoneticInput: String = "",
    val shortcutSuggestions: List<String> = emptyList(),
    val typingSuggestions: List<String> = emptyList(),
    val banglaScriptSuggestions: List<String> = emptyList(),
    val nextWordSuggestions: List<String> = emptyList(),
    val precedingScriptChar: Char? = null,
    val precedingArabicTail: String = "",
    val pickToFix: PickToFixState? = null,
    val lastCorrectionUndo: LastCorrectionUndo? = null
)

@Composable
fun BikolpoKeyboardUi(
    state: BikolpoKeyboardUiState,
    onToggleMode: () -> Unit,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onSwitchPreviousKeyboard: () -> Unit,
    onToggleBanglaScript: () -> Unit,
    onToggleHindiScript: () -> Unit,
    onToggleUrduScript: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onToggleTalk: () -> Unit,
    onKeyText: (String) -> Unit,
    onBackspace: () -> Unit,
    onSpace: () -> Unit,
    onActionKey: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenSettings: () -> Unit = onOpenSetup,
    onOpenEmoji: () -> Unit = {},
    onToggleEmoji: () -> Unit = onOpenEmoji,
    onCloseEmoji: () -> Unit = {},
    onEmojiClick: (String) -> Unit = {},
    onEmojiSuggestionClick: (String) -> Unit = {},
    onVoicePunctuationClick: (String) -> Unit = onKeyText,
    onPickToFixReplace: (String) -> Unit,
    onPickToFixDelete: () -> Unit,
    onPickToFixType: () -> Unit,
    onPickToFixDismiss: () -> Unit,
    onUndoLastCorrection: () -> Unit,
    onToggleClipboard: () -> Unit,
    onCloseClipboard: () -> Unit,
    onClipboardPasteItem: (ClipboardItem) -> Unit,
    onClipboardTogglePin: (ClipboardItem) -> Unit,
    onClipboardDeleteItem: (ClipboardItem) -> Unit,
    onClipboardClearRecent: () -> Unit,
    resolveClipboardImageFile: (ClipboardItem) -> File?,
    onToggleCtrl: () -> Unit,
    onTerminalDirectKey: (TerminalDirectKey) -> Unit,
    onTypingLetter: (Char) -> Unit,
    onTypingSymbol: (String) -> Unit,
    onRawEnglishChipClick: () -> Unit,
    onShortcutClick: (String) -> Unit,
    onTypingCandidate: (String) -> Unit,
    onNextWordClick: (String) -> Unit,
    onTypingQuickSymbol: (String) -> Unit,
    onBanglaScriptInsert: (String) -> Unit,
    onBanglaScriptSuggestionClick: (String) -> Unit,
    onShiftClick: () -> Unit,
    onShiftLongPress: () -> Unit,
    onChangeSymbolLayer: (SymbolLayer) -> Unit,
    onChangeVoiceSymbolLayer: (SymbolLayer) -> Unit
) {
    val view = LocalView.current
    val palette = LocalKeyboardPalette.current
    val previewScope = rememberCoroutineScope()
    val previewController = remember {
        KeyPreviewController(
            scope = previewScope,
            enabled = state.isKeyPopupEnabled,
            durationMs = state.keyPopupDurationMs
        )
    }
    previewController.enabled = state.isKeyPopupEnabled
    previewController.durationMs = state.keyPopupDurationMs

    LaunchedEffect(state.mode, state.symbolLayer, state.voiceSymbolLayer, state.isKeyPopupEnabled) {
        if (!state.isKeyPopupEnabled) {
            previewController.clearImmediately()
        } else {
            previewController.clearImmediately()
        }
    }

    val triggerHaptic: () -> Unit = {
        if (state.hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    val langSpec = BikolpoLanguageRegistry.forCode(state.activeLanguage)
    val isBangla = langSpec.code == BikolpoPreferences.LANG_BN
    val isHindi = langSpec.code == BikolpoPreferences.LANG_HI
    val isUrdu = langSpec.code == BikolpoPreferences.LANG_UR
    val scriptShortcutLabel = if (state.mode == KeyboardMode.TYPING) {
        when {
            isHindi && state.isHindiScriptShortcutEnabled -> "क"
            isUrdu && state.isUrduScriptShortcutEnabled -> "ب"
            state.isBanglaScriptShortcutEnabled &&
                state.enabledLanguages.contains(BikolpoPreferences.LANG_BN) -> "ক"
            else -> null
        }
    } else {
        null
    }
    val isScriptShortcutActive = when (scriptShortcutLabel) {
        "क" -> isHindi && state.hindiTypingStyle == HindiTypingStyle.HINDI_SCRIPT
        "ب" -> isUrdu && state.urduTypingStyle == UrduTypingStyle.URDU_SCRIPT
        "ক" -> isBangla && state.banglaTypingStyle == BanglaTypingStyle.BANGLA_SCRIPT
        else -> false
    }
    val enabledSpecs = remember(state.enabledLanguages) {
        val list = state.enabledLanguages.map { BikolpoLanguageRegistry.forCode(it) }
        if (list.isEmpty()) listOf(BikolpoLanguageRegistry.forCode(BikolpoPreferences.LANG_BN)) else list
    }
    var languagePickerExpanded by remember { mutableStateOf(false) }
    var hoveredLanguageCode by remember { mutableStateOf<String?>(null) }
    val pickerItemBoundsInRoot = remember { mutableStateMapOf<String, Rect>() }
    var undoRedoPopupExpanded by remember { mutableStateOf(false) }
    var undoButtonLeftInRootPx by remember { mutableStateOf(0f) }
    var topBarBottomPx by remember { mutableStateOf(0) }

    LaunchedEffect(enabledSpecs) {
        val activeCodes = enabledSpecs.map { it.code }.toSet()
        pickerItemBoundsInRoot.keys.retainAll(activeCodes)
        if (enabledSpecs.size < 2) {
            languagePickerExpanded = false
            hoveredLanguageCode = null
        }
    }

    LaunchedEffect(state.mode) {
        undoRedoPopupExpanded = false
    }

    LaunchedEffect(state.isClipboardOpen, state.isEmojiPanelOpen) {
        if (state.isClipboardOpen || state.isEmojiPanelOpen) {
            undoRedoPopupExpanded = false
        }
    }

    val scale = (state.keyboardHeightDp / 325f).coerceIn(0.83f, 1.20f)
    val topBarHeight = (44f * scale).roundToInt().dp
    val numericRowHeight = (46f * scale).roundToInt().dp
    val numberRowHeight = (34f * scale).roundToInt().dp
    val bottomRowHeight = (50f * scale).roundToInt().dp
    val terminalRowHeight = (31f * scale).roundToInt().dp
    val suggestionStripHeight = (36f * scale).roundToInt().dp
    val showBanglaScriptStrip = state.isBanglaScriptSuggestionsEnabled ||
        state.shortcutSuggestions.isNotEmpty()
    val scriptStripHeight = if (showBanglaScriptStrip) {
        (34f * scale).roundToInt().dp
    } else {
        suggestionStripHeight
    }
    val showVoicePunctuationRow = state.mode == KeyboardMode.VOICE &&
        state.voiceSymbolLayer == SymbolLayer.ALPHA &&
        !state.isClipboardOpen &&
        !state.isEmojiPanelOpen &&
        state.isVoicePunctuationRowEnabled
    val voicePunctuationExpanded = showVoicePunctuationRow &&
        state.voicePunctuationLayout == VoicePunctuationLayout.EXPANDED
    val voicePunctuationRowHeight = if (voicePunctuationExpanded) 40.dp else 38.dp
    val showTypingNumberRow = state.mode == KeyboardMode.TYPING &&
        state.symbolLayer == SymbolLayer.ALPHA &&
        !state.isClipboardOpen &&
        !state.isEmojiPanelOpen &&
        state.isShowNumberRowEnabled
    val effectiveKeyboardHeightDp = state.keyboardHeightDp +
        (if (voicePunctuationExpanded) 40 else 0) +
        (if (showTypingNumberRow) (38f * scale).roundToInt() else 0)

    CompositionLocalProvider(
        LocalKeyPreviewController provides previewController,
        LocalKeyboardHapticEnabled provides state.hapticEnabled
    ) {
        // Root Box hosts both the keyboard layout and the floating KeyPreviewOverlay
        // (avoids Popup/PopupWindow issues inside InputMethodService).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .onGloballyPositioned { coords ->
                    previewController.rootCoordinates = coords
                    previewController.rootWidthPx = coords.size.width
                }
        ) {
            // Outer container extends backdrop behind the system navigation/gesture bar while
            // keeping all interactive keyboard rows strictly above `state.bottomNavInsetDp`.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .background(palette.backdrop)
                    .padding(bottom = state.bottomNavInsetDp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(effectiveKeyboardHeightDp.dp)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // 1. Unified Top Bar (shared across Voice Canvas & Typing Keyboard)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val root = previewController.rootCoordinates
                                if (root != null && root.isAttached && coords.isAttached) {
                                    val pos = root.localPositionOf(coords, Offset.Zero)
                                    topBarBottomPx = (pos.y + coords.size.height).roundToInt()
                                }
                            }
                    ) {
                        UnifiedTopBar(
                            height = topBarHeight,
                            mode = state.mode,
                            activeLanguage = langSpec.code,
                            enabledSpecs = enabledSpecs,
                            rootCoordinates = previewController.rootCoordinates,
                            scriptShortcutLabel = scriptShortcutLabel,
                            isScriptShortcutActive = isScriptShortcutActive,
                            showClipboardButton = state.isClipboardHistoryEnabled,
                            isClipboardOpen = state.isClipboardOpen,
                            hasFreshClipboardDot = state.hasFreshClipboardDot,
                            isUndoRedoOpen = undoRedoPopupExpanded,
                            canUndoOrRedo = state.canUndo || state.canRedo,
                            showEmojiButton = state.isShowEmojiInTopBarEnabled,
                            isEmojiOpen = state.isEmojiPanelOpen,
                            isListening = state.isListening,
                            isPreparingVoice = state.isPreparingVoice,
                            onUndoButtonPositioned = { leftPx ->
                                undoButtonLeftInRootPx = leftPx
                            },
                            onToggleUndoRedoPopup = {
                                triggerHaptic()
                                languagePickerExpanded = false
                                hoveredLanguageCode = null
                                undoRedoPopupExpanded = !undoRedoPopupExpanded
                            },
                            onToggleMode = {
                                triggerHaptic()
                                undoRedoPopupExpanded = false
                                onToggleMode()
                            },
                            onSwitchPreviousKeyboard = {
                                if (state.hapticEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                }
                                undoRedoPopupExpanded = false
                                onSwitchPreviousKeyboard()
                            },
                            onToggleClipboard = {
                                triggerHaptic()
                                undoRedoPopupExpanded = false
                                onToggleClipboard()
                            },
                            onToggleEmoji = {
                                triggerHaptic()
                                undoRedoPopupExpanded = false
                                onToggleEmoji()
                            },
                            onToggleScriptShortcut = {
                                triggerHaptic()
                                undoRedoPopupExpanded = false
                                when (scriptShortcutLabel) {
                                    "क" -> onToggleHindiScript()
                                    "ب" -> onToggleUrduScript()
                                    else -> onToggleBanglaScript()
                                }
                            },
                            onSelectLanguage = { code ->
                                languagePickerExpanded = false
                                hoveredLanguageCode = null
                                undoRedoPopupExpanded = false
                                triggerHaptic()
                                onSelectLanguage(code)
                            },
                            onTogglePickerOverlay = {
                                if (enabledSpecs.size >= 2) {
                                    triggerHaptic()
                                    undoRedoPopupExpanded = false
                                    languagePickerExpanded = !languagePickerExpanded
                                    hoveredLanguageCode = null
                                }
                            },
                            onLanguagePickerExpandedChange = { expanded, initialHover ->
                                if (expanded && state.hapticEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                }
                                undoRedoPopupExpanded = false
                                languagePickerExpanded = expanded
                                hoveredLanguageCode = initialHover
                            },
                            onLanguagePickerDrag = { rootX, rootY ->
                                val matched = pickerItemBoundsInRoot.entries
                                    .minByOrNull { (_, rect) ->
                                        val dx = when {
                                            rootX < rect.left -> rect.left - rootX
                                            rootX > rect.right -> rootX - rect.right
                                            else -> 0f
                                        }
                                        val dy = when {
                                            rootY < rect.top -> rect.top - rootY
                                            rootY > rect.bottom -> rootY - rect.bottom
                                            else -> 0f
                                        }
                                        dx * dx + dy * dy
                                    }?.key
                                if (matched != null && matched != hoveredLanguageCode) {
                                    triggerHaptic()
                                    hoveredLanguageCode = matched
                                }
                            },
                            onLanguagePickerCommit = {
                                val target = hoveredLanguageCode
                                languagePickerExpanded = false
                                hoveredLanguageCode = null
                                if (target != null && target != langSpec.code) {
                                    triggerHaptic()
                                    onSelectLanguage(target)
                                }
                            },
                            onLanguagePickerKeepOpen = {
                                hoveredLanguageCode = null
                                languagePickerExpanded = enabledSpecs.size >= 2
                            },
                            onToggleTalk = {
                                triggerHaptic()
                                undoRedoPopupExpanded = false
                                onToggleTalk()
                            }
                        )
                    }

                    if (state.isClipboardOpen) {
                        ClipboardPanelUi(
                            items = state.clipboardItems,
                            resolveImageFile = resolveClipboardImageFile,
                            inlineNotice = state.clipboardNotice,
                            onPasteItem = { item ->
                                triggerHaptic()
                                onClipboardPasteItem(item)
                            },
                            onTogglePin = { item ->
                                triggerHaptic()
                                onClipboardTogglePin(item)
                            },
                            onDeleteItem = { item ->
                                triggerHaptic()
                                onClipboardDeleteItem(item)
                            },
                            onClearRecent = {
                                triggerHaptic()
                                onClipboardClearRecent()
                            },
                            onClose = {
                                triggerHaptic()
                                onCloseClipboard()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    } else if (state.isEmojiPanelOpen) {
                        EmojiPanelUi(
                            returnLabel = if (state.mode == KeyboardMode.VOICE) "Voice" else "ABC",
                            recentEmojis = state.recentEmojis,
                            hapticEnabled = state.hapticEnabled,
                            onEmojiClick = { emoji ->
                                triggerHaptic()
                                onEmojiClick(emoji)
                            },
                            onBackspace = {
                                triggerHaptic()
                                onBackspace()
                            },
                            onClose = {
                                triggerHaptic()
                                onCloseEmoji()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    } else if (state.mode == KeyboardMode.VOICE) {
                        when (state.voiceSymbolLayer) {
                            SymbolLayer.ALPHA -> {
                                NumericRow(
                                    height = numericRowHeight,
                                    digits = langSpec.digits,
                                    asciiDigits = langSpec.asciiDigits,
                                    onDigitClick = { digit ->
                                        triggerHaptic()
                                        onKeyText(digit)
                                    },
                                    onBackspace = {
                                        triggerHaptic()
                                        onBackspace()
                                    }
                                )

                                VoiceCenterCanvas(
                                    state = state,
                                    onOpenSetup = {
                                        triggerHaptic()
                                        onOpenSetup()
                                    },
                                    onReplaceWord = { word ->
                                        triggerHaptic()
                                        onPickToFixReplace(word)
                                    },
                                    onDeleteWord = {
                                        triggerHaptic()
                                        onPickToFixDelete()
                                    },
                                    onTypeWord = {
                                        triggerHaptic()
                                        onPickToFixType()
                                    },
                                    onDismissPickToFix = {
                                        triggerHaptic()
                                        onPickToFixDismiss()
                                    },
                                    onUndoCorrection = {
                                        triggerHaptic()
                                        onUndoLastCorrection()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                )

                                if (showVoicePunctuationRow) {
                                    VoicePunctuationRow(
                                        height = voicePunctuationRowHeight,
                                        marks = remember(langSpec.code) {
                                            VoicePunctuationHelper.marksForLanguage(langSpec.code)
                                        },
                                        onPunctuationClick = { mark ->
                                            triggerHaptic()
                                            onVoicePunctuationClick(mark)
                                        }
                                    )
                                }

                                VoiceBottomActionRow(
                                    height = bottomRowHeight,
                                    commaKey = langSpec.commaKey,
                                    questionKey = langSpec.questionKey,
                                    longQuestionKey = langSpec.longQuestionKey,
                                    primaryPeriod = langSpec.primaryPeriod,
                                    secondaryPeriod = langSpec.secondaryPeriod,
                                    imeAction = state.imeAction,
                                    showEmojiKey = state.isEmojiKeyEnabled,
                                    hapticEnabled = state.hapticEnabled,
                                    onOpenSymbols = {
                                        triggerHaptic()
                                        onChangeVoiceSymbolLayer(SymbolLayer.SYMBOLS_1)
                                    },
                                    onPunctuationClick = { symbol ->
                                        triggerHaptic()
                                        onKeyText(symbol)
                                    },
                                    onOpenEmoji = {
                                        triggerHaptic()
                                        onOpenEmoji()
                                    },
                                    onSpace = {
                                        triggerHaptic()
                                        onSpace()
                                    },
                                    onActionKey = {
                                        triggerHaptic()
                                        onActionKey()
                                    },
                                    onOpenSettings = onOpenSettings
                                )
                            }

                            SymbolLayer.SYMBOLS_1 -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    SymbolsPage1Grid(
                                        langSpec = langSpec,
                                        alphaReturnLabel = "Voice",
                                        imeAction = state.imeAction,
                                        showEmojiKey = !state.isEmojiKeyEnabled,
                                        hapticEnabled = state.hapticEnabled,
                                        onSymbolClick = { sym ->
                                            triggerHaptic()
                                            onKeyText(sym)
                                        },
                                        onBackspace = {
                                            triggerHaptic()
                                            onBackspace()
                                        },
                                        onSpace = {
                                            triggerHaptic()
                                            onSpace()
                                        },
                                        onOpenEmoji = {
                                            triggerHaptic()
                                            onOpenEmoji()
                                        },
                                        onActionKey = {
                                            triggerHaptic()
                                            onActionKey()
                                        },
                                        onOpenSettings = onOpenSettings,
                                        onOpenPage2 = {
                                            triggerHaptic()
                                            onChangeVoiceSymbolLayer(SymbolLayer.SYMBOLS_2)
                                        },
                                        onOpenAlpha = {
                                            triggerHaptic()
                                            onChangeVoiceSymbolLayer(SymbolLayer.ALPHA)
                                        }
                                    )
                                }
                            }

                            SymbolLayer.SYMBOLS_2 -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    SymbolsPage2Grid(
                                        langSpec = langSpec,
                                        alphaReturnLabel = "Voice",
                                        imeAction = state.imeAction,
                                        showEmojiKey = !state.isEmojiKeyEnabled,
                                        hapticEnabled = state.hapticEnabled,
                                        onSymbolClick = { sym ->
                                            triggerHaptic()
                                            onKeyText(sym)
                                        },
                                        onBackspace = {
                                            triggerHaptic()
                                            onBackspace()
                                        },
                                        onSpace = {
                                            triggerHaptic()
                                            onSpace()
                                        },
                                        onOpenEmoji = {
                                            triggerHaptic()
                                            onOpenEmoji()
                                        },
                                        onActionKey = {
                                            triggerHaptic()
                                            onActionKey()
                                        },
                                        onOpenSettings = onOpenSettings,
                                        onOpenPage1 = {
                                            triggerHaptic()
                                            onChangeVoiceSymbolLayer(SymbolLayer.SYMBOLS_1)
                                        },
                                        onOpenAlpha = {
                                            triggerHaptic()
                                            onChangeVoiceSymbolLayer(SymbolLayer.ALPHA)
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        if (state.isTerminalKeysEnabled) {
                            TerminalControlRow(
                                height = terminalRowHeight,
                                isCtrlArmed = state.isCtrlArmed,
                                onToggleCtrl = {
                                    triggerHaptic()
                                    onToggleCtrl()
                                },
                                onDirectKey = { key ->
                                    triggerHaptic()
                                    onTerminalDirectKey(key)
                                }
                            )
                        }
                        if (isBangla &&
                            state.isBanglaScriptShortcutEnabled &&
                            state.banglaTypingStyle == BanglaTypingStyle.BANGLA_SCRIPT
                        ) {
                            // 2B-1. Bangla Script (ক খ গ ঘ) Layout
                            BanglaScriptKeyboardBody(
                                precedingChar = state.precedingScriptChar,
                                shortcutSuggestions = state.shortcutSuggestions,
                                wordSuggestions = state.banglaScriptSuggestions,
                                nextWordSuggestions = state.nextWordSuggestions,
                                emojiSuggestions = state.emojiSuggestions,
                                quickPasteItem = state.quickPasteItem,
                                showWordSuggestions = showBanglaScriptStrip,
                                shiftMode = state.shiftMode,
                                symbolLayer = state.symbolLayer,
                                imeAction = state.imeAction,
                                wordStripHeight = scriptStripHeight,
                                stripHeight = scriptStripHeight,
                                showEmojiKey = state.isEmojiKeyEnabled,
                                showNumberRow = state.isShowNumberRowEnabled,
                                numberRowHeight = numberRowHeight,
                                hapticEnabled = state.hapticEnabled,
                                onShortcutClick = { phrase ->
                                    triggerHaptic()
                                    onShortcutClick(phrase)
                                },
                                onWordSuggestionClick = { word ->
                                    triggerHaptic()
                                    onBanglaScriptSuggestionClick(word)
                                },
                                onNextWordClick = { word ->
                                    triggerHaptic()
                                    onNextWordClick(word)
                                },
                                onEmojiSuggestionClick = { emoji ->
                                    triggerHaptic()
                                    onEmojiSuggestionClick(emoji)
                                },
                                onQuickPasteClick = { item ->
                                    triggerHaptic()
                                    onClipboardPasteItem(item)
                                },
                                onInsertText = { txt ->
                                    triggerHaptic()
                                    undoRedoPopupExpanded = false
                                    onBanglaScriptInsert(txt)
                                },
                                onShiftClick = {
                                    triggerHaptic()
                                    onShiftClick()
                                },
                                onShiftLongPress = {
                                    triggerHaptic()
                                    onShiftLongPress()
                                },
                                onBackspace = {
                                    triggerHaptic()
                                    onBackspace()
                                },
                                onSpace = {
                                    triggerHaptic()
                                    onSpace()
                                },
                                onOpenEmoji = {
                                    triggerHaptic()
                                    onOpenEmoji()
                                },
                                onActionKey = {
                                    triggerHaptic()
                                    onActionKey()
                                },
                                onOpenSettings = onOpenSettings,
                                onChangeSymbolLayer = { layer ->
                                    triggerHaptic()
                                    onChangeSymbolLayer(layer)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        } else if (isHindi &&
                            state.isHindiScriptShortcutEnabled &&
                            state.hindiTypingStyle == HindiTypingStyle.HINDI_SCRIPT
                        ) {
                            // 2B-2. Hindi Devanagari (क ख ग) Layout
                            HindiScriptKeyboardBody(
                                precedingChar = state.precedingScriptChar,
                                shortcutSuggestions = state.shortcutSuggestions,
                                nextWordSuggestions = state.nextWordSuggestions,
                                emojiSuggestions = state.emojiSuggestions,
                                quickPasteItem = state.quickPasteItem,
                                shiftMode = state.shiftMode,
                                symbolLayer = state.symbolLayer,
                                imeAction = state.imeAction,
                                wordStripHeight = (34f * scale).roundToInt().dp,
                                stripHeight = (34f * scale).roundToInt().dp,
                                showEmojiKey = state.isEmojiKeyEnabled,
                                showNumberRow = state.isShowNumberRowEnabled,
                                numberRowHeight = numberRowHeight,
                                hapticEnabled = state.hapticEnabled,
                                onShortcutClick = { phrase ->
                                    triggerHaptic()
                                    onShortcutClick(phrase)
                                },
                                onNextWordClick = { word ->
                                    triggerHaptic()
                                    onNextWordClick(word)
                                },
                                onEmojiSuggestionClick = { emoji ->
                                    triggerHaptic()
                                    onEmojiSuggestionClick(emoji)
                                },
                                onQuickPasteClick = { item ->
                                    triggerHaptic()
                                    onClipboardPasteItem(item)
                                },
                                onInsertText = { txt ->
                                    triggerHaptic()
                                    undoRedoPopupExpanded = false
                                    onBanglaScriptInsert(txt)
                                },
                                onShiftClick = {
                                    triggerHaptic()
                                    onShiftClick()
                                },
                                onShiftLongPress = {
                                    triggerHaptic()
                                    onShiftLongPress()
                                },
                                onBackspace = {
                                    triggerHaptic()
                                    onBackspace()
                                },
                                onSpace = {
                                    triggerHaptic()
                                    onSpace()
                                },
                                onOpenEmoji = {
                                    triggerHaptic()
                                    onOpenEmoji()
                                },
                                onActionKey = {
                                    triggerHaptic()
                                    onActionKey()
                                },
                                onOpenSettings = onOpenSettings,
                                onChangeSymbolLayer = { layer ->
                                    triggerHaptic()
                                    onChangeSymbolLayer(layer)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        } else if (langSpec.code == BikolpoPreferences.LANG_AR) {
                            // 2B-3. Arabic Keyboard with Harakat Bar
                            ArabicKeyboardBody(
                                precedingTail = state.precedingArabicTail,
                                showHarakatBar = state.isArabicHarakatBarEnabled,
                                shortcutSuggestions = state.shortcutSuggestions,
                                nextWordSuggestions = state.nextWordSuggestions,
                                emojiSuggestions = state.emojiSuggestions,
                                quickPasteItem = state.quickPasteItem,
                                shiftMode = state.shiftMode,
                                symbolLayer = state.symbolLayer,
                                imeAction = state.imeAction,
                                stripHeight = suggestionStripHeight,
                                showEmojiKey = state.isEmojiKeyEnabled,
                                showNumberRow = state.isShowNumberRowEnabled,
                                numberRowHeight = numberRowHeight,
                                hapticEnabled = state.hapticEnabled,
                                onShortcutClick = { phrase ->
                                    triggerHaptic()
                                    onShortcutClick(phrase)
                                },
                                onNextWordClick = { word ->
                                    triggerHaptic()
                                    onNextWordClick(word)
                                },
                                onEmojiSuggestionClick = { emoji ->
                                    triggerHaptic()
                                    onEmojiSuggestionClick(emoji)
                                },
                                onQuickPasteClick = { item ->
                                    triggerHaptic()
                                    onClipboardPasteItem(item)
                                },
                                onInsertText = { txt ->
                                    triggerHaptic()
                                    undoRedoPopupExpanded = false
                                    onBanglaScriptInsert(txt)
                                },
                                onShiftClick = {
                                    triggerHaptic()
                                    onShiftClick()
                                },
                                onShiftLongPress = {
                                    triggerHaptic()
                                    onShiftLongPress()
                                },
                                onBackspace = {
                                    triggerHaptic()
                                    onBackspace()
                                },
                                onSpace = {
                                    triggerHaptic()
                                    onSpace()
                                },
                                onOpenEmoji = {
                                    triggerHaptic()
                                    onOpenEmoji()
                                },
                                onActionKey = {
                                    triggerHaptic()
                                    onActionKey()
                                },
                                onOpenSettings = onOpenSettings,
                                onChangeSymbolLayer = { layer ->
                                    triggerHaptic()
                                    onChangeSymbolLayer(layer)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        } else if (isUrdu &&
                            state.isUrduScriptShortcutEnabled &&
                            state.urduTypingStyle == UrduTypingStyle.URDU_SCRIPT
                        ) {
                            // 2B-4. Native Urdu Script Keyboard
                            UrduKeyboardBody(
                                shortcutSuggestions = state.shortcutSuggestions,
                                nextWordSuggestions = state.nextWordSuggestions,
                                emojiSuggestions = state.emojiSuggestions,
                                quickPasteItem = state.quickPasteItem,
                                shiftMode = state.shiftMode,
                                symbolLayer = state.symbolLayer,
                                imeAction = state.imeAction,
                                stripHeight = suggestionStripHeight,
                                showEmojiKey = state.isEmojiKeyEnabled,
                                showNumberRow = state.isShowNumberRowEnabled,
                                numberRowHeight = numberRowHeight,
                                hapticEnabled = state.hapticEnabled,
                                onShortcutClick = { phrase ->
                                    triggerHaptic()
                                    onShortcutClick(phrase)
                                },
                                onNextWordClick = { word ->
                                    triggerHaptic()
                                    onNextWordClick(word)
                                },
                                onEmojiSuggestionClick = { emoji ->
                                    triggerHaptic()
                                    onEmojiSuggestionClick(emoji)
                                },
                                onQuickPasteClick = { item ->
                                    triggerHaptic()
                                    onClipboardPasteItem(item)
                                },
                                onInsertText = { txt ->
                                    triggerHaptic()
                                    undoRedoPopupExpanded = false
                                    onBanglaScriptInsert(txt)
                                },
                                onShiftClick = {
                                    triggerHaptic()
                                    onShiftClick()
                                },
                                onShiftLongPress = {
                                    triggerHaptic()
                                    onShiftLongPress()
                                },
                                onBackspace = {
                                    triggerHaptic()
                                    onBackspace()
                                },
                                onSpace = {
                                    triggerHaptic()
                                    onSpace()
                                },
                                onOpenEmoji = {
                                    triggerHaptic()
                                    onOpenEmoji()
                                },
                                onActionKey = {
                                    triggerHaptic()
                                    onActionKey()
                                },
                                onOpenSettings = onOpenSettings,
                                onChangeSymbolLayer = { layer ->
                                    triggerHaptic()
                                    onChangeSymbolLayer(layer)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        } else {
                            // 2B-5. Bangla Phonetic / Hindi Phonetic / Urdu Phonetic / English QWERTY / ?123
                            TypingKeyboardBody(
                                activeLanguage = state.activeLanguage,
                                rawPhoneticInput = state.rawPhoneticInput,
                                showRawEnglishChip = (isBangla || isHindi || isUrdu) &&
                                    state.isEnglishOptionInBanglaEnabled,
                                shortcutSuggestions = state.shortcutSuggestions,
                                suggestions = state.typingSuggestions,
                                nextWordSuggestions = state.nextWordSuggestions,
                                emojiSuggestions = state.emojiSuggestions,
                                quickPasteItem = state.quickPasteItem,
                                shiftMode = state.shiftMode,
                                symbolLayer = state.symbolLayer,
                                imeAction = state.imeAction,
                                suggestionStripHeight = suggestionStripHeight,
                                showEmojiKey = state.isEmojiKeyEnabled,
                                showLongPressSymbols = state.isLongPressSymbolsEnabled,
                                showNumberRow = state.isShowNumberRowEnabled,
                                numberRowHeight = numberRowHeight,
                                hapticEnabled = state.hapticEnabled,
                                onRawEnglishChipClick = {
                                    triggerHaptic()
                                    onRawEnglishChipClick()
                                },
                                onShortcutClick = { phrase ->
                                    triggerHaptic()
                                    onShortcutClick(phrase)
                                },
                                onCandidateClick = { word ->
                                    triggerHaptic()
                                    onTypingCandidate(word)
                                },
                                onNextWordClick = { word ->
                                    triggerHaptic()
                                    onNextWordClick(word)
                                },
                                onEmojiSuggestionClick = { emoji ->
                                    triggerHaptic()
                                    onEmojiSuggestionClick(emoji)
                                },
                                onQuickPasteClick = { item ->
                                    triggerHaptic()
                                    onClipboardPasteItem(item)
                                },
                                onQuickSymbolClick = { sym ->
                                    triggerHaptic()
                                    onTypingQuickSymbol(sym)
                                },
                                onLetterClick = { ch ->
                                    triggerHaptic()
                                    undoRedoPopupExpanded = false
                                    onTypingLetter(ch)
                                },
                                onSymbolClick = { sym ->
                                    triggerHaptic()
                                    undoRedoPopupExpanded = false
                                    onTypingSymbol(sym)
                                },
                                onShiftClick = {
                                    triggerHaptic()
                                    onShiftClick()
                                },
                                onShiftDoubleOrLongPress = {
                                    triggerHaptic()
                                    onShiftLongPress()
                                },
                                onBackspace = {
                                    triggerHaptic()
                                    onBackspace()
                                },
                                onSpace = {
                                    triggerHaptic()
                                    onSpace()
                                },
                                onOpenEmoji = {
                                    triggerHaptic()
                                    onOpenEmoji()
                                },
                                onActionKey = {
                                    triggerHaptic()
                                    onActionKey()
                                },
                                onOpenSettings = onOpenSettings,
                                onChangeSymbolLayer = { layer ->
                                    triggerHaptic()
                                    onChangeSymbolLayer(layer)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                }
            }

            // Inline 2-button Undo / Redo popup (no Settings button; stays open across taps)
            if (undoRedoPopupExpanded && !languagePickerExpanded) {
                UndoRedoOverlay(
                    canUndo = state.canUndo,
                    canRedo = state.canRedo,
                    leftOffsetPx = undoButtonLeftInRootPx,
                    topOffsetPx = topBarBottomPx,
                    onUndo = {
                        triggerHaptic()
                        onUndo()
                    },
                    onRedo = {
                        triggerHaptic()
                        onRedo()
                    },
                    onDismiss = { undoRedoPopupExpanded = false },
                    modifier = Modifier.matchParentSize()
                )
            }

            // Inline tap/slide-to-select language picker overlay (no PopupWindow)
            if (languagePickerExpanded && enabledSpecs.size >= 2) {
                LanguagePickerOverlay(
                    enabledSpecs = enabledSpecs,
                    activeLanguage = langSpec.code,
                    hoveredLanguage = hoveredLanguageCode,
                    topOffsetPx = topBarBottomPx,
                    rootCoordinates = previewController.rootCoordinates,
                    onChipBoundsChanged = { code, rect ->
                        pickerItemBoundsInRoot[code] = rect
                    },
                    onDismiss = {
                        languagePickerExpanded = false
                        hoveredLanguageCode = null
                    },
                    onSelect = { code ->
                        languagePickerExpanded = false
                        hoveredLanguageCode = null
                        if (code != langSpec.code) {
                            triggerHaptic()
                            onSelectLanguage(code)
                        }
                    },
                    modifier = Modifier.matchParentSize()
                )
            }

            // Floating Key Press Preview Overlay (no Popup/PopupWindow)
            KeyPreviewOverlay(controller = previewController)
        }
    }
}

@Composable
private fun KeyPreviewOverlay(controller: KeyPreviewController) {
    val state = controller.currentPreview ?: return
    if (controller.rootWidthPx <= 0) return

    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current
    val bubbleWidthPx = maxOf(
        state.widthPx * 1.18f,
        with(density) { 46.dp.toPx() }
    ).roundToInt()
    val bubbleHeightPx = with(density) { 50.dp.toPx() }.roundToInt()
    val gapPx = with(density) { 4.dp.toPx() }
    val marginPx = with(density) { 4.dp.toPx() }.roundToInt()

    val maxX = (controller.rootWidthPx - bubbleWidthPx - marginPx).coerceAtLeast(marginPx)
    val rawX = (state.leftPx + (state.widthPx - bubbleWidthPx) / 2f).roundToInt()
    val xPx = rawX.coerceIn(marginPx, maxX)
    val yPx = (state.topPx - bubbleHeightPx - gapPx).roundToInt().coerceAtLeast(0)

    val bubbleWidthDp = with(density) { bubbleWidthPx.toDp() }
    val bubbleHeightDp = with(density) { bubbleHeightPx.toDp() }

    Box(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .width(bubbleWidthDp)
            .height(bubbleHeightDp)
            .shadow(6.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(palette.keySurface)
            .border(1.dp, palette.keyBorder, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = state.label,
            color = palette.textPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun TerminalControlRow(
    height: Dp,
    isCtrlArmed: Boolean,
    onToggleCtrl: () -> Unit,
    onDirectKey: (TerminalDirectKey) -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val keyHeight = (height - 2.dp).coerceAtLeast(24.dp)
    val baseShadow = if (palette.isDark || !palette.showKeyBorders) 0.dp else 1.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1.15f)
                .height(keyHeight)
                .shadow(if (isCtrlArmed) 0.dp else baseShadow, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(if (isCtrlArmed) palette.accent else palette.functionKeySurface)
                .then(
                    if (palette.showKeyBorders || isCtrlArmed) {
                        Modifier.border(
                            width = 0.75.dp,
                            color = if (isCtrlArmed) palette.accent else palette.keyBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                    } else {
                        Modifier
                    }
                )
                .clickable(onClick = onToggleCtrl),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Ctrl",
                color = if (isCtrlArmed) palette.onAccent else palette.onFunctionKey,
                fontSize = 12.sp,
                fontWeight = if (isCtrlArmed) FontWeight.Bold else FontWeight.Medium
            )
        }

        val simpleKeys = listOf(
            "Esc" to TerminalDirectKey.ESC,
            "Tab" to TerminalDirectKey.TAB
        )
        simpleKeys.forEach { (label, key) ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight)
                    .shadow(baseShadow, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.functionKeySurface)
                    .then(
                        if (palette.showKeyBorders) {
                            Modifier.border(0.5.dp, palette.keyBorder, RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onDirectKey(key) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = palette.onFunctionKey,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        val arrowKeys = listOf(
            "←" to TerminalDirectKey.LEFT,
            "↓" to TerminalDirectKey.DOWN,
            "↑" to TerminalDirectKey.UP,
            "→" to TerminalDirectKey.RIGHT
        )
        arrowKeys.forEach { (label, key) ->
            HoldToRepeatKeyBox(
                modifier = Modifier
                    .weight(0.95f)
                    .height(keyHeight),
                onStep = { onDirectKey(key) }
            ) {
                Text(
                    text = label,
                    color = palette.onFunctionKey,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun UnifiedTopBar(
    height: Dp,
    mode: KeyboardMode,
    activeLanguage: String,
    enabledSpecs: List<BikolpoLanguageSpec>,
    rootCoordinates: LayoutCoordinates?,
    scriptShortcutLabel: String?,
    isScriptShortcutActive: Boolean,
    showClipboardButton: Boolean,
    isClipboardOpen: Boolean,
    hasFreshClipboardDot: Boolean,
    isUndoRedoOpen: Boolean,
    canUndoOrRedo: Boolean,
    showEmojiButton: Boolean,
    isEmojiOpen: Boolean,
    isListening: Boolean,
    isPreparingVoice: Boolean,
    onUndoButtonPositioned: (Float) -> Unit,
    onToggleUndoRedoPopup: () -> Unit,
    onToggleMode: () -> Unit,
    onSwitchPreviousKeyboard: () -> Unit,
    onToggleClipboard: () -> Unit,
    onToggleEmoji: () -> Unit,
    onToggleScriptShortcut: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onTogglePickerOverlay: () -> Unit,
    onLanguagePickerExpandedChange: (Boolean, String?) -> Unit,
    onLanguagePickerDrag: (Float, Float) -> Unit,
    onLanguagePickerCommit: () -> Unit,
    onLanguagePickerKeepOpen: () -> Unit,
    onToggleTalk: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val currentOnToggleMode by rememberUpdatedState(onToggleMode)
    val currentOnSwitchPrevious by rememberUpdatedState(onSwitchPreviousKeyboard)
    val currentOnSelectLanguage by rememberUpdatedState(onSelectLanguage)
    val currentOnTogglePickerOverlay by rememberUpdatedState(onTogglePickerOverlay)
    val currentOnPickerExpanded by rememberUpdatedState(onLanguagePickerExpandedChange)
    val currentOnPickerDrag by rememberUpdatedState(onLanguagePickerDrag)
    val currentOnPickerCommit by rememberUpdatedState(onLanguagePickerCommit)
    val currentOnPickerKeepOpen by rememberUpdatedState(onLanguagePickerKeepOpen)
    var switcherLeftInRootPx by remember { mutableStateOf(0f) }
    var switcherTopInRootPx by remember { mutableStateOf(0f) }
    var switcherWidthPx by remember { mutableStateOf(0) }
    var chevronStartInPillPx by remember { mutableStateOf(Float.MAX_VALUE) }

    val typingListeningCoral = androidx.compose.ui.graphics.Color(0xFFE84A3C)
    val targetTalkBg = when {
        isListening && mode == KeyboardMode.TYPING -> typingListeningCoral
        isListening -> palette.recordingRed
        else -> palette.accent
    }
    val talkBg by animateColorAsState(targetValue = targetTalkBg, label = "talkBg")
    val talkFg = when {
        isListening && mode == KeyboardMode.TYPING -> androidx.compose.ui.graphics.Color.White
        isListening -> palette.onRecordingRed
        else -> palette.onAccent
    }

    val pulseScale = if (isListening) {
        val transition = rememberInfiniteTransition(label = "micPulse")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = if (mode == KeyboardMode.TYPING) 1.09f else 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(650, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        )
        value
    } else {
        1f
    }

    val pillHeight = (height - 4.dp).coerceAtLeast(32.dp)
    val utilityShadow = if (palette.isDark || !palette.showKeyBorders) 0.dp else 1.dp
    val utilityHorizontalPad = if (showEmojiButton) 7.dp else 8.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Utility Cluster ([Clipboard] far left + dedicated [Undo/Redo] + optional [Emoji]; no Settings button)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (showEmojiButton) 4.dp else 5.dp)
        ) {
            if (showClipboardButton) {
                Box(
                    modifier = Modifier
                        .height(pillHeight)
                        .shadow(utilityShadow, RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isClipboardOpen) palette.actionContainer else palette.functionKeySurface
                        )
                        .then(
                            if (palette.showKeyBorders || isClipboardOpen) {
                                Modifier.border(
                                    0.75.dp,
                                    if (isClipboardOpen) palette.accent else palette.keyBorder,
                                    RoundedCornerShape(10.dp)
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable(onClick = onToggleClipboard)
                        .padding(horizontal = utilityHorizontalPad),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = "Clipboard",
                        tint = if (isClipboardOpen) palette.onActionContainer else palette.onFunctionKey,
                        modifier = Modifier.size(17.dp)
                    )
                    if (!isClipboardOpen && hasFreshClipboardDot) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 3.dp, y = 4.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .height(pillHeight)
                    .shadow(utilityShadow, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isUndoRedoOpen) palette.actionContainer else palette.functionKeySurface
                    )
                    .then(
                        if (palette.showKeyBorders || isUndoRedoOpen) {
                            Modifier.border(
                                0.75.dp,
                                if (isUndoRedoOpen) palette.accent else palette.keyBorder,
                                RoundedCornerShape(10.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .onGloballyPositioned { coords ->
                        if (rootCoordinates != null && rootCoordinates.isAttached && coords.isAttached) {
                            val pos = rootCoordinates.localPositionOf(coords, Offset.Zero)
                            onUndoButtonPositioned(pos.x)
                        }
                    }
                    .clickable(onClick = onToggleUndoRedoPopup)
                    .padding(horizontal = utilityHorizontalPad),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo or Redo",
                    tint = when {
                        isUndoRedoOpen -> palette.onActionContainer
                        canUndoOrRedo -> palette.onFunctionKey
                        else -> palette.onFunctionKey.copy(alpha = 0.55f)
                    },
                    modifier = Modifier.size(17.dp)
                )
            }

            if (showEmojiButton) {
                Box(
                    modifier = Modifier
                        .height(pillHeight)
                        .shadow(utilityShadow, RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isEmojiOpen) palette.actionContainer else palette.functionKeySurface
                        )
                        .then(
                            if (palette.showKeyBorders || isEmojiOpen) {
                                Modifier.border(
                                    0.75.dp,
                                    if (isEmojiOpen) palette.accent else palette.keyBorder,
                                    RoundedCornerShape(10.dp)
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable(onClick = onToggleEmoji)
                        .padding(horizontal = utilityHorizontalPad),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SentimentSatisfiedAlt,
                        contentDescription = "Emoji",
                        tint = if (isEmojiOpen) palette.onActionContainer else palette.onFunctionKey,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // Center: Optional [ক]/[क]/[ب] pill + adaptive 1/2/3-slot language switcher (+ overflow ▾)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val availableForSwitcher = maxWidth - if (scriptShortcutLabel != null) 40.dp else 0.dp
            val maxSlots = when {
                enabledSpecs.size <= 1 -> 1
                enabledSpecs.size == 3 && availableForSwitcher >= 116.dp -> 3
                enabledSpecs.size > 3 && availableForSwitcher >= 132.dp -> 3
                else -> 2
            }
            val visibleSpecs = remember(enabledSpecs, activeLanguage, maxSlots) {
                BikolpoLanguageRegistry.computeVisibleSlots(
                    enabledLanguages = enabledSpecs.map { it.code },
                    activeLanguage = activeLanguage,
                    maxSlots = maxSlots
                ).map { BikolpoLanguageRegistry.forCode(it) }
            }
            val hasOverflow = enabledSpecs.size > visibleSpecs.size
            val currentVisibleSpecs by rememberUpdatedState(visibleSpecs)
            val currentEnabledSpecs by rememberUpdatedState(enabledSpecs)
            val currentActiveLanguage by rememberUpdatedState(activeLanguage)
            val currentHasOverflow by rememberUpdatedState(hasOverflow)
            val swipeThresholdPx = with(density) { 22.dp.toPx() }
            val chevronHitMarginPx = with(density) { 6.dp.toPx() }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (scriptShortcutLabel != null) {
                    Box(
                        modifier = Modifier
                            .height(pillHeight)
                            .shadow(utilityShadow, RoundedCornerShape(18.dp))
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (isScriptShortcutActive) palette.actionContainer else palette.keySurface
                            )
                            .then(
                                if (palette.showKeyBorders || isScriptShortcutActive) {
                                    Modifier.border(
                                        0.75.dp,
                                        if (isScriptShortcutActive) palette.accent else palette.keyBorder,
                                        RoundedCornerShape(18.dp)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(onClick = onToggleScriptShortcut)
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = scriptShortcutLabel,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isScriptShortcutActive) {
                                palette.onActionContainer
                            } else {
                                palette.textPrimary
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .height(pillHeight)
                        .shadow(utilityShadow, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.keySurface)
                        .then(
                            if (palette.showKeyBorders) {
                                Modifier.border(0.75.dp, palette.keyBorder, RoundedCornerShape(18.dp))
                            } else {
                                Modifier
                            }
                        )
                        .onGloballyPositioned { coords ->
                            switcherWidthPx = coords.size.width
                            if (rootCoordinates != null && rootCoordinates.isAttached && coords.isAttached) {
                                val pos = rootCoordinates.localPositionOf(coords, Offset.Zero)
                                switcherLeftInRootPx = pos.x
                                switcherTopInRootPx = pos.y
                            }
                        }
                        .pointerInput(enabledSpecs.size, activeLanguage, hasOverflow) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var releasedQuickly = false
                                var quickSwipedStep = 0
                                val closedEarly = withTimeoutOrNull(350L) {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: event.changes.firstOrNull()
                                        if (change == null) {
                                            releasedQuickly = true
                                            return@withTimeoutOrNull true
                                        }
                                        val dx = change.position.x - down.position.x
                                        if (abs(dx) >= swipeThresholdPx) {
                                            quickSwipedStep = if (dx > 0f) 1 else -1
                                            change.consume()
                                            return@withTimeoutOrNull true
                                        }
                                        if (!change.pressed) {
                                            releasedQuickly = true
                                            return@withTimeoutOrNull true
                                        }
                                    }
                                }
                                val activeList = currentEnabledSpecs
                                val enabledCodes = activeList.map { it.code }
                                val activeNow = currentActiveLanguage

                                if (quickSwipedStep != 0 && closedEarly == true) {
                                    // Drain remaining events until finger lift cleanly.
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val c = ev.changes.firstOrNull { it.id == down.id }
                                            ?: ev.changes.firstOrNull()
                                        c?.consume()
                                        if (c == null || !c.pressed) break
                                    }
                                    if (activeList.size >= 2) {
                                        currentOnSelectLanguage(
                                            BikolpoLanguageRegistry.cycleLanguage(
                                                enabledCodes,
                                                activeNow,
                                                step = quickSwipedStep
                                            )
                                        )
                                    }
                                    return@awaitEachGesture
                                }

                                if (releasedQuickly && closedEarly == true) {
                                    if (activeList.size >= 2) {
                                        val overflowNow = currentHasOverflow
                                        if (overflowNow && down.position.x >= chevronStartInPillPx - chevronHitMarginPx) {
                                            currentOnTogglePickerOverlay()
                                        } else {
                                            val slots = currentVisibleSpecs
                                            val slotsWidth = if (overflowNow && chevronStartInPillPx > 0f &&
                                                chevronStartInPillPx < switcherWidthPx.toFloat()
                                            ) {
                                                chevronStartInPillPx
                                            } else {
                                                switcherWidthPx.toFloat()
                                            }.coerceAtLeast(1f)
                                            val idx = ((down.position.x / slotsWidth) * slots.size)
                                                .toInt()
                                                .coerceIn(0, (slots.size - 1).coerceAtLeast(0))
                                            val tapped = slots.getOrNull(idx)
                                            if (tapped != null && tapped.code != activeNow) {
                                                currentOnSelectLanguage(tapped.code)
                                            } else {
                                                currentOnSelectLanguage(
                                                    BikolpoLanguageRegistry.cycleLanguage(
                                                        enabledCodes,
                                                        activeNow,
                                                        step = 1
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    return@awaitEachGesture
                                }

                                if (activeList.size < 2) return@awaitEachGesture
                                currentOnPickerExpanded(true, activeNow)
                                var didDragAfterLongPress = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    val dist = hypot(
                                        change.position.x - down.position.x,
                                        change.position.y - down.position.y
                                    )
                                    if (dist > viewConfig.touchSlop) {
                                        didDragAfterLongPress = true
                                    }
                                    if (didDragAfterLongPress) {
                                        currentOnPickerDrag(
                                            switcherLeftInRootPx + change.position.x,
                                            switcherTopInRootPx + change.position.y
                                        )
                                    }
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                }
                                if (didDragAfterLongPress) {
                                    currentOnPickerCommit()
                                } else {
                                    currentOnPickerKeepOpen()
                                }
                            }
                        }
                        .padding(
                            start = if (visibleSpecs.size >= 3) 8.dp else 10.dp,
                            end = if (hasOverflow) 5.dp else if (visibleSpecs.size >= 3) 8.dp else 10.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (visibleSpecs.size == 1) {
                        Text(
                            text = visibleSpecs[0].nativeName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        visibleSpecs.forEachIndexed { index, spec ->
                            val isSelected = spec.code == activeLanguage
                            if (index > 0) {
                                if (visibleSpecs.size == 2 && !hasOverflow) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = "Switch language",
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                } else {
                                    Text(
                                        text = "·",
                                        fontSize = 11.sp,
                                        color = palette.textMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                            Text(
                                text = spec.shortLabel,
                                fontSize = if (visibleSpecs.size >= 3) 11.sp else 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) palette.accent else palette.textMuted,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (hasOverflow) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "More languages",
                                tint = palette.textSecondary,
                                modifier = Modifier
                                    .size(15.dp)
                                    .onGloballyPositioned { coords ->
                                        chevronStartInPillPx = coords.positionInParent().x
                                    }
                            )
                        }
                    }
                }
            }
        }

        // Right: Input Cluster ([Mode Switch] + 6dp gap + [Talk / Compact Mic])
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .height(pillHeight)
                    .shadow(utilityShadow, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.functionKeySurface)
                    .then(
                        if (palette.showKeyBorders) {
                            Modifier.border(0.75.dp, palette.keyBorder, RoundedCornerShape(10.dp))
                        } else {
                            Modifier
                        }
                    )
                    .pointerInput(mode) {
                        detectTapGestures(
                            onTap = { currentOnToggleMode() },
                            onLongPress = { currentOnSwitchPrevious() }
                        )
                    }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (mode == KeyboardMode.VOICE) {
                        Icons.Rounded.Keyboard
                    } else {
                        Icons.Rounded.GraphicEq
                    },
                    contentDescription = if (mode == KeyboardMode.VOICE) {
                        "Open typing keyboard"
                    } else {
                        "Open voice canvas"
                    },
                    tint = palette.onFunctionKey,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (mode == KeyboardMode.VOICE) {
                Row(
                    modifier = Modifier
                        .scale(pulseScale)
                        .height(pillHeight)
                        .clip(RoundedCornerShape(18.dp))
                        .background(talkBg)
                        .clickable(enabled = !isPreparingVoice, onClick = onToggleTalk)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isPreparingVoice) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = talkFg
                        )
                    } else {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (isListening) "Stop" else "Talk",
                            tint = talkFg,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = when {
                            isPreparingVoice -> "Wait"
                            isListening -> "Stop"
                            else -> "Talk"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = talkFg,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else {
                // Compact icon-only mic pill in Typing mode; pulses coral-red when live.
                Box(
                    modifier = Modifier
                        .scale(pulseScale)
                        .height(pillHeight)
                        .clip(RoundedCornerShape(18.dp))
                        .background(talkBg)
                        .clickable(enabled = !isPreparingVoice, onClick = onToggleTalk)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPreparingVoice) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = talkFg
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = if (isListening) "Stop voice" else "Talk",
                            tint = talkFg,
                            modifier = Modifier.size(17.dp)
                        )
                        if (isListening) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = 4.dp)
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(androidx.compose.ui.graphics.Color.White)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoicePunctuationRow(
    height: Dp,
    marks: List<String>,
    onPunctuationClick: (String) -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val keyHeight = (height - 2.dp).coerceAtLeast(32.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        marks.forEach { mark ->
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight),
                containerColor = palette.functionKeySurface,
                previewLabel = mark,
                onTap = { onPunctuationClick(mark) }
            ) {
                Text(
                    text = mark,
                    color = palette.onFunctionKey,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguagePickerOverlay(
    enabledSpecs: List<BikolpoLanguageSpec>,
    activeLanguage: String,
    hoveredLanguage: String?,
    topOffsetPx: Int,
    rootCoordinates: LayoutCoordinates?,
    onChipBoundsChanged: (String, Rect) -> Unit,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current
    val topDp = with(density) { (topOffsetPx + with(density) { 4.dp.toPx() }).toDp() }

    Box(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(top = topDp, start = 10.dp, end = 10.dp, bottom = 8.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Row(
            modifier = Modifier
                .shadow(8.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(palette.keySurface)
                .border(1.dp, palette.keyBorder, RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                modifier = Modifier.weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                enabledSpecs.forEach { spec ->
                    val isHighlighted = hoveredLanguage != null && spec.code == hoveredLanguage
                    val isActive = spec.code == activeLanguage
                    Box(
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                if (rootCoordinates != null && rootCoordinates.isAttached && coords.isAttached) {
                                    val pos = rootCoordinates.localPositionOf(coords, Offset.Zero)
                                    onChipBoundsChanged(
                                        spec.code,
                                        Rect(
                                            left = pos.x,
                                            top = pos.y,
                                            right = pos.x + coords.size.width,
                                            bottom = pos.y + coords.size.height
                                        )
                                    )
                                }
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                when {
                                    isHighlighted -> palette.accent
                                    isActive -> palette.actionContainer
                                    else -> palette.functionKeySurface
                                }
                            )
                            .clickable { onSelect(spec.code) }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = spec.nativeName,
                            color = when {
                                isHighlighted -> palette.onAccent
                                isActive -> palette.onActionContainer
                                else -> palette.textPrimary
                            },
                            fontSize = 13.sp,
                            fontWeight = if (isHighlighted || isActive) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(palette.functionKeySurface)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun UndoRedoOverlay(
    canUndo: Boolean,
    canRedo: Boolean,
    leftOffsetPx: Float,
    topOffsetPx: Int,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalKeyboardPalette.current
    val density = LocalDensity.current
    val topDp = with(density) { (topOffsetPx + with(density) { 4.dp.toPx() }).toDp() }
    val startDp = with(density) { leftOffsetPx.coerceAtLeast(with(density) { 6.dp.toPx() }).toDp() }

    Box(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(top = topDp, start = startDp, end = 10.dp, bottom = 8.dp),
        contentAlignment = Alignment.TopStart
    ) {
        Row(
            modifier = Modifier
                .shadow(8.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(palette.keySurface)
                .border(1.dp, palette.keyBorder, RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UndoRedoPopupActionButton(
                label = "Undo",
                icon = Icons.AutoMirrored.Rounded.Undo,
                enabled = canUndo,
                onClick = onUndo
            )
            UndoRedoPopupActionButton(
                label = "Redo",
                icon = Icons.AutoMirrored.Rounded.Redo,
                enabled = canRedo,
                onClick = onRedo
            )
        }
    }
}

@Composable
private fun UndoRedoPopupActionButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val bg = if (enabled) palette.functionKeySurface else palette.functionKeySurface.copy(alpha = 0.45f)
    val fg = if (enabled) palette.textPrimary else palette.textMuted.copy(alpha = 0.45f)

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(
                if (enabled) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun NumericRow(
    height: Dp,
    digits: List<String>,
    asciiDigits: List<String>,
    onDigitClick: (String) -> Unit,
    onBackspace: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val keyHeight = (height - 2.dp).coerceAtLeast(34.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        digits.forEachIndexed { idx, digit ->
            val ascii = asciiDigits.getOrElse(idx) { digit }
            val hasAltAscii = digit != ascii
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .height(keyHeight),
                containerColor = palette.keySurface,
                previewLabel = digit,
                longPressPreviewLabel = if (hasAltAscii) ascii else null,
                onTap = { onDigitClick(digit) },
                onLongPress = if (hasAltAscii) ({ onDigitClick(ascii) }) else null
            ) {
                if (hasAltAscii) {
                    Text(
                        text = ascii,
                        color = palette.textMuted,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 4.dp)
                    )
                }
                Text(
                    text = digit,
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        RepeatBackspaceKey(
            modifier = Modifier
                .width(44.dp)
                .height(keyHeight),
            onBackspace = onBackspace
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceCenterCanvas(
    state: BikolpoKeyboardUiState,
    onOpenSetup: () -> Unit,
    onReplaceWord: (String) -> Unit,
    onDeleteWord: () -> Unit,
    onTypeWord: () -> Unit,
    onDismissPickToFix: () -> Unit,
    onUndoCorrection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalKeyboardPalette.current
    val languageName = BikolpoLanguageRegistry.forCode(state.activeLanguage).nativeName
    val activePick = if (!state.isListening && !state.isPreparingVoice && state.isPickToFixEnabled) {
        state.pickToFix
    } else {
        null
    }
    val activeUndo = if (activePick == null && !state.isListening && !state.isPreparingVoice) {
        state.lastCorrectionUndo
    } else {
        null
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.canvasSurface)
            .border(
                width = 1.dp,
                color = when {
                    state.isListening -> palette.accent.copy(alpha = 0.5f)
                    activePick != null -> palette.accent.copy(alpha = 0.28f)
                    else -> palette.canvasBorder
                },
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = if (activePick != null) Alignment.TopCenter else Alignment.Center
    ) {
        when {
            state.statusError != null -> {
                Text(
                    text = state.statusError,
                    color = palette.recordingRed,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }

            state.isPreparingVoice -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = palette.accent
                    )
                    Text(
                        text = state.preparingStatusText ?: "Preparing voice...",
                        color = palette.textSecondary,
                        fontSize = 14.sp
                    )
                }
            }

            state.isListening -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VoiceBarsVisualizer(amplitude = state.amplitude)
                    Text(
                        text = "Listening in $languageName...",
                        color = palette.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            activePick != null -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Replace “${activePick.originalWord}”",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CanvasToolChip(
                                icon = Icons.Rounded.DeleteOutline,
                                label = "Delete",
                                tint = palette.recordingRed,
                                onClick = onDeleteWord
                            )
                            CanvasToolChip(
                                icon = Icons.Rounded.Keyboard,
                                label = "Type",
                                tint = palette.textSecondary,
                                onClick = onTypeWord
                            )
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(palette.functionKeySurface)
                                    .clickable(onClick = onDismissPickToFix),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    if (activePick.suggestions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No close matches for “${activePick.originalWord}”",
                                color = palette.textMuted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                activePick.suggestions.forEachIndexed { index, candidate ->
                                    val isTop = index == 0
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (isTop) {
                                                    palette.actionContainer.copy(alpha = 0.14f)
                                                } else {
                                                    palette.keySurface
                                                }
                                            )
                                            .border(
                                                width = if (isTop) 1.dp else 0.75.dp,
                                                color = if (isTop) palette.accent.copy(alpha = 0.65f) else palette.keyBorder,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable { onReplaceWord(candidate) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = candidate,
                                            color = if (isTop) palette.accent else palette.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = if (isTop) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            !state.isPackReady -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.activeLanguage == BikolpoPreferences.LANG_BN) {
                                "Bangla voice isn't downloaded"
                            } else {
                                "English voice isn't downloaded"
                            },
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Download once for offline voice typing",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onOpenSetup,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.actionContainer,
                            contentColor = palette.onActionContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Download", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            !state.hasMicPermission -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Microphone access needed",
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Allow microphone access to speak",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onOpenSetup,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.actionContainer,
                            contentColor = palette.onActionContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Allow", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            else -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeUndo != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(palette.functionKeySurface)
                                .border(0.75.dp, palette.keyBorder, RoundedCornerShape(18.dp))
                                .padding(start = 11.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Replaced with “${activeUndo.replacementWord}”",
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.actionContainer.copy(alpha = 0.14f))
                                    .clickable(onClick = onUndoCorrection)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Undo",
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Text(
                        text = if (state.isPickToFixEnabled) {
                            "Tap Talk to speak in $languageName, or tap a word to fix"
                        } else {
                            "Tap Talk to speak in $languageName"
                        },
                        color = palette.textMuted,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun CanvasToolChip(
    icon: ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.functionKeySurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            color = tint,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun VoiceBarsVisualizer(amplitude: Float) {
    val palette = LocalKeyboardPalette.current
    val transition = rememberInfiniteTransition(label = "voiceBars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "barPhase"
    )

    val multipliers = remember { listOf(0.45f, 0.78f, 1.0f, 0.85f, 0.55f) }
    val clampedAmp = amplitude.coerceIn(0.12f, 1f)

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(34.dp)
    ) {
        multipliers.forEachIndexed { idx, weight ->
            val wave = if (idx % 2 == 0) phase else (1f - phase)
            val barHeight = (10f + 22f * clampedAmp * weight * (0.65f + 0.35f * wave)).dp
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(barHeight)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
        }
    }
}

@Composable
private fun VoiceBottomActionRow(
    height: Dp,
    commaKey: String,
    questionKey: String,
    longQuestionKey: String,
    primaryPeriod: String,
    secondaryPeriod: String,
    imeAction: Int,
    showEmojiKey: Boolean,
    hapticEnabled: Boolean,
    onOpenSymbols: () -> Unit,
    onPunctuationClick: (String) -> Unit,
    onOpenEmoji: () -> Unit,
    onSpace: () -> Unit,
    onActionKey: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val keyHeight = (height - 2.dp).coerceAtLeast(40.dp)

    // Layout: [ ?123 ] [ ? (long-press !) ] [ , (long-press -) ] [ 😊? ] [ Space ] [ । / . ] [ ↵+⚙ ]
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(if (showEmojiKey) 4.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KeyCapBox(
            modifier = Modifier
                .width(if (showEmojiKey) 46.dp else 48.dp)
                .height(keyHeight),
            containerColor = palette.functionKeySurface,
            onTap = onOpenSymbols
        ) {
            Text(
                text = "?123",
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        KeyCapBox(
            modifier = Modifier
                .width(if (showEmojiKey) 36.dp else 40.dp)
                .height(keyHeight),
            containerColor = palette.functionKeySurface,
            previewLabel = questionKey,
            longPressPreviewLabel = longQuestionKey,
            onTap = { onPunctuationClick(questionKey) },
            onLongPress = { onPunctuationClick(longQuestionKey) }
        ) {
            Text(
                text = longQuestionKey,
                color = palette.textMuted,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 4.dp)
            )
            Text(
                text = questionKey,
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        KeyCapBox(
            modifier = Modifier
                .width(if (showEmojiKey) 36.dp else 40.dp)
                .height(keyHeight),
            containerColor = palette.functionKeySurface,
            previewLabel = commaKey,
            longPressPreviewLabel = "-",
            onTap = { onPunctuationClick(commaKey) },
            onLongPress = { onPunctuationClick("-") }
        ) {
            Text(
                text = "-",
                color = palette.textMuted,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 4.dp)
            )
            Text(
                text = commaKey,
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (showEmojiKey) {
            EmojiSwitchKeyCap(
                modifier = Modifier
                    .width(36.dp)
                    .height(keyHeight),
                onClick = onOpenEmoji
            )
        }

        // Center Space Bar (no preview popup)
        KeyCapBox(
            modifier = Modifier
                .weight(1f)
                .height(keyHeight),
            containerColor = palette.keySurface,
            onTap = onSpace
        ) {
            Icon(
                imageVector = Icons.Rounded.SpaceBar,
                contentDescription = "Space",
                tint = palette.textSecondary,
                modifier = Modifier
                    .size(20.dp)
                    .align(Alignment.Center)
            )
        }

        // Right-thumb primary terminator: [ । / . ] with long-press alternate
        KeyCapBox(
            modifier = Modifier
                .width(if (showEmojiKey) 40.dp else 44.dp)
                .height(keyHeight),
            containerColor = palette.keySurface,
            previewLabel = primaryPeriod,
            longPressPreviewLabel = secondaryPeriod,
            onTap = { onPunctuationClick(primaryPeriod) },
            onLongPress = { onPunctuationClick(secondaryPeriod) }
        ) {
            Text(
                text = secondaryPeriod,
                color = palette.textMuted,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 4.dp)
            )
            Text(
                text = primaryPeriod,
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Dynamic Enter / Send / Search / Done Action Key (long-press opens Settings)
        EnterActionKeyCap(
            modifier = Modifier
                .width(if (showEmojiKey) 54.dp else 56.dp)
                .height(keyHeight),
            imeAction = imeAction,
            hapticEnabled = hapticEnabled,
            onActionKey = onActionKey,
            onOpenSettings = onOpenSettings
        )
    }
}

internal fun actionIconFor(imeAction: Int): ImageVector = when (imeAction) {
    EditorInfo.IME_ACTION_SEARCH -> Icons.Rounded.Search
    EditorInfo.IME_ACTION_SEND -> Icons.AutoMirrored.Rounded.Send
    EditorInfo.IME_ACTION_DONE -> Icons.Rounded.Done
    EditorInfo.IME_ACTION_GO,
    EditorInfo.IME_ACTION_NEXT -> Icons.AutoMirrored.Rounded.ArrowForward
    else -> Icons.AutoMirrored.Rounded.KeyboardReturn
}
