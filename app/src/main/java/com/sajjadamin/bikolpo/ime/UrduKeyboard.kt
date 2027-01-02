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
import androidx.compose.foundation.layout.Spacer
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

@Composable
fun UrduKeyboardBody(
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
    val langSpec = remember { BikolpoLanguageRegistry.forCode(BikolpoPreferences.LANG_UR) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        UrduTopStrip(
            height = stripHeight,
            shortcutSuggestions = shortcutSuggestions,
            nextWordSuggestions = nextWordSuggestions,
            emojiSuggestions = emojiSuggestions,
            quickPasteItem = quickPasteItem,
            onShortcutClick = onShortcutClick,
            onNextWordClick = onNextWordClick,
            onEmojiSuggestionClick = onEmojiSuggestionClick,
            onQuickPasteClick = onQuickPasteClick,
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
                    UrduAlphaGrid(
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
                    alphaReturnLabel = "ابپ",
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
                    alphaReturnLabel = "ابپ",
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
private fun UrduTopStrip(
    height: Dp,
    shortcutSuggestions: List<String>,
    nextWordSuggestions: List<String>,
    emojiSuggestions: List<String>,
    quickPasteItem: ClipboardItem?,
    onShortcutClick: (String) -> Unit,
    onNextWordClick: (String) -> Unit,
    onEmojiSuggestionClick: (String) -> Unit,
    onQuickPasteClick: (ClipboardItem) -> Unit,
    onQuickSymbolClick: (String) -> Unit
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
        if (shortcutSuggestions.isNotEmpty() || emojiSuggestions.isNotEmpty()) {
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
            Text(
                text = "اردو",
                color = palette.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp)
            )
            listOf("۔", "،", "؟", "!", "—", "\"", "(", ")").forEach { sym ->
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
private fun ColumnScope.UrduAlphaGrid(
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

    val row1Base = remember { listOf("ق", "و", "ع", "ر", "ت", "ے", "ء", "ی", "ہ", "پ") }
    val row1Digits = remember { listOf("۱", "۲", "۳", "۴", "۵", "۶", "۷", "۸", "۹", "۰") }
    val row1Shifted = remember { listOf("آ", "ٹ", "ث", "چ", "خ", "ڈ", "ذ", "ڑ", "ژ", "؟") }

    val row2Base = remember { listOf("ا", "س", "د", "ف", "گ", "ح", "ج", "ک", "ل") }
    val row2LongPress = remember {
        mapOf(
            "ا" to "آ",
            "س" to "ص",
            "د" to "ڈ",
            "ج" to "خ",
            "ک" to "خ",
            "ل" to "ض"
        )
    }
    val row2Shifted = remember { listOf("ص", "ض", "ظ", "غ", "ں", "ھ", "ۃ", "ؤ", "ئ") }

    val row3Base = remember { listOf("ز", "ش", "چ", "ط", "ب", "ن", "م") }
    val row3LongPress = remember {
        mapOf(
            "ز" to "ژ",
            "ط" to "ظ",
            "ب" to "ث",
            "ن" to "ں"
        )
    }
    val row3Shifted = remember { listOf("۔", "،", "ٰ", "َ", "ِ", "ُ", "ّ") }

    val row1 = if (shifted) row1Shifted else row1Base
    val row2 = if (shifted) row2Shifted else row2Base
    val row3 = if (shifted) row3Shifted else row3Base

    // Row 1 (long-press Urdu digits ۱-۰ on base page)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        row1.forEachIndexed { idx, key ->
            val hintDigit = if (!shifted) row1Digits.getOrNull(idx) else null
            KeyCapBox(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = palette.keySurface,
                previewLabel = key,
                longPressPreviewLabel = hintDigit,
                onTap = { onInsertText(key) },
                onLongPress = if (hintDigit != null) ({ onInsertText(hintDigit) }) else null
            ) {
                if (hintDigit != null) {
                    Text(
                        text = hintDigit,
                        color = palette.textMuted,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 4.dp)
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
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Spacer(modifier = Modifier.weight(0.4f))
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
                            .padding(top = 2.dp, end = 4.dp)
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
        Spacer(modifier = Modifier.weight(0.4f))
    }

    // Row 3: [Shift] ز ش چ ط ب ن م [Backspace]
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
                .weight(1.4f)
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
                            .padding(top = 2.dp, end = 4.dp)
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
                .weight(1.4f)
                .fillMaxHeight(),
            onBackspace = onBackspace
        )
    }

    // Row 4: [ ?123 ] [ ، (long -) ] [ 😊? ] [ اردو ] [ ۔ (long .) ] [ ↵+⚙ ]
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
                    text = "اردو",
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
            previewLabel = "۔",
            longPressPreviewLabel = ".",
            onTap = { onInsertText("۔") },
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
                text = "۔",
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
