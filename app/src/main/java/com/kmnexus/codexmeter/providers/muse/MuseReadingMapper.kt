package com.kmnexus.codexmeter.providers.muse

import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.model.QuotaWindowId
import com.kmnexus.codexmeter.domain.model.SnapshotId
import com.kmnexus.codexmeter.domain.muse.MuseReading
import com.kmnexus.codexmeter.domain.muse.MuseReadingSource
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshotSource
import com.kmnexus.codexmeter.domain.quota.QuotaWindow
import com.kmnexus.codexmeter.domain.quota.QuotaWindowAvailability

/** Muse 只有一個每週額度。快照時間填查詢時間，填成收到的時間會讓舊數字看起來像剛更新。 */
object MuseReadingMapper {
    const val WEEKLY_WINDOW_ID = "muse_weekly_window"
    private const val WEEK_SECONDS = 7 * 24 * 60 * 60
    private const val FULL_PERCENT = 100

    fun toSnapshot(reading: MuseReading, account: ProviderAccount): QuotaSnapshot =
        QuotaSnapshot(
            snapshotId = SnapshotId("${account.localAccountId.value}_${reading.checkedAt.toEpochMilli()}"),
            providerId = account.providerId,
            localAccountId = account.localAccountId,
            providerAccountId = account.providerAccountId,
            fetchedAt = reading.checkedAt,
            source = when (reading.source) {
                MuseReadingSource.Shared -> QuotaSnapshotSource.SharedText
                MuseReadingSource.Manual -> QuotaSnapshotSource.ManualEntry
            },
            planType = null,
            windows = listOf(
                QuotaWindow(
                    windowId = QuotaWindowId(WEEKLY_WINDOW_ID),
                    titleKey = WEEKLY_WINDOW_ID,
                    usedPercent = reading.usedPercent,
                    resetAt = reading.resetAt,
                    limitWindowSeconds = WEEK_SECONDS,
                    isPrimaryCandidate = true,
                    availability = if (reading.usedPercent >= FULL_PERCENT) {
                        QuotaWindowAvailability.Depleted
                    } else {
                        QuotaWindowAvailability.Available
                    },
                ),
            ),
            credits = null,
            responseDigest = null,
        )
}
