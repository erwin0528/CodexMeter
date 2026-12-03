package com.kmnexus.codexmeter.domain.cat

import java.time.Instant
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 貓頭選擇、刷新事件：用亂數掃過去，檢查幾條不能破的規則。 */
class CatRulesPropertyTest {
    private val now = Instant.parse("2026-12-03T12:00:00Z")

    @Test
    fun `cat head rules hold for random inputs`() {
        val rnd = Random(7)
        repeat(10_000) {
            val accounts = List(rnd.nextInt(0, 4)) { "acc$it" }
            val inputs = CatHeadInputs(
                blackHome = rnd.nextBoolean(),
                widgetFedAt = if (rnd.nextBoolean()) now.toEpochMilli() - rnd.nextLong(0, 3_600_000) else null,
                watchCandidates = accounts.filter { rnd.nextBoolean() }.associateWith { rnd.nextInt(-20, 140) },
                capturedAt = now,
            )
            val focus = accounts.randomOrNull(rnd)
            val percent = if (rnd.nextInt(5) == 0) null else rnd.nextInt(-20, 140)
            val head = CatHeadChooser.choose(inputs, focus, percent, now)
            val fedWindow = CatHeadChooser.FED_SHOWS_FOR.toMillis()
            val fedRecently = inputs.widgetFedAt?.let { now.toEpochMilli() - it <= fedWindow } == true
            if (fedRecently) assertEquals(CatHead(CatHeadMood.Content, fed = true), head)
            // 黑貓不在家就不可能出黑貓頭
            if (!inputs.blackHome) assertFalse(head?.black == true)
            // 黑貓只盯「不是你正在看的」那碗
            if (head?.black == true) assertTrue(inputs.watchCandidates.keys.any { it != focus })
        }
    }

    @Test
    fun `quota event rules hold for random samples`() {
        val rnd = Random(11)
        repeat(10_000) {
            val reset = now.plusSeconds(rnd.nextLong(-600, 7_200)).toEpochMilli()
            val prev = BowlSample("a", rnd.nextInt(-10, 120), if (rnd.nextInt(4) == 0) reset + 1 else reset)
            val cur = BowlSample("a", rnd.nextInt(-10, 120), reset, weeklyRemainingPercent = rnd.nextInt(-30, 150))
            if (CatQuotaEvents.isClutchClear(prev, cur, now)) {
                assertEquals(prev.resetAtMillis, cur.resetAtMillis)
                assertTrue(prev.remainingPercent > cur.remainingPercent)
                assertFalse(now.isAfter(Instant.ofEpochMilli(reset)))
            }
            assertFalse(CatQuotaEvents.isClutchClear(null, cur, now))
            val samples = List(rnd.nextInt(0, 5)) {
                BowlSample("x$it", rnd.nextInt(-10, 120), null, rnd.nextInt(-30, 150))
            }
            if (samples.size < CatQuotaEvents.MIN_BOWLS_FOR_ALL_CLEAR) assertFalse(CatQuotaEvents.isAllClear(samples))
            CatQuotaEvents.weeklyUsedAverage(samples)?.let { assertTrue(it in 0..100) }
        }
    }
}
