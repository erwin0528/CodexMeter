package com.kmnexus.codexmeter.domain.theme

/**
 * 貓咪畫風。ROUND 是 Gemini 規格書的「麻糬圓貓」（預設），會在首頁卡片上跑跳、趴、睡；
 * INK 是水墨貓；CLASSIC 是原本站在陽台上的 Q 版直立貓，喜歡舊樣子的可以切回去。
 * 讀不懂的舊值（例如之前試做過的 real_2d）一律當成 ROUND。
 */
enum class CatStyle(val storageValue: String) {
    ROUND("round"),

    /** 水墨貓：毛筆感的輪廓與淡彩，動作跟麻糬圓貓一樣。 */
    INK("ink"),
    CLASSIC("classic"),
    ;

    companion object {
        fun fromStorage(value: String?): CatStyle = entries.firstOrNull { it.storageValue == value } ?: ROUND
    }
}
