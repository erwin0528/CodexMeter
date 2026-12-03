package com.kmnexus.codexmeter.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.providers.ProviderRegistry
import com.kmnexus.codexmeter.ui.quota.quotaWindowLabelRes
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaState
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaStatus
import com.kmnexus.codexmeter.domain.quota.Credits
import com.kmnexus.codexmeter.data.currency.ExchangeRateReader
import com.kmnexus.codexmeter.domain.currency.CurrencyPreferenceReader
import com.kmnexus.codexmeter.domain.currency.CurrencyPreferences
import com.kmnexus.codexmeter.domain.currency.ExchangeRates
import com.kmnexus.codexmeter.domain.currency.withConvertedBalance
import com.kmnexus.codexmeter.domain.quota.QuotaWindow
import com.kmnexus.codexmeter.domain.quota.QuotaWindowAvailability
import com.kmnexus.codexmeter.domain.quota.QuotaWindowDisplayKind
import com.kmnexus.codexmeter.domain.account.AccountListUseCase
import com.kmnexus.codexmeter.domain.account.NoopAccountListUseCase
import com.kmnexus.codexmeter.domain.account.DefaultAccountSelectUseCase
import com.kmnexus.codexmeter.domain.account.NoopDefaultAccountSelectUseCase
import com.kmnexus.codexmeter.domain.model.AccountStatus
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.settings.NotificationPreferenceReader
import com.kmnexus.codexmeter.domain.settings.NotificationPreferences
import com.kmnexus.codexmeter.ui.providerPlanDisplayName
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

fun interface HomeCurrentQuotaStateLoader {
    suspend fun loadCurrentState(): CurrentQuotaState
}

fun interface HomeRefreshUseCase {
    suspend fun refreshCurrentState(): CurrentQuotaState
}

data class HomeTrendQuery(
    val windowId: String,
    val displayKind: QuotaWindowDisplayKind,
    val useModelBucketSum: Boolean,
)

fun interface HomeTrendHistoryLoader {
    suspend fun loadTrend(accountId: LocalAccountId?, query: HomeTrendQuery): List<HomeTrendPointUi>

    /** 某個額度視窗從 [since] 之後的（時間, 剩餘 %），算燃燒率用；沒有就空的。 */
    suspend fun loadWindowSamples(
        accountId: LocalAccountId?,
        windowId: String,
        since: Instant,
    ): List<Pair<Instant, Int>> = emptyList()

    /** 所有帳號最近 12 週的清碗熱力圖（帳號頁用）；沒有就空的。 */
    suspend fun loadUsageHeatmap(): List<com.kmnexus.codexmeter.domain.quota.UsageHeatmap.Cell> = emptyList()
}

private object NoopHomeCurrentQuotaStateLoader : HomeCurrentQuotaStateLoader {
    override suspend fun loadCurrentState(): CurrentQuotaState =
        com.kmnexus.codexmeter.domain.quota.CurrentQuotaStateFactory().create(
            account = null,
            latestSnapshot = null,
            latestAttempt = null,
            now = Instant.EPOCH,
        )
}

private object NoopHomeRefreshUseCase : HomeRefreshUseCase {
    override suspend fun refreshCurrentState(): CurrentQuotaState =
        NoopHomeCurrentQuotaStateLoader.loadCurrentState()
}

private object NoopHomeTrendHistoryLoader : HomeTrendHistoryLoader {
    override suspend fun loadTrend(accountId: LocalAccountId?, query: HomeTrendQuery): List<HomeTrendPointUi> = emptyList()
}

private object DefaultHomeNotificationPreferenceReader : NotificationPreferenceReader {
    override suspend fun notificationPreferences(): NotificationPreferences = NotificationPreferences()
}

private object DefaultHomeCurrencyPreferenceReader : CurrencyPreferenceReader {
    override suspend fun currencyPreferences(): CurrencyPreferences = CurrencyPreferences()
}

private object DefaultHomeExchangeRateReader : ExchangeRateReader {
    override suspend fun currentRates(): ExchangeRates? = null
}

