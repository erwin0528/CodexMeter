package com.kmnexus.codexmeter.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.theme.CatStyle
import com.kmnexus.codexmeter.domain.theme.ColorTheme
import com.kmnexus.codexmeter.domain.theme.WidgetOpacity
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import com.kmnexus.codexmeter.ui.theme.codexMeterPalette

/** 配色主題（六個色票）、深色純黑開關、貓咪畫風、小工具底板透明度。 */
@Suppress("FunctionNaming", "LongMethod") // Compose 元件；三個外觀設定放同一張卡比較好對照
@Composable
internal fun ColorThemeCard(style: SettingsColorStyle, onChanged: (SettingsColorStyle) -> Unit) {
    SettingsSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md)) {
            Text(
                text = stringResource(R.string.settings_color_theme_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                ColorTheme.entries.forEach { theme ->
                    ThemeSwatch(
                        theme = theme,
                        selected = style.colorTheme == theme,
                        onSelect = { onChanged(style.copy(colorTheme = theme)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_oled_black_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.settings_oled_black_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = style.oledBlack, onCheckedChange = { onChanged(style.copy(oledBlack = it)) })
            }
            Text(
                text = stringResource(R.string.settings_cat_style_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            SegmentedChoice(
                options = listOf(
                    CatStyle.ROUND to R.string.settings_cat_style_real,
                    CatStyle.CHUBBY to R.string.settings_cat_style_chubby,
                    CatStyle.MAINE_COON to R.string.settings_cat_style_maine_coon,
                    CatStyle.CLASSIC to R.string.settings_cat_style_classic,
                ),
                selected = style.catStyle,
                onSelected = { onChanged(style.copy(catStyle = it)) },
            )
            Text(
                text = stringResource(R.string.settings_widget_opacity_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            SegmentedChoice(
                options = listOf(
                    WidgetOpacity.GLASSY to R.string.settings_widget_opacity_glassy,
                    WidgetOpacity.BALANCED to R.string.settings_widget_opacity_balanced,
                    WidgetOpacity.HIGH_CONTRAST to R.string.settings_widget_opacity_high,
                ),
                selected = style.widgetOpacity,
                onSelected = { onChanged(style.copy(widgetOpacity = it)) },
            )
        }
    }
}

/** 一個色票：圓形色塊＋名字，名字固定兩行高，字長字短都不會讓整排跳動。 */
@Suppress("FunctionNaming") // Compose 元件
@Composable
private fun ThemeSwatch(theme: ColorTheme, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CodexMeterTheme.colors
    val context = LocalContext.current
    val dynamic = if (theme == ColorTheme.DYNAMIC) {
        if (colors.isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }
    val palette = codexMeterPalette(theme, colors.isDark, oledBlack = false, dynamicScheme = dynamic)
    Column(
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(SWATCH)
                .border(if (selected) 2.dp else 0.dp, if (selected) colors.primary else colors.border, CircleShape)
                .padding(if (selected) 3.dp else 0.dp)
                .background(Brush.linearGradient(listOf(palette.accent, palette.glassTintCyan)), CircleShape),
        )
        Text(
            text = stringResource(theme.labelRes()),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.primary else colors.secondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.heightIn(min = LABEL_HEIGHT).fillMaxWidth(),
        )
    }
}

private fun ColorTheme.labelRes(): Int = when (this) {
    ColorTheme.AIR_GLASS -> R.string.settings_color_theme_air_glass
    ColorTheme.DYNAMIC -> R.string.settings_color_theme_dynamic
    ColorTheme.TAROT_GOLD -> R.string.settings_color_theme_tarot_gold
    ColorTheme.ORANGE_CAT -> R.string.settings_color_theme_orange_cat
    ColorTheme.STARRY_CAT -> R.string.settings_color_theme_starry_cat
    ColorTheme.FOREST_MINT -> R.string.settings_color_theme_forest_mint
}

private val SWATCH = 32.dp
private val LABEL_HEIGHT = 32.dp
