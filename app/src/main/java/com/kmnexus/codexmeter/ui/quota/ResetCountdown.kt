package com.kmnexus.codexmeter.ui.quota

import java.time.Duration
import java.time.Instant

/**
 * 「還要多久重置」拆成卡片好顯示的單位。
 * 只保留兩個最大的單位（天＋小時、小時＋分），卡片才放得下；不到一分鐘算「快重置了」。
 */
sealed interface ResetCountdown {
    data class DaysHours(val days: Long, val hours: Long) : ResetCountdown
    data class HoursMinutes(val hours: Long, val minutes: Long) : ResetCountdown
    data class Minutes(val minutes: Long) : ResetCountdown
    data object Imminent : ResetCountdown

    companion object {
        /** 重置時間已經過了就回 null（資料舊了，等下一次刷新，不顯示負數倒數）。 */
        fun between(now: Instant, resetAt: Instant): ResetCountdown? {
            val left = Duration.between(now, resetAt)
            if (left.isNegative) return null
            val days = left.toDays()
            val hours = left.toHoursPart().toLong()
            val minutes = left.toMinutesPart().toLong()
            return when {
                days > 0 -> DaysHours(days, hours)
                hours > 0 -> HoursMinutes(hours, minutes)
                minutes > 0 -> Minutes(minutes)
                else -> Imminent
            }
        }
    }
}

/**
 * 這個額度週期已經走了多少（0～1），給倒數圓環用。
 * 視窗長度不知道（例如餘額型）就回 null，圓環不畫。
 */
fun windowElapsedFraction(now: Instant, resetAt: Instant, windowSeconds: Int?): Float? {
    if (windowSeconds == null || windowSeconds <= 0) return null
    val leftSeconds = Duration.between(now, resetAt).seconds.coerceIn(0L, windowSeconds.toLong())
    return 1f - leftSeconds.toFloat() / windowSeconds
}
