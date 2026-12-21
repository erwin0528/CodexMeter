package com.kmnexus.codexmeter.widget

const val WIDGET_MAX_FIELDS = 4

data class WidgetQuotaConfiguration(
    val providerId: String? = null,
    val localAccountId: String? = null,
    val selectedWindowIds: List<String> = emptyList(),
) {
    val hasAccountOverride: Boolean
        get() = !providerId.isNullOrBlank() && !localAccountId.isNullOrBlank()

    val isDefault: Boolean
        get() = providerId.isNullOrBlank() && localAccountId.isNullOrBlank() && selectedWindowIds.isEmpty()

    fun accountMatches(providerId: String, localAccountId: String): Boolean =
        this.providerId == providerId && this.localAccountId == localAccountId
}

internal enum class WidgetConfigurationSection {
    Account,
    DisplayFields,
}

fun interface WidgetQuotaStateLoader {
    suspend fun loadWidgetQuotaState(configuration: WidgetQuotaConfiguration): WidgetQuotaState
}

/** 總覽小工具：一次取所有啟用中（含需要重新登入）的帳號狀態，依帳號清單順序。 */
fun interface WidgetOverviewLoader {
    suspend fun loadOverview(): List<WidgetQuotaState>
}
