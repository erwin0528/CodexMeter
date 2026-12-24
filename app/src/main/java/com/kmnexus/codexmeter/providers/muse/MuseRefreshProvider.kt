package com.kmnexus.codexmeter.providers.muse

import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.quota.QuotaSnapshot
import com.kmnexus.codexmeter.domain.refresh.RefreshTrigger
import com.kmnexus.codexmeter.refresh.ProviderRefreshResult
import com.kmnexus.codexmeter.refresh.RefreshProvider
import java.util.concurrent.ConcurrentHashMap

/**
 * Muse 的額度來源。不連網路：Meta 的條款不准未經同意用自動化方式收集資料，
 * 所以只交出使用者剛分享或手動輸入的那一筆，沒有就回「沒有新資料」。
 */
class MuseRefreshProvider : RefreshProvider {
    private val pending = ConcurrentHashMap<LocalAccountId, QuotaSnapshot>()

    fun offer(snapshot: QuotaSnapshot) {
        pending[snapshot.localAccountId] = snapshot
    }

    /** 沒存成功就收回，免得下一輪背景刷新又偷偷把它存進去。 */
    fun withdraw(localAccountId: LocalAccountId) {
        pending.remove(localAccountId)
    }

    override suspend fun refresh(account: ProviderAccount, trigger: RefreshTrigger): ProviderRefreshResult =
        pending.remove(account.localAccountId)
            ?.let { ProviderRefreshResult.Success(it) }
            ?: ProviderRefreshResult.NoNewData
}
