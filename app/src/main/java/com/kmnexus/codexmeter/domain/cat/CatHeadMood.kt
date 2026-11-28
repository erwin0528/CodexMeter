package com.kmnexus.codexmeter.domain.cat

import java.time.Duration
import java.time.Instant

/**
 * 小工具、通知用的靜態貓頭表情（不會動，符合 RemoteViews 不跑動畫的限制）。
 * 跟首頁額度貓同一套意思：碗還很滿＝眼睛睜大盯著你；用得剛好＝瞇眼開心；吃光了＝閉眼睡覺等補貨。
 */
enum class CatHeadMood {
    Hungry,
    Content,
    Sleepy,
    ;

    companion object {
        /** 剩這麼多以上算「碗還很滿」。首頁是看用量節奏，這裡只有剩餘 % 可看，用簡單門檻。 */
        const val HUNGRY_FROM_PERCENT = 60

        /** remainingPercent 是主要額度的剩餘 %；不知道就不畫貓頭。 */
        fun fromRemaining(remainingPercent: Int?): CatHeadMood? = when {
            remainingPercent == null -> null
            remainingPercent <= 0 -> Sleepy
            remainingPercent >= HUNGRY_FROM_PERCENT -> Hungry
            else -> Content
        }
    }
}

/** 要畫哪一顆貓頭：哪隻貓、什麼表情、是不是剛被桌面偷餵（瞇眼＋嘴邊一顆飼料）。 */
data class CatHead(val mood: CatHeadMood, val black: Boolean = false, val fed: Boolean = false)

/**
 * 選貓頭需要的資料，小工具跟常駐通知共用。
 * @param watchCandidates 「用太少、還剩一半以上」的帳號：帳號 id → 剩餘 %。黑貓會盯其中「不是你正在看的」那碗。
 */
data class CatHeadInputs(
    val blackHome: Boolean = false,
    val widgetFedAt: Long? = null,
    val watchCandidates: Map<String, Int> = emptyMap(),
    /** 這份資料是什麼時候讀的；判斷「剛被偷餵」要用。 */
    val capturedAt: Instant = Instant.EPOCH,
)

object CatHeadChooser {
    /** 桌面偷餵後，貓頭維持「瞇眼吃東西」這麼久。 */
    private const val FED_SHOWS_MINUTES = 10L
    val FED_SHOWS_FOR: Duration = Duration.ofMinutes(FED_SHOWS_MINUTES)

    /** 別的帳號剩這麼多以上、又用得比節奏慢，黑貓才出來提醒。 */
    const val WATCH_MIN_PERCENT = 50

    /**
     * 優先順序：剛被偷餵 > 黑貓在家而且別的帳號快浪費（換黑貓頭提醒）> 橘貓照眼前這碗的剩餘 %。
     * 眼前這碗不知道剩多少、也沒有黑貓要提醒時回 null（不畫貓頭）。
     */
    fun choose(inputs: CatHeadInputs, focusAccountId: String?, focusPercent: Int?, now: Instant): CatHead? {
        val fedAt = inputs.widgetFedAt
        val fedRecently = fedAt != null && !Instant.ofEpochMilli(fedAt).plus(FED_SHOWS_FOR).isBefore(now)
        val watched = inputs.watchCandidates.filterKeys { it != focusAccountId }.values.maxOrNull()
            ?.takeIf { inputs.blackHome }
        return when {
            fedRecently -> CatHead(CatHeadMood.Content, fed = true)
            watched != null -> CatHeadMood.fromRemaining(watched)?.let { CatHead(it, black = true) }
            else -> CatHeadMood.fromRemaining(focusPercent)?.let { CatHead(it) }
        }
    }
}

/** 會影響小工具／通知貓頭長相的記憶欄位；這些變了才需要重畫。 */
fun CatMemory.catHeadSignal(): Any = blackHome to events.widgetFedAt
