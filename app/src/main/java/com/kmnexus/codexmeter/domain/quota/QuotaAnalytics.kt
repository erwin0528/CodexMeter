package com.kmnexus.codexmeter.domain.quota

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * 週額度跟短額度（5 小時、每日）的連動：週額度用光時，短額度就算顯示還有，實際上也用不了，
 * 所以「能用的」算 0，恢復時間改看週額度重置。週額度還有時，能用的是兩者取小。
 */
object EffectiveQuota {
    data class Result(
        /** 實際還能用多少 %；不知道就 null。 */
        val remainingPercent: Int?,
        /** 什麼時候恢復：週額度用光時是週重置時間，否則照短額度。 */
        val resetAt: Instant?,
        val weeklyExhausted: Boolean,
        /** 短額度明明還有，但被週額度卡住（顯示要另外提醒）。 */
        val cappedByWeekly: Boolean,
    )

    fun resolve(
        shortRemaining: Int?,
        shortResetAt: Instant?,
        weeklyRemaining: Int?,
        weeklyResetAt: Instant?,
    ): Result {
        val short = shortRemaining?.coerceIn(0, FULL)
        val weekly = weeklyRemaining?.coerceIn(0, FULL)
        return when {
            weekly == null || short == null -> Result(short, shortResetAt, weekly == 0, false)
            weekly == 0 -> Result(0, weeklyResetAt ?: shortResetAt, weeklyExhausted = true, cappedByWeekly = short > 0)
            else -> Result(minOf(short, weekly), shortResetAt, weeklyExhausted = false, cappedByWeekly = weekly < short)
        }
    }

    private const val FULL = 100
}

/**
 * 燃燒率：只看官方給的剩餘 %（不估 token、不估錢），用這一輪視窗裡的紀錄算「每小時用掉幾 %」，
 * 推算重置時會剩多少，判斷是會浪費、剛好、還是太快。
 */
object BurnRate {
    enum class Verdict { NotEnoughData, Idle, WillWaste, OnTrack, TooFast }

    data class Forecast(val percentPerHour: Double?, val projectedAtReset: Int?, val verdict: Verdict)

    /** 紀錄至少跨這麼久才算（太短的斜率不可信）。 */
    private const val MIN_SPAN_MINUTES = 10L
    val MIN_SPAN: Duration = Duration.ofMinutes(MIN_SPAN_MINUTES)
    private const val IDLE_PER_HOUR = 0.5
    private const val WASTE_FROM_PERCENT = 20
    private const val TOO_FAST_RATIO = 0.55
    private const val SECONDS_PER_HOUR = 3600.0

    /**
     * @param samples 這一輪視窗內的（時間, 剩餘 %）；重置之前的紀錄要先濾掉。
     */
    fun forecast(samples: List<Pair<Instant, Int>>, remaining: Int, resetAt: Instant?, now: Instant): Forecast {
        val hoursLeft = resetAt?.let { hoursBetween(now, it) }?.takeIf { it > 0 }
        val perHour = hourlyDrop(samples)
        return when {
            remaining <= 0 || hoursLeft == null || perHour == null -> Forecast(null, null, Verdict.NotEnoughData)
            perHour < IDLE_PER_HOUR -> Forecast(0.0, remaining, Verdict.Idle)
            else -> project(perHour, remaining, hoursLeft)
        }
    }

    /** 最早到最晚那筆之間每小時掉幾 %；紀錄太短、或剩餘反而變多（中間重置過）就算不出來。 */
    private fun hourlyDrop(samples: List<Pair<Instant, Int>>): Double? {
        val first = samples.minByOrNull { it.first }
        val last = samples.maxByOrNull { it.first }
        val span = if (first != null && last != null) Duration.between(first.first, last.first) else Duration.ZERO
        val valid = first != null && last != null && span >= MIN_SPAN && last.second <= first.second
        return if (valid) (requireNotNull(first).second - requireNotNull(last).second) / hoursOf(span) else null
    }

