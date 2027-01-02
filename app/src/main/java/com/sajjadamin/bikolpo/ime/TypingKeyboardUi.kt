package com.sajjadamin.bikolpo.ime

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.KeyboardCapslock
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajjadamin.bikolpo.core.clipboard.ClipType
import com.sajjadamin.bikolpo.core.clipboard.ClipboardItem
import com.sajjadamin.bikolpo.core.prefs.BikolpoLanguageRegistry
import com.sajjadamin.bikolpo.core.prefs.BikolpoLanguageSpec
import com.sajjadamin.bikolpo.core.prefs.BikolpoPreferences
import com.sajjadamin.bikolpo.ui.theme.LocalKeyboardPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class ShiftMode {
    OFF,
    SINGLE,
    CAPS_LOCK
}

enum class SymbolLayer {
    ALPHA,
    SYMBOLS_1,
    SYMBOLS_2
}

internal val LocalKeyboardHapticEnabled = staticCompositionLocalOf { true }

object TypingLongPressSymbols {
    private val ROW2_SYMBOLS = mapOf(
        'a' to "@",
        's' to "#",
        'd' to "$",
        'f' to "%",
        'g' to "&",
        'h' to "-",
        'j' to "+",
        'k' to "(",
        'l' to ")"
    )
    private val ROW3_SYMBOLS = mapOf(
        'z' to "!",
        'x' to "\"",
        'c' to "'",
        'v' to ":",
        'b' to ";",
        'n' to "/",
        'm' to "?"
    )

    fun symbolForLetter(ch: Char): String? {
        val lower = ch.lowercaseChar()
        return ROW2_SYMBOLS[lower] ?: ROW3_SYMBOLS[lower]
    }
}

