package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatMemory
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

/** 打開首頁時的狀況：資料舊不舊、有沒有被限流。 */
data class CatOpeningContext(
    val now: Instant,
    val local: LocalDateTime,
    val stale: Boolean,
    val rateLimited: Boolean,
)

/** 開場要講的話（最多兩句接力）＋講完要從記憶裡清掉什麼。 */
data class CatOpeningPlan(
    val lines: List<Pair<StageCat, HomeMascotLine>>,
    val consume: (CatMemory) -> CatMemory,
)

/**
 * 開 App 第一句話講什麼。照 v8 的優先順序，只挑一件事講：
 * 壓線清光光 > 三碗全清 > 新紀念品 > 桌面偷餵道謝 > 被限流 > 資料太舊 > 週日回顧。
 * 都沒有就回 null，交給原本的時段問候。全部純本機、不推播、不催。
 */
object CatOpening {
    /** 壓線、三碗全清這種高光，2 小時內打開才講，過了就默默清掉。 */
    val HIGHLIGHT_VALID_FOR: Duration = Duration.ofHours(2)

    /** 週平均用掉這麼多以上算「這週有在用」，誇一下；不到就說辛苦了。 */
    const val SUNDAY_HIGH_PERCENT = 40

    @Suppress("ReturnCount") // 一條優先順序清單，照順序一個一個比最好讀
    fun plan(memory: CatMemory, context: CatOpeningContext): CatOpeningPlan? {
        highlightPlan(memory, context.now)?.let { return it }
        val black = memory.blackHome
        val clearExpired: (CatMemory) -> CatMemory = { it.withoutExpiredHighlights(context.now) }
        if (context.rateLimited) {
            return CatOpeningPlan(listOf(StageCat.Ginger to HomeMascotLine(R.string.home_cat_rate_limit)), clearExpired)
        }
        if (context.stale) {
            val line = if (black) {
                StageCat.Black to HomeMascotLine(R.string.home_cat_stale_black)
            } else {
                StageCat.Ginger to HomeMascotLine(R.string.home_cat_stale_ginger)
            }
            return CatOpeningPlan(listOf(line), clearExpired)
        }
        return sundayPlan(memory, context, clearExpired)
    }

    /** 高光與待宣布的事：壓線清光光、三碗全清、新紀念品、桌面偷餵。 */
    @Suppress("CyclomaticComplexMethod", "ReturnCount") // 同上：照優先順序一個一個比
    private fun highlightPlan(memory: CatMemory, now: Instant): CatOpeningPlan? {
        val events = memory.events
        val black = memory.blackHome
        val clearExpired: (CatMemory) -> CatMemory = { it.withoutExpiredHighlights(now) }

        if (events.clutchClearAt.isFresh(now)) {
            return CatOpeningPlan(
                lines = listOfNotNull(
                    StageCat.Ginger to HomeMascotLine(R.string.home_cat_clutch_clear_1),
                    (StageCat.Black to HomeMascotLine(R.string.home_cat_clutch_clear_2)).takeIf { black },
                ),
                consume = { clearExpired(it).copy(events = it.events.copy(clutchClearAt = null)) },
            )
        }
        if (events.allClearAt.isFresh(now)) {
            return CatOpeningPlan(
                lines = listOf(StageCat.Ginger to HomeMascotLine(R.string.home_cat_all_three_clear)),
                consume = { clearExpired(it).copy(events = it.events.copy(allClearAt = null)) },
            )
        }
        if (events.keepsakeUnlocked) {
            return CatOpeningPlan(
                lines = listOf(StageCat.Ginger to HomeMascotLine(R.string.home_cat_keepsake_unlock)),
                consume = { clearExpired(it).copy(events = it.events.copy(keepsakeUnlocked = false)) },
            )
        }
        if (events.widgetFedUnthanked) {
            return CatOpeningPlan(
                lines = listOfNotNull(
                    StageCat.Ginger to HomeMascotLine(R.string.home_cat_widget_fed_ginger),
                    (StageCat.Black to HomeMascotLine(R.string.home_cat_widget_fed_black)).takeIf { black },
                ),
                consume = { clearExpired(it).copy(events = it.events.copy(widgetFedUnthanked = false)) },
            )
        }
        return null
    }

    private fun sundayPlan(
        memory: CatMemory,
        context: CatOpeningContext,
        clearExpired: (CatMemory) -> CatMemory,
    ): CatOpeningPlan? {
        val today = context.local.toLocalDate()
        val average = memory.events.weeklyUsedAverage
        if (today.dayOfWeek == DayOfWeek.SUNDAY && memory.progress.sundayRecapDate != today && average != null) {
            val line = if (average >= SUNDAY_HIGH_PERCENT) {
                HomeMascotLine(R.string.home_cat_sunday_high, listOf(average))
            } else {
                HomeMascotLine(R.string.home_cat_sunday_chill)
            }
            return CatOpeningPlan(
                lines = listOf(StageCat.Ginger to line),
                consume = { clearExpired(it).copy(progress = it.progress.copy(sundayRecapDate = today)) },
            )
        }
        return null
    }

    private fun Long?.isFresh(now: Instant): Boolean =
        this != null && !Instant.ofEpochMilli(this).plus(HIGHLIGHT_VALID_FOR).isBefore(now)

    private fun CatMemory.withoutExpiredHighlights(now: Instant): CatMemory = copy(
        events = events.copy(
            clutchClearAt = events.clutchClearAt.takeIf { it.isFresh(now) },
            allClearAt = events.allClearAt.takeIf { it.isFresh(now) },
        ),
    )
}
