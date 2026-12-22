package com.kmnexus.codexmeter.refresh

import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.refresh.QuotaError
import com.kmnexus.codexmeter.domain.refresh.RefreshTrigger
import kotlinx.coroutines.CancellationException

/**
 * 依帳號轉給對應的 provider。每家的意外錯誤在這裡擋下來變成那個帳號的一次失敗：
 * 所有帳號是一起刷新的，錯誤一旦往外丟，其他家正在抓的也會被取消。
 */
class CompositeRefreshProvider(
    private val providers: Map<ProviderId, RefreshProvider>,
) : RefreshProvider {
    override suspend fun refresh(
        account: ProviderAccount,
        trigger: RefreshTrigger,
    ): ProviderRefreshResult {
        val provider = providers[account.providerId]
            ?: return ProviderRefreshResult.Failure(
                QuotaError.AuthRequired(
                    httpStatus = null,
                    diagnosticsDigest = "composite_refresh_no_provider_for_${account.providerId.value}",
                ),
            )
        return try {
            provider.refresh(account, trigger)
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            // 不記錯誤內容：訊息裡可能夾帶 token 或 Cookie
            ProviderRefreshResult.Failure(
                QuotaError.Network(
                    diagnosticsDigest = "provider_unexpected_error_${account.providerId.value}",
                ),
            )
        }
    }
}
