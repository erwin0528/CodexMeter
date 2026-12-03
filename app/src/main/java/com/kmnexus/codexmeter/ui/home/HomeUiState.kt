package com.kmnexus.codexmeter.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.quota.QuotaWindowDisplayKind
import java.time.Instant

enum class HomeContentStatus {
    Unauthenticated,
    Loading,
    Fresh,
    PossiblyStale,
    Expired,
    AuthRequired,
    ErrorWithLastKnownGood,
    NoData,
}

enum class HomeQuotaStatus {
    Normal,
    Caution,
    Warning,
    Exhausted,
    Unavailable,
}

enum class HomeStatusTone {
    Neutral,
    Success,
    Warning,
    Danger,
}

enum class HomeActionKind {
    LoginToCodex,
}

data class HomeAccountUi(
    val localAccountId: com.kmnexus.codexmeter.domain.model.LocalAccountId? = null,
    val providerId: com.kmnexus.codexmeter.domain.model.ProviderId? = null,
    val displayName: String,
    val avatarInitial: String,
    val avatarColorKey: String,
    val planType: String?,
    val credits: HomeCreditsUi,
    @param:DrawableRes val providerIconResId: Int? = null,
)

/** One entry in the Home account selector (every local account, any provider). */
data class HomeAccountChoiceUi(
    val localAccountId: com.kmnexus.codexmeter.domain.model.LocalAccountId,
    val providerId: com.kmnexus.codexmeter.domain.model.ProviderId,
    val displayName: String,
    val avatarInitial: String,
    val avatarColorKey: String,
    @param:DrawableRes val providerIconResId: Int? = null,
    /** 主要額度（通常是 5 小時）還剩幾 %，首頁比較列用；沒資料為 null。 */
    val remainingPercent: Int? = null,
    /** 主要額度的用量節奏，決定比較列小圓點的顏色。 */
    val pace: com.kmnexus.codexmeter.widget.overview.QuotaPace =
        com.kmnexus.codexmeter.widget.overview.QuotaPace.Unknown,
)

sealed class HomeCreditsUi {
    data class Balance(val amount: Double) : HomeCreditsUi()
    object Unlimited : HomeCreditsUi()
    object Unavailable : HomeCreditsUi()
}

data class HomeActionUi(
    val kind: HomeActionKind,
    @get:StringRes val labelResId: Int,
)

data class HomeQuotaCardUi(
    val windowId: String,
    @get:StringRes val titleResId: Int,
    val displayKind: QuotaWindowDisplayKind,
    val usedPercent: Int?,
    val balanceAmount: String?,
    val balanceCurrency: String?,
    val usedCount: Int?,
    val limitCount: Int?,
    val subLabel: String?,
    val isPrimary: Boolean,
    val resetAt: Instant?,
    val status: HomeQuotaStatus,
    val tone: HomeStatusTone,
    @get:StringRes val statusLabelResId: Int,
    val originalBalanceAmount: String? = null,
    val originalBalanceCurrency: String? = null,
    val grantedBalance: String? = null,
    val toppedUpBalance: String? = null,
    /** 視窗長度（秒），吉祥物算用量節奏要用；餘額型沒有。 */
    val limitWindowSeconds: Int? = null,
    /** 週額度已經用光：這張短額度卡實際能用的是 0，恢復時間改看週重置。 */
    val cappedByWeekly: Boolean = false,
) {
    /** Remaining percent for PercentQuotaCard rendering (100 - usedPercent). */
    val percent: Int? get() = usedPercent?.let { 100 - it.coerceIn(0, 100) }
}

data class HomeTrendUi(
    @get:StringRes val titleResId: Int = R.string.home_trend_placeholder_title,
    @get:StringRes val descriptionResId: Int = R.string.home_trend_placeholder_description,
    @get:StringRes val metricLabelResId: Int = R.string.home_trend_metric_usage,
    val points: List<HomeTrendPointUi> = emptyList(),
    /** 有週額度時的節奏預測（照這速度重置時會剩多少）；沒有週額度為 null。 */
    val weeklyForecast: com.kmnexus.codexmeter.domain.quota.WeeklyPaceForecast? = null,
    /** 這個帳號有沒有週額度：有的話預測列一定佔位（沒資料也顯示「收集中」），高度不跳。 */
    val hasWeeklyWindow: Boolean = false,
    /** 主要短額度（例如 5 小時）的燃燒率；沒有短額度就 null（燃燒率列不顯示）。 */
    val burn: com.kmnexus.codexmeter.domain.quota.BurnRate.Forecast? = null,
    /** 有短額度時燃燒率列一定佔位（資料還沒到也顯示「收集中」），高度不跳。 */
    val showBurnRow: Boolean = false,
)

