package com.kmnexus.codexmeter.domain.quota

import java.time.DayOfWeek

/**
 * 週額度節奏要算哪幾天：工地週休一日是週一～六（預設），連假或加班可以切換。
 * 全週 7 天就退回「整週平均」算法（見 WeeklyUsagePace）。
 */
enum class WorkdayMode(val storageValue: String, val activeDays: Set<DayOfWeek>) {
    MON_FRI("mon_fri", DayOfWeek.entries.toSet() - DayOfWeek.SATURDAY - DayOfWeek.SUNDAY),
    MON_SAT("mon_sat", DayOfWeek.entries.toSet() - DayOfWeek.SUNDAY),
    ALL_WEEK("all_week", DayOfWeek.entries.toSet()),
    ;

    companion object {
        val DEFAULT = MON_SAT

        fun fromStorage(value: String?): WorkdayMode = entries.firstOrNull { it.storageValue == value } ?: DEFAULT
    }
}
