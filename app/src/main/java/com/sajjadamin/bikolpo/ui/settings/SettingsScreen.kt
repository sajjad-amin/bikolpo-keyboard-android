package com.sajjadamin.bikolpo.ui.settings

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.sajjadamin.bikolpo.BuildConfig
import com.sajjadamin.bikolpo.MainActivity
import com.sajjadamin.bikolpo.R
import com.sajjadamin.bikolpo.core.prefs.BanglaSetupChoice
import com.sajjadamin.bikolpo.core.prefs.BikolpoLanguageRegistry
import com.sajjadamin.bikolpo.core.prefs.BikolpoPreferences
import com.sajjadamin.bikolpo.core.prefs.KeyboardHeightPreset
import com.sajjadamin.bikolpo.core.prefs.VoiceIsolationMode
import com.sajjadamin.bikolpo.core.prefs.VoicePunctuationLayout
import com.sajjadamin.bikolpo.core.typing.TextShortcut
import com.sajjadamin.bikolpo.core.typing.TextShortcutStore
import com.sajjadamin.bikolpo.core.voice.LanguagePackSpec
import com.sajjadamin.bikolpo.core.voice.VoicePackManager
import com.sajjadamin.bikolpo.core.voice.VoicePackState
import com.sajjadamin.bikolpo.ui.theme.KeyboardThemeConfig
import com.sajjadamin.bikolpo.ui.theme.LocalKeyboardPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal object SettingsVisibility {
    fun showVoicePunctuationLayout(voicePunctuationRowEnabled: Boolean): Boolean =
        voicePunctuationRowEnabled

    fun showAutoPunctuationToggle(punctuationPackState: VoicePackState): Boolean =
        punctuationPackState is VoicePackState.Installed

    fun showAutoPunctuationEndSentence(
        punctuationPackState: VoicePackState,
        autoPunctuationEnabled: Boolean
    ): Boolean = punctuationPackState is VoicePackState.Installed && autoPunctuationEnabled

    fun showBanglaLayoutSection(enabledLanguages: Collection<String>): Boolean =
        "bn" in enabledLanguages

    fun showBanglaScriptSuggestions(
        enabledLanguages: Collection<String>,
        banglaScriptShortcutEnabled: Boolean
    ): Boolean = "bn" in enabledLanguages && banglaScriptShortcutEnabled

    fun showHindiScriptShortcut(enabledLanguages: Collection<String>): Boolean =
        "hi" in enabledLanguages

    fun showUrduScriptShortcut(enabledLanguages: Collection<String>): Boolean =
        "ur" in enabledLanguages

    fun showArabicHarakatBar(enabledLanguages: Collection<String>): Boolean =
        "ar" in enabledLanguages

    fun showOtherLanguageLayoutsSection(enabledLanguages: Collection<String>): Boolean =
        "hi" in enabledLanguages || "ur" in enabledLanguages || "ar" in enabledLanguages

    fun showClipboardSubSettings(clipboardHistoryEnabled: Boolean): Boolean =
        clipboardHistoryEnabled

    fun showEnglishWordOption(enabledLanguages: Collection<String>): Boolean =
        enabledLanguages.any { it == "bn" || it == "hi" || it == "ur" }

    fun showAutoCapitalization(enabledLanguages: Collection<String>): Boolean =
        "en" in enabledLanguages

    fun showKeyPopupDuration(keyPopupEnabled: Boolean): Boolean =
        keyPopupEnabled
}

