package com.kmnexus.codexmeter.domain.cat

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

/** 會影響小工具／通知貓頭長相的記憶欄位；這些變了才需要重畫。 */
fun CatMemory.catHeadSignal(): Any = blackHome
