package com.kmnexus.codexmeter.widget

import androidx.compose.runtime.staticCompositionLocalOf
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.theme.WidgetOpacity

/** 小工具玻璃底板用哪一張圖（依「小工具透明度」設定）；深色版圖由系統自動換 -night。 */
fun WidgetOpacity.glassDrawable(): Int = when (this) {
    WidgetOpacity.GLASSY -> R.drawable.widget_glass_glassy
    WidgetOpacity.BALANCED -> R.drawable.widget_glass_xml
    WidgetOpacity.HIGH_CONTRAST -> R.drawable.widget_glass_high
}

/** 在 provideContent 裡提供一次，三種小工具的底板都從這裡拿；沒提供時就是原本的樣子。 */
internal val LocalWidgetGlass = staticCompositionLocalOf { R.drawable.widget_glass_xml }
