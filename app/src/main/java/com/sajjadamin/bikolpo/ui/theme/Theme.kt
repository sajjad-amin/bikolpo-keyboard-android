package com.sajjadamin.bikolpo.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class KeyboardThemePreset(
    val key: String,
    val label: String
) {
    SYSTEM_AUTO("system_auto", "System Auto"),
    CLEAN_LIGHT("clean_light", "Clean Light"),
    BIKOLPO_WARM("bikolpo_warm", "Bikolpo Warm"),
    DARK_SLATE("dark_slate", "Dark Slate"),
    AMOLED_BLACK("amoled_black", "AMOLED Black"),
    MIDNIGHT_BLUE("midnight_blue", "Midnight Blue"),
    FOREST_DARK("forest_dark", "Forest Dark"),
    SOFT_ROSE("soft_rose", "Soft Rose"),
    CUSTOM("custom", "Custom");

    companion object {
        fun fromKey(key: String?): KeyboardThemePreset =
            entries.find { it.key == key } ?: SYSTEM_AUTO
    }
}

@Immutable
data class KeyboardThemeConfig(
    val preset: KeyboardThemePreset = KeyboardThemePreset.SYSTEM_AUTO,
    val keyBordersEnabled: Boolean = true,
    val customBackgroundArgb: Int = DEFAULT_CUSTOM_BG_ARGB,
    val customKeyArgb: Int = DEFAULT_CUSTOM_KEY_ARGB,
    val customAccentArgb: Int = DEFAULT_CUSTOM_ACCENT_ARGB
) {
    companion object {
        const val DEFAULT_CUSTOM_BG_ARGB = 0xFFECEFF1.toInt()
        const val DEFAULT_CUSTOM_KEY_ARGB = 0xFFFFFFFF.toInt()
        const val DEFAULT_CUSTOM_ACCENT_ARGB = 0xFFE84A3C.toInt()
    }
}

@Immutable
data class KeyboardPalette(
    val isDark: Boolean,
    val showKeyBorders: Boolean = true,
    val backdrop: Color,
    val keySurface: Color,
    val keyBorder: Color,
    val functionKeySurface: Color,
    val canvasSurface: Color,
    val canvasBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val onFunctionKey: Color = textPrimary,
    val onCanvas: Color = textPrimary,
    val onBackdrop: Color = textPrimary,
    val accent: Color,
    val onAccent: Color,
    val actionContainer: Color,
    val onActionContainer: Color,
    val recordingRed: Color,
    val onRecordingRed: Color,
    val readyGreen: Color,
    val warnAmber: Color
)

object ThemeContrastEngine {
    const val LIGHT_FOREGROUND_ARGB = 0xFFFFFFFF.toInt()
    const val DARK_FOREGROUND_ARGB = 0xFF1A1C1E.toInt()

