package com.kmnexus.codexmeter.domain.quota

import java.time.Duration
import java.time.Instant

/**
 * 「資料是不是太舊了」的共用判斷：首頁、帳號頁、小工具、推薦邏輯都用同一條線，
 * 免得某處變灰、某處還當新資料用。
 */
object DataFreshness {
    /** 超過這麼久沒成功更新就算舊資料。 */
    val STALE_AFTER: Duration = Duration.ofHours(2)

    /** [staleAfter] 只有更新得比較慢的 AI 才需要另外給，見 [QuotaFreshnessLimits]。 */
    fun isStale(updatedAt: Instant?, now: Instant, staleAfter: Duration = STALE_AFTER): Boolean =
        updatedAt != null && Duration.between(updatedAt, now) > staleAfter

    /** 多久以前更新（整數小時，至少 1），畫面上「3 小時前更新」用。 */
    fun hoursAgo(updatedAt: Instant, now: Instant): Long =
        Duration.between(updatedAt, now).toHours().coerceAtLeast(1)
}
