package com.kmnexus.codexmeter.domain.status

import com.kmnexus.codexmeter.domain.model.ProviderId

/** 官方狀態頁的嚴重程度，對應 Atlassian Statuspage 的 indicator：none / minor / major / critical。 */
enum class ServiceStatusLevel { Operational, Minor, Major, Critical }

/** 某家 AI 官方服務目前的狀態。[description] 是狀態頁自己寫的一句話（英文），只拿來顯示。 */
data class ServiceStatus(val level: ServiceStatusLevel, val description: String?)

/**
 * 讀某家 AI 的官方服務狀態。
 * 沒有登記狀態頁、網路失敗、格式看不懂，一律回 null：畫面就不顯示狀態燈，其他功能照常。
 */
fun interface ServiceStatusReader {
    suspend fun read(providerId: ProviderId): ServiceStatus?
}
