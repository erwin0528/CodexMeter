package com.kmnexus.codexmeter.widget.overview

import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.quota.DataFreshness
import com.kmnexus.codexmeter.domain.quota.EffectiveQuota
import com.kmnexus.codexmeter.providers.ProviderRegistry
import com.kmnexus.codexmeter.widget.WidgetField
import com.kmnexus.codexmeter.widget.WidgetQuotaState
import com.kmnexus.codexmeter.widget.WidgetQuotaStatus
import com.kmnexus.codexmeter.widget.WidgetQuotaTone
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * 總覽小工具的一列＝一個帳號。存進 Glance 的 Preferences（JSON），
 * 小工具重繪時只讀這份快照，不在畫面執行緒查資料庫。
 * 圖示不存資源 id（每次 build 可能不同），渲染時再用 providerId 查。
 */
@Serializable
data class OverviewRow(
    val providerId: String,
    val accountName: String,
    val status: WidgetQuotaStatus,
    val tone: WidgetQuotaTone,
    /** 主要額度（provider 排序的第一個可顯示視窗），大字顯示＋進度條。 */
    val main: OverviewField?,
    /** 第二個額度（例如每週），以小字附在副標。 */
    val secondary: OverviewField?,
    val localAccountId: String? = null,
    val updatedAtEpochMillis: Long? = null,
)

@Serializable
data class OverviewField(
    val windowId: String,
    val isBalance: Boolean,
    val percent: Int?,
    val balanceAmount: String?,
    val balanceCurrency: String?,
    val resetAtEpochMillis: Long?,
    val limitWindowSeconds: Int?,
    val tone: WidgetQuotaTone,
) {
    /** 進度條比例；餘額型或缺值不畫進度條。 */
    val progressFraction: Float?
        get() = if (isBalance) null else percent?.coerceIn(0, 100)?.div(100f)
}

/** 已選帳號的狀態轉成一列；未設定（沒有帳號）的狀態不顯示。 */
fun WidgetQuotaState.toOverviewRow(): OverviewRow? {
    if (isUnconfigured) return null
    return OverviewRow(
        providerId = providerId ?: return null,
        accountName = accountName ?: providerName,
        status = status,
        tone = tone,
        main = fields.getOrNull(0)?.toOverviewField(),
        secondary = fields.getOrNull(1)?.toOverviewField(),
        localAccountId = localAccountId,
        updatedAtEpochMillis = updatedAt?.toEpochMilli(),
    ).linkedToWeekly()
}

/**
 * 週額度用光時，主要（較短的）額度實際也用不了：改顯示 0%，重置時間換成週重置。
 * 跟首頁同一條規則（EffectiveQuota）。
 */
internal fun OverviewRow.linkedToWeekly(): OverviewRow {
    val weekly = secondary?.takeIf { !it.isBalance && it.limitWindowSeconds == WEEK_SECONDS }
    val short = main?.takeIf { !it.isBalance && (it.limitWindowSeconds ?: Int.MAX_VALUE) < WEEK_SECONDS }
    if (weekly == null || short == null) return this
    val effective = EffectiveQuota.resolve(
        shortRemaining = short.percent,
        shortResetAt = short.resetAtEpochMillis?.let(Instant::ofEpochMilli),
        weeklyRemaining = weekly.percent,
        weeklyResetAt = weekly.resetAtEpochMillis?.let(Instant::ofEpochMilli),
    )
    return if (effective.weeklyExhausted) {
        copy(main = short.copy(percent = 0, resetAtEpochMillis = effective.resetAt?.toEpochMilli()))
    } else {
        this
    }
}


private fun WidgetField.toOverviewField() = OverviewField(
    windowId = windowId,
    isBalance = isBalance,
    percent = percent,
    balanceAmount = balanceAmount,
    balanceCurrency = balanceCurrency,
    resetAtEpochMillis = resetAt?.toEpochMilli(),
    limitWindowSeconds = limitWindowSeconds,
    tone = tone,
)

object OverviewRowsCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(OverviewRow.serializer())

    fun encode(rows: List<OverviewRow>): String = json.encodeToString(serializer, rows)

    /** 解不開（例如升級後格式變了）就當作還沒有資料，等下一次刷新重寫。 */
    fun decode(raw: String?): List<OverviewRow>? =
        raw?.let {
            try {
                json.decodeFromString(serializer, it)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
}

/** 版面尺寸計算（dp），抽出來方便單元測試。 */
object OverviewLayout {
    const val PADDING_DP = 10

    /** 寬度小於這個（約 2 格寬）就改用精簡版。 */
    const val COMPACT_MAX_WIDTH_DP = 200f
    const val HEADER_HEIGHT_DP = 50
    const val RING_DP = 64
    const val ROW_GAP_DP = 6

    /** 兩行字的高度（名稱與 20sp 百分比同一行＋12sp 細節）；約 48dp，會隨系統字體放大。 */
    private const val TEXT_BLOCK_DP = 48

    /** 底部摘要列（Gemini 合計）需要的高度。 */
    const val SUMMARY_DP = 22

    /** 「更新中…」最多顯示這麼久；網路斷掉等情況下不會永遠卡著。 */
    private const val REFRESHING_TIMEOUT_MILLIS = 3 * 60 * 1000L

    /** 依高度決定能放幾列，至少一列。列高＝圓環和三行字取高者＋間距；只有字會跟著系統字體變大。 */
    fun rowCapacity(heightDp: Float, fontScale: Float = 1f): Int {
        val rowHeight = maxOf(RING_DP.toFloat(), TEXT_BLOCK_DP * fontScale.coerceAtLeast(1f)) + ROW_GAP_DP
        return ((heightDp - PADDING_DP * 2 - HEADER_HEIGHT_DP) / rowHeight).toInt().coerceAtLeast(1)
    }

    /** 所有帳號都放得下、底下還有空間時，才在最底下補一條摘要列。 */
    fun hasRoomForSummary(heightDp: Float, rowCount: Int, fontScale: Float = 1f): Boolean {
        val rowHeight = maxOf(RING_DP.toFloat(), TEXT_BLOCK_DP * fontScale.coerceAtLeast(1f)) + ROW_GAP_DP
        val used = PADDING_DP * 2 + HEADER_HEIGHT_DP + rowHeight * rowCount
        return heightDp - used >= SUMMARY_DP * fontScale.coerceAtLeast(1f)
    }

    /** 底部貓陽台的高度（含上方間距）。 */
    const val TERRACE_DP = 54

    /** 帳號列（和合計列，如果有）都放完之後，還剩一整排貓陽台的空間才放。 */
    fun hasRoomForTerrace(
        heightDp: Float,
        rowCount: Int,
        fontScale: Float = 1f,
        withSummary: Boolean = false,
    ): Boolean {
        val scale = fontScale.coerceAtLeast(1f)
        val rowHeight = maxOf(RING_DP.toFloat(), TEXT_BLOCK_DP * scale) + ROW_GAP_DP
        val summary = if (withSummary) SUMMARY_DP * scale + ROW_GAP_DP else 0f
        val used = PADDING_DP * 2 + HEADER_HEIGHT_DP + rowHeight * rowCount + summary
        return heightDp - used >= TERRACE_DP
    }

    fun isRefreshing(sinceEpochMillis: Long?, now: java.time.Instant): Boolean =
        sinceEpochMillis != null && now.toEpochMilli() - sinceEpochMillis in 0 until REFRESHING_TIMEOUT_MILLIS
}

/**
 * 重置時間用「絕對時間」：小工具最快 15 分鐘才重繪一次，倒數（例如「2 小時後」）會過期誤導。
 * 今天內只顯示時間，跨日才帶日期。
 */
fun isSameLocalDay(instant: Instant, now: Instant, zone: ZoneId): Boolean =
    instant.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate()

/** 需要使用者處理的狀態，在列的右側用文字取代百分比。 */
val OverviewRow.needsAttention: Boolean
    get() = status == WidgetQuotaStatus.AuthRequired

/**
 * 標題列的更新時間：取最舊的一筆。要重新登入的帳號本來就停住了，畫面也沒顯示它的數字，所以不算。
 * 靠人回報的（Muse）一兩天才一筆，會把整個標題拖舊，有其他家時也不算。
 */
fun List<OverviewRow>.oldestUpdatedAt(): Long? {
    val shown = filterNot { it.needsAttention }
    return shown.filterNot { ProviderRegistry.isSelfReported(ProviderId(it.providerId)) }
        .ifEmpty { shown }
        .mapNotNull { it.updatedAtEpochMillis }
        .minOrNull()
}

/** 數字夠不夠新、能不能拿來催人。卡片顯示的門檻各家不同，提醒一律只用 2 小時內的。 */
fun OverviewRow.isRecentEnoughToRemind(now: Instant): Boolean =
    !DataFreshness.isStale(updatedAtEpochMillis?.let(Instant::ofEpochMilli), now)

/** 兩個以上 Gemini 帳號時的合計：主要額度（5 小時）剩餘 % 加總，以及最早的補貨（重置）時間。 */
data class GeminiPool(val totalPercent: Int, val accountCount: Int, val nextRefillEpochMillis: Long?)

fun geminiPool(rows: List<OverviewRow>): GeminiPool? {
    val gemini = rows.filter {
        it.providerId == "gemini" &&
            it.status == WidgetQuotaStatus.Fresh &&
            it.main?.percent != null &&
            !it.main.isBalance
    }
    if (gemini.size < 2) return null
    return GeminiPool(
        totalPercent = gemini.sumOf { it.main?.percent ?: 0 },
        accountCount = gemini.size,
        nextRefillEpochMillis = gemini.mapNotNull { it.main?.resetAtEpochMillis }.minOrNull(),
    )
}

/** 小工具副標用的極短視窗名：一週＝7d、5 小時＝5h，其他用原本的名稱。 */
fun shortWindowCode(limitWindowSeconds: Int?): String? = when (limitWindowSeconds) {
    WEEK_SECONDS -> "7d"
    FIVE_HOURS_SECONDS -> "5h"
    else -> null
}

private const val WEEK_SECONDS = 604_800
private const val FIVE_HOURS_SECONDS = 18_000
