package com.kmnexus.codexmeter.widget.overview

import android.content.Context
import com.kmnexus.codexmeter.domain.cat.BowlSample
import com.kmnexus.codexmeter.domain.cat.CatMemoryStore
import com.kmnexus.codexmeter.domain.cat.CatQuotaEvents
import com.kmnexus.codexmeter.domain.quota.CurrentQuotaState
import com.kmnexus.codexmeter.refresh.CurrentQuotaStatePublisher
import com.kmnexus.codexmeter.widget.WidgetOverviewLoader
import java.time.Clock
import java.time.Duration
import java.time.LocalDate

/** 記住上一次看到的每碗額度（只存剩餘 % 與重置時間，不存任何憑證），用來比對「壓線清光」。 */
interface BowlSampleStore {
    fun load(): Map<String, BowlSample>
    fun save(samples: List<BowlSample>)
    fun lastAllClearDay(): LocalDate?
    fun markAllClear(day: LocalDate)
}

class SharedPreferencesBowlSampleStore(context: Context) : BowlSampleStore {
    private val prefs = context.applicationContext.getSharedPreferences("cat_bowl_samples", Context.MODE_PRIVATE)

    override fun load(): Map<String, BowlSample> =
        prefs.getStringSet(KEY_SAMPLES, emptySet()).orEmpty().mapNotNull(::decode).associateBy { it.accountId }

    override fun save(samples: List<BowlSample>) {
        prefs.edit().putStringSet(KEY_SAMPLES, samples.map(::encode).toSet()).apply()
    }

    override fun lastAllClearDay(): LocalDate? =
        prefs.getString(KEY_ALL_CLEAR_DAY, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    override fun markAllClear(day: LocalDate) {
        prefs.edit().putString(KEY_ALL_CLEAR_DAY, day.toString()).apply()
    }

    private fun encode(sample: BowlSample) = listOf(
        sample.accountId,
        sample.remainingPercent,
        sample.resetAtMillis ?: "",
        sample.weeklyRemainingPercent ?: "",
    ).joinToString(SEPARATOR)

    // 格式：帳號|剩餘%|重置毫秒|週剩餘%；壞掉的那筆直接略過
    private fun decode(raw: String): BowlSample? {
        val parts = raw.split(SEPARATOR).takeIf { it.size == FIELDS } ?: return null
        val (id, percent, reset) = parts
        return percent.toIntOrNull()?.let { BowlSample(id, it, reset.toLongOrNull(), parts.last().toIntOrNull()) }
    }

    private companion object {
        const val KEY_SAMPLES = "samples"
        const val KEY_ALL_CLEAR_DAY = "all_clear_day"
        const val SEPARATOR = "|"
        const val FIELDS = 4
    }
}

/**
 * 每次刷新後看一下所有帳號：有沒有壓線清光光、三碗全清，順便算本週平均用了多少。
 * 只寫進貓的本機記憶，等你下次打開 App 時貓才講；不發任何通知、不催。
 */
class CatEventsPublisher(
    private val loader: WidgetOverviewLoader,
    private val catStore: CatMemoryStore,
    private val sampleStore: BowlSampleStore,
    private val clock: Clock = Clock.systemDefaultZone(),
) : CurrentQuotaStatePublisher {
    override suspend fun publish(state: CurrentQuotaState) {
        val now = clock.instant()
        val today = LocalDate.now(clock)
        val samples = loader.loadOverview().mapNotNull { it.toOverviewRow()?.toBowlSample() }
        if (samples.isEmpty()) return
        val previous = sampleStore.load()
        val clutch = samples.any { CatQuotaEvents.isClutchClear(previous[it.accountId], it, now) }
        val allClear = CatQuotaEvents.isAllClear(samples) && sampleStore.lastAllClearDay() != today
        val weekly = CatQuotaEvents.weeklyUsedAverage(samples)
        catStore.update { CatQuotaEvents.apply(it, clutch, allClear, weekly, now) }
        sampleStore.save(samples)
        if (allClear) sampleStore.markAllClear(today)
    }
}

private const val DAYS_PER_WEEK = 7L
private val WEEK_SECONDS = Duration.ofDays(DAYS_PER_WEEK).seconds

/** 一個帳號列轉成一碗；沒有帳號 id 或主要額度是餘額型（沒有 %）就不算。 */
internal fun OverviewRow.toBowlSample(): BowlSample? {
    val field = main?.takeIf { !it.isBalance && it.percent != null }
    val id = localAccountId
    if (field == null || id == null) return null
    val weekly = listOfNotNull(main, secondary)
        .firstOrNull { !it.isBalance && it.limitWindowSeconds?.toLong() == WEEK_SECONDS }
        ?.percent
    return BowlSample(id, requireNotNull(field.percent), field.resetAtEpochMillis, weekly)
}
