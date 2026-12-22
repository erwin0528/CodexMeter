package com.kmnexus.codexmeter.domain.settings

import com.kmnexus.codexmeter.domain.model.QuotaWindowId
import com.kmnexus.codexmeter.domain.quota.QuotaWindow
import com.kmnexus.codexmeter.domain.quota.QuotaWindowAvailability
import com.kmnexus.codexmeter.domain.quota.QuotaWindowDisplayKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultAlertWindowTest {
    @Test
    fun `codex keeps five hour even though both windows are primary candidates`() {
        val windows = listOf(window("weekly", primary = true), window("five_hour", primary = true))

        assertEquals(QuotaWindowId("five_hour"), windows.defaultAlertWindowId())
    }

    @Test
    fun `other providers use their own primary window`() {
        val windows = listOf(window("claude_7d_window"), window("claude_5h_window", primary = true))

        assertEquals(QuotaWindowId("claude_5h_window"), windows.defaultAlertWindowId())
    }

    @Test
    fun `balance windows and empty snapshots have no default`() {
        val balance = window("balance", primary = true).copy(displayKind = QuotaWindowDisplayKind.Balance)

        assertNull(listOf(balance).defaultAlertWindowId())
        assertNull(emptyList<QuotaWindow>().defaultAlertWindowId())
    }

    private fun window(id: String, primary: Boolean = false) = QuotaWindow(
        windowId = QuotaWindowId(id),
        titleKey = id,
        usedPercent = 50,
        resetAt = null,
        limitWindowSeconds = null,
        isPrimaryCandidate = primary,
        availability = QuotaWindowAvailability.Available,
    )
}