data class HomeTrendPointUi(
    val capturedAt: Instant,
    val usageValue: Double,
    val xPositionInWindow: Float? = null,
)

data class HomeLoadingUi(
    @get:StringRes val titleResId: Int,
    @get:StringRes val descriptionResId: Int,
)

data class HomeRefreshUi(
    @get:StringRes val titleResId: Int,
    @get:StringRes val descriptionResId: Int,
    @get:StringRes val buttonTextResId: Int,
    val lastSuccessfulRefreshAt: Instant?,
    val lastAttemptFinishedAt: Instant?,
)

data class HomeUiState(
    val contentStatus: HomeContentStatus,
    @get:StringRes val titleResId: Int = R.string.app_name,
    @get:StringRes val statusTitleResId: Int,
    @get:StringRes val statusDescriptionResId: Int,
    @get:StringRes val errorMessageResId: Int?,
    val account: HomeAccountUi?,
    /** Every selectable account for the top selector; hidden when it has fewer than two entries. */
    val accountChoices: List<HomeAccountChoiceUi> = emptyList(),
    val quotaCards: List<HomeQuotaCardUi> = emptyList(),
    val trend: HomeTrendUi,
    val loading: HomeLoadingUi?,
    val refresh: HomeRefreshUi,
    val primaryAction: HomeActionUi?,
    val secondaryAction: HomeActionUi?,
    val isRefreshing: Boolean,
    val manualRefreshSuccessCount: Int = 0,
) {
    /** Backward-compat computed property for the five-hour window card. */
    val fiveHourCard: HomeQuotaCardUi? get() = quotaCards.firstOrNull { it.windowId == "five_hour" }

    /** Backward-compat computed property for the weekly window card. */
    val weeklyCard: HomeQuotaCardUi? get() = quotaCards.firstOrNull { it.windowId == "weekly" }

    companion object {
        fun loading(): HomeUiState =
            HomeUiState(
                contentStatus = HomeContentStatus.Loading,
                statusTitleResId = R.string.home_state_loading_title,
                statusDescriptionResId = R.string.home_state_loading_description,
                errorMessageResId = null,
                account = null,
                quotaCards = emptyList(),
                trend = HomeTrendUi(),
                loading = HomeLoadingUi(
                    titleResId = R.string.home_loading_card_title,
                    descriptionResId = R.string.home_loading_card_description,
                ),
                refresh = HomeRefreshUi(
                    titleResId = R.string.home_state_loading_title,
                    descriptionResId = R.string.home_state_loading_description,
                    buttonTextResId = R.string.home_refreshing,
                    lastSuccessfulRefreshAt = null,
                    lastAttemptFinishedAt = null,
                ),
                primaryAction = null,
                secondaryAction = null,
                isRefreshing = true,
                manualRefreshSuccessCount = 0,
            )

        fun unauthenticated(isRefreshing: Boolean = false): HomeUiState =
            HomeUiState(
                contentStatus = HomeContentStatus.Unauthenticated,
                statusTitleResId = R.string.home_state_unauthenticated_title,
                statusDescriptionResId = R.string.home_state_unauthenticated_description,
                errorMessageResId = null,
                account = null,
                quotaCards = emptyList(),
                trend = HomeTrendUi(),
                loading = null,
                refresh = HomeRefreshUi(
                    titleResId = R.string.home_state_unauthenticated_title,
                    descriptionResId = R.string.home_state_unauthenticated_description,
                    buttonTextResId = if (isRefreshing) R.string.home_refreshing else R.string.home_refresh,
                    lastSuccessfulRefreshAt = null,
                    lastAttemptFinishedAt = null,
                ),
                primaryAction = HomeActionUi(
                    kind = HomeActionKind.LoginToCodex,
                    labelResId = R.string.home_login_to_codex,
                ),
                secondaryAction = null,
                isRefreshing = isRefreshing,
                manualRefreshSuccessCount = 0,
            )
    }
}