private enum class SettingsDestination(val title: String) {
    HOME("Bikolpo"),
    LANGUAGES_VOICE("Languages & Voice"),
    THEMES("Appearance & Themes"),
    KEYBOARD_LAYOUT("Keyboard & Layout"),
    TYPING_FEEDBACK("Typing & Feedback"),
    CLIPBOARD("Clipboard"),
    TEXT_SHORTCUTS("Text Shortcuts"),
    LEARNED_WORDS_BACKUP("Personal Words & Backup"),
    LEARNED_WORDS_VIEWER("Learned Words"),
    ABOUT("About")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    highlightSection: String?,
    onTurnOnBikolpo: () -> Unit,
    onSelectBikolpo: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onHighlightConsumed: () -> Unit
) {
    val setupStatus by viewModel.setupStatus.collectAsState()
    val activeLanguage by viewModel.activeLanguage.collectAsState()
    val enabledLanguages by viewModel.enabledLanguages.collectAsState()
    val hapticEnabled by viewModel.hapticEnabled.collectAsState()
    val keyboardHeightPreset by viewModel.keyboardHeightPreset.collectAsState()
    val banglaScriptShortcutEnabled by viewModel.banglaScriptShortcutEnabled.collectAsState()
    val banglaScriptSuggestionsEnabled by viewModel.banglaScriptSuggestionsEnabled.collectAsState()
    val hindiScriptShortcutEnabled by viewModel.hindiScriptShortcutEnabled.collectAsState()
    val urduScriptShortcutEnabled by viewModel.urduScriptShortcutEnabled.collectAsState()
    val arabicHarakatBarEnabled by viewModel.arabicHarakatBarEnabled.collectAsState()
    val englishOptionInBanglaEnabled by viewModel.englishOptionInBanglaEnabled.collectAsState()
    val nextWordPredictionEnabled by viewModel.nextWordPredictionEnabled.collectAsState()
    val pickToFixEnabled by viewModel.pickToFixEnabled.collectAsState()
    val clipboardHistoryEnabled by viewModel.clipboardHistoryEnabled.collectAsState()
    val clipboardImagesEnabled by viewModel.clipboardImagesEnabled.collectAsState()
    val clipboardAutoExpireEnabled by viewModel.clipboardAutoExpireEnabled.collectAsState()
    val clipboardItemCount by viewModel.clipboardItemCount.collectAsState()
    val terminalKeysEnabled by viewModel.terminalKeysEnabled.collectAsState()
    val autoCapitalizationEnabled by viewModel.autoCapitalizationEnabled.collectAsState()
    val doubleSpacePunctuationEnabled by viewModel.doubleSpacePunctuationEnabled.collectAsState()
    val blockOffensiveWordsEnabled by viewModel.blockOffensiveWordsEnabled.collectAsState()
    val textShortcutsEnabled by viewModel.textShortcutsEnabled.collectAsState()
    val textShortcuts by viewModel.textShortcuts.collectAsState()
    val keyPopupEnabled by viewModel.keyPopupEnabled.collectAsState()
    val keyPopupDurationMs by viewModel.keyPopupDurationMs.collectAsState()
    val voiceIsolationMode by viewModel.voiceIsolationMode.collectAsState()
    val emojiKeyEnabled by viewModel.emojiKeyEnabled.collectAsState()
    val emojiSuggestionsEnabled by viewModel.emojiSuggestionsEnabled.collectAsState()
    val showEmojiInTopBar by viewModel.showEmojiInTopBar.collectAsState()
    val showNumberRow by viewModel.showNumberRow.collectAsState()
    val keepVoiceActiveWhileTyping by viewModel.keepVoiceActiveWhileTyping.collectAsState()
    val longPressSymbolsEnabled by viewModel.longPressSymbolsEnabled.collectAsState()
    val voicePunctuationRowEnabled by viewModel.voicePunctuationRowEnabled.collectAsState()
    val voicePunctuationLayout by viewModel.voicePunctuationLayout.collectAsState()
    val themeConfig by viewModel.themeConfig.collectAsState()
    val profileStatusMessage by viewModel.profileStatusMessage.collectAsState()
    val learnedWordsPreview by viewModel.learnedWordsPreview.collectAsState()
    val manifest by viewModel.manifest.collectAsState()
    val packStates by viewModel.packStates.collectAsState()
    val punctuationPackState by viewModel.punctuationPackState.collectAsState()
    val autoPunctuationEnabled by viewModel.autoPunctuationEnabled.collectAsState()
    val autoPunctuationEndSentence by viewModel.autoPunctuationEndSentence.collectAsState()

    val colors = MaterialTheme.colorScheme
    val clipboardManager = LocalClipboardManager.current
    var currentScreen by rememberSaveable { mutableStateOf(SettingsDestination.HOME) }
    var testText by rememberSaveable { mutableStateOf("") }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var copiedBanner by remember { mutableStateOf(false) }
    var showShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<TextShortcut?>(null) }

    val navigateBack: () -> Unit = {
        currentScreen = when (currentScreen) {
            SettingsDestination.LEARNED_WORDS_VIEWER,
            SettingsDestination.TEXT_SHORTCUTS -> SettingsDestination.LEARNED_WORDS_BACKUP
            else -> SettingsDestination.HOME
        }
        copiedBanner = false
    }

    BackHandler(enabled = currentScreen != SettingsDestination.HOME) {
        navigateBack()
    }

    LaunchedEffect(highlightSection) {
        when (highlightSection) {
            MainActivity.SECTION_LANGUAGES -> {
                currentScreen = SettingsDestination.LANGUAGES_VOICE
                onHighlightConsumed()
            }
            MainActivity.SECTION_SETUP -> {
                currentScreen = SettingsDestination.HOME
                onHighlightConsumed()
            }
        }
    }

    if (showLicensesDialog) {
        OpenSourceLicensesDialog(onDismiss = { showLicensesDialog = false })
    }

    if (showShortcutDialog) {
        ShortcutEditorDialog(
            initial = editingShortcut,
            onDismiss = {
                showShortcutDialog = false
                editingShortcut = null
            },
            onSave = { trigger, phrases ->
                val saved = viewModel.saveTextShortcut(editingShortcut?.trigger, trigger, phrases)
                if (saved) {
                    showShortcutDialog = false
                    editingShortcut = null
                }
                saved
            }
        )
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (currentScreen != SettingsDestination.HOME) {
                        IconButton(onClick = navigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = colors.onBackground
                            )
                        }
                    }
                },
                title = {
                    if (currentScreen == SettingsDestination.HOME) {
                        Column {
                            Text(
                                text = "Bikolpo",
                                color = colors.onBackground,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Voice-first multilingual keyboard",
                                color = colors.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        Text(
                            text = currentScreen.title,
                            color = colors.onBackground,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                actions = {
                    if (currentScreen == SettingsDestination.LEARNED_WORDS_VIEWER &&
                        !learnedWordsPreview.isLoading &&
                        !learnedWordsPreview.isEmpty
                    ) {
                        TextButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(learnedWordsPreview.prettyText))
                                copiedBanner = true
                            }
                        ) {
                            Text(
                                text = if (copiedBanner) "Copied" else "Copy Data",
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (currentScreen == SettingsDestination.TEXT_SHORTCUTS) {
                        IconButton(
                            onClick = {
                                editingShortcut = null
                                showShortcutDialog = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add Shortcut",
                                tint = colors.primary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        }
    ) { innerPadding ->
        if (currentScreen == SettingsDestination.LEARNED_WORDS_VIEWER) {
            LearnedWordsViewerScreen(
                previewState = learnedWordsPreview,
                onSelectFilter = viewModel::selectLearnedWordsLanguageFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        } else if (currentScreen == SettingsDestination.THEMES) {
            AppearanceAndThemesScreen(
                themeConfig = themeConfig,
                longPressSymbolsEnabled = longPressSymbolsEnabled,
                onSelectPreset = viewModel::setThemePreset,
                onKeyBordersChange = viewModel::setKeyBordersEnabled,
                onCustomColorChange = viewModel::setCustomThemeColors,
                onResetCustomColors = viewModel::resetCustomThemeColors,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .imePadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (currentScreen) {
                    SettingsDestination.HOME -> SettingsHomeContent(
                        setupStatus = setupStatus,
                        activeLanguage = activeLanguage,
                        enabledLanguages = enabledLanguages,
                        packStates = packStates,
                        themeConfig = themeConfig,
                        keyboardHeightPreset = keyboardHeightPreset,
                        banglaScriptShortcutEnabled = banglaScriptShortcutEnabled,
                        clipboardHistoryEnabled = clipboardHistoryEnabled,
                        clipboardItemCount = clipboardItemCount,
                        keyPopupEnabled = keyPopupEnabled,
                        keyPopupDurationMs = keyPopupDurationMs,
                        hapticEnabled = hapticEnabled,
                        highlightSetup = highlightSection == MainActivity.SECTION_SETUP,
                        testText = testText,
                        onTestTextChange = { testText = it },
                        onTurnOnBikolpo = onTurnOnBikolpo,
                        onSelectBikolpo = onSelectBikolpo,
                        onRequestMicrophone = onRequestMicrophone,
                        onApplyTypingStyle = viewModel::applyTypingStyleChoice,
                        onNavigate = { currentScreen = it }
                    )

                    SettingsDestination.LANGUAGES_VOICE -> LanguagesAndVoiceScreen(
                        activeLanguage = activeLanguage,
                        enabledLanguages = enabledLanguages,
                        languages = manifest.languages,
                        packStates = packStates,
                        punctuationPackState = punctuationPackState,
                        punctuationPackSizeBytes = manifest.punctuationPack?.totalDownloadBytes()
                            ?: VoicePackManager.DEFAULT_PUNCTUATION_PACK.totalDownloadBytes(),
                        voiceIsolationMode = voiceIsolationMode,
                        keepVoiceActiveWhileTyping = keepVoiceActiveWhileTyping,
                        voicePunctuationRowEnabled = voicePunctuationRowEnabled,
                        voicePunctuationLayout = voicePunctuationLayout,
                        autoPunctuationEnabled = autoPunctuationEnabled,
                        autoPunctuationEndSentence = autoPunctuationEndSentence,
                        sharedVoiceLanguagesFor = viewModel::sharedVoiceLanguagesFor,
                        onSelectLanguage = viewModel::setLanguage,
                        onEnableLanguage = viewModel::enableLanguage,
                        onDisableLanguage = viewModel::disableLanguage,
                        onMoveLanguage = viewModel::moveLanguage,
                        onVoiceIsolationModeChange = viewModel::setVoiceIsolationMode,
                        onKeepVoiceActiveWhileTypingChange = viewModel::setKeepVoiceActiveWhileTypingEnabled,
                        onVoicePunctuationRowChange = viewModel::setVoicePunctuationRowEnabled,
                        onVoicePunctuationLayoutChange = viewModel::setVoicePunctuationLayout,
                        onAutoPunctuationChange = viewModel::setAutoPunctuationEnabled,
                        onAutoPunctuationEndSentenceChange = viewModel::setAutoPunctuationEndSentenceEnabled,
                        onDownload = viewModel::downloadLanguage,
                        onCancel = viewModel::cancelDownload,
                        onDelete = viewModel::deleteLanguage,
                        onDownloadPunctuation = viewModel::downloadPunctuationPack,
                        onCancelPunctuation = viewModel::cancelPunctuationDownload,
                        onDeletePunctuation = viewModel::deletePunctuationPack
                    )

                    SettingsDestination.THEMES -> Unit

                    SettingsDestination.KEYBOARD_LAYOUT -> KeyboardAndLayoutScreen(
                        enabledLanguages = enabledLanguages,
                        keyboardHeightPreset = keyboardHeightPreset,
                        banglaScriptShortcutEnabled = banglaScriptShortcutEnabled,
                        banglaScriptSuggestionsEnabled = banglaScriptSuggestionsEnabled,
                        hindiScriptShortcutEnabled = hindiScriptShortcutEnabled,
                        urduScriptShortcutEnabled = urduScriptShortcutEnabled,
                        arabicHarakatBarEnabled = arabicHarakatBarEnabled,
                        showNumberRow = showNumberRow,
                        terminalKeysEnabled = terminalKeysEnabled,
                        emojiKeyEnabled = emojiKeyEnabled,
                        showEmojiInTopBar = showEmojiInTopBar,
                        onHeightPresetChange = viewModel::setKeyboardHeightPreset,
                        onBanglaScriptShortcutChange = viewModel::setBanglaScriptShortcutEnabled,
                        onBanglaScriptSuggestionsChange = viewModel::setBanglaScriptSuggestionsEnabled,
                        onHindiScriptShortcutChange = viewModel::setHindiScriptShortcutEnabled,
                        onUrduScriptShortcutChange = viewModel::setUrduScriptShortcutEnabled,
                        onArabicHarakatBarChange = viewModel::setArabicHarakatBarEnabled,
                        onShowNumberRowChange = viewModel::setShowNumberRowEnabled,
                        onTerminalKeysChange = viewModel::setTerminalKeysEnabled,
                        onEmojiKeyChange = viewModel::setEmojiKeyEnabled,
                        onShowEmojiInTopBarChange = viewModel::setShowEmojiInTopBarEnabled
                    )

                    SettingsDestination.TYPING_FEEDBACK -> TypingAndFeedbackScreen(
                        enabledLanguages = enabledLanguages,
                        englishOptionInBanglaEnabled = englishOptionInBanglaEnabled,
                        nextWordPredictionEnabled = nextWordPredictionEnabled,
                        pickToFixEnabled = pickToFixEnabled,
                        emojiSuggestionsEnabled = emojiSuggestionsEnabled,
                        longPressSymbolsEnabled = longPressSymbolsEnabled,
                        autoCapitalizationEnabled = autoCapitalizationEnabled,
                        doubleSpacePunctuationEnabled = doubleSpacePunctuationEnabled,
                        blockOffensiveWordsEnabled = blockOffensiveWordsEnabled,
                        keyPopupEnabled = keyPopupEnabled,
                        keyPopupDurationMs = keyPopupDurationMs,
                        hapticEnabled = hapticEnabled,
                        onEnglishOptionInBanglaChange = viewModel::setEnglishOptionInBanglaEnabled,
                        onNextWordPredictionChange = viewModel::setNextWordPredictionEnabled,
                        onPickToFixEnabledChange = viewModel::setPickToFixEnabled,
                        onEmojiSuggestionsChange = viewModel::setEmojiSuggestionsEnabled,
                        onLongPressSymbolsChange = viewModel::setLongPressSymbolsEnabled,
                        onAutoCapitalizationChange = viewModel::setAutoCapitalizationEnabled,
                        onDoubleSpacePunctuationChange = viewModel::setDoubleSpacePunctuationEnabled,
                        onBlockOffensiveWordsChange = viewModel::setBlockOffensiveWordsEnabled,
                        onKeyPopupEnabledChange = viewModel::setKeyPopupEnabled,
                        onKeyPopupDurationChange = viewModel::setKeyPopupDurationMs,
                        onHapticChange = viewModel::setHapticEnabled
                    )

                    SettingsDestination.CLIPBOARD -> ClipboardSettingsScreen(
                        clipboardHistoryEnabled = clipboardHistoryEnabled,
                        clipboardImagesEnabled = clipboardImagesEnabled,
                        clipboardAutoExpireEnabled = clipboardAutoExpireEnabled,
                        clipboardItemCount = clipboardItemCount,
                        onClipboardHistoryChange = viewModel::setClipboardHistoryEnabled,
                        onClipboardImagesChange = viewModel::setClipboardImagesEnabled,
                        onClipboardAutoExpireChange = viewModel::setClipboardAutoExpireEnabled,
                        onClearRecent = viewModel::clearClipboardRecent,
                        onClearAll = viewModel::clearClipboardAll
                    )

                    SettingsDestination.TEXT_SHORTCUTS -> TextShortcutsScreen(
                        enabled = textShortcutsEnabled,
                        shortcuts = textShortcuts,
                        onToggleEnabled = viewModel::setTextShortcutsEnabled,
                        onAddClick = {
                            editingShortcut = null
                            showShortcutDialog = true
                        },
                        onEditClick = { shortcut ->
                            editingShortcut = shortcut
                            showShortcutDialog = true
                        },
                        onDeleteClick = { shortcut ->
                            viewModel.deleteTextShortcut(shortcut.trigger)
                        }
                    )

                    SettingsDestination.LEARNED_WORDS_BACKUP -> LearnedWordsAndBackupScreen(
                        textShortcutsEnabled = textShortcutsEnabled,
                        textShortcutsCount = textShortcuts.size,
                        profileStatusMessage = profileStatusMessage,
                        onOpenTextShortcuts = { currentScreen = SettingsDestination.TEXT_SHORTCUTS },
                        onViewLearnedWords = {
                            copiedBanner = false
                            viewModel.loadLearnedWordsPreview()
                            currentScreen = SettingsDestination.LEARNED_WORDS_VIEWER
                        },
                        onExportBackup = viewModel::exportLearnedWordsToUri,
                        onImportBackup = viewModel::importLearnedWordsFromUri,
                        onClearProfileStatus = viewModel::clearProfileStatusMessage,
                        onClearLearnedWords = viewModel::clearLearnedWords
                    )

                    SettingsDestination.ABOUT -> AboutScreen(
                        onOpenLicenses = { showLicensesDialog = true }
                    )

                    SettingsDestination.LEARNED_WORDS_VIEWER -> Unit
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun SettingsHomeContent(
    setupStatus: SetupStatus,
    activeLanguage: String,
    enabledLanguages: List<String>,
    packStates: Map<String, VoicePackState>,
    themeConfig: KeyboardThemeConfig,
    keyboardHeightPreset: KeyboardHeightPreset,
    banglaScriptShortcutEnabled: Boolean,
    clipboardHistoryEnabled: Boolean,
    clipboardItemCount: Int,
    keyPopupEnabled: Boolean,
    keyPopupDurationMs: Int,
    hapticEnabled: Boolean,
    highlightSetup: Boolean,
    testText: String,
    onTestTextChange: (String) -> Unit,
    onTurnOnBikolpo: () -> Unit,
    onSelectBikolpo: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onApplyTypingStyle: (BanglaSetupChoice) -> Unit,
    onNavigate: (SettingsDestination) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val palette = LocalKeyboardPalette.current

    // 1. Setup Card (compact summary once complete; actionable checklist when incomplete)
    if (setupStatus.isAllReady) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = palette.readyGreen,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = "All set",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Bikolpo is active and ready for voice typing",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
    } else {
        SectionCard(title = "Setup", highlighted = highlightSetup) {
            SetupRow(
                title = "Turn on Bikolpo",
                subtitle = if (setupStatus.isKeyboardEnabled) "Enabled in keyboard settings" else "Allow Bikolpo in system settings",
                done = setupStatus.isKeyboardEnabled,
                actionLabel = "Turn on",
                onAction = onTurnOnBikolpo
            )
            HorizontalDivider(color = colors.outlineVariant)
            SetupRow(
                title = "Select Bikolpo",
                subtitle = if (setupStatus.isKeyboardSelected) "Active keyboard" else "Choose Bikolpo as your keyboard",
                done = setupStatus.isKeyboardSelected,
                actionLabel = "Select",
                onAction = onSelectBikolpo
            )
            HorizontalDivider(color = colors.outlineVariant)
            SetupRow(
                title = "Microphone Access",
                subtitle = if (setupStatus.hasMicrophoneAccess) "Ready for voice typing" else "Needed to hear your voice",
                done = setupStatus.hasMicrophoneAccess,
                actionLabel = "Allow",
                onAction = onRequestMicrophone
            )
            if (!setupStatus.hasCompletedTypingStyleSetup) {
                HorizontalDivider(color = colors.outlineVariant)
                TypingStyleSetupStep(onSelectChoice = onApplyTypingStyle)
            }
        }
    }

    // 2. Categorized Navigation List
    val activeNames = enabledLanguages.take(2).map { BikolpoLanguageRegistry.forCode(it).nativeName }
    val enabledLabel = if (enabledLanguages.size > 2) {
        "${activeNames.joinToString(" • ")} + ${enabledLanguages.size - 2} more"
    } else {
        activeNames.joinToString(" • ")
    }
    val readyPacksCount = enabledLanguages
        .mapNotNull { code -> packStates[code] }
        .count { it is VoicePackState.Installed || it is VoicePackState.UpdateAvailable }
    val voiceSummary = if (readyPacksCount > 0) {
        "$enabledLabel • $readyPacksCount voice ready"
    } else {
        enabledLabel
    }
    val layoutSummary = "${keyboardHeightPreset.label} height • " +
        if (banglaScriptShortcutEnabled) "ক খ গ enabled" else "ক খ গ off"
    val popupSummary = if (keyPopupEnabled) {
        "Key popup ${keyPopupDurationMs} ms"
    } else {
        "Key popup off"
    }
    val feedbackSummary = "$popupSummary • Vibration " + if (hapticEnabled) "on" else "off"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        SettingsCategoryRow(
            icon = Icons.Rounded.Language,
            title = "Languages & Voice",
            subtitle = voiceSummary,
            onClick = { onNavigate(SettingsDestination.LANGUAGES_VOICE) }
        )
        HorizontalDivider(color = colors.outlineVariant)
        SettingsCategoryRow(
            icon = Icons.Rounded.Palette,
            title = "Appearance & Themes",
            subtitle = "${themeConfig.preset.label} • " +
                if (themeConfig.keyBordersEnabled) "Key borders on" else "Borderless keys",
            onClick = { onNavigate(SettingsDestination.THEMES) }
        )
        HorizontalDivider(color = colors.outlineVariant)
        SettingsCategoryRow(
            icon = Icons.Rounded.Keyboard,
            title = "Keyboard & Layout",
            subtitle = layoutSummary,
            onClick = { onNavigate(SettingsDestination.KEYBOARD_LAYOUT) }
        )
        HorizontalDivider(color = colors.outlineVariant)
        SettingsCategoryRow(
            icon = Icons.Rounded.Tune,
            title = "Typing & Feedback",
            subtitle = feedbackSummary,
            onClick = { onNavigate(SettingsDestination.TYPING_FEEDBACK) }
        )
        HorizontalDivider(color = colors.outlineVariant)
        val clipboardSummary = when {
            !clipboardHistoryEnabled -> "Off"
            clipboardItemCount == 0 -> "On • No saved items"
            clipboardItemCount == 1 -> "On • 1 saved item"
            else -> "On • $clipboardItemCount saved items"
        }
        SettingsCategoryRow(
            icon = Icons.Rounded.ContentPaste,
            title = "Clipboard",
            subtitle = clipboardSummary,
            onClick = { onNavigate(SettingsDestination.CLIPBOARD) }
        )
        HorizontalDivider(color = colors.outlineVariant)
        SettingsCategoryRow(
            icon = Icons.Rounded.BookmarkBorder,
            title = "Personal Words & Backup",
            subtitle = "Learned words, shortcuts & backup",
            onClick = { onNavigate(SettingsDestination.LEARNED_WORDS_BACKUP) }
        )
        HorizontalDivider(color = colors.outlineVariant)
        SettingsCategoryRow(
            icon = Icons.Rounded.Info,
            title = "About",
            subtitle = "Version ${BuildConfig.VERSION_NAME}",
            onClick = { onNavigate(SettingsDestination.ABOUT) }
        )
    }

    // 3. Try Bikolpo Box on Home
    SectionCard(title = "Try Bikolpo") {
        OutlinedTextField(
            value = testText,
            onValueChange = onTestTextChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text("Try Bikolpo here", color = colors.onSurfaceVariant)
            },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.onSurface,
                unfocusedTextColor = colors.onSurface,
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outlineVariant,
                focusedContainerColor = colors.surfaceVariant.copy(alpha = 0.5f),
                unfocusedContainerColor = colors.surfaceVariant.copy(alpha = 0.35f)
            )
        )
    }
}

@Composable
private fun TypingStyleSetupStep(
    onSelectChoice: (BanglaSetupChoice) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Bangla Typing Style",
                color = colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Choose how you type Bangla",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TypingStyleOptionCard(
                title = "English letters → বাংলা",
                subtitle = "ami → আমি",
                onClick = { onSelectChoice(BanglaSetupChoice.ENGLISH_TO_BANGLA) },
                modifier = Modifier.fillMaxWidth()
            )
            TypingStyleOptionCard(
                title = "Bangla letters (ক খ গ)",
                subtitle = "Direct Bangla keys",
                onClick = { onSelectChoice(BanglaSetupChoice.BANGLA_LETTERS) },
                modifier = Modifier.fillMaxWidth()
            )
            TypingStyleOptionCard(
                title = "Use both",
                subtitle = "Switch anytime with ক",
                onClick = { onSelectChoice(BanglaSetupChoice.BOTH) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun TypingStyleOptionCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant.copy(alpha = 0.6f))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = colors.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = colors.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsCategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun LanguagesAndVoiceScreen(
    activeLanguage: String,
    enabledLanguages: List<String>,
    languages: List<LanguagePackSpec>,
    packStates: Map<String, VoicePackState>,
    punctuationPackState: VoicePackState,
    punctuationPackSizeBytes: Long,
    voiceIsolationMode: VoiceIsolationMode,
    keepVoiceActiveWhileTyping: Boolean,
    voicePunctuationRowEnabled: Boolean,
    voicePunctuationLayout: VoicePunctuationLayout,
    autoPunctuationEnabled: Boolean,
    autoPunctuationEndSentence: Boolean,
    sharedVoiceLanguagesFor: (String) -> List<LanguagePackSpec>,
    onSelectLanguage: (String) -> Unit,
    onEnableLanguage: (String) -> Unit,
    onDisableLanguage: (String) -> Unit,
    onMoveLanguage: (String, Int) -> Unit,
    onVoiceIsolationModeChange: (VoiceIsolationMode) -> Unit,
    onKeepVoiceActiveWhileTypingChange: (Boolean) -> Unit,
    onVoicePunctuationRowChange: (Boolean) -> Unit,
    onVoicePunctuationLayoutChange: (VoicePunctuationLayout) -> Unit,
    onAutoPunctuationChange: (Boolean) -> Unit,
    onAutoPunctuationEndSentenceChange: (Boolean) -> Unit,
    onDownload: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDownloadPunctuation: () -> Unit,
    onCancelPunctuation: () -> Unit,
    onDeletePunctuation: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val manifestByCode = remember(languages) { languages.associateBy { it.code } }
    var pendingSharedDeleteCode by remember { mutableStateOf<String?>(null) }

    val requestDelete: (String) -> Unit = { code ->
        val shared = sharedVoiceLanguagesFor(code)
        if (shared.size > 1) {
            pendingSharedDeleteCode = code
        } else {
            onDelete(code)
        }
    }

    val deleteTarget = pendingSharedDeleteCode
    if (deleteTarget != null) {
        val shared = sharedVoiceLanguagesFor(deleteTarget)
        val namesList = shared.joinToString(" and ") { it.name }
        AlertDialog(
            onDismissRequest = { pendingSharedDeleteCode = null },
            title = {
                Text(
                    text = "Remove shared voice download?",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = "Used by both $namesList. Removing it turns off offline voice typing for those languages until downloaded again.",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(deleteTarget)
                        pendingSharedDeleteCode = null
                    }
                ) {
                    Text("Remove", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSharedDeleteCode = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    SectionCard(
        title = "Active Languages",
        subtitle = "First languages in this list show in your keyboard bar. Drag the handle or use arrows to reorder."
    ) {
        var draggingCode by remember { mutableStateOf<String?>(null) }
        var dragAccumulatedPx by remember { mutableFloatStateOf(0f) }
        var rowHeightPx by remember { mutableFloatStateOf(160f) }

        enabledLanguages.forEachIndexed { index, code ->
            if (index > 0) {
                HorizontalDivider(color = colors.outlineVariant)
            }
            val spec = manifestByCode[code] ?: LanguagePackSpec(
                code = code,
                name = BikolpoLanguageRegistry.forCode(code).englishName,
                nativeName = BikolpoLanguageRegistry.forCode(code).nativeName,
                version = 1,
                filename = "$code.tzf",
                url = "",
                sizeBytes = 0L
            )
            val isDragging = draggingCode == code
            val packState = packStates[code] ?: VoicePackState.NotDownloaded

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 1f else 0f)
                    .offset {
                        IntOffset(
                            0,
                            if (isDragging) dragAccumulatedPx.roundToInt() else 0
                        )
                    }
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            rowHeightPx = size.height.toFloat()
                        }
                    }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "Reorder",
                        tint = if (isDragging) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .pointerInput(code, enabledLanguages) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        draggingCode = code
                                        dragAccumulatedPx = 0f
                                    },
                                    onDragEnd = {
                                        draggingCode = null
                                        dragAccumulatedPx = 0f
                                    },
                                    onDragCancel = {
                                        draggingCode = null
                                        dragAccumulatedPx = 0f
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragAccumulatedPx += dragAmount
                                        val threshold = (rowHeightPx * 0.55f).coerceAtLeast(48f)
                                        if (dragAccumulatedPx > threshold) {
                                            onMoveLanguage(code, +1)
                                            dragAccumulatedPx -= rowHeightPx
                                        } else if (dragAccumulatedPx < -threshold) {
                                            onMoveLanguage(code, -1)
                                            dragAccumulatedPx += rowHeightPx
                                        }
                                    }
                                )
                            }
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectLanguage(code) }
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (spec.nativeName == spec.name) {
                                    spec.name
                                } else {
                                    "${spec.name} (${spec.nativeName})"
                                },
                                color = colors.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (activeLanguage == code) {
                                Text(
                                    text = "Selected",
                                    color = colors.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.primaryContainer)
                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { onMoveLanguage(code, -1) },
                        enabled = index > 0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Move up",
                            tint = if (index > 0) colors.onSurfaceVariant else colors.outlineVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { onMoveLanguage(code, +1) },
                        enabled = index < enabledLanguages.lastIndex,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Move down",
                            tint = if (index < enabledLanguages.lastIndex) colors.onSurfaceVariant else colors.outlineVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Switch(
                        checked = true,
                        enabled = enabledLanguages.size > 1,
                        onCheckedChange = { checked ->
                            if (!checked) {
                                onDisableLanguage(code)
                            }
                        }
                    )
                }

                LanguagePackRow(
                    spec = spec,
                    state = packState,
                    showLanguageTitle = false,
                    onDownload = { onDownload(code) },
                    onCancel = { onCancel(code) },
                    onDelete = { requestDelete(code) }
                )
            }
        }
    }

    val disabledSpecs = BikolpoLanguageRegistry.ALL
        .filter { it.code !in enabledLanguages }
        .map { reg ->
            manifestByCode[reg.code] ?: LanguagePackSpec(
                code = reg.code,
                name = reg.englishName,
                nativeName = reg.nativeName,
                version = 1,
                filename = "${reg.code}.tzf",
                url = "",
                sizeBytes = 0L
            )
        }

    if (disabledSpecs.isNotEmpty()) {
        SectionCard(
            title = "Add Languages",
            subtitle = "Turn on more languages for offline voice typing and quick switching."
        ) {
            disabledSpecs.forEachIndexed { index, spec ->
                if (index > 0) {
                    HorizontalDivider(color = colors.outlineVariant)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (spec.nativeName == spec.name) {
                                spec.name
                            } else {
                                "${spec.name} (${spec.nativeName})"
                            },
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        val infoText = if (spec.sizeBytes > 0L) {
                            "Offline voice download: ${formatBytes(spec.sizeBytes)}"
                        } else {
                            "Ready to add"
                        }
                        Text(
                            text = infoText,
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { onEnableLanguage(spec.code) },
                        border = BorderStroke(1.dp, colors.primary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    SectionCard(
        title = "Voice Isolation",
        subtitle = "Control how clearly Bikolpo separates your voice from room noise."
    ) {
        val options = listOf(
            Triple(
                VoiceIsolationMode.OFF,
                "Off",
                "Use raw microphone audio with no sound filtering"
            ),
            Triple(
                VoiceIsolationMode.BALANCED,
                "Balanced",
                "Whisper-friendly cleanup that keeps soft close speech clear"
            ),
            Triple(
                VoiceIsolationMode.STRONG,
                "Strong",
                "Filter out room noise and distant voices around you"
            )
        )
        options.forEachIndexed { index, (mode, title, subtitle) ->
            if (index > 0) {
                HorizontalDivider(color = colors.outlineVariant)
            }
            val selected = voiceIsolationMode == mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onVoiceIsolationModeChange(mode) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RadioButton(
                    selected = selected,
                    onClick = { onVoiceIsolationModeChange(mode) }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (mode == VoiceIsolationMode.BALANCED) {
                            Text(
                                text = "Default",
                                color = colors.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.primaryContainer)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }

    SectionCard(
        title = "Voice Controls",
        subtitle = "Customize how voice input behaves alongside typing."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Keep Voice Active While Typing",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Keep listening when switching to the typing keyboard",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = keepVoiceActiveWhileTyping,
                onCheckedChange = onKeepVoiceActiveWhileTypingChange
            )
        }

        HorizontalDivider(color = colors.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Quick Punctuation Row",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Show one-tap punctuation marks in voice mode",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = voicePunctuationRowEnabled,
                onCheckedChange = onVoicePunctuationRowChange
            )
        }

        AnimatedVisibility(
            visible = SettingsVisibility.showVoicePunctuationLayout(voicePunctuationRowEnabled)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HorizontalDivider(color = colors.outlineVariant)
                Text(
                    text = "Punctuation Row Layout",
                    color = colors.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                VoicePunctuationLayout.entries.forEach { layoutOption ->
                    val selectedLayout = voicePunctuationLayout == layoutOption
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onVoicePunctuationLayoutChange(layoutOption) }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RadioButton(
                            selected = selectedLayout,
                            onClick = { onVoicePunctuationLayoutChange(layoutOption) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = layoutOption.label,
                                    color = colors.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                if (layoutOption == VoicePunctuationLayout.EXPANDED) {
                                    Text(
                                        text = "Default",
                                        color = colors.primary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.primaryContainer)
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = layoutOption.subtitle,
                                color = colors.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }

    val palette = LocalKeyboardPalette.current
    SectionCard(
        title = "Smart Punctuation (Experimental)",
        subtitle = "Offline commas, periods & question marks for Bangla, English, Arabic & Hindi"
    ) {
        val punctDisplaySpec = remember(punctuationPackSizeBytes) {
            LanguagePackSpec(
                code = "punctuation",
                name = "Smart Punctuation",
                nativeName = "Smart Punctuation",
                version = 1,
                filename = "punctuation",
                url = "",
                sizeBytes = punctuationPackSizeBytes
            )
        }
        LanguagePackRow(
            spec = punctDisplaySpec,
            state = punctuationPackState,
            showLanguageTitle = false,
            onDownload = onDownloadPunctuation,
            onCancel = onCancelPunctuation,
            onDelete = onDeletePunctuation
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.warnAmber.copy(alpha = 0.12f))
                .border(0.75.dp, palette.warnAmber.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(
                text = "Experimental: Runs an extra offline language model alongside voice recognition. May slightly increase memory usage or response time on some devices.",
                color = colors.onSurface,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }

        AnimatedVisibility(
            visible = SettingsVisibility.showAutoPunctuationToggle(punctuationPackState)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalDivider(color = colors.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enable Auto-Punctuation",
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Add commas and question marks automatically as you speak",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = autoPunctuationEnabled,
                        onCheckedChange = onAutoPunctuationChange
                    )
                }

                AnimatedVisibility(
                    visible = SettingsVisibility.showAutoPunctuationEndSentence(
                        punctuationPackState = punctuationPackState,
                        autoPunctuationEnabled = autoPunctuationEnabled
                    )
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HorizontalDivider(color = colors.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-End Sentence (। / .)",
                                    color = colors.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Add a danda or period automatically after a pause. Keep off to avoid unexpected sentence endings while thinking.",
                                    color = colors.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = autoPunctuationEndSentence,
                                onCheckedChange = onAutoPunctuationEndSentenceChange
                            )
                        }
                    }
                }
            }
        }
    }

    Text(
        text = "Offline voice files stay on your phone. Bangla, English, Arabic, Urdu, and Hindi all include dedicated keyboards and word suggestions.",
        color = colors.onSurfaceVariant,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyboardAndLayoutScreen(
    enabledLanguages: Collection<String>,
    keyboardHeightPreset: KeyboardHeightPreset,
    banglaScriptShortcutEnabled: Boolean,
    banglaScriptSuggestionsEnabled: Boolean,
    hindiScriptShortcutEnabled: Boolean,
    urduScriptShortcutEnabled: Boolean,
    arabicHarakatBarEnabled: Boolean,
    showNumberRow: Boolean,
    terminalKeysEnabled: Boolean,
    emojiKeyEnabled: Boolean,
    showEmojiInTopBar: Boolean,
    onHeightPresetChange: (KeyboardHeightPreset) -> Unit,
    onBanglaScriptShortcutChange: (Boolean) -> Unit,
    onBanglaScriptSuggestionsChange: (Boolean) -> Unit,
    onHindiScriptShortcutChange: (Boolean) -> Unit,
    onUrduScriptShortcutChange: (Boolean) -> Unit,
    onArabicHarakatBarChange: (Boolean) -> Unit,
    onShowNumberRowChange: (Boolean) -> Unit,
    onTerminalKeysChange: (Boolean) -> Unit,
    onEmojiKeyChange: (Boolean) -> Unit,
    onShowEmojiInTopBarChange: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme

    SectionCard(title = "Size") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Height,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Keyboard Height",
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Adjust how tall the keyboard appears",
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeyboardHeightPreset.entries.forEach { preset ->
                    val selected = keyboardHeightPreset == preset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
                            .border(
                                1.dp,
                                if (selected) colors.primary else colors.outlineVariant,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onHeightPresetChange(preset) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = preset.label,
                            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    AnimatedVisibility(visible = SettingsVisibility.showBanglaLayoutSection(enabledLanguages)) {
        SectionCard(title = "Bangla Layout") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bangla Letter Layout (ক খ গ)",
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Show the ক button for direct Bangla letter typing",
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = banglaScriptShortcutEnabled,
                    onCheckedChange = onBanglaScriptShortcutChange
                )
            }
            AnimatedVisibility(
                visible = SettingsVisibility.showBanglaScriptSuggestions(
                    enabledLanguages = enabledLanguages,
                    banglaScriptShortcutEnabled = banglaScriptShortcutEnabled
                )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Word Suggestions for ক খ গ",
                                color = colors.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Show word suggestions above Bangla letters",
                                color = colors.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = banglaScriptSuggestionsEnabled,
                            onCheckedChange = onBanglaScriptSuggestionsChange
                        )
                    }
                }
            }
        }
    }

    AnimatedVisibility(visible = SettingsVisibility.showOtherLanguageLayoutsSection(enabledLanguages)) {
        SectionCard(title = "Hindi, Urdu & Arabic Layouts") {
            var shownFirst = false
            if (SettingsVisibility.showHindiScriptShortcut(enabledLanguages)) {
                shownFirst = true
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hindi Letter Layout (क ख ग)",
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Show a क button on the keyboard bar for direct Hindi letters",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = hindiScriptShortcutEnabled,
                        onCheckedChange = onHindiScriptShortcutChange
                    )
                }
            }
            if (SettingsVisibility.showUrduScriptShortcut(enabledLanguages)) {
                if (shownFirst) {
                    HorizontalDivider(color = colors.outlineVariant)
                }
                shownFirst = true
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Urdu Letter Layout (ا ب پ)",
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Show a quick switch between Roman Urdu and Urdu letters",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = urduScriptShortcutEnabled,
                        onCheckedChange = onUrduScriptShortcutChange
                    )
                }
            }
            if (SettingsVisibility.showArabicHarakatBar(enabledLanguages)) {
                if (shownFirst) {
                    HorizontalDivider(color = colors.outlineVariant)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Arabic Vowel Marks Bar",
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Show quick vowel marks above Arabic letters",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = arabicHarakatBarEnabled,
                        onCheckedChange = onArabicHarakatBarChange
                    )
                }
            }
        }
    }

    SectionCard(title = "Extra Keys") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Number row",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Show a dedicated number row at the top of the keyboard",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(
                checked = showNumberRow,
                onCheckedChange = onShowNumberRowChange
            )
        }
        HorizontalDivider(color = colors.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Control & Arrow Keys",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Show Ctrl, Esc, Tab, and arrow keys while typing",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(
                checked = terminalKeysEnabled,
                onCheckedChange = onTerminalKeysChange
            )
        }
        HorizontalDivider(color = colors.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Show Emoji Switch Key",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Place an emoji key on the bottom row (moves to ?123 when off)",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(
                checked = emojiKeyEnabled,
                onCheckedChange = onEmojiKeyChange
            )
        }
        HorizontalDivider(color = colors.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Show Emoji in Top Bar",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Keep a quick emoji button in the top keyboard bar",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(
                checked = showEmojiInTopBar,
                onCheckedChange = onShowEmojiInTopBarChange
            )
        }
    }
}

@Composable
private fun ClipboardSettingsScreen(
    clipboardHistoryEnabled: Boolean,
    clipboardImagesEnabled: Boolean,
    clipboardAutoExpireEnabled: Boolean,
    clipboardItemCount: Int,
    onClipboardHistoryChange: (Boolean) -> Unit,
    onClipboardImagesChange: (Boolean) -> Unit,
    onClipboardAutoExpireChange: (Boolean) -> Unit,
    onClearRecent: () -> Unit,
    onClearAll: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = {
                Text(
                    text = "Clear Clipboard History",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose whether to remove only recent items or clear everything including pinned items.",
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                    Button(
                        onClick = {
                            onClearRecent()
                            showClearDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear Recent")
                    }
                    OutlinedButton(
                        onClick = {
                            onClearAll()
                            showClearDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear All", color = colors.error)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    SectionCard(title = "Clipboard History") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Clipboard History",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Keep up to 30 recent copied items for quick pasting",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = clipboardHistoryEnabled,
                onCheckedChange = onClipboardHistoryChange
            )
        }

        AnimatedVisibility(
            visible = SettingsVisibility.showClipboardSubSettings(clipboardHistoryEnabled)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalDivider(color = colors.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Save Copied Images",
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Keep copied screenshots and photos in clipboard",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = clipboardImagesEnabled,
                        onCheckedChange = onClipboardImagesChange
                    )
                }

                HorizontalDivider(color = colors.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Clear After 24 Hours",
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Automatically remove unpinned items older than 24 hours",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = clipboardAutoExpireEnabled,
                        onCheckedChange = onClipboardAutoExpireChange
                    )
                }
            }
        }
    }

    SectionCard(title = "Manage") {
        val countSubtitle = when (clipboardItemCount) {
            0 -> "No saved items right now"
            1 -> "1 saved item right now"
            else -> "$clipboardItemCount saved items right now"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { showClearDialog = true }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Clear Clipboard History",
                    color = colors.error,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = countSubtitle,
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }

    Text(
        text = "Passwords and private copies are automatically skipped.",
        color = colors.onSurfaceVariant,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun TypingAndFeedbackScreen(
    enabledLanguages: Collection<String>,
    englishOptionInBanglaEnabled: Boolean,
    nextWordPredictionEnabled: Boolean,
    pickToFixEnabled: Boolean,
    emojiSuggestionsEnabled: Boolean,
    longPressSymbolsEnabled: Boolean,
    autoCapitalizationEnabled: Boolean,
    doubleSpacePunctuationEnabled: Boolean,
    blockOffensiveWordsEnabled: Boolean,
    keyPopupEnabled: Boolean,
    keyPopupDurationMs: Int,
    hapticEnabled: Boolean,
    onEnglishOptionInBanglaChange: (Boolean) -> Unit,
    onNextWordPredictionChange: (Boolean) -> Unit,
    onPickToFixEnabledChange: (Boolean) -> Unit,
    onEmojiSuggestionsChange: (Boolean) -> Unit,
    onLongPressSymbolsChange: (Boolean) -> Unit,
    onAutoCapitalizationChange: (Boolean) -> Unit,
    onDoubleSpacePunctuationChange: (Boolean) -> Unit,
    onBlockOffensiveWordsChange: (Boolean) -> Unit,
    onKeyPopupEnabledChange: (Boolean) -> Unit,
    onKeyPopupDurationChange: (Int) -> Unit,
    onHapticChange: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme

    SectionCard(title = "Suggestions") {
        AnimatedVisibility(visible = SettingsVisibility.showEnglishWordOption(enabledLanguages)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "English Word Option",
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Show typed English word first while typing other languages",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = englishOptionInBanglaEnabled,
                        onCheckedChange = onEnglishOptionInBanglaChange
                    )
                }

                HorizontalDivider(color = colors.outlineVariant)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Next-Word Suggestions",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Predict the next word as you type and speak",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = nextWordPredictionEnabled,
                onCheckedChange = onNextWordPredictionChange
            )
        }

        HorizontalDivider(color = colors.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tap Word to Fix",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Show quick word replacements when you tap a word in voice mode",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = pickToFixEnabled,
                onCheckedChange = onPickToFixEnabledChange
            )
        }

        HorizontalDivider(color = colors.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Emoji Suggestions",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Show matching emojis above the keyboard as you type",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = emojiSuggestionsEnabled,
                onCheckedChange = onEmojiSuggestionsChange
            )
        }
    }

    SectionCard(title = "Smart Typing") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Long-Press Symbols",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Show numbers and symbols on letter keys for quick long-press",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = longPressSymbolsEnabled,
                onCheckedChange = onLongPressSymbolsChange
            )
        }

        HorizontalDivider(color = colors.outlineVariant)

        AnimatedVisibility(visible = SettingsVisibility.showAutoCapitalization(enabledLanguages)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Capitalization",
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Capitalize the first letter of new English sentences",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = autoCapitalizationEnabled,
                        onCheckedChange = onAutoCapitalizationChange
                    )
                }

                HorizontalDivider(color = colors.outlineVariant)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Double-Space Period / Dari",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Double-tap Space to insert । or .",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = doubleSpacePunctuationEnabled,
                onCheckedChange = onDoubleSpacePunctuationChange
            )
        }

        HorizontalDivider(color = colors.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Block Offensive Words",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Hide offensive words from suggestions and voice",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = blockOffensiveWordsEnabled,
                onCheckedChange = onBlockOffensiveWordsChange
            )
        }
    }

    SectionCard(title = "Key Preview") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Key Press Popup",
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Show an enlarged character above each pressed key",
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = keyPopupEnabled,
                onCheckedChange = onKeyPopupEnabledChange
            )
        }

        AnimatedVisibility(visible = SettingsVisibility.showKeyPopupDuration(keyPopupEnabled)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HorizontalDivider(color = colors.outlineVariant)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Popup Duration",
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (keyPopupDurationMs == 0) "Instant" else "$keyPopupDurationMs ms",
                        color = colors.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Slider(
                    value = keyPopupDurationMs.toFloat(),
                    onValueChange = { raw ->
                        val snapped = ((raw / 10f).roundToInt() * 10).coerceIn(
                            0,
                            BikolpoPreferences.MAX_KEY_POPUP_DURATION_MS
                        )
                        onKeyPopupDurationChange(snapped)
                    },
                    valueRange = 0f..BikolpoPreferences.MAX_KEY_POPUP_DURATION_MS.toFloat(),
                    steps = 19
                )
            }
        }
    }

    SectionCard(title = "Touch Feedback") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Vibration,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Key Press Vibration",
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Subtle tap feedback while typing",
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
            Switch(
                checked = hapticEnabled,
                onCheckedChange = onHapticChange
            )
        }
    }
}

