package com.kmnexus.codexmeter.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResetCelebrationTest {
    @Test
    fun `celebrates when a nearly empty quota refills`() {
        assertTrue(shouldCelebrateReset(previousPercent = 12, currentPercent = 100))
        assertTrue(shouldCelebrateReset(previousPercent = 30, currentPercent = 95))
    }

    @Test
    fun `stays quiet on first show, normal changes and partial refills`() {
        assertFalse(shouldCelebrateReset(previousPercent = null, currentPercent = 100))
        assertFalse(shouldCelebrateReset(previousPercent = 60, currentPercent = 100))
        assertFalse(shouldCelebrateReset(previousPercent = 10, currentPercent = 80))
        assertFalse(shouldCelebrateReset(previousPercent = 10, currentPercent = null))
    }
}