@Composable
fun TypingKeyboardBody(
    activeLanguage: String,
    rawPhoneticInput: String,
    showRawEnglishChip: Boolean,
    shortcutSuggestions: List<String>,
    suggestions: List<String>,
    nextWordSuggestions: List<String>,
    emojiSuggestions: List<String> = emptyList(),
    quickPasteItem: ClipboardItem?,
    shiftMode: ShiftMode,
    symbolLayer: SymbolLayer,
    imeAction: Int,
    suggestionStripHeight: Dp,
    showEmojiKey: Boolean = true,
    showLongPressSymbols: Boolean = true,
    showNumberRow: Boolean = false,
    numberRowHeight: Dp = 34.dp,
    hapticEnabled: Boolean = true,
    onRawEnglishChipClick: () -> Unit,
    onShortcutClick: (String) -> Unit,
    onCandidateClick: (String) -> Unit,
    onNextWordClick: (String) -> Unit,
    onEmojiSuggestionClick: (String) -> Unit = {},
    onQuickPasteClick: (ClipboardItem) -> Unit,
    onQuickSymbolClick: (String) -> Unit,
    onLetterClick: (Char) -> Unit,
    onSymbolClick: (String) -> Unit,
    onShiftClick: () -> Unit,
    onShiftDoubleOrLongPress: () -> Unit,
    onBackspace: () -> Unit,
    onSpace: () -> Unit,
    onOpenEmoji: () -> Unit = {},
    onActionKey: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onChangeSymbolLayer: (SymbolLayer) -> Unit,
    modifier: Modifier = Modifier
) {
    val langSpec = remember(activeLanguage) { BikolpoLanguageRegistry.forCode(activeLanguage) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        SuggestionStrip(
            height = suggestionStripHeight,
            langSpec = langSpec,
            rawPhoneticInput = rawPhoneticInput,
            showRawEnglishChip = showRawEnglishChip,
            shortcutSuggestions = shortcutSuggestions,
            suggestions = suggestions,
            nextWordSuggestions = nextWordSuggestions,
            emojiSuggestions = emojiSuggestions,
            quickPasteItem = quickPasteItem,
            onRawEnglishChipClick = onRawEnglishChipClick,
            onShortcutClick = onShortcutClick,
            onCandidateClick = onCandidateClick,
            onNextWordClick = onNextWordClick,
            onEmojiSuggestionClick = onEmojiSuggestionClick,
            onQuickPasteClick = onQuickPasteClick,
            onQuickSymbolClick = onQuickSymbolClick
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            when (symbolLayer) {
                SymbolLayer.ALPHA -> {
                    if (showNumberRow) {
                        KeyboardNumberRow(
                            height = numberRowHeight,
                            digits = langSpec.digits,
                            asciiDigits = langSpec.asciiDigits,
                            onDigitClick = onSymbolClick
                        )
                    }
                    AlphabetGrid(
                        langSpec = langSpec,
                        shiftMode = shiftMode,
                        imeAction = imeAction,
                        showEmojiKey = showEmojiKey,
                        showLongPressSymbols = showLongPressSymbols,
                        hapticEnabled = hapticEnabled,
                        onLetterClick = onLetterClick,
                        onSymbolClick = onSymbolClick,
                        onShiftClick = onShiftClick,
                        onShiftLongPress = onShiftDoubleOrLongPress,
                        onBackspace = onBackspace,
                        onSpace = onSpace,
                        onOpenEmoji = onOpenEmoji,
                        onActionKey = onActionKey,
                        onOpenSettings = onOpenSettings,
                        onOpenSymbols = { onChangeSymbolLayer(SymbolLayer.SYMBOLS_1) }
                    )
                }

                SymbolLayer.SYMBOLS_1 -> SymbolsPage1Grid(
                    langSpec = langSpec,
                    alphaReturnLabel = "ABC",
                    imeAction = imeAction,
                    showEmojiKey = !showEmojiKey,
                    hapticEnabled = hapticEnabled,
                    onSymbolClick = onSymbolClick,
                    onBackspace = onBackspace,
                    onSpace = onSpace,
                    onOpenEmoji = onOpenEmoji,
                    onActionKey = onActionKey,
                    onOpenSettings = onOpenSettings,
                    onOpenPage2 = { onChangeSymbolLayer(SymbolLayer.SYMBOLS_2) },
                    onOpenAlpha = { onChangeSymbolLayer(SymbolLayer.ALPHA) }
                )

                SymbolLayer.SYMBOLS_2 -> SymbolsPage2Grid(
                    langSpec = langSpec,
                    alphaReturnLabel = "ABC",
                    imeAction = imeAction,
                    showEmojiKey = !showEmojiKey,
                    hapticEnabled = hapticEnabled,
                    onSymbolClick = onSymbolClick,
                    onBackspace = onBackspace,
                    onSpace = onSpace,
                    onOpenEmoji = onOpenEmoji,
                    onActionKey = onActionKey,
                    onOpenSettings = onOpenSettings,
                    onOpenPage1 = { onChangeSymbolLayer(SymbolLayer.SYMBOLS_1) },
                    onOpenAlpha = { onChangeSymbolLayer(SymbolLayer.ALPHA) }
                )
            }
        }
    }
}

