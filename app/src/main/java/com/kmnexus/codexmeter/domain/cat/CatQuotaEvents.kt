package com.kmnexus.codexmeter.domain.cat

import java.time.Duration
import java.time.Instant

/** 一碗（一個帳號主要額度）在某次刷新時的樣子。 */
data class BowlSample(
    val accountId: String,
    val remainingPercent: Int,
    val resetAtMillis: Long?,
    /** 週額度剩幾 %（有的話），週日回顧算「本週用掉多少」用。 */
    val weeklyRemainingPercent: Int? = null,
)

/**
 * 從刷新結果找出值得貓開心的事，全部純本機：
 * - 壓線清光光：重置前 30 分鐘內，從還剩 15% 以上被清到 5% 以下。
 * - 三碗全清：所有帳號（至少兩個）都在 20% 以下。
 * - 本週平均用掉幾 %：週日回顧用。
 */
object CatQuotaEvents {
    private const val CLUTCH_WINDOW_MINUTES = 30L
    val CLUTCH_WINDOW: Duration = Duration.ofMinutes(CLUTCH_WINDOW_MINUTES)
    const val CLUTCH_FROM_ABOVE_PERCENT = 15
    const val CLUTCH_TO_AT_MOST_PERCENT = 5
    const val ALL_CLEAR_AT_MOST_PERCENT = 20
    const val MIN_BOWLS_FOR_ALL_CLEAR = 2
    private const val FULL = 100

    fun isClutchClear(previous: BowlSample?, current: BowlSample, now: Instant): Boolean {
        val reset = current.resetAtMillis?.let(Instant::ofEpochMilli) ?: return false
        val sameWindow = previous != null && previous.resetAtMillis == current.resetAtMillis
        val nearReset = !now.isAfter(reset) && !now.isBefore(reset.minus(CLUTCH_WINDOW))
        return sameWindow && nearReset &&
            requireNotNull(previous).remainingPercent > CLUTCH_FROM_ABOVE_PERCENT &&
            current.remainingPercent <= CLUTCH_TO_AT_MOST_PERCENT
    }

    fun isAllClear(samples: List<BowlSample>): Boolean =
        samples.size >= MIN_BOWLS_FOR_ALL_CLEAR && samples.all { it.remainingPercent <= ALL_CLEAR_AT_MOST_PERCENT }

    fun weeklyUsedAverage(samples: List<BowlSample>): Int? =
        samples.mapNotNull { it.weeklyRemainingPercent }
            .takeIf { it.isNotEmpty() }
            ?.let { remaining -> remaining.sumOf { FULL - it.coerceIn(0, FULL) } / remaining.size }

    /** 把這次刷新發現的事寫進貓的記憶（待開 App 時講），並收下對應的紀念品。 */
    fun apply(memory: CatMemory, clutch: Boolean, allClear: Boolean, weeklyUsed: Int?, now: Instant): CatMemory {
        val nowMillis = now.toEpochMilli()
        val events = memory.events.copy(
            clutchClearAt = if (clutch) nowMillis else memory.events.clutchClearAt,
            allClearAt = if (allClear) nowMillis else memory.events.allClearAt,
            weeklyUsedAverage = weeklyUsed ?: memory.events.weeklyUsedAverage,
        )
        val extra = buildSet {
            if (clutch) add(Keepsake.GOLD_RIM)
            if (allClear) add(Keepsake.BOX)
        }
        val withEvents = memory.copy(events = events).withKeepsakes(extra)
        // 壓線清光一碗：額外給一包小魚乾（陽台小舖用）
        val today = now.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return if (clutch) CatShop.earn(withEvents, CatShop.CLEAR_REWARD, today) else withEvents
    }
}
