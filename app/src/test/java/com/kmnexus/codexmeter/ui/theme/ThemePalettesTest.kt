package com.kmnexus.codexmeter.ui.theme

import androidx.compose.ui.graphics.Color
import com.kmnexus.codexmeter.domain.theme.ColorTheme
import com.kmnexus.codexmeter.domain.theme.WidgetOpacity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ThemePalettesTest {
    @Test
    fun `air glass is exactly the original palette`() {
        assertEquals(LightCodexMeterColors, codexMeterPalette(ColorTheme.AIR_GLASS, dark = false, oledBlack = false))
        assertEquals(DarkCodexMeterColors, codexMeterPalette(ColorTheme.AIR_GLASS, dark = true, oledBlack = false))
    }

    @Test
    fun `themes never change the meaning colors`() {
        val bools = listOf(false, true)
        val combos = ColorTheme.entries.flatMap { t -> bools.flatMap { d -> bools.map { o -> t to d to o } } }
        combos.forEach { (themeDark, oled) ->
            val (theme, dark) = themeDark
            val base = if (dark) DarkCodexMeterColors else LightCodexMeterColors
            val p = codexMeterPalette(theme, dark, oled)
            assertEquals(base.success, p.success)
            assertEquals(base.warning, p.warning)
            assertEquals(base.danger, p.danger)
            assertEquals(base.primary, p.primary)
            assertEquals(dark, p.isDark)
        }
    }

    @Test
    fun `fixed themes really change the accent`() {
        listOf(ColorTheme.TAROT_GOLD, ColorTheme.ORANGE_CAT, ColorTheme.STARRY_CAT, ColorTheme.FOREST_MINT).forEach {
            assertNotEquals(LightCodexMeterColors.accent, codexMeterPalette(it, dark = false, oledBlack = false).accent)
        }
    }

    @Test
    fun `dynamic without a system scheme falls back to air glass`() {
        assertEquals(LightCodexMeterColors, codexMeterPalette(ColorTheme.DYNAMIC, dark = false, oledBlack = false))
    }

    @Test
    fun `oled black only applies in dark mode`() {
        assertEquals(LightCodexMeterColors, codexMeterPalette(ColorTheme.AIR_GLASS, dark = false, oledBlack = true))
        assertEquals(Color.Black, codexMeterPalette(ColorTheme.AIR_GLASS, dark = true, oledBlack = true).neutral)
    }

    @Test
    fun `stored values round trip and garbage falls back`() {
        ColorTheme.entries.forEach { assertEquals(it, ColorTheme.fromStorage(it.storageValue)) }
        WidgetOpacity.entries.forEach { assertEquals(it, WidgetOpacity.fromStorage(it.storageValue)) }
        assertEquals(ColorTheme.AIR_GLASS, ColorTheme.fromStorage("neon"))
        assertEquals(WidgetOpacity.BALANCED, WidgetOpacity.fromStorage(null))
    }
}
