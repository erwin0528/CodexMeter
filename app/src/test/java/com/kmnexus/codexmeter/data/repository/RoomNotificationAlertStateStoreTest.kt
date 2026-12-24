package com.kmnexus.codexmeter.data.repository

import com.kmnexus.codexmeter.data.local.dao.AlertStateDao
import com.kmnexus.codexmeter.data.local.entity.AlertStateEntity
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.model.QuotaWindowId
import com.kmnexus.codexmeter.notification.AccountErrorDedupeKey
import com.kmnexus.codexmeter.notification.AccountErrorNotificationReason
import com.kmnexus.codexmeter.notification.AlertDedupeKey
import com.kmnexus.codexmeter.notification.AlertLevel
import com.kmnexus.codexmeter.notification.QuotaAlertEvent
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomNotificationAlertStateStoreTest {
    private val resetAt = Instant.parse("2026-12-22T10:00:00Z")
    private val store = RoomNotificationAlertStateStore(FakeAlertStateDao())

    @Test
    fun `reset time jitter counts as already notified`() = runTest {
        store.markNotified(event(resetAt), notifiedAt = resetAt)

        assertTrue(store.hasNotified(key(resetAt)))
        assertTrue(store.hasNotified(key(resetAt.plusMillis(121))))
        assertTrue(store.hasNotified(key(resetAt.minusSeconds(2))))
    }

    @Test
    fun `next window and other thresholds can still notify`() = runTest {
        store.markNotified(event(resetAt), notifiedAt = resetAt)

        assertFalse(store.hasNotified(key(resetAt.plusSeconds(FIVE_HOURS))))
        assertFalse(store.hasNotified(key(resetAt).copy(threshold = 0.0)))
    }

    @Test
    fun `balance alerts without a reset time notify once`() = runTest {
        assertFalse(store.hasNotified(key(null)))

        store.markNotified(event(null), notifiedAt = resetAt)

        assertTrue(store.hasNotified(key(null)))
        assertFalse(store.hasNotified(key(resetAt)))
    }

    @Test
    fun `account error is told once until the next successful refresh`() = runTest {
        val key = accountErrorKey(lastSuccessAt = resetAt)
        assertFalse(store.hasNotified(key))

        store.markNotified(key, notifiedAt = resetAt)

        assertTrue(store.hasNotified(key))
        assertFalse(store.hasNotified(key.copy(lastSuccessAt = resetAt.plusSeconds(1))))
        assertFalse(store.hasNotified(key.copy(reason = AccountErrorNotificationReason.AuthRequired)))
        assertFalse(store.hasNotified(key.copy(localAccountId = LocalAccountId("b"))))
    }

    @Test
    fun `account error without any success is told once`() = runTest {
        val key = accountErrorKey(lastSuccessAt = null)
        assertFalse(store.hasNotified(key))

        store.markNotified(key, notifiedAt = resetAt)

        assertTrue(store.hasNotified(key))
        assertFalse(store.hasNotified(key.copy(lastSuccessAt = resetAt)))
    }

    private fun accountErrorKey(lastSuccessAt: Instant?) = AccountErrorDedupeKey(
        providerId = ProviderId("claude"),
        localAccountId = LocalAccountId("a"),
        reason = AccountErrorNotificationReason.RepeatedRefreshFailure,
        lastSuccessAt = lastSuccessAt,
    )

    private fun key(resetAt: Instant?) = AlertDedupeKey(
        providerId = ProviderId("claude"),
        localAccountId = LocalAccountId("a"),
        windowId = QuotaWindowId("claude_5h_window"),
        resetAt = resetAt,
        threshold = 10.0,
    )

    private fun event(resetAt: Instant?) = QuotaAlertEvent(
        key = key(resetAt),
        accountDisplayName = "Claude",
        windowId = QuotaWindowId("claude_5h_window"),
        threshold = 10.0,
        level = AlertLevel.Warning,
        remainingText = "8%",
        resetAt = resetAt,
    )

    private class FakeAlertStateDao : AlertStateDao {
        private val rows = mutableMapOf<String, AlertStateEntity>()

        override suspend fun upsert(alertState: AlertStateEntity) {
            rows[alertState.alertStateId] = alertState
        }

        override suspend fun getLatestNotified(
            providerId: String,
            localAccountId: String,
            windowId: String,
            threshold: Double,
        ): AlertStateEntity? = rows.values
            .filter { it.providerId == providerId && it.localAccountId == localAccountId }
            .filter { it.windowId == windowId && it.threshold == threshold }
            .maxByOrNull { it.lastNotifiedAt }

        override suspend fun deleteForAccount(providerId: String, localAccountId: String): Int = 0

        override suspend fun deleteAll(): Int = 0
    }

    private companion object {
        const val FIVE_HOURS = 18_000L
    }
}