    /**
     * Computes standard WCAG relative luminance using linear sRGB channels:
     * L = 0.2126 * R_lin + 0.7152 * G_lin + 0.0722 * B_lin
     */
    fun relativeLuminance(argb: Int): Double {
        val r = linearizeChannel(((argb ushr 16) and 0xFF) / 255.0)
        val g = linearizeChannel(((argb ushr 8) and 0xFF) / 255.0)
        val b = linearizeChannel((argb and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun bestForegroundArgb(bgArgb: Int): Int {
        val lightContrast = contrastRatio(LIGHT_FOREGROUND_ARGB, bgArgb)
        val darkContrast = contrastRatio(DARK_FOREGROUND_ARGB, bgArgb)
        return if (lightContrast >= darkContrast) LIGHT_FOREGROUND_ARGB else DARK_FOREGROUND_ARGB
    }

    fun isDarkColor(argb: Int): Boolean =
        bestForegroundArgb(argb) == LIGHT_FOREGROUND_ARGB

    fun blendArgb(fromArgb: Int, toArgb: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        val inv = 1f - t
        val r = (((fromArgb ushr 16) and 0xFF) * inv + ((toArgb ushr 16) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val g = (((fromArgb ushr 8) and 0xFF) * inv + ((toArgb ushr 8) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val b = ((fromArgb and 0xFF) * inv + (toArgb and 0xFF) * t).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun withAlphaArgb(argb: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (argb and 0x00FFFFFF)
    }

    fun formatHex(argb: Int): String = String.format("#%06X", argb and 0x00FFFFFF)

    fun parseHexColor(raw: String): Int? {
        val cleaned = raw.trim().removePrefix("#")
        if (cleaned.length != 6) return null
        val rgb = cleaned.toIntOrNull(16) ?: return null
        return (0xFF shl 24) or rgb
    }

    private fun linearizeChannel(c: Double): Double =
        if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

val LocalKeyboardPalette = staticCompositionLocalOf {
    buildKeyboardPalette(
        config = KeyboardThemeConfig(),
        isSystemDark = false,
        colorScheme = FallbackLightColorScheme
    )
}

private val FallbackLightColorScheme = lightColorScheme(
    primary = LightSystemBlue,
    onPrimary = Color.White,
    primaryContainer = LightSystemBlueContainer,
    onPrimaryContainer = LightOnBlueContainer,
    background = Color(0xFFF8F9FA),
    onBackground = LightTextPrimary,
    surface = Color.White,
    onSurface = LightTextPrimary,
    surfaceVariant = Color(0xFFF1F3F4),
    onSurfaceVariant = LightTextSecondary,
    outline = LightKeyBorder,
    outlineVariant = Color(0xFFE0E3E7),
    error = LightRecordingRed,
    onError = Color.White
)

private val FallbackDarkColorScheme = darkColorScheme(
    primary = DarkSystemBlue,
    onPrimary = Color(0xFF062E6F),
    primaryContainer = DarkSystemBlueContainer,
    onPrimaryContainer = DarkOnBlueContainer,
    background = DarkBackdrop,
    onBackground = DarkTextPrimary,
    surface = Color(0xFF232528),
    onSurface = DarkTextPrimary,
    surfaceVariant = Color(0xFF2B2D30),
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkKeyBorder,
    outlineVariant = Color(0xFF33363A),
    error = DarkRecordingRed,
    onError = Color(0xFF601410)
)

fun buildKeyboardPalette(
    config: KeyboardThemeConfig,
    isSystemDark: Boolean,
    colorScheme: ColorScheme? = null
): KeyboardPalette {
    val borders = config.keyBordersEnabled
    return when (config.preset) {
        KeyboardThemePreset.SYSTEM_AUTO -> {
            val scheme = colorScheme ?: if (isSystemDark) FallbackDarkColorScheme else FallbackLightColorScheme
            buildSystemAutoPalette(isDark = isSystemDark, showBorders = borders, colorScheme = scheme)
        }

        KeyboardThemePreset.CLEAN_LIGHT -> KeyboardPalette(
            isDark = false,
            showKeyBorders = borders,
            backdrop = LightBackdrop,
            keySurface = LightKeySurface,
            keyBorder = LightKeyBorder,
            functionKeySurface = LightFunctionKey,
            canvasSurface = LightCanvasSurface,
            canvasBorder = LightKeyBorder,
            textPrimary = LightTextPrimary,
            textSecondary = LightTextSecondary,
            textMuted = LightTextMuted,
            accent = LightSystemBlue,
            onAccent = Color.White,
            actionContainer = LightSystemBlueContainer,
            onActionContainer = LightOnBlueContainer,
            recordingRed = LightRecordingRed,
            onRecordingRed = Color.White,
            readyGreen = LightReadyGreen,
            warnAmber = LightWarnAmber
        )

        KeyboardThemePreset.BIKOLPO_WARM -> KeyboardPalette(
            isDark = false,
            showKeyBorders = borders,
            backdrop = WarmBackdrop,
            keySurface = WarmKeySurface,
            keyBorder = WarmKeyBorder,
            functionKeySurface = WarmFunctionKey,
            canvasSurface = WarmCanvasSurface,
            canvasBorder = WarmKeyBorder,
            textPrimary = WarmTextPrimary,
            textSecondary = WarmTextSecondary,
            textMuted = WarmTextMuted,
            accent = WarmAccent,
            onAccent = Color.White,
            actionContainer = WarmActionContainer,
            onActionContainer = WarmOnActionContainer,
            recordingRed = Color(0xFFD93025),
            onRecordingRed = Color.White,
            readyGreen = LightReadyGreen,
            warnAmber = LightWarnAmber
        )

        KeyboardThemePreset.DARK_SLATE -> KeyboardPalette(
            isDark = true,
            showKeyBorders = borders,
            backdrop = DarkBackdrop,
            keySurface = DarkKeySurface,
            keyBorder = DarkKeyBorder,
            functionKeySurface = DarkFunctionKey,
            canvasSurface = DarkCanvasSurface,
            canvasBorder = DarkKeyBorder,
            textPrimary = DarkTextPrimary,
            textSecondary = DarkTextSecondary,
            textMuted = DarkTextMuted,
            accent = DarkSystemBlue,
            onAccent = Color(0xFF062E6F),
            actionContainer = DarkSystemBlueContainer,
            onActionContainer = DarkOnBlueContainer,
            recordingRed = DarkRecordingRed,
            onRecordingRed = Color(0xFF200807),
            readyGreen = DarkReadyGreen,
            warnAmber = DarkWarnAmber
        )

        KeyboardThemePreset.AMOLED_BLACK -> KeyboardPalette(
            isDark = true,
            showKeyBorders = borders,
            backdrop = AmoledBackdrop,
            keySurface = AmoledKeySurface,
            keyBorder = AmoledKeyBorder,
            functionKeySurface = AmoledFunctionKey,
            canvasSurface = AmoledCanvasSurface,
            canvasBorder = AmoledCanvasBorder,
            textPrimary = AmoledTextPrimary,
            textSecondary = AmoledTextSecondary,
            textMuted = AmoledTextMuted,
            accent = AmoledAccent,
            onAccent = AmoledOnAccent,
            actionContainer = AmoledActionContainer,
            onActionContainer = AmoledOnActionContainer,
            recordingRed = DarkRecordingRed,
            onRecordingRed = Color(0xFF200807),
            readyGreen = DarkReadyGreen,
            warnAmber = DarkWarnAmber
        )

        KeyboardThemePreset.MIDNIGHT_BLUE -> KeyboardPalette(
            isDark = true,
            showKeyBorders = borders,
            backdrop = MidnightBackdrop,
            keySurface = MidnightKeySurface,
            keyBorder = MidnightKeyBorder,
            functionKeySurface = MidnightFunctionKey,
            canvasSurface = MidnightCanvasSurface,
            canvasBorder = MidnightKeyBorder,
            textPrimary = MidnightTextPrimary,
            textSecondary = MidnightTextSecondary,
            textMuted = MidnightTextMuted,
            accent = MidnightAccent,
            onAccent = MidnightOnAccent,
            actionContainer = MidnightActionContainer,
            onActionContainer = MidnightOnActionContainer,
            recordingRed = DarkRecordingRed,
            onRecordingRed = Color(0xFF200807),
            readyGreen = DarkReadyGreen,
            warnAmber = DarkWarnAmber
        )

        KeyboardThemePreset.FOREST_DARK -> KeyboardPalette(
            isDark = true,
            showKeyBorders = borders,
            backdrop = ForestBackdrop,
            keySurface = ForestKeySurface,
            keyBorder = ForestKeyBorder,
            functionKeySurface = ForestFunctionKey,
            canvasSurface = ForestCanvasSurface,
            canvasBorder = ForestKeyBorder,
            textPrimary = ForestTextPrimary,
            textSecondary = ForestTextSecondary,
            textMuted = ForestTextMuted,
            accent = ForestAccent,
            onAccent = ForestOnAccent,
            actionContainer = ForestActionContainer,
            onActionContainer = ForestOnActionContainer,
            recordingRed = DarkRecordingRed,
            onRecordingRed = Color(0xFF200807),
            readyGreen = DarkReadyGreen,
            warnAmber = DarkWarnAmber
        )

        KeyboardThemePreset.SOFT_ROSE -> KeyboardPalette(
            isDark = false,
            showKeyBorders = borders,
            backdrop = RoseBackdrop,
            keySurface = RoseKeySurface,
            keyBorder = RoseKeyBorder,
            functionKeySurface = RoseFunctionKey,
            canvasSurface = RoseCanvasSurface,
            canvasBorder = RoseKeyBorder,
            textPrimary = RoseTextPrimary,
            textSecondary = RoseTextSecondary,
            textMuted = RoseTextMuted,
            accent = RoseAccent,
            onAccent = Color.White,
            actionContainer = RoseActionContainer,
            onActionContainer = RoseOnActionContainer,
            recordingRed = Color(0xFFD93025),
            onRecordingRed = Color.White,
            readyGreen = LightReadyGreen,
            warnAmber = LightWarnAmber
        )

        KeyboardThemePreset.CUSTOM -> buildCustomPalette(config)
    }
}

private fun buildSystemAutoPalette(
    isDark: Boolean,
    showBorders: Boolean,
    colorScheme: ColorScheme
): KeyboardPalette {
    return if (isDark) {
        KeyboardPalette(
            isDark = true,
            showKeyBorders = showBorders,
            backdrop = DarkBackdrop,
            keySurface = DarkKeySurface,
            keyBorder = DarkKeyBorder,
            functionKeySurface = DarkFunctionKey,
            canvasSurface = DarkCanvasSurface,
            canvasBorder = DarkKeyBorder,
            textPrimary = DarkTextPrimary,
            textSecondary = DarkTextSecondary,
            textMuted = DarkTextMuted,
            accent = colorScheme.primary,
            onAccent = colorScheme.onPrimary,
            actionContainer = colorScheme.primaryContainer,
            onActionContainer = colorScheme.onPrimaryContainer,
            recordingRed = DarkRecordingRed,
            onRecordingRed = Color(0xFF200807),
            readyGreen = DarkReadyGreen,
            warnAmber = DarkWarnAmber
        )
    } else {
        KeyboardPalette(
            isDark = false,
            showKeyBorders = showBorders,
            backdrop = LightBackdrop,
            keySurface = LightKeySurface,
            keyBorder = LightKeyBorder,
            functionKeySurface = LightFunctionKey,
            canvasSurface = LightCanvasSurface,
            canvasBorder = LightKeyBorder,
            textPrimary = LightTextPrimary,
            textSecondary = LightTextSecondary,
            textMuted = LightTextMuted,
            accent = colorScheme.primary,
            onAccent = colorScheme.onPrimary,
            actionContainer = colorScheme.primaryContainer,
            onActionContainer = colorScheme.onPrimaryContainer,
            recordingRed = LightRecordingRed,
            onRecordingRed = Color.White,
            readyGreen = LightReadyGreen,
            warnAmber = LightWarnAmber
        )
    }
}

private fun buildCustomPalette(config: KeyboardThemeConfig): KeyboardPalette {
    val bgArgb = config.customBackgroundArgb or (0xFF shl 24)
    val keyArgb = config.customKeyArgb or (0xFF shl 24)
    val accentArgb = config.customAccentArgb or (0xFF shl 24)

    val bgIsDark = ThemeContrastEngine.isDarkColor(bgArgb)
    val keyFgArgb = ThemeContrastEngine.bestForegroundArgb(keyArgb)
    val bgFgArgb = ThemeContrastEngine.bestForegroundArgb(bgArgb)
    val accentFgArgb = ThemeContrastEngine.bestForegroundArgb(accentArgb)

    val funcShiftTarget = if (bgIsDark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    val functionKeyArgb = if (ThemeContrastEngine.contrastRatio(bgArgb, keyArgb) >= 1.15) {
        ThemeContrastEngine.blendArgb(bgArgb, keyArgb, 0.55f)
    } else {
        ThemeContrastEngine.blendArgb(keyArgb, funcShiftTarget, 0.14f)
    }
    val functionFgArgb = ThemeContrastEngine.bestForegroundArgb(functionKeyArgb)

    val canvasArgb = ThemeContrastEngine.blendArgb(keyArgb, bgArgb, 0.25f)
    val canvasFgArgb = ThemeContrastEngine.bestForegroundArgb(canvasArgb)

    val borderBase = if (ThemeContrastEngine.isDarkColor(keyArgb)) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    val keyBorderArgb = ThemeContrastEngine.withAlphaArgb(
        ThemeContrastEngine.blendArgb(keyArgb, borderBase, 0.26f),
        0.78f
    )
    val canvasBorderArgb = ThemeContrastEngine.withAlphaArgb(
        ThemeContrastEngine.blendArgb(canvasArgb, borderBase, 0.26f),
        0.78f
    )

    val actionContainerArgb = ThemeContrastEngine.blendArgb(keyArgb, accentArgb, 0.24f)
    val onActionContainerArgb = ThemeContrastEngine.bestForegroundArgb(actionContainerArgb)

    val recordingRedArgb = 0xFFE84A3C.toInt()
    val onRecordingRedArgb = ThemeContrastEngine.bestForegroundArgb(recordingRedArgb)

    return KeyboardPalette(
        isDark = bgIsDark,
        showKeyBorders = config.keyBordersEnabled,
        backdrop = Color(bgArgb),
        keySurface = Color(keyArgb),
        keyBorder = Color(keyBorderArgb),
        functionKeySurface = Color(functionKeyArgb),
        canvasSurface = Color(canvasArgb),
        canvasBorder = Color(canvasBorderArgb),
        textPrimary = Color(keyFgArgb),
        textSecondary = Color(ThemeContrastEngine.withAlphaArgb(keyFgArgb, 0.72f)),
        textMuted = Color(ThemeContrastEngine.withAlphaArgb(keyFgArgb, 0.50f)),
        onFunctionKey = Color(functionFgArgb),
        onCanvas = Color(canvasFgArgb),
        onBackdrop = Color(bgFgArgb),
        accent = Color(accentArgb),
        onAccent = Color(accentFgArgb),
        actionContainer = Color(actionContainerArgb),
        onActionContainer = Color(onActionContainerArgb),
        recordingRed = Color(recordingRedArgb),
        onRecordingRed = Color(onRecordingRedArgb),
        readyGreen = if (bgIsDark) DarkReadyGreen else LightReadyGreen,
        warnAmber = if (bgIsDark) DarkWarnAmber else LightWarnAmber
    )
}

@Composable
fun BikolpoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeConfig: KeyboardThemeConfig = KeyboardThemeConfig(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (darkTheme) FallbackDarkColorScheme else FallbackLightColorScheme
    }

    val keyboardPalette = buildKeyboardPalette(
        config = themeConfig,
        isSystemDark = darkTheme,
        colorScheme = colorScheme
    )

    CompositionLocalProvider(LocalKeyboardPalette provides keyboardPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
