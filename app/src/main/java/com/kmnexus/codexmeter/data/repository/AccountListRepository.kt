package com.kmnexus.codexmeter.data.repository

import com.kmnexus.codexmeter.data.local.dao.ProviderAccountDao
import com.kmnexus.codexmeter.data.local.dao.QuotaSnapshotDao
import com.kmnexus.codexmeter.data.preferences.CurrentAccountReader
import com.kmnexus.codexmeter.domain.account.AccountListResult
import com.kmnexus.codexmeter.domain.account.AccountListUseCase
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.quota.QuotaFreshnessLimits
import java.time.Clock

class AccountListRepository(
    private val providerAccountDao: ProviderAccountDao,
    private val quotaSnapshotDao: QuotaSnapshotDao,
    private val currentAccountReader: CurrentAccountReader,
    private val limitsFor: (ProviderId) -> QuotaFreshnessLimits = { QuotaFreshnessLimits.DEFAULT },
    private val clock: Clock = Clock.systemUTC(),
) : AccountListUseCase {
    override suspend fun loadAccounts(): AccountListResult {
        val rawAccounts = providerAccountDao.listAll().map { it.toDomain() }
        val currentSelection = currentAccountReader.currentAccountSelection()
            ?.takeIf { selection -> rawAccounts.any { it.localAccountId == selection.localAccountId } }

        val latestQuotaSnapshots = rawAccounts.mapNotNull { account ->
            quotaSnapshotDao.getLatestForAccount(
                providerId = account.providerId.value,
                localAccountId = account.localAccountId.value,
            )?.toDomain()?.let { account.localAccountId to it }
        }.toMap()

        val accounts = rawAccounts.map { account ->
            if (account.lastSuccessfulRefreshAt != null) {
                account
            } else {
                latestQuotaSnapshots[account.localAccountId]
                    ?.let { account.copy(lastSuccessfulRefreshAt = it.fetchedAt) }
                    ?: account
            }
        }

        val now = clock.instant()
        return AccountListResult(
            accounts = accounts,
            defaultAccountId = currentSelection?.localAccountId,
            // 更新時間照舊顯示，但已經重置過的舊數字不給畫面用
            latestQuotaSnapshots = latestQuotaSnapshots.filterValues { !limitsFor(it.providerId).isOutdated(it, now) },
        )
    }
}
