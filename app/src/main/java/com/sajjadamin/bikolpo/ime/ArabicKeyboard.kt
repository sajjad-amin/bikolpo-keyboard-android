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
import androidx.compose.ui.graphics.Color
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

data class ArabicHarakatOption(
    val display: String,
    val insertText: String,
    val isCombinedForm: Boolean
)

object ArabicHarakatComposer {
    private val HARAKAT_SUFFIXES = listOf(
        "\u064E", // Fatha َ
        "\u0650", // Kasra ِ
        "\u064F", // Damma ُ
        "\u064B", // Fathatan ً
        "\u064D", // Kasratan ٍ
        "\u064C", // Dammatan ٌ
        "\u0651", // Shadda ّ
        "\u0652", // Sukun ْ
        "\u0670"  // Superscript Alef ٰ
    )

    private val SHADDA_VOWEL_SUFFIXES = listOf(
        "\u064E", // Fatha َ
        "\u0650", // Kasra ِ
        "\u064F", // Damma ُ
        "\u064B", // Fathatan ً
        "\u064D", // Kasratan ٍ
        "\u064C"  // Dammatan ٌ
    )

    val IDLE_STANDALONE_MARKS: List<ArabicHarakatOption> = HARAKAT_SUFFIXES.map { mark ->
        ArabicHarakatOption(display = mark, insertText = mark, isCombinedForm = false)
    }

    fun isArabicLetter(ch: Char?): Boolean {
        if (ch == null) return false
        return ch in '\u0621'..'\u064A' || ch == '\u0671'
    }

    fun buildStripOptions(precedingTail: String?): List<ArabicHarakatOption> {
        if (precedingTail.isNullOrEmpty()) return emptyList()
        val last = precedingTail.last()
        if (last == '\u0651' && precedingTail.length >= 2) {
            val base = precedingTail[precedingTail.length - 2]
            if (isArabicLetter(base)) {
                return SHADDA_VOWEL_SUFFIXES.map { suffix ->
                    ArabicHarakatOption(
                        display = "$base$last$suffix",
                        insertText = suffix,
                        isCombinedForm = true
                    )
                }
            }
        }
        if (isArabicLetter(last)) {
            return HARAKAT_SUFFIXES.map { suffix ->
                ArabicHarakatOption(
                    display = "$last$suffix",
                    insertText = suffix,
                    isCombinedForm = true
                )
            }
        }
        return emptyList()
    }
}

