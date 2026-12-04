package com.kmnexus.codexmeter.domain.theme

/**
 * 貓咪畫風。REAL_2D 是側面四腳走路、會趴會睡會伸懶腰的貓（預設）；
 * CLASSIC 是原本站在陽台上的 Q 版直立貓，喜歡舊樣子的可以切回去。
 */
enum class CatStyle(val storageValue: String) {
    REAL_2D("real_2d"),
    CLASSIC("classic"),
    ;

    companion object {
        fun fromStorage(value: String?): CatStyle = entries.firstOrNull { it.storageValue == value } ?: REAL_2D
    }
}
