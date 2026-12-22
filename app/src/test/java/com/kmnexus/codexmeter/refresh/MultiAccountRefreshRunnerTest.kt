package com.kmnexus.codexmeter.refresh

import com.kmnexus.codexmeter.core.concurrency.VersionedStateGuard
import com.kmnexus.codexmeter.domain.model.AccountStatus
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.model.ProviderAccountId
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.model.RefreshAttemptId
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import com.kmnexus.codexmeter.domain.refresh.QuotaError
import com.kmnexus.codexmeter.domain.refresh.RefreshAttempt
import com.kmnexus.codexmeter.domain.refresh.RefreshTrigger
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MultiAccountRefreshRunnerTest {
    private val now = Instant.parse("2026-05-23T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun `refresh covers needs-reauth accounts passed in for a manual retry`() = runTest {
        // A manual pull-to-refresh hands in Active + NeedsReauth accounts; the runner must refresh
        // every one it is given. Account-state filtering is the caller's job (activeAccounts for
        // background, manuallyRefreshableAccounts for manual), not the runner's.
        val provider = RecordingRefreshProvider()
        val runner = MultiAccountRefreshRunner(refreshCoordinator = coordinator(provider))

        runner.refresh(
            accounts = listOf(
                account("local-active", AccountStatus.Active),
                account("local-reauth", AccountStatus.NeedsReauth),
            ),
            trigger = RefreshTrigger.Manual,
        )

        assertEquals(
            setOf("local-active", "local-reauth"),
            provider.refreshedAccountIds.toSet(),
        )
    }

    @Test
    fun `gemini accounts are staggered while other providers keep full parallelism`() = runTest {
        // 兩個 Google 帳號同一毫秒打同一個端點太像機器人，同家帳號之間要錯開。
        val startedAt = mutableMapOf<String, Long>()
        val provider = object : RefreshProvider {
            override suspend fun refresh(
                account: ProviderAccount,
                trigger: RefreshTrigger,
            ): ProviderRefreshResult {
                startedAt[account.localAccountId.value] = testScheduler.currentTime
                return ProviderRefreshResult.Failure(QuotaError.Network(diagnosticsDigest = null))
            }
        }
        val runner = MultiAccountRefreshRunner(
            refreshCoordinator = coordinator(provider),
            sameProviderSpacingMillis = 5_000,
        )

        runner.refresh(
            accounts = listOf(
                account("gemini-a", AccountStatus.Active, providerId = "gemini"),
                account("gemini-b", AccountStatus.Active, providerId = "gemini"),
                account("codex-a", AccountStatus.Active),
                account("codex-b", AccountStatus.Active),
            ),
            trigger = RefreshTrigger.Periodic,
        )

        assertEquals(0L, startedAt["gemini-a"])
        assertEquals(5_000L, startedAt["gemini-b"])
        assertEquals(0L, startedAt["codex-a"])
        assertEquals(0L, startedAt["codex-b"])
    }

    @Test
    fun `one provider throwing does not stop the other accounts`() = runTest {
        val provider = CompositeRefreshProvider(
            mapOf(
                ProviderId("claude") to RefreshProvider { _, _ -> error("unexpected") },
                ProviderId("codex") to RefreshProvider { _, _ ->
                    delay(1_000)
                    ProviderRefreshResult.Failure(QuotaError.Network(diagnosticsDigest = "codex_finished"))
                },
            ),
        )

        val results = MultiAccountRefreshRunner(refreshCoordinator = coordinator(provider)).refresh(
            accounts = listOf(
                account("claude-a", AccountStatus.Active, providerId = "claude"),
                account("codex-a", AccountStatus.Active),
            ),
            trigger = RefreshTrigger.Periodic,
        )

        assertEquals(
            listOf("provider_unexpected_error_claude", "codex_finished"),
            results.map { (it as RefreshResult.Failure).error.diagnosticsDigest },
        )
    }

    private fun coordinator(provider: RefreshProvider): RefreshCoordinator =
        RefreshCoordinator(
            provider = provider,
            snapshotStore = NoopSnapshotStore,
            attemptStore = NoopAttemptStore,
            attemptIdProvider = SequentialAttemptIdProvider(),
            clock = clock,
            stateGuard = VersionedStateGuard(),
        )

    private fun account(
        localAccountId: String,
        status: AccountStatus,
        providerId: String = "codex",
    ): ProviderAccount =
        ProviderAccount.createNew(
            localAccountId = LocalAccountId(localAccountId),
            providerId = ProviderId(providerId),
            providerAccountId = ProviderAccountId("acct-$localAccountId"),
            displayName = localAccountId,
            now = now,
        ).copy(status = status)

    private class RecordingRefreshProvider : RefreshProvider {
        val refreshedAccountIds = mutableListOf<String>()

        override suspend fun refresh(
            account: ProviderAccount,
            trigger: RefreshTrigger,
        ): ProviderRefreshResult {
            refreshedAccountIds += account.localAccountId.value
            return ProviderRefreshResult.Failure(QuotaError.Network(diagnosticsDigest = null))
        }
    }

    private object NoopSnapshotStore : SnapshotStore {
        override suspend fun save(snapshot: QuotaSnapshot) = Unit
        override suspend fun latestFor(account: ProviderAccount): QuotaSnapshot? = null
    }

    private object NoopAttemptStore : RefreshAttemptStore {
        override suspend fun save(attempt: RefreshAttempt) = Unit
    }

    private class SequentialAttemptIdProvider : AttemptIdProvider {
        private var next = 1
        override fun nextId(): RefreshAttemptId = RefreshAttemptId("attempt-${next++}")
    }
}
