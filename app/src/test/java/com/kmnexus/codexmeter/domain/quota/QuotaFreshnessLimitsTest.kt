package com.kmnexus.codexmeter.domain.quota

import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.muse.MuseReading
import com.kmnexus.codexmeter.domain.muse.MuseReadingSource
import com.kmnexus.codexmeter.providers.ProviderRegistry
import com.kmnexus.codexmeter.providers.muse.MuseReadingMapper
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class QuotaFreshnessLimitsTest {
    private val checkedAt = Instant.parse("2026-12-22T01:00:00Z")
    private val resetAt = checkedAt.plus(Duration.ofDays(4))
    private val account =
        ProviderAccount.createNew(LocalAccountId("muse-1"), ProviderRegistry.MUSE, null, "Muse", checkedAt)
    private val snapshot =
        MuseReadingMapper.toSnapshot(MuseReading(53, resetAt, checkedAt, MuseReadingSource.Shared), account)
    private val factory = CurrentQuotaStateFactory(limitsFor = ProviderRegistry::freshnessFor)

    @Test
    fun `a Muse reading stays fresh for a day, then possibly stale, never expired`() {
        assertEquals(CurrentQuotaStatus.Fresh, statusAfter(Duration.ofHours(26)))
        assertEquals(CurrentQuotaStatus.PossiblyStale, statusAfter(Duration.ofHours(27)))
        assertEquals(CurrentQuotaStatus.PossiblyStale, statusAfter(Duration.ofHours(95)))
    }

    @Test
    fun `the number goes away once the quota has reset`() {
        val state = factory.create(account, snapshot, null, resetAt)

        assertNull(state.snapshot)
        assertEquals(CurrentQuotaFreshness.Unknown, state.freshness)
    }

    @Test
    fun `providers that fetch by themselves keep the old number after a reset`() {
        assertFalse(QuotaFreshnessLimits.DEFAULT.isOutdated(snapshot, resetAt.plusSeconds(1)))
    }

    private fun statusAfter(age: Duration) = factory.create(account, snapshot, null, checkedAt.plus(age)).status
}
