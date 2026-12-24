package com.kmnexus.codexmeter.domain.quota

import java.time.Duration
import java.time.Instant

/**
 * 一家 AI 的資料放多久算舊。大多數每 15 分鐘自動抓一次，用 [DEFAULT]；
 * 靠人回報的（Muse）幾天才一筆，照同一條線會整天掛著過期，所以可以各家自己訂。
 */
data class QuotaFreshnessLimits(
    /** 超過這麼久，狀態變成「可能過期」。 */
    val possiblyStaleAfter: Duration = Duration.ofMinutes(DEFAULT_POSSIBLY_STALE_MINUTES),
    /** 超過這麼久，狀態變成「已過期」；null 表示不會變成已過期。 */
    val expiredAfter: Duration? = Duration.ofHours(DEFAULT_EXPIRED_HOURS),
    /** 超過這麼久，畫面調淡並標「幾小時前更新」。 */
    val staleAfter: Duration = DataFreshness.STALE_AFTER,
    /**
     * 重置時間過了就當作不知道剩多少。會自動抓的下一輪就有新數字，不需要；
     * 靠人回報的可能好幾天沒有新的一筆，舊百分比不能繼續留在畫面上。
     */
    val unknownAfterReset: Boolean = false,
) {
    /** 這筆資料的額度是不是都已經重置過、不能再拿來顯示。 */
    fun isOutdated(snapshot: QuotaSnapshot, now: Instant): Boolean =
        unknownAfterReset && snapshot.windows.isNotEmpty() &&
            snapshot.windows.all { window -> window.resetAt?.let { !it.isAfter(now) } ?: false }

    companion object {
        private const val DEFAULT_POSSIBLY_STALE_MINUTES = 30L
        private const val DEFAULT_EXPIRED_HOURS = 2L
        val DEFAULT = QuotaFreshnessLimits()
    }
}
