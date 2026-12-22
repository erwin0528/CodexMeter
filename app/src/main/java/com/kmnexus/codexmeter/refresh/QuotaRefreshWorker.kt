package com.kmnexus.codexmeter.refresh

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kmnexus.codexmeter.domain.model.ProviderAccount
import com.kmnexus.codexmeter.domain.refresh.RefreshTrigger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

fun interface ExchangeRateRefresher {
    suspend fun refreshExchangeRates()
}

class QuotaRefreshWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val dependencies = applicationContext as? QuotaRefreshDependenciesProvider
        val isWidgetTick = inputData.getBoolean(WidgetRefreshTick.INPUT_KEY, false)
        if (isWidgetTick && dependencies?.isWidgetTickDue() == false) return Result.success()
        return when (QuotaRefreshWorkerOutcome.fromDependencies(dependencies)) {
            QuotaRefreshWorkerOutcome.Success -> Result.success()
            // 重試的等待時間每次加倍，最長 5 小時。一直重試會讓自動更新越來越慢，
            // 所以試幾次就收手，回到原本的固定間隔。
            QuotaRefreshWorkerOutcome.Retry ->
                if (QuotaRefreshWorkerOutcome.canRetry(runAttemptCount)) Result.retry() else Result.success()
            QuotaRefreshWorkerOutcome.Failure -> Result.failure()
        }
    }
}

interface QuotaRefreshDependenciesProvider {
    val refreshCoordinator: RefreshCoordinator

    val exchangeRateRefresher: ExchangeRateRefresher
        get() = ExchangeRateRefresher { }

    suspend fun activeQuotaRefreshAccounts(): List<ProviderAccount>

    /** 小工具的備援刷新該不該真的跑，見 [WidgetRefreshTick]。 */
    suspend fun isWidgetTickDue(): Boolean = true
}

enum class QuotaRefreshWorkerOutcome {
    Success,
    Retry,
    Failure;

    companion object {
        private const val MAX_RETRIES = 2

        /** [runAttemptCount] 從 0 開始：第一次跑是 0。 */
        fun canRetry(runAttemptCount: Int): Boolean = runAttemptCount < MAX_RETRIES

        suspend fun fromDependencies(provider: QuotaRefreshDependenciesProvider?): QuotaRefreshWorkerOutcome {
            val dependencies = provider ?: return Failure
            val results = MultiAccountRefreshRunner(
                refreshCoordinator = dependencies.refreshCoordinator,
                exchangeRateRefresher = dependencies.exchangeRateRefresher,
            ).refresh(
                accounts = dependencies.activeQuotaRefreshAccounts(),
                trigger = RefreshTrigger.Periodic,
            )
            return when {
                // 有任何一家抓到就算這輪完成；壞掉的那家等下一輪，不拖累其他家的更新節奏。
                results.any { it is RefreshResult.Success } -> Success
                results.any { it.isRetryableFailure() } -> Retry
                results.any { it is RefreshResult.Failure } -> Failure
                else -> Success
            }
        }
    }
}

class MultiAccountRefreshRunner(
    private val refreshCoordinator: RefreshCoordinator,
    private val parallelism: Int = DEFAULT_PARALLELISM,
    private val exchangeRateRefresher: ExchangeRateRefresher = ExchangeRateRefresher { },
    private val sameProviderSpacingMillis: Long = DEFAULT_SAME_PROVIDER_SPACING_MILLIS,
    private val staggeredProviderIds: Set<String> = DEFAULT_STAGGERED_PROVIDER_IDS,
) {
    init {
        require(parallelism > 0) { "parallelism must be positive" }
    }

    suspend fun refresh(
        accounts: List<ProviderAccount>,
        trigger: RefreshTrigger,
    ): List<RefreshResult> = coroutineScope {
        runCatching { exchangeRateRefresher.refreshExchangeRates() }
        val semaphore = Semaphore(parallelism)
        // The caller decides which accounts are eligible: activeAccounts for background refresh, or
        // manuallyRefreshableAccounts for a manual retry that may include NeedsReauth. The runner
        // refreshes exactly what it is handed and does not re-filter by status.
        // 指定 provider（目前只有走網頁 Cookie 的 Gemini）的第 N 個帳號延後 N × 間隔才送出，
        // 兩個 Google 帳號就不會同一瞬間打同一個非公開端點。其他 provider 維持原本的並發行為。
        // 延遲放在 semaphore 外面，等待時不佔並發名額。
        val seenPerProvider = mutableMapOf<String, Int>()
        accounts
            .map { account ->
                val providerId = account.providerId.value
                val providerIndex = if (providerId in staggeredProviderIds) {
                    seenPerProvider.merge(providerId, 1, Int::plus)!! - 1
                } else {
                    0
                }
                async {
                    if (providerIndex > 0) delay(providerIndex * sameProviderSpacingMillis)
                    semaphore.withPermit {
                        refreshCoordinator.refresh(account = account, trigger = trigger)
                    }
                }
            }
            .awaitAll()
    }

    companion object {
        const val DEFAULT_PARALLELISM = 4

        // 5 秒對使用者無感，但足以讓同家帳號的請求看起來不像同時發出的腳本。
        const val DEFAULT_SAME_PROVIDER_SPACING_MILLIS = 5_000L
        val DEFAULT_STAGGERED_PROVIDER_IDS: Set<String> = setOf("gemini")
    }
}

private fun RefreshResult.isRetryableFailure(): Boolean =
    this is RefreshResult.Failure && error.retryable
