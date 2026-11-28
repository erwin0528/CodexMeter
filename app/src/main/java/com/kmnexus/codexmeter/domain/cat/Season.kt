package com.kmnexus.codexmeter.domain.cat

import java.time.Month

/** 台灣的四季，用本機月份判斷（不連網）。陽台背景的淡淡季節點綴、季節閒聊用。 */
enum class Season {
    Spring,
    Summer,
    Autumn,
    Winter,
    ;

    companion object {
        fun of(month: Month): Season = when (month) {
            Month.MARCH, Month.APRIL, Month.MAY -> Spring
            Month.JUNE, Month.JULY, Month.AUGUST -> Summer
            Month.SEPTEMBER, Month.OCTOBER, Month.NOVEMBER -> Autumn
            Month.DECEMBER, Month.JANUARY, Month.FEBRUARY -> Winter
        }
    }
}
