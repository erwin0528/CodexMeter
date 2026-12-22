package com.kmnexus.codexmeter.data.repository

import com.kmnexus.codexmeter.data.local.dao.AlertStateDao
import com.kmnexus.codexmeter.data.local.entity.AlertStateEntity
import com.kmnexus.codexmeter.domain.quota.isSameQuotaCycle
import com.kmnexus.codexmeter.notification.AlertDedupeKey
import com.kmnexus.codexmeter.notification.NotificationAlertStateStore
import com.kmnexus.codexmeter.notification.QuotaAlertEvent
import java.time.Instant

class RoomNotificationAlertStateStore(
    private val alertStateDao: AlertStateDao,
) : NotificationAlertStateStore {
    override suspend fun hasNotified(key: AlertDedupeKey): Boolean {
        val last = alertStateDao.getLatestNotified(
            providerId = key.providerId.value,
            localAccountId = key.localAccountId.value,
            windowId = key.windowId.value,
            threshold = key.threshold,
        ) ?: return false
        // 餘額型沒有重置時間，存的是空字串
        val lastResetAt = last.resetAt.takeIf { it.isNotEmpty() }?.let(Instant::parse)
        val resetAt = key.resetAt
        return if (lastResetAt == null || resetAt == null) {
            lastResetAt == resetAt
        } else {
            isSameQuotaCycle(lastResetAt, resetAt)
        }
    }

    override suspend fun markNotified(event: QuotaAlertEvent, notifiedAt: Instant) {
        alertStateDao.upsert(
            AlertStateEntity(
                alertStateId = event.key.toAlertStateId(),
                providerId = event.key.providerId.value,
                localAccountId = event.key.localAccountId.value,
                windowId = event.key.windowId.value,
                threshold = event.key.threshold,
                resetAt = event.key.resetAt?.toString().orEmpty(),
                lastNotifiedAt = notifiedAt.toString(),
            ),
        )
    }

    private fun AlertDedupeKey.toAlertStateId(): String =
        listOf(
            providerId.value,
            localAccountId.value,
            windowId.value,
            (resetAt?.toEpochMilli()?.toString()).orEmpty(),
            threshold.toString(),
        ).joinToString(separator = "-")
}
