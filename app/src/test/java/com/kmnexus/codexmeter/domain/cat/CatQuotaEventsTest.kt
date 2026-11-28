package com.kmnexus.codexmeter.domain.cat

import java.time.Instant
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatQuotaEventsTest {
    private val now = Instant.parse("2026-11-28T10:00:00Z")
    private val resetSoon = now.plusSeconds(20 * 60).toEpochMilli()
    private val resetLater = now.plusSeconds(3 * 3600).toEpochMilli()

    @Test
    fun `clutch clear needs same window, near reset, from above 15 to at most 5`() {
        val before = BowlSample("a", 40, resetSoon)
        assertTrue(CatQuotaEvents.isClutchClear(before, BowlSample("a", 3, resetSoon), now))
        // 離重置還很久：不算壓線
        val later = before.copy(resetAtMillis = resetLater)
        assertFalse(CatQuotaEvents.isClutchClear(later, BowlSample("a", 3, resetLater), now))
        // 已經是新的一個週期（重置時間變了）：不算
        assertFalse(CatQuotaEvents.isClutchClear(later, BowlSample("a", 3, resetSoon), now))
        // 本來就快沒了，不是這次清掉的
        assertFalse(CatQuotaEvents.isClutchClear(BowlSample("a", 10, resetSoon), BowlSample("a", 3, resetSoon), now))
        assertFalse(CatQuotaEvents.isClutchClear(null, BowlSample("a", 3, resetSoon), now))
    }

    @Test
    fun `all clear needs at least two bowls all at or under 20`() {
        assertTrue(CatQuotaEvents.isAllClear(listOf(BowlSample("a", 20, null), BowlSample("b", 5, null))))
        assertFalse(CatQuotaEvents.isAllClear(listOf(BowlSample("a", 5, null))))
        assertFalse(CatQuotaEvents.isAllClear(listOf(BowlSample("a", 5, null), BowlSample("b", 21, null))))
    }

    @Test
    fun `weekly used average and keepsake unlocks`() {
        val samples = listOf(BowlSample("a", 50, null, 20), BowlSample("b", 50, null, 60), BowlSample("c", 50, null))
        assertEquals(60, CatQuotaEvents.weeklyUsedAverage(samples))
        assertNull(CatQuotaEvents.weeklyUsedAverage(listOf(BowlSample("a", 50, null))))
        val after = CatQuotaEvents.apply(CatMemory(), clutch = true, allClear = true, weeklyUsed = 60, now = now)
        assertEquals(now.toEpochMilli(), after.events.clutchClearAt)
        assertEquals(setOf(Keepsake.GOLD_RIM, Keepsake.BOX), after.progress.keepsakes)
        assertTrue(after.events.keepsakeUnlocked)
        assertEquals(60, after.events.weeklyUsedAverage)
        // 沒事發生：不動既有的待講事件
        assertEquals(after, CatQuotaEvents.apply(after, clutch = false, allClear = false, weeklyUsed = null, now = now))
    }

    @Test
    fun `seasons follow taiwan months and keepsakes can only be displayed once unlocked`() {
        assertEquals(Season.Spring, Season.of(Month.MARCH))
        assertEquals(Season.Summer, Season.of(Month.AUGUST))
        assertEquals(Season.Autumn, Season.of(Month.NOVEMBER))
        assertEquals(Season.Winter, Season.of(Month.JANUARY))
        val memory = CatMemory()
        assertNull(memory.displayKeepsake(Keepsake.BOX).progress.displayedKeepsake)
        val owned = memory.copy(progress = CatProgress(keepsakes = setOf(Keepsake.BOX)))
        assertEquals(Keepsake.BOX, owned.displayKeepsake(Keepsake.BOX).progress.displayedKeepsake)
    }
}
