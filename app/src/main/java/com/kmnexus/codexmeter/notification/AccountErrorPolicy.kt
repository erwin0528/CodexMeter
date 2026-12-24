package com.kmnexus.codexmeter.notification

import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaState
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaStatus
import java.time.Instant

/** [lastSuccessAt] 沒變就還是同一串失敗，同一種錯誤只通知一次；從沒抓成功過是 null。 */
data class AccountErrorDedupeKey(
    val providerId: ProviderId,
    val localAccountId: LocalAccountId,
    val reason: AccountErrorNotificationReason,
    val lastSuccessAt: Instant?,
)

class AccountErrorPolicy(
    private val repeatedFailureThreshold: Int = REPEATED_FAILURE_THRESHOLD,
) {
    fun evaluate(
        state: CurrentQuotaState,
        consecutiveFailureCount: Int,
    ): AccountErrorNotificationEvent? =
        when {
            state.status == CurrentQuotaStatus.AuthRequired ->
                AccountErrorNotificationEvent(AccountErrorNotificationReason.AuthRequired)
            consecutiveFailureCount >= repeatedFailureThreshold ->
                AccountErrorNotificationEvent(AccountErrorNotificationReason.RepeatedRefreshFailure)
            else -> null
        }

    companion object {
        const val REPEATED_FAILURE_THRESHOLD = 3
    }
}