@Composable
fun ArabicKeyboardBody(
    precedingTail: String,
    showHarakatBar: Boolean,
    shortcutSuggestions: List<String>,
    nextWordSuggestions: List<String>,
    emojiSuggestions: List<String> = emptyList(),
    quickPasteItem: ClipboardItem?,
    shiftMode: ShiftMode,
    symbolLayer: SymbolLayer,
    imeAction: Int,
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
    val langSpec = remember { BikolpoLanguageRegistry.forCode(BikolpoPreferences.LANG_AR) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        ArabicTopStrip(
            height = stripHeight,
            precedingTail = precedingTail,
            showHarakatBar = showHarakatBar,
            shortcutSuggestions = shortcutSuggestions,
            nextWordSuggestions = nextWordSuggestions,
            emojiSuggestions = emojiSuggestions,
            quickPasteItem = quickPasteItem,
            onShortcutClick = onShortcutClick,
            onNextWordClick = onNextWordClick,
            onEmojiSuggestionClick = onEmojiSuggestionClick,
            onQuickPasteClick = onQuickPasteClick,
            onHarakatClick = { option -> onInsertText(option.insertText) },
            onQuickSymbolClick = onInsertText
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
                            onDigitClick = onInsertText
                        )
                    }
                    ArabicAlphaGrid(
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
                    alphaReturnLabel = "أبج",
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
                    alphaReturnLabel = "أبج",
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
private fun ArabicTopStrip(
    height: Dp,
    precedingTail: String,
    showHarakatBar: Boolean,
    shortcutSuggestions: List<String>,
    nextWordSuggestions: List<String>,
    emojiSuggestions: List<String>,
    quickPasteItem: ClipboardItem?,
    onShortcutClick: (String) -> Unit,
    onNextWordClick: (String) -> Unit,
    onEmojiSuggestionClick: (String) -> Unit,
    onQuickPasteClick: (ClipboardItem) -> Unit,
    onHarakatClick: (ArabicHarakatOption) -> Unit,
    onQuickSymbolClick: (String) -> Unit
) {
    val palette = LocalKeyboardPalette.current
    val scrollState = rememberScrollState()
    val harakatOptions = remember(precedingTail, showHarakatBar) {
        if (showHarakatBar) ArabicHarakatComposer.buildStripOptions(precedingTail) else emptyList()
    }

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

        if (harakatOptions.isNotEmpty()) {
            harakatOptions.forEach { option ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.actionContainer.copy(alpha = 0.7f))
                        .clickable { onHarakatClick(option) }
                        .padding(horizontal = 11.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option.display,
                        color = palette.onActionContainer,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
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
        } else if (showHarakatBar) {
            ArabicHarakatComposer.IDLE_STANDALONE_MARKS.forEach { mark ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.functionKeySurface.copy(alpha = 0.78f))
                        .clickable { onHarakatClick(mark) }
                        .padding(horizontal = 11.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mark.display,
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
            listOf("؟", "،", ".", "!", "«", "»").forEach { sym ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.functionKeySurface.copy(alpha = 0.6f))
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
        } else {
            Text(
                text = "العربية",
                color = palette.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp)
            )
            listOf("؟", "،", ".", "!", "—", "\"", "(", ")").forEach { sym ->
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
private fun ColumnScope.ArabicAlphaGrid(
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

    // All 28 standard Arabic letters plus ة ى ء live directly on the base page;
    // Shift reveals Hamza/Alef forms, ligatures, and standalone vowel marks.
    val row1Base = remember { listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج") }
    val row1Digits = remember { listOf("١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩", "٠", "چ") }
    val row1Shifted = remember { listOf("أ", "إ", "آ", "ٱ", "ؤ", "ئ", "لا", "لأ", "لإ", "لآ", "چ") }

    val row2Base = remember { listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط") }
    val row2LongPress = remember {
        mapOf("ا" to "أ", "ي" to "ئ", "ل" to "لا", "ك" to "گ", "ه" to "ة")
    }
    val row2Shifted = remember { listOf("َ", "ِ", "ُ", "ً", "ٍ", "ٌ", "ّ", "ْ", "ٰ", "ـ", "گ") }

    val row3Base = remember { listOf("ذ", "ر", "د", "ز", "و", "ة", "ى", "ء", "ظ") }
    val row3LongPress = remember { mapOf("و" to "ؤ") }
    val row3Shifted = remember { listOf("؟", "،", "؛", "«", "»", "ـ", "ة", "ى", "ء") }

    val row1 = if (shifted) row1Shifted else row1Base
    val row2 = if (shifted) row2Shifted else row2Base
    val row3 = if (shifted) row3Shifted else row3Base

    // Row 1
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        row1.forEachIndexed { idx, key ->
            val hint = if (!shifted) row1Digits.getOrNull(idx) else null
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = key,
                longPressPreviewLabel = hint,
                onTap = { onInsertText(key) },
                onLongPress = if (hint != null) ({ onInsertText(hint) }) else null
            ) {
                if (hint != null) {
                    Text(
                        text = hint,
                        color = palette.textMuted,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 3.dp)
                    )
                }
                Text(
                    text = key,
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
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        row2.forEach { key ->
            val alt = if (!shifted) row2LongPress[key] else null
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = key,
                longPressPreviewLabel = alt,
                onTap = { onInsertText(key) },
                onLongPress = if (alt != null) ({ onInsertText(alt) }) else null
            ) {
                if (alt != null) {
                    Text(
                        text = alt,
                        color = palette.textMuted,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 3.dp)
                    )
                }
                Text(
                    text = key,
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }

    // Row 3: [Shift] ذ ر د ز و ة ى ء ظ [Backspace]
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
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

        row3.forEach { key ->
            val alt = if (!shifted) row3LongPress[key] else null
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = key,
                longPressPreviewLabel = alt,
                onTap = { onInsertText(key) },
                onLongPress = if (alt != null) ({ onInsertText(alt) }) else null
            ) {
                if (alt != null) {
                    Text(
                        text = alt,
                        color = palette.textMuted,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 3.dp)
                    )
                }
                Text(
                    text = key,
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        RepeatBackspaceKey(
            modifier = Modifier
                .weight(1.35f)
                .fillMaxHeight(),
            onBackspace = onBackspace
        )
    }

    // Row 4: [ ?123 ] [ ، (long -) ] [ 😊? ] [ العربية ] [ . (long ،) ] [ ↵+⚙ ]
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        KeyCapBox(
            modifier = Modifier
                .weight(if (showEmojiKey) 1.3f else 1.35f)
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
            previewLabel = "،",
            longPressPreviewLabel = "-",
            onTap = { onInsertText("،") },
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
                text = "،",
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
                .weight(if (showEmojiKey) 3.45f else 4.2f)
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
                    text = "العربية",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        KeyCapBox(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight(),
            containerColor = palette.functionKeySurface,
            previewLabel = ".",
            longPressPreviewLabel = "،",
            onTap = { onInsertText(".") },
            onLongPress = { onInsertText("،") }
        ) {
            Text(
                text = "،",
                color = palette.textMuted,
                fontSize = 9.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 3.dp)
            )
            Text(
                text = ".",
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
