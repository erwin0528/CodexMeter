package com.kmnexus.codexmeter.domain.refresh

sealed class QuotaError {
    companion object {
        /** 對方網頁／回應格式變了，解析不出來（多半要等 App 更新）。 */
        const val PROVIDER_CHANGED_KEY = "error_provider_changed"
    }

    abstract val safeMessageKey: String
    abstract val httpStatus: Int?
    abstract val diagnosticsDigest: String?
    abstract val retryable: Boolean
    abstract val userActionRequired: Boolean

    data class AuthRequired(
        override val httpStatus: Int?,
        override val diagnosticsDigest: String?,
    ) : QuotaError() {
        override val safeMessageKey: String = "error_auth_required"
        override val retryable: Boolean = false
        override val userActionRequired: Boolean = true
    }

    data class Network(
        override val diagnosticsDigest: String?,
        override val safeMessageKey: String = "error_network",
    ) : QuotaError() {
        override val httpStatus: Int? = null
        override val retryable: Boolean = true
        override val userActionRequired: Boolean = false
    }

    /**
     * 對方說「請求太頻繁」（HTTP 429）。不能馬上重試：背景刷新會冷卻 [BACKOFF_MINUTES] 分鐘，
     * 手動刷新仍然可以試一次。舊的額度數字保留不清掉。
     */
    data class RateLimited(
        override val diagnosticsDigest: String?,
    ) : QuotaError() {
        override val safeMessageKey: String = RATE_LIMITED_KEY
        override val httpStatus: Int? = HTTP_TOO_MANY_REQUESTS
        override val retryable: Boolean = false
        override val userActionRequired: Boolean = false

        companion object {
            const val RATE_LIMITED_KEY = "error_rate_limited"
            const val HTTP_TOO_MANY_REQUESTS = 429
            const val BACKOFF_MINUTES = 60L
        }
    }
}
