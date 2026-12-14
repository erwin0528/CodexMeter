package com.kmnexus.codexmeter.ui.quota

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

class ResetCountdownTest {

    private val now = Instant.parse("2026-12-14T12:00:00Z")

    @Test
    fun `more than a day shows days and hours`() {
        val resetAt = now + Duration.ofDays(2).plusHours(5).plusMinutes(30)
        assertEquals(ResetCountdown.DaysHours(2, 5), ResetCountdown.between(now, resetAt))
    }

    @Test
    fun `under a day shows hours and minutes`() {
        val resetAt = now + Duration.ofHours(2).plusMinutes(13).plusSeconds(40)
        assertEquals(ResetCountdown.HoursMinutes(2, 13), ResetCountdown.between(now, resetAt))
    }

    @Test
    fun `under an hour shows minutes only`() {
        val resetAt = now + Duration.ofMinutes(42)
        assertEquals(ResetCountdown.Minutes(42), ResetCountdown.between(now, resetAt))
    }

    @Test
    fun `under a minute is imminent`() {
        assertEquals(ResetCountdown.Imminent, ResetCountdown.between(now, now.plusSeconds(20)))
    }

    @Test
    fun `reset already passed gives null`() {
        assertNull(ResetCountdown.between(now, now.minusSeconds(1)))
    }

    @Test
    fun `elapsed fraction follows time through the window`() {
        val window = 5 * 60 * 60
        val resetAt = now + Duration.ofHours(1)
        assertEquals(0.8f, windowElapsedFraction(now, resetAt, window)!!, 0.0001f)
    }

    @Test
    fun `elapsed fraction is clamped and needs a window length`() {
        val window = 60 * 60
        assertEquals(0f, windowElapsedFraction(now, now + Duration.ofHours(3), window)!!, 0.0001f)
        assertEquals(1f, windowElapsedFraction(now, now.minusSeconds(5), window)!!, 0.0001f)
        assertNull(windowElapsedFraction(now, now, null))
    }
}
