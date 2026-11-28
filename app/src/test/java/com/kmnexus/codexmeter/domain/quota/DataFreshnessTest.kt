package com.kmnexus.codexmeter.domain.quota

import java.time.DayOfWeek
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataFreshnessTest {
    private val now = Instant.parse("2026-11-28T12:00:00Z")

    @Test
    fun `data older than two hours is stale`() {
        assertFalse(DataFreshness.isStale(null, now))
        assertFalse(DataFreshness.isStale(now.minusSeconds(2 * 3600), now))
        assertTrue(DataFreshness.isStale(now.minusSeconds(2 * 3600 + 60), now))
        assertEquals(3L, DataFreshness.hoursAgo(now.minusSeconds(3 * 3600 + 600), now))
        assertEquals(1L, DataFreshness.hoursAgo(now.minusSeconds(60), now))
    }

    @Test
    fun `workday modes map to day sets and default to mon-sat`() {
        assertEquals(5, WorkdayMode.MON_FRI.activeDays.size)
        assertFalse(DayOfWeek.SUNDAY in WorkdayMode.MON_SAT.activeDays)
        assertEquals(7, WorkdayMode.ALL_WEEK.activeDays.size)
        assertEquals(WorkdayMode.MON_SAT, WorkdayMode.fromStorage(null))
        assertEquals(WorkdayMode.MON_FRI, WorkdayMode.fromStorage("mon_fri"))
    }
}