    private fun project(perHour: Double, remaining: Int, hoursLeft: Double): Forecast {
        val projected = (remaining - perHour * hoursLeft).coerceIn(0.0, FULL).roundToInt()
        val verdict = when {
            projected >= WASTE_FROM_PERCENT -> Verdict.WillWaste
            remaining / perHour < hoursLeft * TOO_FAST_RATIO -> Verdict.TooFast
            else -> Verdict.OnTrack
        }
        return Forecast((perHour * TENTHS).roundToInt() / TENTHS, projected, verdict)
    }

    private fun hoursBetween(from: Instant, to: Instant): Double = hoursOf(Duration.between(from, to))

    private fun hoursOf(duration: Duration): Double = duration.seconds / SECONDS_PER_HOUR

    private const val FULL = 100.0
    private const val TENTHS = 10.0
}

/** 同一家（例如兩個 Gemini 帳號）的額度池：平均還剩多少、幾碗還能用。舊資料不算，除非全部都是舊的。 */
object ProviderPools {
    data class Input(val providerKey: String, val remainingPercent: Int?, val stale: Boolean)
    data class Pool(val providerKey: String, val accounts: Int, val averageRemaining: Int, val withQuota: Int)

    fun aggregate(inputs: List<Input>): List<Pool> =
        inputs.filter { it.remainingPercent != null }
            .groupBy { it.providerKey }
            .map { (provider, list) ->
                val fresh = list.filterNot { it.stale }.ifEmpty { list }
                val values = fresh.map { requireNotNull(it.remainingPercent).coerceIn(0, FULL) }
                Pool(provider, list.size, values.average().roundToInt(), values.count { it > 0 })
            }

    private const val FULL = 100
}

/**
 * 12 週清碗熱力圖：每天所有帳號主要額度「用掉了多少」的平均（只算往下掉的部分，重置回升不算），
 * 以及那天有幾碗被清到 5% 以下。
 */
object UsageHeatmap {
    data class Cell(val date: LocalDate, val usedPercent: Int, val clearedBowls: Int)

    const val WEEKS = 12
    private const val CLEARED_AT_MOST = 5
    private const val FULL = 100

    /** @param series 每個帳號一串（時間, 剩餘 %），照時間排好或沒排都可以。 */
    fun build(series: List<List<Pair<Instant, Int>>>, today: LocalDate, zone: ZoneId): List<Cell> {
        // 從 11 週前的星期一開始，畫到今天為止：每一直欄剛好是一個「週一到週日」，
        // 最右邊那欄是這週（還沒過完的日子不畫）
        val start = today.with(java.time.DayOfWeek.MONDAY).minusWeeks((WEEKS - 1).toLong())
        val usedByAccount = series.map { dailyUsed(it, zone) }
        val clearedByDay = series.flatMap { clearedDays(it, zone) }.groupingBy { it }.eachCount()
        val days = java.time.temporal.ChronoUnit.DAYS.between(start, today).toInt() + 1
        return (0 until days).map { offset ->
            val date = start.plusDays(offset.toLong())
            val used = usedByAccount.mapNotNull { it[date] }
            Cell(
                date = date,
                usedPercent = if (used.isEmpty()) 0 else used.average().roundToInt().coerceIn(0, FULL),
                clearedBowls = clearedByDay[date] ?: 0,
            )
        }
    }

    private fun dailyUsed(samples: List<Pair<Instant, Int>>, zone: ZoneId): Map<LocalDate, Int> =
        samples.sortedBy { it.first }.zipWithNext()
            .mapNotNull { (prev, curr) ->
                val drop = prev.second - curr.second
                if (drop > 0) curr.first.atZone(zone).toLocalDate() to drop else null
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, drops) -> drops.sum().coerceAtMost(FULL) }

    /** 從還有 5% 以上掉到 5% 以下的那天，算清掉一碗。 */
    private fun clearedDays(samples: List<Pair<Instant, Int>>, zone: ZoneId): List<LocalDate> =
        samples.sortedBy { it.first }.zipWithNext()
            .filter { (prev, curr) -> prev.second > CLEARED_AT_MOST && curr.second <= CLEARED_AT_MOST }
            .map { (_, curr) -> curr.first.atZone(zone).toLocalDate() }
}