class HomeViewModel(
    private val currentQuotaStateLoader: HomeCurrentQuotaStateLoader = NoopHomeCurrentQuotaStateLoader,
    private val refreshUseCase: HomeRefreshUseCase = NoopHomeRefreshUseCase,
    private val trendHistoryLoader: HomeTrendHistoryLoader = NoopHomeTrendHistoryLoader,
    private val notificationPreferenceReader: NotificationPreferenceReader = DefaultHomeNotificationPreferenceReader,
    private val currencyPreferenceReader: CurrencyPreferenceReader = DefaultHomeCurrencyPreferenceReader,
    private val exchangeRateReader: ExchangeRateReader = DefaultHomeExchangeRateReader,
    private val accountListUseCase: AccountListUseCase = NoopAccountListUseCase,
    private val defaultAccountSelectUseCase: DefaultAccountSelectUseCase = NoopDefaultAccountSelectUseCase,
    private val workdayModeReader: suspend () -> com.kmnexus.codexmeter.domain.quota.WorkdayMode =
        { com.kmnexus.codexmeter.domain.quota.WorkdayMode.DEFAULT },
) : ViewModel() {
    private var workdayMode = com.kmnexus.codexmeter.domain.quota.WorkdayMode.DEFAULT
    private val _uiState = MutableStateFlow(HomeUiState.loading())
    private var currentTrendAccountId: LocalAccountId? = null
    private var currentTrendQuery: HomeTrendQuery? = null
    private var notificationPreferences = NotificationPreferences()
    private var currencyPreferences: CurrencyPreferences = CurrencyPreferences()
    private var exchangeRates: ExchangeRates? = null
    private val trendPointsByAccount = mutableMapOf<LocalAccountId?, List<HomeTrendPointUi>>()
    private var currentStateLoadJob: Job? = null
    private var trendLoadJob: Job? = null
    private var accountListLoadJob: Job? = null
    private var selectAccountJob: Job? = null
    private var manualRefreshSuccessCount = 0

    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun updateCurrentQuotaState(state: CurrentQuotaState, isRefreshing: Boolean = false) {
        currentTrendAccountId = state.account?.localAccountId
        currentTrendQuery = state.trendWindow()?.toTrendQuery()
        clearTrendCacheFor(currentTrendAccountId)
        _uiState.value = mapToUiState(state = state, isRefreshing = isRefreshing)
        if (state.account != null && currentTrendQuery != null) {
            loadTrend()
        }
    }

    /**
     * Loads the latest persisted snapshot for display. Deliberately does NOT hit the network: opening
     * Home (and every ON_RESUME / tab re-entry) must not trigger an API refresh, which previously
     * caused frequent calls when switching pages. Freshness comes from manual pull-to-refresh and the
     * periodic background worker; this only reflects whatever those have already written.
     */
    fun loadCurrentState() {
        loadAccountChoices()
        if (currentStateLoadJob?.isActive == true) {
            return
        }
        currentStateLoadJob = viewModelScope.launch {
            loadNotificationPreferences()
            workdayMode = runCatching { workdayModeReader() }.getOrDefault(workdayMode)
            val persistedState = loadPersistedCurrentStateOrNull()
            if (persistedState != null) {
                updateCurrentQuotaState(state = persistedState, isRefreshing = false)
            } else {
                _uiState.value = _uiState.value.copy(isRefreshing = false)
            }
        }
    }

    /**
     * The Home selector's only job: pick a different default account. Two reload moments:
     * - when the selection write is durably saved → render the newly selected account's cached
     *   snapshot and trend (store reads may themselves suspend, so no speculative earlier load);
     * - when the post-selection refresh finishes → swap in the freshly persisted snapshot.
     * Reading the stored selection each time keeps this correct when selections arrive back to back.
     */
    fun selectAccount(providerId: ProviderId, localAccountId: LocalAccountId) {
        val previousJob = selectAccountJob
        previousJob?.cancel()
        selectAccountJob = viewModelScope.launch {
            previousJob?.join()
            val saved = try {
                defaultAccountSelectUseCase.persistDefaultAccountSelection(providerId, localAccountId)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                false
            }
            if (!saved) {
                return@launch
            }
            currentStateLoadJob?.join()
            loadCurrentState()
            try {
                defaultAccountSelectUseCase.refreshSelectedAccount(providerId, localAccountId)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                return@launch
            }
            currentStateLoadJob?.join()
            loadCurrentState()
        }
    }

    private fun loadAccountChoices() {
        if (accountListLoadJob?.isActive == true) return
        accountListLoadJob = viewModelScope.launch {
            val choices = try {
                val result = accountListUseCase.loadAccounts()
                result.accounts
                    .filterNot { it.status == AccountStatus.Deleted }
                    .map { account ->
                        val quota = HomeAccountChoiceQuota.from(result.latestQuotaSnapshots[account.localAccountId])
                        HomeAccountChoiceUi(
                            localAccountId = account.localAccountId,
                            providerId = account.providerId,
                            displayName = account.displayName,
                            avatarInitial = account.avatarInitial,
                            avatarColorKey = account.avatarColorKey,
                            providerIconResId = ProviderRegistry.iconFor(account.providerId),
                            remainingPercent = quota.remainingPercent,
                            pace = quota.pace,
                        )
                    }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                emptyList()
            }
            _uiState.value = _uiState.value.copy(accountChoices = choices)
        }
    }

    fun refreshNow() {
        _uiState.value = _uiState.value.copy(isRefreshing = true)
        viewModelScope.launch {
            loadNotificationPreferences()
            val refreshedState = refreshUseCase.refreshCurrentState()
            if (refreshedState.status.isRefreshSweepSuccess()) {
                manualRefreshSuccessCount += 1
            }
            updateCurrentQuotaState(refreshedState)
            // 刷新後比較列的百分比也要跟著更新
            loadAccountChoices()
        }
    }

    private suspend fun loadNotificationPreferences() {
        runCatching {
            notificationPreferenceReader.notificationPreferences()
        }.onSuccess { preferences ->
            notificationPreferences = preferences
        }
        currencyPreferences = currencyPreferenceReader.currencyPreferences()
        exchangeRates = exchangeRateReader.currentRates()
    }

    /** Test-only: populate preference fields via injected readers without triggering a full state load. */
    internal suspend fun loadPreferencesForTest() {
        notificationPreferences = notificationPreferenceReader.notificationPreferences()
        currencyPreferences = currencyPreferenceReader.currencyPreferences()
        exchangeRates = exchangeRateReader.currentRates()
    }

    private suspend fun loadPersistedCurrentStateOrNull(): CurrentQuotaState? =
        try {
            currentQuotaStateLoader.loadCurrentState()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        }

    fun mapToUiState(
        state: CurrentQuotaState,
        isRefreshing: Boolean = false,
    ): HomeUiState {
        if (state.status == CurrentQuotaStatus.Unauthenticated) {
            return HomeUiState.unauthenticated(isRefreshing = isRefreshing)
                .copy(accountChoices = _uiState.value.accountChoices)
        }

        val contentStatus = state.status.toHomeStatus()
        val statusTitleResId = state.statusTitleResId()
        val statusDescriptionResId = state.statusDescriptionResId()
        val allWindows = state.allWindows()
        val quotaCards = allWindows
            // A slot the provider simply did not send (Codex without a secondary_window) is noise as a
            // "--" placeholder card; decode failures stay visible so a broken payload is noticeable.
            .filterNot { it.availability == QuotaWindowAvailability.Missing }
            .map { it.withConvertedBalance(currencyPreferences.targetCurrency, exchangeRates) }
            .map { window -> window.toQuotaCard() }
            .linkedToWeekly()
        val effectiveRefreshing = isRefreshing || state.status == CurrentQuotaStatus.Loading

        return HomeUiState(
            contentStatus = contentStatus,
            statusTitleResId = statusTitleResId,
            statusDescriptionResId = statusDescriptionResId,
            errorMessageResId = state.error?.safeMessageKey?.toErrorMessageResId(),
            account = state.account?.let {
                HomeAccountUi(
                    localAccountId = it.localAccountId,
                    providerId = it.providerId,
                    displayName = it.displayName,
                    avatarInitial = it.avatarInitial,
                    avatarColorKey = it.avatarColorKey,
                    planType = providerPlanDisplayName(it.providerId, state.snapshot?.planType),
                    credits = state.snapshot?.credits.toHomeCredits(),
                    providerIconResId = ProviderRegistry.iconFor(it.providerId),
                )
            },
            accountChoices = _uiState.value.accountChoices,
            quotaCards = quotaCards,
            trend = HomeTrendUi(
                metricLabelResId = state.trendWindow()?.displayKind.metricLabelResId(),
                points = trendPointsByAccount[state.account?.localAccountId].orEmpty(),
                weeklyForecast = weeklyForecastFor(quotaCards),
                hasWeeklyWindow = quotaCards.any { it.isWeeklyPercentCard() },
                burn = _uiState.value.trend.burn,
                showBurnRow = quotaCards.any {
                    it.displayKind != QuotaWindowDisplayKind.Balance && !it.isWeeklyPercentCard() &&
                        it.limitWindowSeconds != null
                },
            ),
            loading = if (
                state.status == CurrentQuotaStatus.Loading &&
                quotaCards.isEmpty()
            ) {
                HomeLoadingUi(
                    titleResId = R.string.home_loading_card_title,
                    descriptionResId = R.string.home_loading_card_description,
                )
            } else {
                null
            },
            refresh = HomeRefreshUi(
                titleResId = if (effectiveRefreshing) R.string.home_state_loading_title else statusTitleResId,
                descriptionResId = if (effectiveRefreshing) {
                    R.string.home_state_loading_description
                } else {
                    statusDescriptionResId
                },
                buttonTextResId = if (effectiveRefreshing) R.string.home_refreshing else R.string.home_refresh,
                lastSuccessfulRefreshAt = state.snapshot?.fetchedAt ?: state.account?.lastSuccessfulRefreshAt,
                lastAttemptFinishedAt = state.latestAttempt?.finishedAt,
            ),
            primaryAction = state.primaryAction(),
            secondaryAction = state.secondaryAction(),
            isRefreshing = effectiveRefreshing,
            manualRefreshSuccessCount = manualRefreshSuccessCount,
        )
    }

    private fun CurrentQuotaStatus.toHomeStatus(): HomeContentStatus =
        when (this) {
            CurrentQuotaStatus.Unauthenticated -> HomeContentStatus.Unauthenticated
            CurrentQuotaStatus.Loading -> HomeContentStatus.Loading
            CurrentQuotaStatus.Fresh -> HomeContentStatus.Fresh
            CurrentQuotaStatus.PossiblyStale -> HomeContentStatus.PossiblyStale
            CurrentQuotaStatus.Expired -> HomeContentStatus.Expired
            CurrentQuotaStatus.AuthRequired -> HomeContentStatus.AuthRequired
            CurrentQuotaStatus.ErrorWithLastKnownGood -> HomeContentStatus.ErrorWithLastKnownGood
            CurrentQuotaStatus.NoData -> HomeContentStatus.NoData
        }

    private fun CurrentQuotaStatus.isRefreshSweepSuccess(): Boolean =
        this == CurrentQuotaStatus.Fresh || this == CurrentQuotaStatus.PossiblyStale

    private fun CurrentQuotaState.statusTitleResId(): Int =
        when (status) {
            CurrentQuotaStatus.Unauthenticated -> R.string.home_state_unauthenticated_title
            CurrentQuotaStatus.Loading -> R.string.home_state_loading_title
            CurrentQuotaStatus.Fresh -> R.string.home_state_fresh_title
            CurrentQuotaStatus.PossiblyStale -> R.string.home_state_possibly_stale_title
            CurrentQuotaStatus.Expired -> R.string.home_state_expired_title
            CurrentQuotaStatus.AuthRequired -> R.string.home_state_auth_required_title
            CurrentQuotaStatus.ErrorWithLastKnownGood -> R.string.home_state_error_lkg_title
            CurrentQuotaStatus.NoData -> R.string.home_state_no_data_title
        }

    private fun CurrentQuotaState.statusDescriptionResId(): Int =
        when (status) {
            CurrentQuotaStatus.Unauthenticated -> R.string.home_state_unauthenticated_description
            CurrentQuotaStatus.Loading -> R.string.home_state_loading_description
            CurrentQuotaStatus.Fresh -> R.string.home_state_fresh_description
            CurrentQuotaStatus.PossiblyStale -> R.string.home_state_possibly_stale_description
            CurrentQuotaStatus.Expired -> R.string.home_state_expired_description
            CurrentQuotaStatus.AuthRequired -> R.string.home_state_auth_required_description
            CurrentQuotaStatus.ErrorWithLastKnownGood -> R.string.home_state_error_lkg_description
            CurrentQuotaStatus.NoData -> R.string.home_state_no_data_description
        }

    private fun CurrentQuotaState.primaryAction(): HomeActionUi? =
        when (status) {
            CurrentQuotaStatus.Unauthenticated,
            CurrentQuotaStatus.AuthRequired -> HomeActionUi(
                kind = HomeActionKind.LoginToCodex,
                labelResId = R.string.home_login_to_codex,
            )
            else -> null
        }

    private fun CurrentQuotaState.secondaryAction(): HomeActionUi? = null

    private fun CurrentQuotaState.allWindows(): List<QuotaWindow> =
        (listOfNotNull(primaryWindow) + secondaryWindows).distinctBy { it.windowId.value }

    private fun loadTrend() {
        val accountId = currentTrendAccountId
        val query = currentTrendQuery ?: return
        trendLoadJob?.cancel()
        trendLoadJob = viewModelScope.launch {
            val points = try {
                trendHistoryLoader.loadTrend(accountId = accountId, query = query)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                emptyList()
            }
            trendPointsByAccount[accountId] = points
            val burn = burnForecastFor(accountId, _uiState.value.quotaCards)
            if (currentTrendAccountId == accountId) {
                _uiState.value = _uiState.value.copy(
                    trend = _uiState.value.trend.copy(points = points, burn = burn),
                )
            }
        }
    }

    /** 主要短額度（例如 5 小時）這一輪的燃燒率；沒有短額度或資料不夠就 null。 */
    private suspend fun burnForecastFor(
        accountId: LocalAccountId?,
        cards: List<HomeQuotaCardUi>,
    ): com.kmnexus.codexmeter.domain.quota.BurnRate.Forecast? {
        val card = cards.firstOrNull {
            it.displayKind != QuotaWindowDisplayKind.Balance && !it.isWeeklyPercentCard() &&
                it.resetAt != null && it.limitWindowSeconds != null && it.percent != null && !it.cappedByWeekly
        } ?: return null
        val resetAt = requireNotNull(card.resetAt)
        val cycleStart = resetAt.minusSeconds(requireNotNull(card.limitWindowSeconds).toLong())
        val samples = runCatching { trendHistoryLoader.loadWindowSamples(accountId, card.windowId, cycleStart) }
            .getOrDefault(emptyList())
        return com.kmnexus.codexmeter.domain.quota.BurnRate.forecast(
            samples = samples,
            remaining = requireNotNull(card.percent),
            resetAt = resetAt,
            now = Instant.now(),
        )
    }

    private fun clearTrendCacheFor(accountId: LocalAccountId?) {
        trendPointsByAccount.remove(accountId)
    }

    // The trend follows the window the user sees as primary. CurrentQuotaState.primaryWindow is only
    // non-null when the snapshot contains the globally-configured primary window id (default
    // "five_hour"), which never matches non-Codex providers (DeepSeek "balance", Antigravity families,
    // etc.). Fall back to the snapshot's own primary-candidate window so every provider charts usage.
    private fun CurrentQuotaState.trendWindow(): QuotaWindow? =
        primaryWindow
            ?: secondaryWindows.firstOrNull { it.isPrimaryCandidate }
            ?: secondaryWindows.firstOrNull()

    private fun QuotaWindow.toTrendQuery(): HomeTrendQuery =
        HomeTrendQuery(
            windowId = windowId.value,
            displayKind = displayKind,
            useModelBucketSum = usesModelBucketSum,
        )

    private fun QuotaWindowDisplayKind?.metricLabelResId(): Int =
        when (this) {
            QuotaWindowDisplayKind.Balance -> R.string.home_trend_metric_spend
            QuotaWindowDisplayKind.UsageCount -> R.string.home_trend_metric_calls
            else -> R.string.home_trend_metric_usage
        }

    private fun QuotaWindow.toQuotaCard(): HomeQuotaCardUi {
        val quotaStatus = toQuotaStatus()
        return HomeQuotaCardUi(
            windowId = windowId.value,
            titleResId = quotaWindowLabelRes(windowId.value, limitWindowSeconds),
            displayKind = displayKind,
            usedPercent = usedPercent,
            balanceAmount = balanceAmount,
            balanceCurrency = balanceCurrency,
            usedCount = usedCount,
            limitCount = limitCount,
            subLabel = subLabel,
            isPrimary = isPrimaryCandidate,
            resetAt = resetAt,
            status = quotaStatus,
            tone = quotaStatus.toTone(),
            statusLabelResId = quotaStatus.labelResId(),
            originalBalanceAmount = originalBalanceAmount,
            originalBalanceCurrency = originalBalanceCurrency,
            grantedBalance = grantedBalance,
            toppedUpBalance = toppedUpBalance,
            limitWindowSeconds = limitWindowSeconds,
        )
    }

    private fun QuotaWindow.toQuotaStatus(): HomeQuotaStatus {
        if (!availability.isPresentable) return HomeQuotaStatus.Unavailable
        if (displayKind == QuotaWindowDisplayKind.Balance) {
            val amount = balanceAmount?.toDoubleOrNull() ?: return HomeQuotaStatus.Unavailable
            return when {
                availability == QuotaWindowAvailability.Depleted -> HomeQuotaStatus.Exhausted
                amount <= 0.0 -> HomeQuotaStatus.Exhausted
                amount <= notificationPreferences.balanceWarningThreshold -> HomeQuotaStatus.Warning
                amount <= notificationPreferences.balanceCautionThreshold -> HomeQuotaStatus.Caution
                else -> HomeQuotaStatus.Normal
            }
        }
        val percent = displayPercent ?: return HomeQuotaStatus.Unavailable
        return when {
            availability == QuotaWindowAvailability.Depleted -> HomeQuotaStatus.Exhausted
            percent <= notificationPreferences.limitThreshold -> HomeQuotaStatus.Exhausted
            percent <= notificationPreferences.warningThreshold -> HomeQuotaStatus.Warning
            percent <= notificationPreferences.cautionThreshold -> HomeQuotaStatus.Caution
            else -> HomeQuotaStatus.Normal
        }
    }

    internal fun testQuotaStatusFor(window: QuotaWindow): HomeQuotaStatus =
        window.withConvertedBalance(currencyPreferences.targetCurrency, exchangeRates).toQuotaStatus()

    private fun Credits?.toHomeCredits(): HomeCreditsUi =
        when {
            this == null || !hasCredits -> HomeCreditsUi.Unavailable
            unlimited -> HomeCreditsUi.Unlimited
            balance != null -> HomeCreditsUi.Balance(balance)
            else -> HomeCreditsUi.Unavailable
        }

    private fun HomeQuotaStatus.toTone(): HomeStatusTone =
        when (this) {
            HomeQuotaStatus.Normal -> HomeStatusTone.Success
            HomeQuotaStatus.Caution -> HomeStatusTone.Warning
            HomeQuotaStatus.Warning -> HomeStatusTone.Danger
            HomeQuotaStatus.Exhausted -> HomeStatusTone.Danger
            HomeQuotaStatus.Unavailable -> HomeStatusTone.Neutral
        }

    private fun HomeQuotaStatus.labelResId(): Int =
        when (this) {
            HomeQuotaStatus.Normal -> R.string.home_quota_status_normal
            HomeQuotaStatus.Caution -> R.string.home_quota_status_caution
            HomeQuotaStatus.Warning -> R.string.home_quota_status_warning
            HomeQuotaStatus.Exhausted -> R.string.home_quota_status_exhausted
            HomeQuotaStatus.Unavailable -> R.string.home_quota_status_unavailable
        }

    /**
     * 週額度用光時，其他較短的額度卡跟著歸零、恢復時間改成週重置（不然會誤以為 5 小時額度還能用）。
     */
    private fun List<HomeQuotaCardUi>.linkedToWeekly(): List<HomeQuotaCardUi> {
        val weekly = firstOrNull { it.isWeeklyPercentCard() } ?: return this
        return map { card ->
            val shorter = card !== weekly && card.displayKind != QuotaWindowDisplayKind.Balance &&
                (card.limitWindowSeconds?.toLong() ?: Long.MAX_VALUE) < WEEK_SECONDS
            if (!shorter) return@map card
            val effective = com.kmnexus.codexmeter.domain.quota.EffectiveQuota.resolve(
                shortRemaining = card.percent,
                shortResetAt = card.resetAt,
                weeklyRemaining = weekly.percent,
                weeklyResetAt = weekly.resetAt,
            )
            if (!effective.weeklyExhausted) return@map card
            card.copy(usedPercent = 100, resetAt = effective.resetAt, cappedByWeekly = effective.cappedByWeekly)
        }
    }

    /** 首頁 7 天卡的週預測：跟帳號頁同一套算法，上班日照設定。 */
    private fun weeklyForecastFor(
        cards: List<HomeQuotaCardUi>,
    ): com.kmnexus.codexmeter.domain.quota.WeeklyPaceForecast? {
        val weekly = cards.firstOrNull { it.isWeeklyPercentCard() && it.usedPercent != null && it.resetAt != null }
            ?: return null
        return com.kmnexus.codexmeter.domain.quota.WeeklyUsagePace.forecast(
            usedPercent = requireNotNull(weekly.usedPercent),
            resetAt = requireNotNull(weekly.resetAt),
            windowSeconds = WEEK_SECONDS,
            now = Instant.now(),
            zone = java.time.ZoneId.systemDefault(),
            activeDays = workdayMode.activeDays,
        )
    }

    private fun HomeQuotaCardUi.isWeeklyPercentCard(): Boolean =
        limitWindowSeconds?.toLong() == WEEK_SECONDS && displayKind != QuotaWindowDisplayKind.Balance

    private fun String.toErrorMessageResId(): Int =
        when (this) {
            "error_auth_required" -> R.string.error_auth_required
            "error_network" -> R.string.error_network
            "error_rate_limited" -> R.string.error_rate_limited
            "error_provider_changed" -> R.string.error_provider_changed
            else -> R.string.error_unknown
        }

    companion object {
        fun factory(
            currentQuotaStateLoader: HomeCurrentQuotaStateLoader,
            refreshUseCase: HomeRefreshUseCase,
            trendHistoryLoader: HomeTrendHistoryLoader = NoopHomeTrendHistoryLoader,
            notificationPreferenceReader: NotificationPreferenceReader = DefaultHomeNotificationPreferenceReader,
            currencyPreferenceReader: CurrencyPreferenceReader = DefaultHomeCurrencyPreferenceReader,
            exchangeRateReader: ExchangeRateReader = DefaultHomeExchangeRateReader,
            accountListUseCase: AccountListUseCase = NoopAccountListUseCase,
            defaultAccountSelectUseCase: DefaultAccountSelectUseCase = NoopDefaultAccountSelectUseCase,
            workdayModeReader: suspend () -> com.kmnexus.codexmeter.domain.quota.WorkdayMode =
                { com.kmnexus.codexmeter.domain.quota.WorkdayMode.DEFAULT },
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HomeViewModel(
                        currentQuotaStateLoader = currentQuotaStateLoader,
                        refreshUseCase = refreshUseCase,
                        trendHistoryLoader = trendHistoryLoader,
                        notificationPreferenceReader = notificationPreferenceReader,
                        currencyPreferenceReader = currencyPreferenceReader,
                        exchangeRateReader = exchangeRateReader,
                        accountListUseCase = accountListUseCase,
                        defaultAccountSelectUseCase = defaultAccountSelectUseCase,
                        workdayModeReader = workdayModeReader,
                    ) as T
            }

    }
}

private const val DAYS_PER_WEEK = 7L
private val WEEK_SECONDS = java.time.Duration.ofDays(DAYS_PER_WEEK).seconds