@Composable
private fun LearnedWordsAndBackupScreen(
    textShortcutsEnabled: Boolean,
    textShortcutsCount: Int,
    profileStatusMessage: String?,
    onOpenTextShortcuts: () -> Unit,
    onViewLearnedWords: () -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri, Boolean) -> Unit,
    onClearProfileStatus: () -> Unit,
    onClearLearnedWords: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var showResetDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            onExportBackup(uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = {
                Text(
                    text = "Reset personal word suggestions?",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = "This removes words Bikolpo learned from your typing and speech. Built-in suggestions will stay.",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearLearnedWords()
                        showResetDialog = false
                    }
                ) {
                    Text("Reset", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val restoreTargetUri = pendingRestoreUri
    if (restoreTargetUri != null) {
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            title = {
                Text(
                    text = "Restore Learned Words",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Choose how to restore your saved words:",
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                    Button(
                        onClick = {
                            onImportBackup(restoreTargetUri, true)
                            pendingRestoreUri = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Combine with Current")
                    }
                    OutlinedButton(
                        onClick = {
                            onImportBackup(restoreTargetUri, false)
                            pendingRestoreUri = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Replace Current")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingRestoreUri = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (!profileStatusMessage.isNullOrEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.primaryContainer)
                .border(1.dp, colors.primary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = profileStatusMessage,
                color = colors.onPrimaryContainer,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onClearProfileStatus,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }

    SectionCard(title = "Shortcuts") {
        val shortcutsSubtitle = when {
            !textShortcutsEnabled -> "Off"
            textShortcutsCount == 0 -> "On • No shortcuts yet"
            textShortcutsCount == 1 -> "On • 1 shortcut"
            else -> "On • $textShortcutsCount shortcuts"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    onClearProfileStatus()
                    onOpenTextShortcuts()
                }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Text Shortcuts",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = shortcutsSubtitle,
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant
            )
        }
    }

    SectionCard(title = "Your Typing Style") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    onClearProfileStatus()
                    onViewLearnedWords()
                }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "View Learned Words",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Inspect the words and phrases Bikolpo has learned",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Icon(
                imageVector = Icons.Rounded.Visibility,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        HorizontalDivider(color = colors.outlineVariant)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    onClearProfileStatus()
                    val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                    exportLauncher.launch("bikolpo-backup-$dateStamp.zip")
                }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Back Up Learned Words",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Save your personal typing style to a file",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Icon(
                imageVector = Icons.Rounded.Upload,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        HorizontalDivider(color = colors.outlineVariant)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    onClearProfileStatus()
                    importLauncher.launch(
                        arrayOf("application/zip", "application/json", "application/octet-stream", "*/*")
                    )
                }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Restore Learned Words",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Bring back your saved typing style on this device",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Icon(
                imageVector = Icons.Rounded.Restore,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        HorizontalDivider(color = colors.outlineVariant)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { showResetDialog = true }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Clear Learned Words",
                    color = colors.error,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Reset all personal word suggestions on this device",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }

    Text(
        text = "Your learned words stay on your device. Keep backup files in a private place.",
        color = colors.onSurfaceVariant,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun LearnedWordsViewerScreen(
    previewState: LearnedWordsPreviewState,
    onSelectFilter: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val horizontalScroll = rememberScrollState()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (previewState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (!previewState.hasAnySavedData) {
            SectionCard(title = "Saved Data") {
                Text(
                    text = "No learned words yet. As you type and speak, Bikolpo learns your style here.",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        } else {
            if (previewState.availableLanguages.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filterOptions = listOf(
                        LearnedWordsPreviewState.FILTER_ALL to "All"
                    ) + previewState.availableLanguages.map { code ->
                        code to BikolpoLanguageRegistry.forCode(code).nativeName
                    }
                    filterOptions.forEach { (code, label) ->
                        val selected = previewState.selectedLanguageFilter == code
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (selected) colors.primaryContainer else colors.surface
                                )
                                .border(
                                    1.dp,
                                    if (selected) colors.primary else colors.outlineVariant,
                                    RoundedCornerShape(18.dp)
                                )
                                .clickable { onSelectFilter(code) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (selected) {
                                    colors.onPrimaryContainer
                                } else {
                                    colors.onSurfaceVariant
                                },
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            SectionCard(title = "Summary") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "${previewState.wordChoicesCount}",
                            color = colors.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Word choices",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Column {
                        Text(
                            text = "${previewState.phrasesCount}",
                            color = colors.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Learned phrases",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Column {
                        Text(
                            text = "${previewState.shortcutsCount}",
                            color = colors.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Shortcuts",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatBytes(previewState.sizeBytes.toLong()),
                            color = colors.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Saved data",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = "Saved Data",
                    color = colors.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                SelectionContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(horizontalScroll)
                    ) {
                        items(previewState.prettyLines) { line ->
                            Text(
                                text = line,
                                color = colors.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextShortcutsScreen(
    enabled: Boolean,
    shortcuts: List<TextShortcut>,
    onToggleEnabled: (Boolean) -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (TextShortcut) -> Unit,
    onDeleteClick: (TextShortcut) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var pendingDelete by remember { mutableStateOf<TextShortcut?>(null) }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = {
                Text(
                    text = "Delete shortcut?",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = "Remove “${deleteTarget.trigger}” and its saved phrases?",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteClick(deleteTarget)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    SectionCard(title = "Shortcuts") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Text Shortcuts",
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Expand short words into full phrases as you type",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = enabled,
                onCheckedChange = onToggleEnabled
            )
        }
    }

    if (shortcuts.isEmpty()) {
        SectionCard(title = "Your Shortcuts") {
            Text(
                text = "Create shortcuts for phrases you type often, like “hbd” for “Happy Birthday” and “হ্যাপি বার্থডে”, or “কাবিএ” for “কাল বিকালে এসো”.",
                color = colors.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
            Button(
                onClick = onAddClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Add Shortcut")
            }
        }
    } else {
        SectionCard(title = "Your Shortcuts") {
            shortcuts.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(color = colors.outlineVariant)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onEditClick(item) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.primaryContainer)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = item.trigger,
                                color = colors.onPrimaryContainer,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = item.phrases.joinToString("  •  "),
                            color = colors.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                    IconButton(onClick = { pendingDelete = item }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutEditorDialog(
    initial: TextShortcut?,
    onDismiss: () -> Unit,
    onSave: (String, List<String>) -> Boolean
) {
    val colors = MaterialTheme.colorScheme
    var trigger by remember(initial) { mutableStateOf(initial?.trigger ?: "") }
    var phrases by remember(initial) {
        mutableStateOf(
            if (initial != null && initial.phrases.isNotEmpty()) initial.phrases else listOf("")
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial == null) "Add Shortcut" else "Edit Shortcut",
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = trigger,
                    onValueChange = {
                        trigger = it
                        validationError = null
                    },
                    label = { Text("Shortcut") },
                    placeholder = { Text("e.g. hbd or কাবিএ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Phrases",
                    color = colors.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )

                phrases.forEachIndexed { idx, value ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = value,
                            onValueChange = { updated ->
                                phrases = phrases.toMutableList().also { it[idx] = updated }
                                validationError = null
                            },
                            label = { Text("Phrase ${idx + 1}") },
                            modifier = Modifier.weight(1f),
                            maxLines = 3
                        )
                        if (phrases.size > 1) {
                            IconButton(
                                onClick = {
                                    phrases = phrases.toMutableList().also { it.removeAt(idx) }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove phrase",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                TextButton(
                    onClick = { phrases = phrases + "" },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text("+ Add another phrase", color = colors.primary)
                }

                if (!validationError.isNullOrEmpty()) {
                    Text(
                        text = validationError.orEmpty(),
                        color = colors.error,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = trigger.trim()
                    if (trimmed.isEmpty()) {
                        validationError = "Please enter a shortcut"
                        return@TextButton
                    }
                    if (trimmed.any { it.isWhitespace() }) {
                        validationError = "Shortcut cannot contain spaces"
                        return@TextButton
                    }
                    if (TextShortcutStore.cleanPhrases(phrases).isEmpty()) {
                        validationError = "Please enter at least one phrase"
                        return@TextButton
                    }
                    if (!onSave(trimmed, phrases)) {
                        validationError = "Please check your shortcut and phrases"
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun AboutScreen(onOpenLicenses: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    SectionCard(title = "About Bikolpo") {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFFFF8F5))
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                    contentDescription = "Bikolpo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Bikolpo",
                    color = colors.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME}",
                    color = colors.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Text(
            text = "Voice-first multilingual keyboard designed for effortless offline voice and typing on your phone.",
            color = colors.onSurfaceVariant,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        HorizontalDivider(color = colors.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenLicenses)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Open Source Licenses",
                color = colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun SectionCard(
    title: String,
    subtitle: String? = null,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) colors.primary else colors.outlineVariant,
        label = "cardBorder"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = colors.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
        content()
    }
}

@Composable
private fun SetupRow(
    title: String,
    subtitle: String,
    done: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val palette = LocalKeyboardPalette.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (done) palette.readyGreen else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = title,
                    color = colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }

        if (!done) {
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(actionLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LanguagePackRow(
    spec: LanguagePackSpec,
    state: VoicePackState,
    showLanguageTitle: Boolean = true,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val palette = LocalKeyboardPalette.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (showLanguageTitle) {
                    Text(
                        text = if (spec.nativeName == spec.name) spec.name else "${spec.name} (${spec.nativeName})",
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                val statusLine = when (state) {
                    is VoicePackState.NotDownloaded ->
                        "Download size: ${formatBytes(spec.sizeBytes)}"
                    is VoicePackState.Downloading ->
                        "Downloading… ${(state.progress * 100).toInt()}%"
                    is VoicePackState.Installed ->
                        "Ready for offline use • ${formatBytes(state.sizeBytes)}"
                    is VoicePackState.UpdateAvailable ->
                        "Update available • ${formatBytes(state.downloadSizeBytes)}"
                    is VoicePackState.Error ->
                        state.message
                }
                Text(
                    text = statusLine,
                    color = when (state) {
                        is VoicePackState.Installed -> palette.readyGreen
                        is VoicePackState.UpdateAvailable -> palette.warnAmber
                        is VoicePackState.Error -> colors.error
                        else -> colors.onSurfaceVariant
                    },
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            when (state) {
                is VoicePackState.NotDownloaded,
                is VoicePackState.Error -> {
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (state is VoicePackState.Error) "Try again" else "Download",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                is VoicePackState.Downloading -> {
                    OutlinedButton(
                        onClick = onCancel,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancel", color = colors.onSurfaceVariant, fontSize = 12.sp)
                    }
                }

                is VoicePackState.Installed -> {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove",
                            tint = colors.onSurfaceVariant
                        )
                    }
                }

                is VoicePackState.UpdateAvailable -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = onDownload,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryContainer,
                                contentColor = colors.onPrimaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Update", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove",
                                tint = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (state is VoicePackState.Downloading) {
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = colors.primary,
                trackColor = colors.surfaceVariant
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
