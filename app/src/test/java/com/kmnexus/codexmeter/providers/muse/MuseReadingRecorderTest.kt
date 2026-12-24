package com.kmnexus.codexmeter.providers.muse

import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.muse.MuseReading
import com.kmnexus.codexmeter.domain.muse.MuseReadingSource
import com.kmnexus.codexmeter.domain.muse.MuseRejection
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshotSource
import com.kmnexus.codexmeter.domain.quota.QuotaWindowAvailability
import com.kmnexus.codexmeter.domain.refresh.RefreshTrigger
import com.kmnexus.codexmeter.providers.ProviderRegistry
import com.kmnexus.codexmeter.refresh.ProviderRefreshResult
import com.kmnexus.codexmeter.refresh.RefreshResult
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MuseReadingRecorderTest {
    private val checkedAt = Instant.parse("2026-12-22T01:00:00Z")
    private val resetAt = Instant.parse("2026-12-25T11:56:00Z")
    private val provider = MuseRefreshProvider()
    private val accounts = FakeAccounts()
    private val recorder = MuseReadingRecorder(accounts, provider, ::refresh)

    @Test
    fun `first reading creates the account and saves the check time`() = runTest {
        assertNull(recorder.latestResetAt())
        assertNull(recorder.submit(reading()))

        val snapshot = accounts.saved.single()
        assertEquals(1, accounts.created)
        assertEquals(checkedAt, snapshot.fetchedAt)
        assertEquals(QuotaSnapshotSource.SharedText, snapshot.source)
        assertEquals(53, snapshot.windows.single().usedPercent)
        assertEquals(resetAt, recorder.latestResetAt())
    }

    @Test
    fun `next reading reuses the account and full usage counts as depleted`() = runTest {
        recorder.submit(reading())
        assertNull(recorder.submit(reading(percent = 100, checkedAt = checkedAt.plusSeconds(60))))

        assertEquals(1, accounts.created)
        assertEquals(QuotaWindowAvailability.Depleted, accounts.saved.last().windows.single().availability)
    }

    @Test
    fun `sharing the same or an older line again is refused`() = runTest {
        recorder.submit(reading())

        assertEquals(MuseRejection.NotNewer, recorder.submit(reading()))
        assertEquals(MuseRejection.NotNewer, recorder.submit(reading(checkedAt = checkedAt.minusSeconds(1))))
        assertEquals(1, accounts.saved.size)
    }

    @Test
    fun `manual entry can always replace the last reading`() = runTest {
        recorder.submit(reading())

        assertNull(recorder.submit(reading(60, checkedAt.minusSeconds(60), MuseReadingSource.Manual)))

        assertEquals(60, accounts.saved.last().windows.single().usedPercent)
        assertEquals(checkedAt.plusMillis(1), accounts.saved.last().fetchedAt)
    }

    @Test
    fun `waits out a background refresh that started before the reading arrived`() = runTest {
        var calls = 0
        val recorder = MuseReadingRecorder(accounts, provider) { account ->
            calls += 1
            if (calls == 1) RefreshResult.NoNewData(null) else refresh(account)
        }

        assertNull(recorder.submit(reading()))
        assertEquals(2, calls)
    }

    @Test
    fun `a failed save says so and does not leak into the next refresh`() = runTest {
        val broken = MuseReadingRecorder(accounts, provider) { throw IllegalStateException("db is locked") }

        assertEquals(MuseRejection.SaveFailed, broken.submit(reading()))
        assertEquals(
            ProviderRefreshResult.NoNewData,
            provider.refresh(accounts.find()!!, RefreshTrigger.Periodic),
        )
    }

    private suspend fun refresh(account: ProviderAccount): RefreshResult =
        when (val result = provider.refresh(account, RefreshTrigger.Manual)) {
            is ProviderRefreshResult.Success -> {
                accounts.saved += result.snapshot
                RefreshResult.Success(result.snapshot)
            }
            is ProviderRefreshResult.Failure -> error("Muse 沒有失敗這種結果")
            ProviderRefreshResult.NoNewData -> RefreshResult.NoNewData(accounts.saved.lastOrNull())
        }

    private fun reading(
        percent: Int = 53,
        checkedAt: Instant = this.checkedAt,
        source: MuseReadingSource = MuseReadingSource.Shared,
    ) = MuseReading(percent, resetAt, checkedAt, source)

    private inner class FakeAccounts : MuseAccountStore {
        var created = 0
        val saved = mutableListOf<QuotaSnapshot>()
        private var account: ProviderAccount? = null

        override suspend fun find(): ProviderAccount? = account

        override suspend fun create(): ProviderAccount {
            created += 1
            return ProviderAccount.createNew(
                localAccountId = LocalAccountId("muse-1"),
                providerId = ProviderRegistry.MUSE,
                providerAccountId = null,
                displayName = "Muse",
                now = checkedAt,
            ).also { account = it }
        }

        override suspend fun latestSnapshot(account: ProviderAccount): QuotaSnapshot? = saved.lastOrNull()
    }
}
