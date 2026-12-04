package com.kmnexus.codexmeter.domain.quota

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotaAnalyticsTest {
    private val now = Instant.parse("2026-12-03T06:00:00Z")
    private val shortReset = now.plusSeconds(2 * 3600)
    private val weeklyReset = now.plusSeconds(3 * 86_400)

    @Test
    fun `weekly exhausted zeroes the short window and points to the weekly reset`() {
        val result = EffectiveQuota.resolve(80, shortReset, 0, weeklyReset)
        assertEquals(0, result.remainingPercent)
        assertEquals(weeklyReset, result.resetAt)
        assertTrue(result.weeklyExhausted && result.cappedByWeekly)
        val normal = EffectiveQuota.resolve(80, shortReset, 30, weeklyReset)
        assertEquals(30, normal.remainingPercent)
        assertEquals(shortReset, normal.resetAt)
        assertFalse(normal.weeklyExhausted)
    }

    @Test
    fun `effective quota never exceeds either window for any input`() {
        val random = Random(1203)
        repeat(1_000) {
            val short = if (random.nextInt(10) == 0) null else random.nextInt(-50, 160)
            val weekly = if (random.nextInt(10) == 0) null else random.nextInt(-50, 160)
            val result = EffectiveQuota.resolve(short, shortReset, weekly, weeklyReset)
            result.remainingPercent?.let { remaining ->
                assertTrue(remaining in 0..100)
                short?.let { assertTrue(remaining <= it.coerceIn(0, 100)) }
            }
            if (weekly != null && weekly <= 0 && short != null) assertEquals(0, result.remainingPercent)
        }
    }

    @Test
    fun `burn rate verdicts`() {
        fun samples(vararg pairs: Pair<Long, Int>) = pairs.map { (minutesAgo, remaining) ->
            now.minusSeconds(minutesAgo * 60) to remaining
        }
        // 1 小時用 10%，還剩 2 小時、剩 80% → 重置時剩 60%，會浪費
        val waste = BurnRate.forecast(samples(60L to 90, 0L to 80), 80, shortReset, now)
        assertEquals(BurnRate.Verdict.WillWaste, waste.verdict)
        assertEquals(60, waste.projectedAtReset)
        // 1 小時用 40%：剩 80% 只撐 2 小時 → 剛好
        fun verdict(samples: List<Pair<Instant, Int>>, remaining: Int = 80) =
            BurnRate.forecast(samples, remaining, shortReset, now).verdict
        assertEquals(BurnRate.Verdict.OnTrack, verdict(samples(60L to 120, 0L to 80)))
        // 1 小時用 80%：1 小時就見底，太快
        assertEquals(BurnRate.Verdict.TooFast, verdict(samples(60L to 160, 0L to 80)))
        assertEquals(BurnRate.Verdict.Idle, verdict(samples(60L to 80, 0L to 80)))
        // 紀錄太短、只有一筆、已經用光、剩餘反而變多（剛重置）都不算
        assertEquals(BurnRate.Verdict.NotEnoughData, verdict(samples(5L to 90, 0L to 80)))
        assertEquals(BurnRate.Verdict.NotEnoughData, verdict(samples(0L to 80)))
        assertEquals(BurnRate.Verdict.NotEnoughData, verdict(samples(60L to 90, 0L to 0), remaining = 0))
        assertEquals(BurnRate.Verdict.NotEnoughData, verdict(samples(60L to 10, 0L to 95), remaining = 95))
    }

    @Test
    fun `burn rate output stays sane for random inputs`() {
        val random = Random(42)
        repeat(1_000) {
            val samples = List(random.nextInt(0, 6)) {
                now.minusSeconds(random.nextLong(0, 5 * 3600)) to random.nextInt(-20, 140)
            }
            val reset = now.plusSeconds(random.nextLong(-3600, 5 * 3600))
            val forecast = BurnRate.forecast(samples, random.nextInt(-20, 140), reset, now)
            forecast.percentPerHour?.let { assertTrue(it.isFinite() && it >= 0) }
            forecast.projectedAtReset?.let { assertTrue(it in 0..140) }
        }
    }

    @Test
    fun `pools average fresh accounts per provider`() {
        val pools = ProviderPools.aggregate(
            listOf(
                ProviderPools.Input("gemini", 90, stale = false),
                ProviderPools.Input("gemini", 30, stale = false),
                ProviderPools.Input("gemini", 0, stale = true),
                ProviderPools.Input("claude", 40, stale = false),
                ProviderPools.Input("claude", null, stale = false),
            ),
        )
        assertEquals(ProviderPools.Pool("gemini", 3, 60, 2), pools.first { it.providerKey == "gemini" })
        assertEquals(ProviderPools.Pool("claude", 1, 40, 1), pools.first { it.providerKey == "claude" })
    }

    @Test
    fun `heatmap counts only drops and marks cleared bowls`() {
        val zone = ZoneId.of("Asia/Taipei")
        val today = LocalDate.of(2026, 12, 3)
        val day = today.atStartOfDay(zone).toInstant()
        val bowl = listOf(
            day.plusSeconds(3600) to 100,
            day.plusSeconds(7200) to 60,
            day.plusSeconds(9000) to 3,
            day.plusSeconds(20_000) to 100, // 重置回升不算用掉
        )
        val cells = UsageHeatmap.build(listOf(bowl), today, zone)
        // 每欄是完整的一週（從週一開始），最後一格是今天
        assertEquals(java.time.DayOfWeek.MONDAY, cells.first().date.dayOfWeek)
        assertEquals(today, cells.last().date)
        assertTrue(cells.size in (UsageHeatmap.WEEKS - 1) * 7 + 1..UsageHeatmap.WEEKS * 7)
        val last = cells.last()
        assertEquals(today, last.date)
        assertEquals(97, last.usedPercent)
        assertEquals(1, last.clearedBowls)
        assertTrue(cells.dropLast(1).all { it.usedPercent == 0 })
        assertNull(cells.firstOrNull { it.usedPercent > 100 })
    }
}
