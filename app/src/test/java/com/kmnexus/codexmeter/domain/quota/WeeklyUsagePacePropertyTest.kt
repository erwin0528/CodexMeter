package com.kmnexus.codexmeter.domain.quota

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

/** 拿上萬組亂數丟進週節奏預測，檢查輸出永遠是「合理的數字」，不會 NaN、不會超過 0～100%。 */
class WeeklyUsagePacePropertyTest {
    private val zones = listOf("Asia/Taipei", "UTC", "America/Los_Angeles", "Pacific/Kiritimati", "Asia/Kathmandu")
        .map(ZoneId::of)

    @Test
    fun `forecast outputs stay finite and in range for random inputs`() {
        val rnd = Random(20261203)
        repeat(20_000) {
            val now = Instant.ofEpochSecond(1_700_000_000L + rnd.nextLong(0, 100_000_000L))
            val window = when (rnd.nextInt(10)) {
                0 -> rnd.nextLong(-1_000, 1)
                else -> rnd.nextLong(60, 8L * 24 * 3600)
            }
            val resetAt = now.plusSeconds(rnd.nextLong(-3_600, 9L * 24 * 3600))
            val used = rnd.nextInt(-50, 160)
            val days = DayOfWeek.entries.filter { rnd.nextBoolean() }.toSet()
            val zone = zones[rnd.nextInt(zones.size)]
            val f = WeeklyUsagePace.forecast(used, resetAt, window, now, zone, days) ?: return@repeat
            val ctx = "used=$used window=$window now=$now reset=$resetAt zone=$zone days=$days -> $f"
            assertTrue(ctx, f.expectedUsedPercent.isFinite() && f.expectedUsedPercent in 0.0..100.0)
            assertTrue(ctx, f.actualUsedPercent in 0.0..100.0)
            f.projectedLeftoverPercent?.let { assertTrue(ctx, it.isFinite() && it in 0.0..100.0) }
            f.dailyTargetPercent?.let { assertTrue(ctx, it.isFinite() && it >= 0.0 && it <= 100.0) }
            if (f.willLastToReset) assertTrue(ctx, f.runOutAt == null)
            f.runOutAt?.let { assertTrue(ctx, !it.isBefore(now) && !it.isAfter(resetAt)) }
        }
    }
}
