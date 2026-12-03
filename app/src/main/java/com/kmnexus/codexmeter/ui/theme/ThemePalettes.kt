// 色票檔就是一堆色碼；每個都取成常數只會變成 GOLD_1、GOLD_2，反而看不出是哪一套
@file:Suppress("MagicNumber")

package com.kmnexus.codexmeter.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.kmnexus.codexmeter.domain.theme.ColorTheme

/**
 * 每套主題只換「重點色」那幾個（按鈕、選取框、玻璃的染色）。
 * 文字、底色、成功／警告／危險色都沿用原本的淺色／深色盤：那些是看資料用的，換主題不能讓紅綠燈變意思。
 */
private data class ThemeTint(
    val accent: Color,
    val accentSoft: Color,
    val glassBase: Color,
    val glassStrokeCool: Color,
    val glassTintBlue: Color,
    val glassTintCyan: Color,
    val glassTintViolet: Color,
)

private fun CodexMeterColorPalette.tinted(t: ThemeTint) = copy(
    accent = t.accent,
    accentSoft = t.accentSoft,
    glassBase = t.glassBase,
    glassStrokeCool = t.glassStrokeCool,
    glassTintBlue = t.glassTintBlue,
    glassTintCyan = t.glassTintCyan,
    glassTintViolet = t.glassTintViolet,
)

/** 塔羅金：沉穩的金色，配一點牌背紫。 */
private val TarotLight = ThemeTint(
    accent = Color(0xFFB07A12),
    accentSoft = Color(0xFFFFF7E6),
    glassBase = Color(0xFFFFF6E5),
    glassStrokeCool = Color(0xFFE9D3A0),
    glassTintBlue = Color(0xFFE8C26A),
    glassTintCyan = Color(0xFFF3DFA2),
    glassTintViolet = Color(0xFF9C7BD6),
)
private val TarotDark = ThemeTint(
    accent = Color(0xFFE3B341),
    accentSoft = Color(0xFF3A2C0E),
    glassBase = Color(0xFF2A2416),
    glassStrokeCool = Color(0xFF5C4A22),
    glassTintBlue = Color(0xFFE8C26A),
    glassTintCyan = Color(0xFFF3DFA2),
    glassTintViolet = Color(0xFF9C7BD6),
)

/** 暖橘貓：橘貓的毛色。 */
private val OrangeLight = ThemeTint(
    accent = Color(0xFFE0701A),
    accentSoft = Color(0xFFFFF1E6),
    glassBase = Color(0xFFFFF0E3),
    glassStrokeCool = Color(0xFFFFD1B0),
    glassTintBlue = Color(0xFFFFB27A),
    glassTintCyan = Color(0xFFFFD9A8),
    glassTintViolet = Color(0xFFFF8F70),
)
private val OrangeDark = ThemeTint(
    accent = Color(0xFFFF9A4D),
    accentSoft = Color(0xFF3D2412),
    glassBase = Color(0xFF2E2118),
    glassStrokeCool = Color(0xFF6A4026),
    glassTintBlue = Color(0xFFFFB27A),
    glassTintCyan = Color(0xFFFFD9A8),
    glassTintViolet = Color(0xFFFF8F70),
)

/** 星夜黑貓：靛藍夜空＋一點紫。 */
private val StarryLight = ThemeTint(
    accent = Color(0xFF4B4FD1),
    accentSoft = Color(0xFFF0F0FF),
    glassBase = Color(0xFFECEEFF),
    glassStrokeCool = Color(0xFFC7CBFF),
    glassTintBlue = Color(0xFF7C83FF),
    glassTintCyan = Color(0xFFB9C2FF),
    glassTintViolet = Color(0xFFC08CFF),
)
private val StarryDark = ThemeTint(
    accent = Color(0xFF8E93FF),
    accentSoft = Color(0xFF1E2050),
    glassBase = Color(0xFF1A1C38),
    glassStrokeCool = Color(0xFF3D4280),
    glassTintBlue = Color(0xFF7C83FF),
    glassTintCyan = Color(0xFFB9C2FF),
    glassTintViolet = Color(0xFFC08CFF),
)

/** 森林薄荷：綠，但比「成功」的綠偏藍，免得跟額度充足的顏色搞混。 */
private val MintLight = ThemeTint(
    accent = Color(0xFF14866D),
    accentSoft = Color(0xFFE9F8F3),
    glassBase = Color(0xFFE6F7F0),
    glassStrokeCool = Color(0xFFAEE3CF),
    glassTintBlue = Color(0xFF5ED3B0),
    glassTintCyan = Color(0xFFA8F0D8),
    glassTintViolet = Color(0xFF8FCB7A),
)
private val MintDark = ThemeTint(
    accent = Color(0xFF4FD1AE),
    accentSoft = Color(0xFF113027),
    glassBase = Color(0xFF15281F),
    glassStrokeCool = Color(0xFF2F5A49),
    glassTintBlue = Color(0xFF5ED3B0),
    glassTintCyan = Color(0xFFA8F0D8),
    glassTintViolet = Color(0xFF8FCB7A),
)

private fun Pair<ThemeTint, ThemeTint>.pick(dark: Boolean) = if (dark) second else first

/** 固定配色的主題：淺色版 to 深色版。空氣玻璃（原本的配色）不在這裡。 */
private val fixedTints: Map<ColorTheme, Pair<ThemeTint, ThemeTint>> = mapOf(
    ColorTheme.TAROT_GOLD to (TarotLight to TarotDark),
    ColorTheme.ORANGE_CAT to (OrangeLight to OrangeDark),
    ColorTheme.STARRY_CAT to (StarryLight to StarryDark),
    ColorTheme.FOREST_MINT to (MintLight to MintDark),
)

/** 桌布取色：拿系統 Material You 的色盤當重點色。 */
private fun dynamicTint(scheme: ColorScheme) = ThemeTint(
    accent = scheme.primary,
    accentSoft = scheme.primaryContainer,
    glassBase = scheme.surfaceContainerHigh,
    glassStrokeCool = scheme.outlineVariant,
    glassTintBlue = scheme.primary,
    glassTintCyan = scheme.tertiary,
    glassTintViolet = scheme.secondary,
)

/** OLED 純黑：深色模式的底改成真黑，卡片只比黑亮一點點，省電又不會糊成一片。 */
private fun CodexMeterColorPalette.oled() = copy(
    neutral = Color(0xFF000000),
    neutralAlt = Color(0xFF0B0B0D),
    surface = Color(0xFF101012),
    surfaceSoft = Color(0xFF000000),
    glassBase = Color(0xFF0A0A0C),
)

/**
 * 依設定組出最後的色盤。
 * @param dynamicScheme 只有選「桌布取色」時才需要；拿不到（例如預覽）就退回空氣玻璃藍。
 * @param oledBlack 只在深色模式生效。
 */
fun codexMeterPalette(
    theme: ColorTheme,
    dark: Boolean,
    oledBlack: Boolean,
    dynamicScheme: ColorScheme? = null,
): CodexMeterColorPalette {
    val base = if (dark) DarkCodexMeterColors else LightCodexMeterColors
    val tint = if (theme == ColorTheme.DYNAMIC) dynamicScheme?.let(::dynamicTint) else fixedTints[theme]?.pick(dark)
    val tinted = tint?.let(base::tinted) ?: base
    return if (dark && oledBlack) tinted.oled() else tinted
}
