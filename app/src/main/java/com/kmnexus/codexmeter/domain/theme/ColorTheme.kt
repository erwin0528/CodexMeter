package com.kmnexus.codexmeter.domain.theme

/**
 * 配色主題。這裡只記「選了哪一套」，實際顏色放在 ui/theme（domain 不碰顏色）。
 * DYNAMIC 跟著桌布取色（Android 12 的 Material You）。
 */
enum class ColorTheme(val storageValue: String) {
    AIR_GLASS("air_glass"),
    DYNAMIC("dynamic"),
    TAROT_GOLD("tarot_gold"),
    ORANGE_CAT("orange_cat"),
    STARRY_CAT("starry_cat"),
    FOREST_MINT("forest_mint"),
    ;

    companion object {
        /** 讀不懂（舊版、檔案壞掉）就回預設的空氣玻璃藍。 */
        fun fromStorage(value: String?): ColorTheme = entries.firstOrNull { it.storageValue == value } ?: AIR_GLASS
    }
}

/** 桌面小工具底板的透明度。BALANCED 就是原本的樣子。 */
enum class WidgetOpacity(val storageValue: String) {
    GLASSY("glassy"),
    BALANCED("balanced"),
    HIGH_CONTRAST("high_contrast"),
    ;

    companion object {
        fun fromStorage(value: String?): WidgetOpacity = entries.firstOrNull { it.storageValue == value } ?: BALANCED
    }
}
