package com.sajjadamin.bikolpo.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.KeyboardCapslock
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajjadamin.bikolpo.core.clipboard.ClipType
import com.sajjadamin.bikolpo.core.clipboard.ClipboardItem
import com.sajjadamin.bikolpo.core.prefs.BikolpoLanguageRegistry
import com.sajjadamin.bikolpo.core.prefs.BikolpoPreferences
import com.sajjadamin.bikolpo.ui.theme.LocalKeyboardPalette

data class HindiStripOption(
    val display: String,
    val insertText: String,
    val isCombinedForm: Boolean
)

object HindiScriptComposer {
    private val MATRA_SIGNS = listOf(
        "ा", "ि", "ी", "ु", "ू", "ृ", "े", "ै", "ो", "ौ", "ं", "ः", "ँ"
    )

    private val INDEPENDENT_VOWELS = listOf(
        "अ", "आ", "इ", "ई", "उ", "ऊ", "ऋ", "ए", "ऐ", "ओ", "औ"
    )

    private val STANDALONE_SIGNS = listOf(
        "ा", "ि", "ी", "ु", "ू", "ृ", "े", "ै", "ो", "ौ", "ं", "ः", "ँ"
    )

    fun isDevanagariConsonant(ch: Char?): Boolean {
        if (ch == null) return false
        return ch in '\u0915'..'\u0939' || ch in '\u0958'..'\u095F'
    }

    fun buildStripOptions(precedingChar: Char?): List<HindiStripOption> {
        if (isDevanagariConsonant(precedingChar)) {
            val base = precedingChar!!
            return MATRA_SIGNS.map { suffix ->
                HindiStripOption(
                    display = "$base$suffix",
                    insertText = suffix,
                    isCombinedForm = true
                )
            }
        }
        val items = ArrayList<HindiStripOption>(INDEPENDENT_VOWELS.size + STANDALONE_SIGNS.size)
        for (vowel in INDEPENDENT_VOWELS) {
            items.add(HindiStripOption(display = vowel, insertText = vowel, isCombinedForm = false))
        }
        for (sign in STANDALONE_SIGNS) {
            items.add(HindiStripOption(display = sign, insertText = sign, isCombinedForm = false))
        }
        return items
    }

    fun applyHalantConjunct(existingPreceding: String, nextInput: String): String {
        return existingPreceding + nextInput
    }
}

