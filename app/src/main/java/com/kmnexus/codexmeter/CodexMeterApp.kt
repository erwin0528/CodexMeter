package com.kmnexus.codexmeter

import com.kmnexus.codexmeter.domain.cat.catHeadSignal
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import android.app.Application
import androidx.work.Configuration
import com.kmnexus.codexmeter.BuildConfig
import com.kmnexus.codexmeter.app.AppContainer
import com.kmnexus.codexmeter.core.i18n.AppLocaleController
import com.kmnexus.codexmeter.domain.account.AccountDeleteUseCase
import com.kmnexus.codexmeter.domain.account.AccountListUseCase
import com.kmnexus.codexmeter.domain.account.AccountRenameUseCase
import com.kmnexus.codexmeter.domain.account.DefaultAccountSelectUseCase
import com.kmnexus.codexmeter.data.currency.ExchangeRateReader
import com.kmnexus.codexmeter.domain.auth.ApiKeyLoginUseCase
import com.kmnexus.codexmeter.domain.auth.SessionLoginUseCase
import com.kmnexus.codexmeter.domain.currency.CurrencyPreferenceReader
import com.kmnexus.codexmeter.domain.currency.CurrencyPreferenceStore
import com.kmnexus.codexmeter.domain.auth.DeviceCodeLoginController
import com.kmnexus.codexmeter.domain.auth.DeviceCodeLoginNotifier
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.settings.DEFAULT_REFRESH_INTERVAL_MINUTES
import com.kmnexus.codexmeter.domain.settings.NotificationPreferenceStore
import com.kmnexus.codexmeter.domain.settings.PrimaryQuotaWindowPreferenceStore
import com.kmnexus.codexmeter.domain.settings.QuotaHistoryClearUseCase
import com.kmnexus.codexmeter.domain.settings.RetentionPreferenceStore
import com.kmnexus.codexmeter.domain.theme.AppearancePreferenceStore
import com.kmnexus.codexmeter.domain.theme.ThemeMode
import com.kmnexus.codexmeter.domain.update.AppUpdateCheckUseCase
import com.kmnexus.codexmeter.domain.update.AppUpdateDownloadUseCase
import com.kmnexus.codexmeter.domain.update.AppUpdateNotifier
import com.kmnexus.codexmeter.domain.update.UpdatePreferenceStore
import com.kmnexus.codexmeter.providers.ProviderRegistry
import com.kmnexus.codexmeter.refresh.ExchangeRateRefresher
import com.kmnexus.codexmeter.refresh.QuotaRefreshDependenciesProvider
import com.kmnexus.codexmeter.refresh.RefreshCoordinator
import com.kmnexus.codexmeter.ui.home.HomeCurrentQuotaStateLoader
import com.kmnexus.codexmeter.ui.home.HomeRefreshUseCase
import com.kmnexus.codexmeter.ui.home.HomeTrendHistoryLoader
import com.kmnexus.codexmeter.refresh.RefreshWorkScheduler
import com.kmnexus.codexmeter.refresh.WidgetRefreshTick
import com.kmnexus.codexmeter.app.NotificationWindowChoicesLoader
import com.kmnexus.codexmeter.ui.account.AccountQuotaAlertEvaluationRequester
import com.kmnexus.codexmeter.ui.settings.SettingsBackgroundRefreshStatusReader
import com.kmnexus.codexmeter.ui.settings.SettingsDiagnosticsReader
import com.kmnexus.codexmeter.update.UpdateCheckDependenciesProvider
import com.kmnexus.codexmeter.update.UpdateCheckWorkScheduler
import com.kmnexus.codexmeter.widget.WidgetQuotaStateLoader
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CodexMeterApp :
    Application(),
    Configuration.Provider,
    QuotaRefreshDependenciesProvider,
    UpdateCheckDependenciesProvider {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val appContainer: AppContainer by lazy {
        AppContainer.create(this)
    }

    override val workManagerConfiguration: Configuration =
        Configuration.Builder().build()

    override val refreshCoordinator: RefreshCoordinator
        get() = appContainer.refreshCoordinator

    override val exchangeRateRefresher: ExchangeRateRefresher
        get() = appContainer.exchangeRateRefresher

    val accountListUseCase: AccountListUseCase
        get() = appContainer.accountListUseCase

    val accountDeleteUseCase: AccountDeleteUseCase
        get() = appContainer.accountDeleteUseCase

    val defaultAccountSelectUseCase: DefaultAccountSelectUseCase
        get() = appContainer.defaultAccountSelectUseCase

    val accountRenameUseCase: AccountRenameUseCase
        get() = appContainer.accountRenameUseCase

    val accountRefreshAllUseCase: com.kmnexus.codexmeter.ui.account.AccountRefreshAllUseCase
        get() = appContainer.accountRefreshAllUseCase

    val accountQuotaAlertEvaluationRequester: AccountQuotaAlertEvaluationRequester
        get() = appContainer.accountQuotaAlertEvaluationRequester

    val homeCurrentQuotaStateLoader: HomeCurrentQuotaStateLoader
        get() = appContainer.homeCurrentQuotaStateLoader

    val homeRefreshUseCase: HomeRefreshUseCase
        get() = appContainer.homeRefreshUseCase

    val deviceCodeLoginController: DeviceCodeLoginController
        get() = appContainer.deviceCodeLoginController

    val deviceCodeLoginControllers: Map<ProviderId, DeviceCodeLoginController>
        get() = appContainer.deviceCodeLoginControllers

    val deviceCodeLoginNotifiers: Map<ProviderId, DeviceCodeLoginNotifier>
        get() = appContainer.deviceCodeLoginNotifiers

    val deviceCodeLoginNotifier: DeviceCodeLoginNotifier
        get() = appContainer.deviceCodeLoginNotifier

    val retentionPreferenceStore: RetentionPreferenceStore
        get() = appContainer.retentionPreferences

    val notificationPreferenceStore: NotificationPreferenceStore
        get() = appContainer.notificationPreferences

    val primaryQuotaWindowPreferenceStore: PrimaryQuotaWindowPreferenceStore
        get() = appContainer.primaryQuotaWindowPreferences

    val quotaHistoryClearUseCase: QuotaHistoryClearUseCase
        get() = appContainer.quotaHistoryClearUseCase

    val homeTrendHistoryLoader: HomeTrendHistoryLoader
        get() = appContainer.homeTrendHistoryLoader

    /** 首頁官方服務狀態燈用；只打各家公開狀態頁，不帶任何帳號資料。 */
    val serviceStatusReader: com.kmnexus.codexmeter.domain.status.ServiceStatusReader by lazy {
        com.kmnexus.codexmeter.data.status.StatusPageServiceStatusReader(
            com.kmnexus.codexmeter.core.network.ProviderHttpClient(),
        )
    }

    val backgroundRefreshStatusReader: SettingsBackgroundRefreshStatusReader
        get() = appContainer.backgroundRefreshStatusReader

    val settingsDiagnosticsReader: SettingsDiagnosticsReader
        get() = appContainer.settingsDiagnosticsReader

    val appUpdateChecker: AppUpdateCheckUseCase
        get() = appContainer.appUpdateChecker

    val appUpdateDownloader: AppUpdateDownloadUseCase
        get() = appContainer.appUpdateDownloader

    override val appUpdateCheck: AppUpdateCheckUseCase
        get() = appContainer.appUpdateChecker

    override val updatePreferenceStore: UpdatePreferenceStore
        get() = appContainer.updatePreferenceStore

    override val appUpdateNotifier: AppUpdateNotifier
        get() = appContainer.appUpdateNotifier

    override val currentVersionName: String
        get() = BuildConfig.VERSION_NAME

    val widgetQuotaStateLoader: WidgetQuotaStateLoader
        get() = appContainer.widgetQuotaStateLoader

    val widgetOverviewLoader: com.kmnexus.codexmeter.widget.WidgetOverviewLoader
        get() = appContainer.widgetOverviewLoader

    val apiKeyLoginUseCase: SessionLoginUseCase
        get() = appContainer.apiKeyLoginUseCase

    val currencyPreferenceReader: CurrencyPreferenceReader
        get() = appContainer.currencyPreferences

    val currencyPreferenceStore: CurrencyPreferenceStore
        get() = appContainer.currencyPreferences

    val exchangeRateReader: ExchangeRateReader
        get() = appContainer.exchangeRateRepository

    val museReadingInbox: com.kmnexus.codexmeter.domain.muse.MuseReadingInbox
        get() = appContainer.museReadingInbox

    val notificationWindowChoicesLoader: NotificationWindowChoicesLoader
        get() = appContainer.notificationWindowChoicesLoader

    val appearancePreferenceStore: AppearancePreferenceStore
        get() = appContainer.appearancePreferences

    /** 額度貓的記憶存在外觀設定同一個檔案裡。 */
    val catMemoryStore: com.kmnexus.codexmeter.domain.cat.CatMemoryStore by lazy {
        appContainer.appearancePreferences as? com.kmnexus.codexmeter.domain.cat.CatMemoryStore
            ?: com.kmnexus.codexmeter.domain.cat.InMemoryCatMemoryStore()
    }

    val initialThemeMode: ThemeMode
        get() = appContainer.initialThemeMode

    internal val debugFixtureBridge: com.kmnexus.codexmeter.app.DebugFixtureBridge?
        get() = appContainer.debugFixtureBridge

    override fun onCreate() {
        super.onCreate()
        AppLocaleController.ensureFollowsSystemLocale(this)
        appContainer.startupMaintenance.start(applicationScope)
        // 長按桌面圖示的捷徑（新增帳號、看全部帳號）
        com.kmnexus.codexmeter.app.LauncherShortcuts.publish(this)
        val scheduler = RefreshWorkScheduler.from(this)
        applicationScope.launch {
            registerRefreshWork(scheduler, refreshIntervalMinutes())
        }
        val updateScheduler = UpdateCheckWorkScheduler.from(this)
        applicationScope.launch {
            val autoCheck = runCatching {
                appContainer.updatePreferenceStore.preferences().autoCheckEnabled
            }.getOrDefault(true)
            updateScheduler.setAutoCheckEnabled(autoCheck)
        }
        // 額度貓的顯示設定（特效等級、黑貓在不在家、桌面偷餵）或小工具透明度一改，就重發常駐通知、重畫小工具，
        // 貓頭立刻跟著變，不用等下一次背景刷新。第一筆是開 App 時的現況，跳過不重發。
        applicationScope.launch {
            kotlinx.coroutines.flow.combine(
                appearancePreferenceStore.catEffects,
                catMemoryStore.memory.map { it.catHeadSignal() },
                appearancePreferenceStore.widgetOpacity,
            ) { effects, signal, opacity -> Triple(effects, signal, opacity) }
                .distinctUntilChanged()
                .drop(1)
                .collect { runCatching { appContainer.republishCurrentState() } }
        }
    }

    override suspend fun activeQuotaRefreshAccounts(): List<ProviderAccount> =
        appContainer.activeQuotaRefreshAccounts()

    override suspend fun isWidgetTickDue(): Boolean =
        WidgetRefreshTick.isDue(
            intervalMinutes = refreshIntervalMinutes(),
            newestFetchedAt = widgetOverviewLoader.loadOverview()
                // 剛分享一筆 Muse 不代表其他家也剛抓過
                .filterNot { row -> ProviderRegistry.isSelfReported(row.providerId?.let(::ProviderId)) }
                .mapNotNull { it.updatedAt }
                .maxOrNull(),
            now = Instant.now(),
        )

    private suspend fun refreshIntervalMinutes(): Int =
        runCatching {
            appContainer.notificationPreferences.notificationPreferences().backgroundRefreshIntervalMinutes
        }.getOrDefault(DEFAULT_REFRESH_INTERVAL_MINUTES)

    companion object {
        fun registerRefreshWork(scheduler: RefreshWorkScheduler, intervalMinutes: Int) {
            scheduler.ensureScheduled(intervalMinutes)
        }
    }
}
