package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.CatPendingEvents
import com.kmnexus.codexmeter.domain.cat.Keepsake
import com.kmnexus.codexmeter.domain.cat.groomed
import com.kmnexus.codexmeter.domain.cat.playedWithBlackAt
import com.kmnexus.codexmeter.domain.cat.visitedAt
import java.time.Instant
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatOpeningTest {
    private val now = Instant.parse("2026-11-28T07:00:00Z")
    private val saturday = LocalDateTime.of(2026, 11, 28, 15, 0)
    private val sunday = LocalDateTime.of(2026, 11, 29, 15, 0)

    private fun context(local: LocalDateTime = saturday, stale: Boolean = false, rateLimited: Boolean = false) =
        CatOpeningContext(now, local, stale, rateLimited)

    @Test
    fun `clutch clear beats everything and is consumed`() {
        val memory = CatMemory(
            events = CatPendingEvents(clutchClearAt = now.toEpochMilli() - 60_000, widgetFedUnthanked = true),
        )
        val plan = CatOpening.plan(memory, context(stale = true))!!
        assertEquals(R.string.home_cat_clutch_clear_1, plan.lines.single().second.resId)
        val after = plan.consume(memory)
        assertNull(after.events.clutchClearAt)
        // 下一次開：輪到桌面偷餵道謝
        val next = CatOpening.plan(after, context())!!
        assertEquals(R.string.home_cat_widget_fed_ginger, next.lines.first().second.resId)
    }

    @Test
    fun `expired highlights are skipped silently`() {
        val old = now.toEpochMilli() - 3 * 3_600_000L
        val memory = CatMemory(events = CatPendingEvents(clutchClearAt = old))
        assertNull(CatOpening.plan(memory, context()))
    }

    @Test
    fun `black cat relays the highlight when home`() {
        val memory = CatMemory(events = CatPendingEvents(clutchClearAt = now.toEpochMilli())).adoptedBlack("墨點")
        val plan = CatOpening.plan(memory, context())!!
        assertEquals(listOf(StageCat.Ginger, StageCat.Black), plan.lines.map { it.first })
    }

    @Test
    fun `stale and rate limit lines, rate limit first`() {
        fun first(ctx: CatOpeningContext) = CatOpening.plan(CatMemory(), ctx)!!.lines[0].second.resId
        assertEquals(R.string.home_cat_rate_limit, first(context(stale = true, rateLimited = true)))
        assertEquals(R.string.home_cat_stale_ginger, first(context(stale = true)))
    }

    @Test
    fun `sunday recap only once per sunday, praise or rest`() {
        val busy = CatMemory(events = CatPendingEvents(weeklyUsedAverage = 20))
        val plan = CatOpening.plan(busy, context(local = sunday))!!
        assertEquals(R.string.home_cat_sunday_chill, plan.lines[0].second.resId)
        assertNull(CatOpening.plan(plan.consume(busy), context(local = sunday)))
        val good = CatMemory(events = CatPendingEvents(weeklyUsedAverage = 75))
        val praise = CatOpening.plan(good, context(local = sunday))!!
        assertEquals(R.string.home_cat_sunday_high, praise.lines[0].second.resId)
        assertNull(CatOpening.plan(good, context(local = saturday)))
    }

    @Test
    fun `keepsakes unlock from counts and announce once`() {
        var memory = CatMemory(totalFeedCount = 29)
        memory = memory.fed()
        assertTrue(Keepsake.FISH_CAN in memory.progress.keepsakes)
        assertTrue(memory.events.keepsakeUnlocked)
        repeat(10) { memory = memory.groomed() }
        assertTrue(Keepsake.CUSHION in memory.progress.keepsakes)
        val night = LocalDateTime.of(2026, 11, 28, 23, 30)
        repeat(5) { memory = memory.playedWithBlackAt(night) }
        assertTrue(Keepsake.MOON in memory.progress.keepsakes)
        // 白天跟黑貓玩不算
        assertEquals(memory, memory.playedWithBlackAt(saturday))
    }

    @Test
    fun `evening visits count once per day toward the helmet`() {
        val evening = LocalDateTime.of(2026, 11, 28, 19, 0)
        var memory = CatMemory().visitedAt(evening).visitedAt(evening.plusMinutes(30))
        assertEquals(1, memory.progress.eveningDays)
        for (day in 1L..13L) memory = memory.visitedAt(evening.plusDays(day))
        assertTrue(Keepsake.HELMET in memory.progress.keepsakes)
        assertFalse(Keepsake.BADGE in memory.progress.keepsakes)
    }
}
