package com.kmnexus.codexmeter.domain.theme

/**
 * 貓咪畫風。
 * - ROUND：Gemini 規格書的「麻糬圓貓」（預設）。
 * - CHUBBY：胖胖貓，阿蝕用 Gemini 畫的第二套側面貓（走路、吃飯、側坐、蜷睡、被摸開心），跳躍、趴、理毛由 Muse 補畫。
 * - MAINE_COON：緬因貓，Muse 畫的長毛虎斑，八格走路。
 * - CLASSIC：原本站在陽台上的 Q 版直立貓。
 * 除了 CLASSIC，其他都會在首頁卡片上跑跳趴睡。讀不懂的舊值當成 ROUND，
 * 所以選過水墨貓（ink）、流線貓（sleek，2026-12-22 阿蝕決定刪掉）的手機，更新後會回到麻糬圓貓。
 */
enum class CatStyle(val storageValue: String) {
    ROUND("round"),
    CHUBBY("chubby"),
    MAINE_COON("maine_coon"),
    CLASSIC("classic"),
    ;

    companion object {
        fun fromStorage(value: String?): CatStyle = entries.firstOrNull { it.storageValue == value } ?: ROUND
    }
}
