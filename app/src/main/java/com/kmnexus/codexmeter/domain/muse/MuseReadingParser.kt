package com.kmnexus.codexmeter.domain.muse

import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * 把一行 `MQ1|53|2026-12-25T19:56+08:00|2026-12-22T09:00+08:00` 或手動輸入的三個欄位變成 [MuseReading]。
 * 四格依序是格式版本、已用百分比、重置時間、查詢時間。一項不對就整筆不收，不猜。
 */
object MuseReadingParser {
    private const val SUPPORTED_VERSION = "1"

    /** MQ0 專門給測試和舉例用，看到就略過，範例才不會變成真資料。 */
    private const val TEST_VERSION = "0"
    private const val MAX_PERCENT = 100
    private const val MAX_RESET_DAYS = 8L
    private const val CLOCK_TOLERANCE_MINUTES = 5L

    /** 分享整段對話時可能很長，那行通常在最後面，只看尾巴就夠。 */
    private const val MAX_TEXT_LENGTH = 20_000

    private val LINE = Regex("""MQ(\d+)\s*[|｜]\s*(\d+)\s*%?\s*[|｜]\s*([0-9T:+\-.Z]+)\s*[|｜]\s*([0-9T:+\-.Z]+)""")
    private val MONTH_DAY = Regex("""(\d{1,2})[/\-.月](\d{1,2})日?""")
    private val HOUR_MINUTE = Regex("""(\d{1,2})[:：](\d{2})""")

    /** 分享進來的文字可以夾著別的話；有好幾行時用最後一行。 */
    fun parseShared(text: String, now: Instant): MuseParseResult {
        val lines = LINE.findAll(text.takeLast(MAX_TEXT_LENGTH)).toList()
        val line = lines.lastOrNull { it.groupValues[1] == SUPPORTED_VERSION }
        if (line == null) {
            val reason = when {
                lines.isEmpty() -> MuseRejection.NoReadingLine
                lines.any { it.groupValues[1] == TEST_VERSION } -> MuseRejection.TestLine
                else -> MuseRejection.UnsupportedVersion
            }
            return MuseParseResult.Rejected(reason)
        }
        val (percent, resetAt, checkedAt) = line.groupValues.drop(2)
        return validate(
            usedPercent = percent.toIntOrNull(),
            resetAt = parseTime(resetAt),
            checkedAt = parseTime(checkedAt),
            now = now,
            source = MuseReadingSource.Shared,
        )
    }

    /** 手動輸入：[date] 是「12/25」、[time] 是「19:56」，用手機的時區。沒寫年份，取接下來最近的那一天。 */
    fun parseManual(percent: String, date: String, time: String, now: Instant, zone: ZoneId): MuseParseResult =
        validate(
            usedPercent = percent.trim().removeSuffix("%").trim().toIntOrNull(),
            resetAt = parseLocal(date.trim(), time.trim(), now, zone),
            checkedAt = now,
            now = now,
            source = MuseReadingSource.Manual,
        )

    private fun validate(
        usedPercent: Int?,
        resetAt: Instant?,
        checkedAt: Instant?,
        now: Instant,
        source: MuseReadingSource,
    ): MuseParseResult {
        val reason = when {
            usedPercent == null || usedPercent !in 0..MAX_PERCENT -> MuseRejection.InvalidPercent
            resetAt == null || checkedAt == null || !resetAt.isAfter(checkedAt) -> MuseRejection.InvalidTime
            checkedAt.isAfter(now.plus(Duration.ofMinutes(CLOCK_TOLERANCE_MINUTES))) -> MuseRejection.CheckedInFuture
            Duration.between(checkedAt, resetAt) > Duration.ofDays(MAX_RESET_DAYS) -> MuseRejection.ResetTooFar
            !resetAt.isAfter(now) -> MuseRejection.AlreadyReset
            else -> return MuseParseResult.Accepted(MuseReading(usedPercent, resetAt, checkedAt, source))
        }
        return MuseParseResult.Rejected(reason)
    }

    private fun parseTime(raw: String): Instant? =
        try {
            OffsetDateTime.parse(raw).toInstant()
        } catch (_: DateTimeException) {
            null
        }

    private fun parseLocal(date: String, time: String, now: Instant, zone: ZoneId): Instant? {
        val monthDay = MONTH_DAY.matchEntire(date)
        val hourMinute = HOUR_MINUTE.matchEntire(time)
        if (monthDay == null || hourMinute == null) return null
        return try {
            val (month, day) = monthDay.destructured
            val (hour, minute) = hourMinute.destructured
            val year = now.atZone(zone).year
            // 12 月底填 1 月初是跨年，今年的那天早就過了
            listOf(year, year + 1)
                .map {
                    LocalDate.of(it, month.toInt(), day.toInt())
                        .atTime(LocalTime.of(hour.toInt(), minute.toInt())).atZone(zone).toInstant()
                }
                .let { days -> days.firstOrNull { it.isAfter(now) } ?: days.first() }
        } catch (_: DateTimeException) {
            null
        }
    }
}
