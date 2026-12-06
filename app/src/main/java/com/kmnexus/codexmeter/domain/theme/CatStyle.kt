package com.kmnexus.codexmeter.domain.theme

/**
 * 貓咪畫風。
 * - ROUND：Gemini 規格書的「麻糬圓貓」（預設）。
 * - SLEEK：流線貓，阿蝕用 Gemini 畫的 13 格貓咪套圖。
 * - CHUBBY：胖胖貓，阿蝕用 Gemini 畫的第二套側面貓（六格走路、吃飯、側坐、蜷睡、被摸開心）。
 * - CLASSIC：原本站在陽台上的 Q 版直立貓。
 * 除了 CLASSIC，其他都會在首頁卡片上跑跳趴睡。讀不懂的舊值當成 ROUND；之前試做過的水墨貓（ink）換成流線貓。
 */
enum class CatStyle(val storageValue: String) {
    ROUND("round"),
    SLEEK("sleek"),
    CHUBBY("chubby"),
    CLASSIC("classic"),
    ;

    companion object {
        private const val RETIRED_INK = "ink"

        fun fromStorage(value: String?): CatStyle = when (value) {
            RETIRED_INK -> SLEEK
            else -> entries.firstOrNull { it.storageValue == value } ?: ROUND
        }
    }
}