@Composable
fun HindiScriptKeyboardBody(
    precedingChar: Char?,
    shortcutSuggestions: List<String>,
    nextWordSuggestions: List<String>,
    emojiSuggestions: List<String> = emptyList(),
    quickPasteItem: ClipboardItem?,
    shiftMode: ShiftMode,
    symbolLayer: SymbolLayer,
    imeAction: Int,
    wordStripHeight: Dp,
    stripHeight: Dp,
    showEmojiKey: Boolean = true,
    showNumberRow: Boolean = false,
    numberRowHeight: Dp = 34.dp,
    hapticEnabled: Boolean = true,
    onShortcutClick: (String) -> Unit,
    onNextWordClick: (String) -> Unit,
    onEmojiSuggestionClick: (String) -> Unit = {},
    onQuickPasteClick: (ClipboardItem) -> Unit,
    onInsertText: (String) -> Unit,
    onShiftClick: () -> Unit,
    onShiftLongPress: () -> Unit,
    onBackspace: () -> Unit,
    onSpace: () -> Unit,
    onOpenEmoji: () -> Unit = {},
    onActionKey: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onChangeSymbolLayer: (SymbolLayer) -> Unit,
    modifier: Modifier = Modifier
) {
    val langSpec = remember { BikolpoLanguageRegistry.forCode(BikolpoPreferences.LANG_HI) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HindiWordSuggestionStrip(
            height = wordStripHeight,
            shortcutSuggestions = shortcutSuggestions,
            nextWordSuggestions = nextWordSuggestions,
            emojiSuggestions = emojiSuggestions,
            quickPasteItem = quickPasteItem,
            onShortcutClick = onShortcutClick,
            onNextWordClick = onNextWordClick,
            onEmojiSuggestionClick = onEmojiSuggestionClick,
            onQuickPasteClick = onQuickPasteClick
        )

        HindiDynamicStrip(
            height = stripHeight,
            precedingChar = precedingChar,
            onOptionClick = { option -> onInsertText(option.insertText) }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when (symbolLayer) {
                SymbolLayer.ALPHA -> {
                    if (showNumberRow) {
                        KeyboardNumberRow(
                            height = numberRowHeight,
                            digits = langSpec.digits,
                            asciiDigits = langSpec.asciiDigits,
                            onDigitClick = onInsertText
                        )
                    }
                    HindiScriptAlphaGrid(
                        shiftMode = shiftMode,
                        imeAction = imeAction,
                        showEmojiKey = showEmojiKey,
                        hapticEnabled = hapticEnabled,
                        onInsertText = onInsertText,
                        onShiftClick = onShiftClick,
                        onShiftLongPress = onShiftLongPress,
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
                    alphaReturnLabel = "कखग",
                    imeAction = imeAction,
                    showEmojiKey = !showEmojiKey,
                    hapticEnabled = hapticEnabled,
                    onSymbolClick = onInsertText,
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
                    alphaReturnLabel = "कखग",
                    imeAction = imeAction,
                    showEmojiKey = !showEmojiKey,
                    hapticEnabled = hapticEnabled,
                    onSymbolClick = onInsertText,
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
private fun HindiWordSuggestionStrip(
    height: Dp,
    shortcutSuggestions: List<String>,
    nextWordSuggestions: List<String>,
    emojiSuggestions: List<String>,
    quickPasteItem: ClipboardItem?,
    onShortcutClick: (String) -> Unit,
    onNextWordClick: (String) -> Unit,
    onEmojiSuggestionClick: (String) -> Unit,
    onQuickPasteClick: (ClipboardItem) -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val scrollState = rememberScrollState()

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
        if (shortcutSuggestions.isNotEmpty() || emojiSuggestions.isNotEmpty() || quickPasteItem != null || nextWordSuggestions.isNotEmpty()) {
            if (quickPasteItem != null &&
                shortcutSuggestions.isEmpty() &&
                emojiSuggestions.isEmpty() &&
                (quickPasteItem.type == ClipType.TEXT || quickPasteItem.type == ClipType.LINK)
            ) {
                QuickPasteStripChip(
                    item = quickPasteItem,
                    onClick = { onQuickPasteClick(quickPasteItem) }
                )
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
            emojiSuggestions.forEach { emoji ->
                EmojiSuggestionChip(
                    emoji = emoji,
                    onClick = { onEmojiSuggestionClick(emoji) }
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
            Text(
                text = "हिन्दी (क ख ग)",
                color = palette.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}

@Composable
private fun HindiDynamicStrip(
    height: Dp,
    precedingChar: Char?,
    onOptionClick: (HindiStripOption) -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val options = remember(precedingChar) {
        HindiScriptComposer.buildStripOptions(precedingChar)
    }
    val scrollState = rememberScrollState()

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
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        options.forEach { option ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (option.isCombinedForm) {
                            palette.actionContainer.copy(alpha = 0.65f)
                        } else {
                            palette.functionKeySurface.copy(alpha = 0.78f)
                        }
                    )
                    .clickable { onOptionClick(option) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option.display,
                    color = if (option.isCombinedForm) {
                        palette.onActionContainer
                    } else {
                        palette.textPrimary
                    },
                    fontSize = 15.sp,
                    fontWeight = if (option.isCombinedForm) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.HindiScriptAlphaGrid(
    shiftMode: ShiftMode,
    imeAction: Int,
    showEmojiKey: Boolean,
    hapticEnabled: Boolean,
    onInsertText: (String) -> Unit,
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
    val shifted = shiftMode != ShiftMode.OFF

    val row1Base = remember { listOf("क", "ख", "ग", "घ", "ङ", "च", "छ", "ज", "झ", "ञ") }
    val row1Shifted = remember { listOf("व", "श", "ष", "स", "ह", "क़", "ज़", "फ़", "ड़", "ढ़") }
    val row1Digits = remember { listOf("१", "२", "३", "४", "५", "६", "७", "८", "९", "०") }

    val row2Base = remember { listOf("ट", "ठ", "ड", "ढ", "ण", "त", "थ", "द", "ध", "न") }
    val row2Shifted = remember { listOf("अ", "आ", "इ", "ई", "उ", "ऊ", "ऋ", "ए", "ऐ", "ओ") }

    val row3Base = remember { listOf("प", "फ", "ब", "भ", "म", "य", "र", "ल") }
    val row3Shifted = remember { listOf("औ", "ं", "ः", "ँ", "ृ", "े", "ो", "ॉ") }

    val row1 = if (shifted) row1Shifted else row1Base
    val row2 = if (shifted) row2Shifted else row2Base
    val row3 = if (shifted) row3Shifted else row3Base

    // Row 1 (long-press Hindi digits १-०)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        row1.forEachIndexed { idx, letter ->
            val hintDigit = row1Digits[idx]
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = letter,
                longPressPreviewLabel = hintDigit,
                onTap = { onInsertText(letter) },
                onLongPress = { onInsertText(hintDigit) }
            ) {
                Text(
                    text = hintDigit,
                    color = palette.textMuted,
                    fontSize = 9.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 4.dp)
                )
                Text(
                    text = letter,
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }

    // Row 2
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        row2.forEach { letter ->
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = letter,
                onTap = { onInsertText(letter) }
            ) {
                Text(
                    text = letter,
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }

    // Row 3: [Shift] प फ ब भ म य र ल [Backspace]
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
            ShiftMode.OFF -> palette.textPrimary
            ShiftMode.SINGLE -> palette.onActionContainer
            ShiftMode.CAPS_LOCK -> palette.onAccent
        }

        KeyCapBox(
            modifier = Modifier
                .weight(1.25f)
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
                contentDescription = "Extra letters",
                tint = shiftFg,
                modifier = Modifier
                    .size(20.dp)
                    .align(Alignment.Center)
            )
        }

        row3.forEach { letter ->
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = letter,
                onTap = { onInsertText(letter) }
            ) {
                Text(
                    text = letter,
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        RepeatBackspaceKey(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight(),
            onBackspace = onBackspace
        )
    }

    // Row 4: [ ?123 ] [ ् ] [ , ] [ 😊? ] [ हिन्दी ] [ । (long .) ] [ ↵+⚙ ]
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        KeyCapBox(
            modifier = Modifier
                .weight(if (showEmojiKey) 1.25f else 1.3f)
                .fillMaxHeight(),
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
                .weight(if (showEmojiKey) 0.9f else 0.95f)
                .fillMaxHeight(),
            containerColor = palette.functionKeySurface,
            previewLabel = "्",
            onTap = { onInsertText("\u094D") }
        ) {
            Text(
                text = "्",
                color = palette.textPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        KeyCapBox(
            modifier = Modifier
                .weight(if (showEmojiKey) 0.85f else 0.9f)
                .fillMaxHeight(),
            containerColor = palette.functionKeySurface,
            previewLabel = ",",
            longPressPreviewLabel = "-",
            onTap = { onInsertText(",") },
            onLongPress = { onInsertText("-") }
        ) {
            Text(
                text = "-",
                color = palette.textMuted,
                fontSize = 9.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 3.dp)
            )
            Text(
                text = ",",
                color = palette.textPrimary,
                fontSize = 18.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (showEmojiKey) {
            EmojiSwitchKeyCap(
                modifier = Modifier
                    .weight(0.9f)
                    .fillMaxHeight(),
                onClick = onOpenEmoji
            )
        }

        KeyCapBox(
            modifier = Modifier
                .weight(if (showEmojiKey) 3.05f else 3.8f)
                .fillMaxHeight(),
            containerColor = palette.keySurface,
            onTap = onSpace
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SpaceBar,
                    contentDescription = "Space",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "हिन्दी",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        KeyCapBox(
            modifier = Modifier
                .weight(0.9f)
                .fillMaxHeight(),
            containerColor = palette.functionKeySurface,
            previewLabel = "।",
            longPressPreviewLabel = ".",
            onTap = { onInsertText("।") },
            onLongPress = { onInsertText(".") }
        ) {
            Text(
                text = ".",
                color = palette.textMuted,
                fontSize = 9.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 3.dp)
            )
            Text(
                text = "।",
                color = palette.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        EnterActionKeyCap(
            modifier = Modifier
                .weight(1.45f)
                .fillMaxHeight(),
            imeAction = imeAction,
            hapticEnabled = hapticEnabled,
            onActionKey = onActionKey,
            onOpenSettings = onOpenSettings
        )
    }
}
