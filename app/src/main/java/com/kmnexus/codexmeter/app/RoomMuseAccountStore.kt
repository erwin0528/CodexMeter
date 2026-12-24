package com.kmnexus.codexmeter.app

import com.kmnexus.codexmeter.core.concurrency.VersionedStateGuard
import com.kmnexus.codexmeter.data.local.dao.ProviderAccountDao
import com.kmnexus.codexmeter.data.local.dao.QuotaSnapshotDao
import com.kmnexus.codexmeter.data.preferences.CurrentAccountSelection
import com.kmnexus.codexmeter.data.preferences.CurrentAccountStore
import com.kmnexus.codexmeter.data.repository.toDomain
import com.kmnexus.codexmeter.data.repository.toEntity
import com.kmnexus.codexmeter.domain.model.AccountStatus
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import com.kmnexus.codexmeter.notification.NotificationTargetBoundary
import com.kmnexus.codexmeter.providers.ProviderRegistry
import com.kmnexus.codexmeter.providers.muse.MuseAccountStore
import java.time.Clock
import java.util.UUID

internal class RoomMuseAccountStore(
    private val accountDao: ProviderAccountDao,
    private val snapshotDao: QuotaSnapshotDao,
    private val currentAccountStore: CurrentAccountStore,
    private val stateGuard: VersionedStateGuard,
    private val notificationTargetBoundary: NotificationTargetBoundary,
    private val clock: Clock,
) : MuseAccountStore {
    override suspend fun find(): ProviderAccount? =
        accountDao.listByProvider(ProviderRegistry.MUSE.value)
            .map { it.toDomain() }
            .firstOrNull { it.status != AccountStatus.Deleted }

    override suspend fun create(): ProviderAccount {
        val account = ProviderAccount.createNew(
            localAccountId = LocalAccountId("${ProviderRegistry.MUSE.value}-${UUID.randomUUID()}"),
            providerId = ProviderRegistry.MUSE,
            providerAccountId = null,
            displayName = ProviderRegistry.displayNameFor(ProviderRegistry.MUSE),
            now = clock.instant(),
        )
        stateGuard.beginEdit()
        try {
            notificationTargetBoundary.serialize {
                accountDao.upsert(account.toEntity())
                // 手機裡還沒有任何帳號時，首頁才需要改看 Muse；已經在看別家就不搶
                if (currentAccountStore.currentAccountSelection() == null) {
                    currentAccountStore.updateCurrentAccountSelection(
                        CurrentAccountSelection(account.providerId, account.localAccountId),
                    )
                }
            }
        } finally {
            stateGuard.endEdit()
        }
        return account
    }

    override suspend fun latestSnapshot(account: ProviderAccount): QuotaSnapshot? =
        snapshotDao.getLatestForAccount(
            providerId = account.providerId.value,
            localAccountId = account.localAccountId.value,
        )?.toDomain()
}
