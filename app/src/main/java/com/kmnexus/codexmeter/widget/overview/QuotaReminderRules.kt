package com.kmnexus.codexmeter.widget.overview

import com.kmnexus.codexmeter.widget.WidgetQuotaStatus
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

/** 週額度快作廢的三段提醒：越後面越急，門檻也越低。順序就是急迫程度，不要調換。 */
enum class WeeklyWasteStage(private val withinHours: Long, val minRemainingPercent: Int) {
    TwoDays(withinHours = 48, minRemainingPercent = 30),
    OneDay(withinHours = 24, minRemainingPercent = 20),
    LastHours(withinHours = 6, minRemainingPercent = 10),
    ;

    /** 離重置多久以內算這一段。 */
    val within: Duration get() = Duration.ofHours(withinHours)
}

/** 某個帳號在某一輪週額度裡，最後一次提醒到哪一段。 */
data class WeeklyWasteMark(val resetAtEpochMillis: Long, val stage: WeeklyWasteStage)

/**
 * 額度提醒的判斷（純計算）：週額度快重置還剩很多、用光之後又能用了。
 * 只看官方剛回的數字，抓失敗或過期的資料一律不判斷。百分比都是「剩餘」。
 */
object QuotaReminderRules {
    /** 能用的額度低於這個就當作還不能用：不叫你衝，也不說「回來了」（避免 0% 和 1% 之間來回跳）。 */
    const val USABLE_FROM_PERCENT = 10

    /** 官方每次回的重置時間可能差幾秒，差在這之內都算同一輪。 */
    private val SAME_CYCLE: Duration = Duration.ofHours(1)
    private const val DAYS_PER_WEEK = 7L
    private val WEEK_SECONDS = Duration.ofDays(DAYS_PER_WEEK).seconds

    fun weeklyField(row: OverviewRow): OverviewField? =
        listOfNotNull(row.main, row.secondary)
            .firstOrNull { !it.isBalance && it.limitWindowSeconds?.toLong() == WEEK_SECONDS }

    /**
     * 現在該不該提醒週額度快作廢；不該就回 null。
     * 只回最急的那一段，前面錯過的不補；同一輪每段最多一次。
     * 5 小時額度見底時先不吵（這時想用也用不了），等它回來那次刷新再提醒。
     */
    fun weeklyWasteStage(row: OverviewRow, last: WeeklyWasteMark?, now: Instant): WeeklyWasteStage? {
        val weekly = weeklyField(row)
        val remaining = weekly?.percent
        val resetAt = weekly?.resetAtEpochMillis
        val usable = usablePercent(row) ?: 0
        if (remaining == null || resetAt == null || usable < USABLE_FROM_PERCENT) return null

        val untilReset = Duration.between(now, Instant.ofEpochMilli(resetAt))
        val alreadyReminded = last?.takeIf { isSameCycle(it.resetAtEpochMillis, resetAt) }?.stage
        return WeeklyWasteStage.entries
            .lastOrNull { untilReset <= it.within }
            ?.takeIf { !untilReset.isNegative && remaining >= it.minRemainingPercent }
            ?.takeIf { alreadyReminded == null || it > alreadyReminded }
    }

    /**
     * 現在實際能用多少 %：短額度和週額度取小的，週額度用光時短額度再滿也沒用。
     * 資料不是剛成功抓到的、或是餘額型帳號，就回 null（不知道）。
     */
    fun usablePercent(row: OverviewRow): Int? {
        val main = row.main?.takeIf { row.status == WidgetQuotaStatus.Fresh && !it.isBalance }?.percent
        val weekly = weeklyField(row)?.percent
        return if (main == null || weekly == null) main else minOf(main, weekly)
    }

    private fun isSameCycle(a: Long, b: Long): Boolean = abs(a - b) < SAME_CYCLE.toMillis()
}
