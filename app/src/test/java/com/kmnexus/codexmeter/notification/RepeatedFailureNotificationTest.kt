package com.kmnexus.codexmeter.notification

import androidx.room.Room
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.core.concurrency.VersionedStateGuard
import com.kmnexus.codexmeter.data.local.db.CodexMeterDatabase
import com.kmnexus.codexmeter.data.repository.RoomNotificationAlertStateStore
import com.kmnexus.codexmeter.data.repository.RoomQuotaSnapshotStore
import com.kmnexus.codexmeter.data.repository.RoomRefreshAttemptStore
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.model.RefreshAttemptId
import com.kmnexus.codexmeter.domain.model.SnapshotId
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshotSource
import com.kmnexus.codexmeter.domain.refresh.QuotaError
import com.kmnexus.codexmeter.domain.refresh.RefreshTrigger
import com.kmnexus.codexmeter.refresh.AttemptIdProvider
import com.kmnexus.codexmeter.refresh.ProviderRefreshResult
import com.kmnexus.codexmeter.refresh.RefreshCoordinator
import com.kmnexus.codexmeter.refresh.RefreshProvider
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 走真的刷新流程和資料庫，確認連續抓失敗時通知叫幾次。 */
@RunWith(RobolectricTestRunner::class)
// Robolectric SDK 36 currently requires Java 21, while this project is pinned to Java 17.
@Config(sdk = [35])
class RepeatedFailureNotificationTest {
    private var now = Instant.parse("2026-12-22T10:00:00Z")
    private val clock = object : Clock() {
        override fun instant(): Instant = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
    }
    private val db = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(),
        CodexMeterDatabase::class.java,
    ).build()
    private val account = ProviderAccount.createNew(
        localAccountId = LocalAccountId("local-1"),
        providerId = ProviderId("claude"),
        providerAccountId = null,
        displayName = "Claude",
        now = now,
    )
    private val posted = mutableListOf<Int>()
    private var error: QuotaError? = null
    private var attempts = 0

    private val publisher = CurrentQuotaNotificationPublisher(
        notificationSink = { posted += it.body.resourceId },
        alertStateStore = RoomNotificationAlertStateStore(db.alertStateDao()),
        optionsReader = StaticNotificationRequestOptionsReader(
            NotificationRequestOptions(notificationPermissionAvailable = true),
        ),
        alertThresholdsReader = StaticAlertThresholdsReader(AlertThresholds()),
        accountErrorEventReader = { state ->
            AccountErrorPolicy().evaluate(
                state = state,
                consecutiveFailureCount = db.refreshAttemptDao().countConsecutiveFailuresSinceLatestSuccess(
                    providerId = account.providerId.value,
                    localAccountId = account.localAccountId.value,
                ),
            )
        },
        clock = clock,
    )
    private val coordinator = RefreshCoordinator(
        provider = RefreshProvider { _, _ ->
            error?.let(ProviderRefreshResult::Failure) ?: ProviderRefreshResult.Success(snapshot())
        },
        snapshotStore = RoomQuotaSnapshotStore(db.quotaSnapshotDao()),
        attemptStore = RoomRefreshAttemptStore(db.refreshAttemptDao()),
        perAccountEffectsPublisher = publisher,
        attemptIdProvider = AttemptIdProvider { RefreshAttemptId("attempt-${++attempts}") },
        clock = clock,
        stateGuard = VersionedStateGuard(),
    )

    @After
    fun closeDatabase() = db.close()

    @Test
    fun `one failure streak notifies once and a later streak notifies again`() = runTest {
        refresh(times = 1, error = null)
        refresh(times = 2, error = networkError)
        assertEquals(emptyList<Int>(), posted)
        refresh(times = 5, error = networkError)
        assertEquals(listOf(REFRESH_FAILED), posted)

        refresh(times = 1, error = null)
        refresh(times = 2, error = networkError)
        assertEquals(listOf(REFRESH_FAILED), posted)
        refresh(times = 5, error = networkError)
        assertEquals(listOf(REFRESH_FAILED, REFRESH_FAILED), posted)
    }

    @Test
    fun `account that never succeeded notifies once`() = runTest {
        refresh(times = 6, error = networkError)

        assertEquals(listOf(REFRESH_FAILED), posted)
    }

    @Test
    fun `needing login during a failure streak notifies once more`() = runTest {
        refresh(times = 1, error = null)
        refresh(times = 4, error = networkError)
        refresh(times = 3, error = loginExpired)
        refresh(times = 2, error = networkError)

        assertEquals(listOf(REFRESH_FAILED, AUTH_REQUIRED), posted)
    }

    @Test
    fun `needing login is not replaced by a plain failure in the same streak`() = runTest {
        refresh(times = 1, error = null)
        refresh(times = 1, error = loginExpired)
        refresh(times = 4, error = networkError)

        assertEquals(listOf(AUTH_REQUIRED), posted)
    }

    private suspend fun refresh(times: Int, error: QuotaError?) {
        this.error = error
        repeat(times) {
            now += Duration.ofMinutes(15)
            coordinator.refresh(account, RefreshTrigger.Periodic)
        }
    }

    private fun snapshot() = QuotaSnapshot(
        snapshotId = SnapshotId("snapshot-$now"),
        providerId = account.providerId,
        localAccountId = account.localAccountId,
        providerAccountId = null,
        fetchedAt = now,
        source = QuotaSnapshotSource.ManualRefresh,
        planType = null,
        windows = emptyList(),
        credits = null,
        responseDigest = null,
    )

    private companion object {
        val networkError = QuotaError.Network(diagnosticsDigest = null)
        val loginExpired = QuotaError.AuthRequired(httpStatus = 401, diagnosticsDigest = null)
        val REFRESH_FAILED = R.string.notification_account_error_body_refresh_failed
        val AUTH_REQUIRED = R.string.notification_account_error_body_auth_required
    }
}