@Composable
private fun SuggestionStrip(
    height: Dp,
    langSpec: BikolpoLanguageSpec,
    rawPhoneticInput: String,
    showRawEnglishChip: Boolean,
    shortcutSuggestions: List<String>,
    suggestions: List<String>,
    nextWordSuggestions: List<String>,
    emojiSuggestions: List<String>,
    quickPasteItem: ClipboardItem?,
    onRawEnglishChipClick: () -> Unit,
    onShortcutClick: (String) -> Unit,
    onCandidateClick: (String) -> Unit,
    onNextWordClick: (String) -> Unit,
    onEmojiSuggestionClick: (String) -> Unit,
    onQuickPasteClick: (ClipboardItem) -> Unit,
    onQuickSymbolClick: (String) -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val scrollState = rememberScrollState()
    val isPhoneticLang = langSpec.code == BikolpoPreferences.LANG_BN ||
        langSpec.code == BikolpoPreferences.LANG_HI ||
        langSpec.code == BikolpoPreferences.LANG_UR

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.canvasSurface)
            .border(0.75.dp, palette.canvasBorder, RoundedCornerShape(10.dp))
            .horizontalScroll(scrollState)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isPhoneticLang &&
            (suggestions.isNotEmpty() || shortcutSuggestions.isNotEmpty() || emojiSuggestions.isNotEmpty())
        ) {
            if (showRawEnglishChip && rawPhoneticInput.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.functionKeySurface.copy(alpha = 0.85f))
                        .border(0.75.dp, palette.canvasBorder, RoundedCornerShape(8.dp))
                        .clickable { onRawEnglishChipClick() }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "\"$rawPhoneticInput\"",
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            shortcutSuggestions.forEach { phrase ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accent.copy(alpha = 0.16f))
                        .border(0.85.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .clickable { onShortcutClick(phrase) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = phrase,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            val firstCandidate = suggestions.firstOrNull()
            if (firstCandidate != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.actionContainer)
                        .clickable { onCandidateClick(firstCandidate) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = firstCandidate,
                        color = palette.onActionContainer,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            emojiSuggestions.forEach { emoji ->
                EmojiSuggestionChip(
                    emoji = emoji,
                    onClick = { onEmojiSuggestionClick(emoji) }
                )
            }
            suggestions.drop(1).forEach { word ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onCandidateClick(word) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = word,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else if (langSpec.code == BikolpoPreferences.LANG_EN &&
            (suggestions.isNotEmpty() || shortcutSuggestions.isNotEmpty() || emojiSuggestions.isNotEmpty())
        ) {
            shortcutSuggestions.forEach { phrase ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accent.copy(alpha = 0.16f))
                        .border(0.85.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .clickable { onShortcutClick(phrase) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = phrase,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            suggestions.forEachIndexed { index, word ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (index == 0) {
                                palette.actionContainer.copy(alpha = 0.55f)
                            } else {
                                palette.functionKeySurface.copy(alpha = 0.72f)
                            }
                        )
                        .clickable { onCandidateClick(word) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = word,
                        color = if (index == 0) palette.onActionContainer else palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = if (index == 0) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            emojiSuggestions.forEach { emoji ->
                EmojiSuggestionChip(
                    emoji = emoji,
                    onClick = { onEmojiSuggestionClick(emoji) }
                )
            }
            if (suggestions.isEmpty()) {
                nextWordSuggestions.forEach { word ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.functionKeySurface.copy(alpha = 0.72f))
                            .clickable { onNextWordClick(word) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = word,
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else if (!isPhoneticLang &&
            (shortcutSuggestions.isNotEmpty() || emojiSuggestions.isNotEmpty())
        ) {
            shortcutSuggestions.forEach { phrase ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accent.copy(alpha = 0.16f))
                        .border(0.85.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .clickable { onShortcutClick(phrase) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = phrase,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            emojiSuggestions.forEach { emoji ->
                EmojiSuggestionChip(
                    emoji = emoji,
                    onClick = { onEmojiSuggestionClick(emoji) }
                )
            }
            nextWordSuggestions.forEach { word ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.functionKeySurface.copy(alpha = 0.72f))
                        .clickable { onNextWordClick(word) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = word,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else if (quickPasteItem != null || nextWordSuggestions.isNotEmpty()) {
            if (quickPasteItem != null &&
                (quickPasteItem.type == ClipType.TEXT || quickPasteItem.type == ClipType.LINK)
            ) {
                QuickPasteStripChip(
                    item = quickPasteItem,
                    onClick = { onQuickPasteClick(quickPasteItem) }
                )
            }
            nextWordSuggestions.forEachIndexed { index, word ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (index == 0) {
                                palette.actionContainer.copy(alpha = 0.55f)
                            } else {
                                palette.functionKeySurface.copy(alpha = 0.72f)
                            }
                        )
                        .clickable { onNextWordClick(word) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = word,
                        color = if (index == 0) palette.onActionContainer else palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = if (index == 0) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            val quickSymbols = listOf(
                langSpec.primaryPeriod,
                langSpec.commaKey,
                langSpec.questionKey,
                "!",
                "—",
                "\"",
                "(",
                ")"
            )
            Text(
                text = when (langSpec.code) {
                    BikolpoPreferences.LANG_BN -> "Bangla Typing"
                    BikolpoPreferences.LANG_HI -> "Hindi Typing"
                    BikolpoPreferences.LANG_UR -> "Urdu Typing"
                    else -> langSpec.nativeName
                },
                color = palette.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp)
            )
            quickSymbols.forEach { sym ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.functionKeySurface.copy(alpha = 0.7f))
                        .clickable { onQuickSymbolClick(sym) }
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = sym,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun KeyboardNumberRow(
    height: Dp,
    digits: List<String>,
    asciiDigits: List<String>,
    onDigitClick: (String) -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val keyHeight = (height - 2.dp).coerceAtLeast(30.dp)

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
                        color = palette.textPrimary.copy(alpha = 0.45f),
                        fontSize = 8.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 1.dp, end = 3.dp)
                    )
                }
                Text(
                    text = digit,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.AlphabetGrid(
    langSpec: BikolpoLanguageSpec,
    shiftMode: ShiftMode,
    imeAction: Int,
    showEmojiKey: Boolean,
    showLongPressSymbols: Boolean,
    hapticEnabled: Boolean,
    onLetterClick: (Char) -> Unit,
    onSymbolClick: (String) -> Unit,
    onShiftClick: () -> Unit,
    onShiftLongPress: () -> Unit,
    onBackspace: () -> Unit,
    onSpace: () -> Unit,
    onOpenEmoji: () -> Unit,
    onActionKey: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSymbols: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val hintColor = palette.textPrimary.copy(alpha = 0.45f)
    val row1Letters = remember { listOf('q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p') }
    val row1Digits = langSpec.digits
    val row2Letters = remember { listOf('a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l') }
    val row3Letters = remember { listOf('z', 'x', 'c', 'v', 'b', 'n', 'm') }
    val upper = shiftMode != ShiftMode.OFF

    // Row 1: q-p with long-press digits
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        row1Letters.forEachIndexed { idx, ch ->
            val displayChar = if (upper) ch.uppercaseChar() else ch
            val hintDigit = if (showLongPressSymbols) row1Digits[idx] else null
            val label = displayChar.toString()
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = label,
                longPressPreviewLabel = hintDigit,
                onTap = { onLetterClick(displayChar) },
                onLongPress = if (hintDigit != null) ({ onSymbolClick(hintDigit) }) else null
            ) {
                if (hintDigit != null) {
                    Text(
                        text = hintDigit,
                        color = hintColor,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 4.dp)
                    )
                }
                Text(
                    text = label,
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }

    // Row 2: a-l centered with optional long-press symbols
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Spacer(modifier = Modifier.weight(0.5f))
        row2Letters.forEach { ch ->
            val displayChar = if (upper) ch.uppercaseChar() else ch
            val label = displayChar.toString()
            val hintSym = if (showLongPressSymbols) TypingLongPressSymbols.symbolForLetter(ch) else null
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = label,
                longPressPreviewLabel = hintSym,
                onTap = { onLetterClick(displayChar) },
                onLongPress = if (hintSym != null) ({ onSymbolClick(hintSym) }) else null
            ) {
                if (hintSym != null) {
                    Text(
                        text = hintSym,
                        color = hintColor,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 4.dp)
                    )
                }
                Text(
                    text = label,
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
        Spacer(modifier = Modifier.weight(0.5f))
    }

    // Row 3: [Shift] z-m [Backspace]
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val shiftBg = when (shiftMode) {
            ShiftMode.OFF -> palette.functionKeySurface
            ShiftMode.SINGLE -> palette.actionContainer
            ShiftMode.CAPS_LOCK -> palette.accent
        }
        val shiftFg = when (shiftMode) {
            ShiftMode.OFF -> palette.onFunctionKey
            ShiftMode.SINGLE -> palette.onActionContainer
            ShiftMode.CAPS_LOCK -> palette.onAccent
        }
        KeyCapBox(
            modifier = Modifier
                .weight(1.5f)
                .fillMaxHeight(),
            containerColor = shiftBg,
            onTap = onShiftClick,
            onLongPress = onShiftLongPress
        ) {
            Icon(
                imageVector = if (shiftMode == ShiftMode.CAPS_LOCK) {
                    Icons.Rounded.KeyboardCapslock
                } else {
                    Icons.Rounded.ArrowUpward
                },
                contentDescription = "Shift",
                tint = shiftFg,
                modifier = Modifier
                    .size(20.dp)
                    .align(Alignment.Center)
            )
        }

        row3Letters.forEach { ch ->
            val displayChar = if (upper) ch.uppercaseChar() else ch
            val label = displayChar.toString()
            val hintSym = if (showLongPressSymbols) TypingLongPressSymbols.symbolForLetter(ch) else null
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = label,
                longPressPreviewLabel = hintSym,
                onTap = { onLetterClick(displayChar) },
                onLongPress = if (hintSym != null) ({ onSymbolClick(hintSym) }) else null
            ) {
                if (hintSym != null) {
                    Text(
                        text = hintSym,
                        color = hintColor,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 4.dp)
                    )
                }
                Text(
                    text = label,
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        RepeatBackspaceKey(
            modifier = Modifier
                .weight(1.5f)
                .fillMaxHeight(),
            onBackspace = onBackspace
        )
    }

    TypingBottomRow(
        leftSwitchLabel = "?123",
        spaceLabel = langSpec.nativeName,
        commaKey = langSpec.commaKey,
        primaryPeriod = langSpec.primaryPeriod,
        secondaryPeriod = langSpec.secondaryPeriod,
        imeAction = imeAction,
        showEmojiKey = showEmojiKey,
        hapticEnabled = hapticEnabled,
        onLeftSwitchClick = onOpenSymbols,
        onCommaTap = { onSymbolClick(langSpec.commaKey) },
        onCommaLongPress = { onSymbolClick("-") },
        onOpenEmoji = onOpenEmoji,
        onSpace = onSpace,
        onPeriodTap = { onSymbolClick(langSpec.primaryPeriod) },
        onPeriodLongPress = { onSymbolClick(langSpec.secondaryPeriod) },
        onActionKey = onActionKey,
        onOpenSettings = onOpenSettings
    )
}

@Composable
internal fun ColumnScope.SymbolsPage1Grid(
    langSpec: BikolpoLanguageSpec,
    alphaReturnLabel: String,
    imeAction: Int,
    showEmojiKey: Boolean = false,
    hapticEnabled: Boolean = true,
    onSymbolClick: (String) -> Unit,
    onBackspace: () -> Unit,
    onSpace: () -> Unit,
    onOpenEmoji: () -> Unit = {},
    onActionKey: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenPage2: () -> Unit,
    onOpenAlpha: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val isBangla = langSpec.code == BikolpoPreferences.LANG_BN
    val row1 = langSpec.digits
    val asciiDigits = langSpec.asciiDigits
    val currencySym = when (langSpec.code) {
        "bn" -> "৳"
        "hi" -> "₹"
        "ar" -> "﷼"
        "ur" -> "₨"
        else -> "$"
    }
    val row2 = remember(currencySym) { listOf("@", "#", currencySym, "%", "&", "-", "+", "(", ")") }
    val row3 = remember(langSpec.questionKey) {
        listOf("*", "\"", "'", ":", ";", "!", langSpec.questionKey, "/")
    }

    SymbolDigitRow(
        digits = row1,
        asciiDigits = asciiDigits,
        onSymbolClick = onSymbolClick
    )
    SymbolUniformRow(items = row2, onSymbolClick = onSymbolClick)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        KeyCapBox(
            modifier = Modifier
                .weight(1.4f)
                .fillMaxHeight(),
            containerColor = palette.functionKeySurface,
            onTap = onOpenPage2
        ) {
            Text(
                text = "=\\<",
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        row3.forEach { sym ->
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = sym,
                onTap = { onSymbolClick(sym) }
            ) {
                Text(
                    text = sym,
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        RepeatBackspaceKey(
            modifier = Modifier
                .weight(1.4f)
                .fillMaxHeight(),
            onBackspace = onBackspace
        )
    }

    TypingBottomRow(
        leftSwitchLabel = alphaReturnLabel,
        spaceLabel = langSpec.nativeName,
        commaKey = langSpec.commaKey,
        primaryPeriod = langSpec.primaryPeriod,
        secondaryPeriod = langSpec.secondaryPeriod,
        imeAction = imeAction,
        showEmojiKey = showEmojiKey,
        hapticEnabled = hapticEnabled,
        onLeftSwitchClick = onOpenAlpha,
        onCommaTap = { onSymbolClick(langSpec.commaKey) },
        onCommaLongPress = { onSymbolClick("-") },
        onOpenEmoji = onOpenEmoji,
        onSpace = onSpace,
        onPeriodTap = { onSymbolClick(langSpec.primaryPeriod) },
        onPeriodLongPress = { onSymbolClick(langSpec.secondaryPeriod) },
        onActionKey = onActionKey,
        onOpenSettings = onOpenSettings
    )
}

@Composable
internal fun ColumnScope.SymbolsPage2Grid(
    langSpec: BikolpoLanguageSpec,
    alphaReturnLabel: String,
    imeAction: Int,
    showEmojiKey: Boolean = false,
    hapticEnabled: Boolean = true,
    onSymbolClick: (String) -> Unit,
    onBackspace: () -> Unit,
    onSpace: () -> Unit,
    onOpenEmoji: () -> Unit = {},
    onActionKey: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenPage1: () -> Unit,
    onOpenAlpha: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val isNonEnglishDigits = langSpec.code != BikolpoPreferences.LANG_EN
    val row1 = if (isNonEnglishDigits) {
        langSpec.asciiDigits
    } else {
        listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "∆")
    }
    val row2 = if (isNonEnglishDigits) {
        listOf("~", "`", "|", "•", "√", "÷", "×", "=", "{", "}")
    } else {
        listOf("£", "€", "¥", "¢", "^", "°", "=", "{", "}", "\\")
    }
    val row3 = if (isNonEnglishDigits) {
        listOf("^", "\\", "[", "]", "<", ">", "—", "…", "॥")
    } else {
        listOf("©", "®", "™", "✓", "[", "]", "<", ">", "—")
    }

    SymbolUniformRow(items = row1, onSymbolClick = onSymbolClick)
    SymbolUniformRow(items = row2, onSymbolClick = onSymbolClick)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        KeyCapBox(
            modifier = Modifier
                .weight(1.4f)
                .fillMaxHeight(),
            containerColor = palette.functionKeySurface,
            onTap = onOpenPage1
        ) {
            Text(
                text = "?123",
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        row3.forEach { sym ->
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = sym,
                onTap = { onSymbolClick(sym) }
            ) {
                Text(
                    text = sym,
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        RepeatBackspaceKey(
            modifier = Modifier
                .weight(1.4f)
                .fillMaxHeight(),
            onBackspace = onBackspace
        )
    }

    TypingBottomRow(
        leftSwitchLabel = alphaReturnLabel,
        spaceLabel = langSpec.nativeName,
        commaKey = langSpec.commaKey,
        primaryPeriod = langSpec.primaryPeriod,
        secondaryPeriod = langSpec.secondaryPeriod,
        imeAction = imeAction,
        showEmojiKey = showEmojiKey,
        hapticEnabled = hapticEnabled,
        onLeftSwitchClick = onOpenAlpha,
        onCommaTap = { onSymbolClick(langSpec.commaKey) },
        onCommaLongPress = { onSymbolClick("-") },
        onOpenEmoji = onOpenEmoji,
        onSpace = onSpace,
        onPeriodTap = { onSymbolClick(langSpec.primaryPeriod) },
        onPeriodLongPress = { onSymbolClick(langSpec.secondaryPeriod) },
        onActionKey = onActionKey,
        onOpenSettings = onOpenSettings
    )
}

@Composable
private fun ColumnScope.SymbolDigitRow(
    digits: List<String>,
    asciiDigits: List<String>,
    onSymbolClick: (String) -> Unit
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        digits.forEachIndexed { idx, digit ->
            val ascii = asciiDigits.getOrNull(idx) ?: digit
            val showHint = ascii != digit
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = digit,
                longPressPreviewLabel = if (showHint) ascii else null,
                onTap = { onSymbolClick(digit) },
                onLongPress = if (showHint) ({ onSymbolClick(ascii) }) else null
            ) {
                if (showHint) {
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
                    fontSize = 18.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.SymbolUniformRow(
    items: List<String>,
    onSymbolClick: (String) -> Unit
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { sym ->
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = sym,
                onTap = { onSymbolClick(sym) }
            ) {
                Text(
                    text = sym,
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.TypingBottomRow(
    leftSwitchLabel: String,
    spaceLabel: String,
    commaKey: String = ",",
    primaryPeriod: String,
    secondaryPeriod: String,
    imeAction: Int,
    showEmojiKey: Boolean = false,
    hapticEnabled: Boolean = true,
    onLeftSwitchClick: () -> Unit,
    onCommaTap: () -> Unit,
    onCommaLongPress: () -> Unit,
    onOpenEmoji: () -> Unit = {},
    onSpace: () -> Unit,
    onPeriodTap: () -> Unit,
    onPeriodLongPress: () -> Unit,
    onActionKey: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        KeyCapBox(
            modifier = Modifier
                .weight(if (showEmojiKey) 1.35f else 1.45f)
                .fillMaxHeight(),
            containerColor = palette.functionKeySurface,
            onTap = onLeftSwitchClick
        ) {
            Text(
                text = leftSwitchLabel,
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        KeyCapBox(
            modifier = Modifier
                .weight(if (showEmojiKey) 0.95f else 1.0f)
                .fillMaxHeight(),
            containerColor = palette.functionKeySurface,
            previewLabel = commaKey,
            longPressPreviewLabel = "-",
            onTap = onCommaTap,
            onLongPress = onCommaLongPress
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
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (showEmojiKey) {
            EmojiSwitchKeyCap(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight(),
                onClick = onOpenEmoji
            )
        }

        KeyCapBox(
            modifier = Modifier
                .weight(if (showEmojiKey) 3.6f else 4.3f)
                .fillMaxHeight(),
            containerColor = palette.keySurface,
            onTap = onSpace
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SpaceBar,
                    contentDescription = "Space",
                    tint = palette.textMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = spaceLabel,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        KeyCapBox(
            modifier = Modifier
                .weight(if (showEmojiKey) 1.0f else 1.1f)
                .fillMaxHeight(),
            containerColor = palette.keySurface,
            previewLabel = primaryPeriod,
            longPressPreviewLabel = secondaryPeriod,
            onTap = onPeriodTap,
            onLongPress = onPeriodLongPress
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

        EnterActionKeyCap(
            modifier = Modifier
                .weight(1.55f)
                .fillMaxHeight(),
            imeAction = imeAction,
            hapticEnabled = hapticEnabled,
            onActionKey = onActionKey,
            onOpenSettings = onOpenSettings
        )
    }
}

@Composable
internal fun EmojiSwitchKeyCap(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    onClick: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val resolvedBg = containerColor ?: palette.functionKeySurface
    val iconTint = if (resolvedBg == palette.functionKeySurface) {
        palette.onFunctionKey
    } else {
        palette.textPrimary
    }
    KeyCapBox(
        modifier = modifier,
        containerColor = resolvedBg,
        onTap = onClick
    ) {
        Icon(
            imageVector = Icons.Rounded.SentimentSatisfiedAlt,
            contentDescription = "Emoji",
            tint = iconTint,
            modifier = Modifier
                .size(19.dp)
                .align(Alignment.Center)
        )
    }
}

@Composable
internal fun EnterActionKeyCap(
    modifier: Modifier = Modifier,
    imeAction: Int,
    hapticEnabled: Boolean = true,
    onActionKey: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val view = LocalView.current
    KeyCapBox(
        modifier = modifier,
        containerColor = palette.accent,
        borderColor = palette.accent,
        elevation = 0.dp,
        onTap = onActionKey,
        onLongPress = {
            if (hapticEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
            onOpenSettings()
        }
    ) {
        Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = null,
            tint = palette.onAccent.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 3.dp, end = 4.dp)
                .size(10.dp)
        )
        Icon(
            imageVector = actionIconFor(imeAction),
            contentDescription = "Enter",
            tint = palette.onAccent,
            modifier = Modifier
                .size(20.dp)
                .align(Alignment.Center)
        )
    }
}

@Composable
internal fun EmojiSuggestionChip(
    emoji: String,
    onClick: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.functionKeySurface.copy(alpha = 0.85f))
            .border(0.75.dp, palette.canvasBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = emoji,
            fontSize = 16.sp
        )
    }
}

@Composable
internal fun QuickPasteStripChip(
    item: ClipboardItem,
    onClick: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    Row(
        modifier = Modifier
            .widthIn(max = 175.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.accent.copy(alpha = 0.14f))
            .border(0.85.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.ContentPaste,
            contentDescription = "Paste",
            tint = palette.accent,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = item.text.trim().replace('\n', ' '),
            color = palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun HoldToRepeatKeyBox(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    borderColor: Color? = null,
    onStep: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val scope = rememberCoroutineScope()
    val currentOnStep by rememberUpdatedState(onStep)
    var pressed by remember { mutableStateOf(false) }
    val baseShadow = if (palette.isDark || !palette.showKeyBorders || pressed) 0.dp else 1.dp

    Box(
        modifier = modifier
            .shadow(baseShadow, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (pressed) palette.keySurface else (containerColor ?: palette.functionKeySurface)
            )
            .then(
                if (palette.showKeyBorders) {
                    Modifier.border(0.5.dp, borderColor ?: palette.keyBorder, RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    currentOnStep()
                    val repeatJob = scope.launch {
                        delay(380L)
                        while (true) {
                            currentOnStep()
                            delay(55L)
                        }
                    }
                    waitForUpOrCancellation()
                    repeatJob.cancel()
                    pressed = false
                }
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
internal fun RowScope.RepeatBackspaceKey(
    modifier: Modifier,
    onBackspace: () -> Unit
) {
    val palette = LocalKeyboardPalette.current
    HoldToRepeatKeyBox(
        modifier = modifier,
        onStep = onBackspace
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.Backspace,
            contentDescription = "Delete",
            tint = palette.onFunctionKey,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun KeyCapBox(
    modifier: Modifier = Modifier,
    containerColor: Color,
    borderColor: Color? = null,
    elevation: Dp? = null,
    previewLabel: String? = null,
    longPressPreviewLabel: String? = null,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val previewController = LocalKeyPreviewController.current
    val hapticEnabled = LocalKeyboardHapticEnabled.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentPreviewLabel by rememberUpdatedState(previewLabel)
    val currentLongPreviewLabel by rememberUpdatedState(longPressPreviewLabel)
    var pressed by remember { mutableStateOf(false) }
    var keyCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val resolvedBorder = borderColor ?: palette.keyBorder
    val resolvedShadow = elevation ?: if (palette.isDark || !palette.showKeyBorders || pressed) 0.dp else 1.dp
    val resolvedBg = if (pressed) {
        if (containerColor == palette.accent) containerColor.copy(alpha = 0.82f)
        else if (containerColor == palette.functionKeySurface) palette.keySurface
        else palette.functionKeySurface
    } else {
        containerColor
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { keyCoords = it }
            .shadow(resolvedShadow, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .background(resolvedBg)
            .then(
                if (palette.showKeyBorders) {
                    Modifier.border(0.5.dp, resolvedBorder, RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
            )
            .pointerInput(onLongPress != null, hapticEnabled) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    currentPreviewLabel?.let { lbl ->
                        previewController?.show(lbl, keyCoords)
                    }
                    var longPressed = false
                    val longPressJob = currentOnLongPress?.let { lp ->
                        scope.launch {
                            delay(380L)
                            longPressed = true
                            if (hapticEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            }
                            currentLongPreviewLabel?.let { altLbl ->
                                previewController?.updateLabel(altLbl)
                            }
                            lp()
                        }
                    }
                    val up = waitForUpOrCancellation()
                    longPressJob?.cancel()
                    pressed = false
                    if (currentPreviewLabel != null) {
                        previewController?.scheduleDismiss()
                    }
                    if (up != null && !longPressed) {
                        currentOnTap()
                    }
                }
            },
        content = content
    )
}
