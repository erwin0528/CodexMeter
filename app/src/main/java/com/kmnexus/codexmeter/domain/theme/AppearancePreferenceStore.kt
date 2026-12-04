package com.kmnexus.codexmeter.domain.theme

import com.kmnexus.codexmeter.domain.quota.WorkdayMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface AppearancePreferenceStore {
    val themeMode: Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)

    /** 額度貓特效等級；預設實作給測試替身用，正式存檔見 AppearancePreferences。 */
    val catEffects: Flow<CatEffectsLevel> get() = flowOf(CatEffectsLevel.FULL)
    suspend fun setCatEffects(level: CatEffectsLevel) = Unit

    /** 週額度節奏用的上班日模式；預設週一～六。 */
    val workdayMode: Flow<WorkdayMode> get() = flowOf(WorkdayMode.DEFAULT)
    suspend fun setWorkdayMode(mode: WorkdayMode) = Unit

    /** 配色主題；預設空氣玻璃藍。 */
    val colorTheme: Flow<ColorTheme> get() = flowOf(ColorTheme.AIR_GLASS)
    suspend fun setColorTheme(theme: ColorTheme) = Unit

    /** 深色模式改用純黑底（OLED 省電）；預設關。 */
    val oledBlack: Flow<Boolean> get() = flowOf(false)
    suspend fun setOledBlack(enabled: Boolean) = Unit

    /** 桌面小工具底板透明度；預設 BALANCED（原本的樣子）。 */
    val widgetOpacity: Flow<WidgetOpacity> get() = flowOf(WidgetOpacity.BALANCED)
    suspend fun setWidgetOpacity(opacity: WidgetOpacity) = Unit

    /** 貓咪畫風；預設 2D 真貓。 */
    val catStyle: Flow<CatStyle> get() = flowOf(CatStyle.REAL_2D)
    suspend fun setCatStyle(style: CatStyle) = Unit
}
