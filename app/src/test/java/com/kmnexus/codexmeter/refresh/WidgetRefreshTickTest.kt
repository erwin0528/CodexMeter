package com.kmnexus.codexmeter.refresh

import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRefreshTickTest {
    private val now = Instant.parse("2026-12-22T00:30:00Z")

    @Test
    fun `old or missing data is refreshed`() {
        assertTrue(WidgetRefreshTick.isDue(15, now.minusSeconds(15 * 60), now))
        assertTrue(WidgetRefreshTick.isDue(15, null, now))
    }

    @Test
    fun `fresh data is not fetched twice`() {
        assertFalse(WidgetRefreshTick.isDue(15, now.minusSeconds(5 * 60), now))
    }

    @Test
    fun `manual only setting is respected`() {
        assertFalse(WidgetRefreshTick.isDue(0, null, now))
    }
}
