package com.sajjadamin.bikolpo.ui.settings

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajjadamin.bikolpo.ui.theme.KeyboardPalette
import com.sajjadamin.bikolpo.ui.theme.KeyboardThemeConfig
import com.sajjadamin.bikolpo.ui.theme.KeyboardThemePreset
import com.sajjadamin.bikolpo.ui.theme.ThemeContrastEngine
import com.sajjadamin.bikolpo.ui.theme.buildKeyboardPalette

private enum class CustomColorTarget(val label: String) {
    BACKGROUND("Background"),
    KEY("Keys"),
    ACCENT("Accent")
}

private val QUICK_COLOR_SWATCHES = listOf(
    0xFF000000.toInt(),
    0xFF141414.toInt(),
    0xFF1B1B1D.toInt(),
    0xFF0C1424.toInt(),
    0xFF0E1A14.toInt(),
    0xFFECEFF1.toInt(),
    0xFFFFF8F5.toInt(),
    0xFFFFFFFF.toInt(),
    0xFFF6E6EB.toInt(),
    0xFFE84A3C.toInt(),
    0xFF1A73E8.toInt(),
    0xFF34D399.toInt()
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceAndThemesScreen(
    themeConfig: KeyboardThemeConfig,
    longPressSymbolsEnabled: Boolean,
    onSelectPreset: (KeyboardThemePreset) -> Unit,
    onKeyBordersChange: (Boolean) -> Unit,
    onCustomColorChange: (backgroundArgb: Int?, keyArgb: Int?, accentArgb: Int?) -> Unit,
    onResetCustomColors: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isSystemDark = isSystemInDarkTheme()
    val livePalette = remember(themeConfig, isSystemDark, colors) {
        buildKeyboardPalette(
            config = themeConfig,
            isSystemDark = isSystemDark,
            colorScheme = colors
        )
    }

    var lastPreviewTap by remember { mutableStateOf<String?>(null) }
    var activeTarget by remember { mutableStateOf(CustomColorTarget.ACCENT) }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Pinned Interactive Mini-Keyboard Preview
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Preview",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                if (lastPreviewTap != null) {
                    Text(
                        text = "Tapped: $lastPreviewTap",
                        color = colors.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            MiniKeyboardPreview(
                palette = livePalette,
                showHintSymbols = longPressSymbolsEnabled,
                onKeyPreviewTap = { label -> lastPreviewTap = label }
            )
        }

        // Scrollable options beneath the pinned preview
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionCard(title = "Key Style") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Key Borders",
                            color = colors.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Show outlined keys or switch to a flat borderless look",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = themeConfig.keyBordersEnabled,
                        onCheckedChange = onKeyBordersChange
                    )
                }
            }

            SectionCard(
                title = "Themes",
                subtitle = "Updates your keyboard immediately"
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columns = if (maxWidth >= 420.dp) 3 else 2
                    val spacing = 8.dp
                    val itemWidth = (maxWidth - spacing * (columns - 1)) / columns

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalArrangement = Arrangement.spacedBy(spacing)
                    ) {
                        KeyboardThemePreset.entries.forEach { preset ->
                            val swatchPalette = remember(preset, themeConfig, isSystemDark, colors) {
                                buildKeyboardPalette(
                                    config = themeConfig.copy(preset = preset),
                                    isSystemDark = isSystemDark,
                                    colorScheme = colors
                                )
                            }
                            ThemePresetTile(
                                preset = preset,
                                swatchPalette = swatchPalette,
                                selected = themeConfig.preset == preset,
                                onClick = { onSelectPreset(preset) },
                                modifier = Modifier.width(itemWidth)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = themeConfig.preset == KeyboardThemePreset.CUSTOM) {
                CustomThemeBuilderCard(
                    themeConfig = themeConfig,
                    activeTarget = activeTarget,
                    onSelectTarget = { activeTarget = it },
                    onColorSelected = { argb ->
                        when (activeTarget) {
                            CustomColorTarget.BACKGROUND -> onCustomColorChange(argb, null, null)
                            CustomColorTarget.KEY -> onCustomColorChange(null, argb, null)
                            CustomColorTarget.ACCENT -> onCustomColorChange(null, null, argb)
                        }
                    },
                    onReset = onResetCustomColors
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun MiniKeyboardPreview(
    palette: KeyboardPalette,
    showHintSymbols: Boolean,
    onKeyPreviewTap: (String) -> Unit
) {
    val borderMod: Modifier.(Color, RoundedCornerShape) -> Modifier = { col, shape ->
        if (palette.showKeyBorders) this.border(0.6.dp, col, shape) else this
    }
    val shadowDp = if (palette.isDark || !palette.showKeyBorders) 0.dp else 1.dp
    val hintColor = palette.textPrimary.copy(alpha = 0.45f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.backdrop)
            .border(1.dp, palette.canvasBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Mini Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .shadow(shadowDp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.functionKeySurface)
                        .borderMod(palette.keyBorder, RoundedCornerShape(8.dp))
                        .clickable { onKeyPreviewTap("Settings") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = palette.onFunctionKey,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .shadow(shadowDp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.functionKeySurface)
                        .borderMod(palette.keyBorder, RoundedCornerShape(8.dp))
                        .clickable { onKeyPreviewTap("Clipboard") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = palette.onFunctionKey,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .height(28.dp)
                        .shadow(shadowDp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.keySurface)
                        .borderMod(palette.keyBorder, RoundedCornerShape(14.dp))
                        .clickable { onKeyPreviewTap("BN | EN") }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "BN",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "·",
                        color = palette.textMuted,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "EN",
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .shadow(shadowDp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.functionKeySurface)
                        .borderMod(palette.keyBorder, RoundedCornerShape(8.dp))
                        .clickable { onKeyPreviewTap("Mode") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Keyboard,
                        contentDescription = null,
                        tint = palette.onFunctionKey,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent)
                        .clickable { onKeyPreviewTap("Talk") }
                        .padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = palette.onAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Talk",
                        color = palette.onAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Sample Letter Row 1
        val topPreviewKeys = listOf("q" to "1", "w" to "2", "e" to "3", "r" to "4", "t" to "5", "y" to "6")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            topPreviewKeys.forEach { (letter, hint) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .shadow(shadowDp, RoundedCornerShape(7.dp))
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.keySurface)
                        .borderMod(palette.keyBorder, RoundedCornerShape(7.dp))
                        .clickable { onKeyPreviewTap(letter) }
                ) {
                    if (showHintSymbols) {
                        Text(
                            text = hint,
                            color = hintColor,
                            fontSize = 8.sp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 1.dp, end = 3.dp)
                        )
                    }
                    Text(
                        text = letter,
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }

        // Sample Letter Row 2
        val midPreviewKeys = listOf("a" to "@", "s" to "#", "d" to "$", "f" to "%", "g" to "&")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            midPreviewKeys.forEach { (letter, hint) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .shadow(shadowDp, RoundedCornerShape(7.dp))
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.keySurface)
                        .borderMod(palette.keyBorder, RoundedCornerShape(7.dp))
                        .clickable { onKeyPreviewTap(letter) }
                ) {
                    if (showHintSymbols) {
                        Text(
                            text = hint,
                            color = hintColor,
                            fontSize = 8.sp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 1.dp, end = 3.dp)
                        )
                    }
                    Text(
                        text = letter,
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }

        // Sample Bottom Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1.2f)
                    .height(34.dp)
                    .shadow(shadowDp, RoundedCornerShape(7.dp))
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.functionKeySurface)
                    .borderMod(palette.keyBorder, RoundedCornerShape(7.dp))
                    .clickable { onKeyPreviewTap("?123") },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "?123",
                    color = palette.onFunctionKey,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Box(
                modifier = Modifier
                    .weight(3.2f)
                    .height(34.dp)
                    .shadow(shadowDp, RoundedCornerShape(7.dp))
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.keySurface)
                    .borderMod(palette.keyBorder, RoundedCornerShape(7.dp))
                    .clickable { onKeyPreviewTap("Space") },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SpaceBar,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Bikolpo",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1.3f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.accent)
                    .clickable { onKeyPreviewTap("Enter") },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardReturn,
                    contentDescription = null,
                    tint = palette.onAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ThemePresetTile(
    preset: KeyboardThemePreset,
    swatchPalette: KeyboardPalette,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primaryContainer.copy(alpha = 0.55f) else colors.surfaceVariant.copy(alpha = 0.45f))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.primary else colors.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Mini 3-color preview badge
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(swatchPalette.backdrop)
                .border(0.75.dp, colors.outlineVariant, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 10.dp, height = 14.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(swatchPalette.keySurface)
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(swatchPalette.accent)
                )
            }
        }

        Text(
            text = preset.label,
            color = colors.onSurface,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )

        if (selected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomThemeBuilderCard(
    themeConfig: KeyboardThemeConfig,
    activeTarget: CustomColorTarget,
    onSelectTarget: (CustomColorTarget) -> Unit,
    onColorSelected: (Int) -> Unit,
    onReset: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val currentArgb = when (activeTarget) {
        CustomColorTarget.BACKGROUND -> themeConfig.customBackgroundArgb
        CustomColorTarget.KEY -> themeConfig.customKeyArgb
        CustomColorTarget.ACCENT -> themeConfig.customAccentArgb
    }

    var hue by remember { mutableFloatStateOf(0f) }
    var sat by remember { mutableFloatStateOf(0f) }
    var bri by remember { mutableFloatStateOf(1f) }
    var hexText by remember { mutableStateOf(ThemeContrastEngine.formatHex(currentArgb)) }

    LaunchedEffect(activeTarget, currentArgb) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(currentArgb, hsv)
        hue = hsv[0]
        sat = hsv[1]
        bri = hsv[2]
        val formatted = ThemeContrastEngine.formatHex(currentArgb)
        if (ThemeContrastEngine.parseHexColor(hexText) != (currentArgb or (0xFF shl 24))) {
            hexText = formatted
        }
    }

    val emitFromHsv = { h: Float, s: Float, v: Float ->
        val nextArgb = AndroidColor.HSVToColor(floatArrayOf(h, s, v))
        hexText = ThemeContrastEngine.formatHex(nextArgb)
        onColorSelected(nextArgb)
    }

    SectionCard(
        title = "Custom Theme Builder",
        subtitle = "Pick your 3 core colors; text adjusts automatically for clear reading"
    ) {
        // 3 core color slot selectors
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CustomColorTarget.entries.forEach { target ->
                val slotArgb = when (target) {
                    CustomColorTarget.BACKGROUND -> themeConfig.customBackgroundArgb
                    CustomColorTarget.KEY -> themeConfig.customKeyArgb
                    CustomColorTarget.ACCENT -> themeConfig.customAccentArgb
                }
                val isSelected = activeTarget == target
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) colors.primaryContainer else colors.surfaceVariant.copy(alpha = 0.55f))
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) colors.primary else colors.outlineVariant,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectTarget(target) }
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(slotArgb))
                            .border(0.75.dp, colors.outline, CircleShape)
                    )
                    Text(
                        text = target.label,
                        color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        HorizontalDivider(color = colors.outlineVariant)

        // Quick Swatches
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Quick Swatches",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QUICK_COLOR_SWATCHES.forEach { swatchArgb ->
                    val selectedSwatch = (swatchArgb and 0x00FFFFFF) == (currentArgb and 0x00FFFFFF)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(swatchArgb))
                            .border(
                                width = if (selectedSwatch) 2.5.dp else 1.dp,
                                color = if (selectedSwatch) colors.primary else colors.outlineVariant,
                                shape = CircleShape
                            )
                            .clickable {
                                hexText = ThemeContrastEngine.formatHex(swatchArgb)
                                onColorSelected(swatchArgb)
                            }
                    )
                }
            }
        }

        // Smooth Hue / Saturation / Brightness sliders
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Hue",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFFFF0000),
                                Color(0xFFFFFF00),
                                Color(0xFF00FF00),
                                Color(0xFF00FFFF),
                                Color(0xFF0000FF),
                                Color(0xFFFF00FF),
                                Color(0xFFFF0000)
                            )
                        )
                    )
            )
            Slider(
                value = hue,
                onValueChange = { nextH ->
                    hue = nextH
                    emitFromHsv(nextH, sat, bri)
                },
                valueRange = 0f..360f
            )

            Text(
                text = "Saturation",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Slider(
                value = sat,
                onValueChange = { nextS ->
                    sat = nextS
                    emitFromHsv(hue, nextS, bri)
                },
                valueRange = 0f..1f
            )

            Text(
                text = "Brightness",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Slider(
                value = bri,
                onValueChange = { nextB ->
                    bri = nextB
                    emitFromHsv(hue, sat, nextB)
                },
                valueRange = 0f..1f
            )
        }

        // Hex color input + live color dot
        val hexValid = ThemeContrastEngine.parseHexColor(hexText) != null
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(currentArgb))
                    .border(1.dp, colors.outline, RoundedCornerShape(10.dp))
            )
            OutlinedTextField(
                value = hexText,
                onValueChange = { raw ->
                    val cleaned = raw.uppercase().take(7)
                    hexText = cleaned
                    ThemeContrastEngine.parseHexColor(cleaned)?.let { parsed ->
                        onColorSelected(parsed)
                    }
                },
                label = { Text("Hex Color (#RRGGBB)") },
                singleLine = true,
                isError = hexText.isNotEmpty() && !hexValid,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.outlineVariant
                )
            )
        }

        OutlinedButton(
            onClick = onReset,
            border = BorderStroke(1.dp, colors.outlineVariant),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Reset Custom Colors", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
