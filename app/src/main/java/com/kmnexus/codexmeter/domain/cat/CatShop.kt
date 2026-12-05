package com.kmnexus.codexmeter.domain.cat

import java.time.LocalDate

/**
 * 陽台小舖賣的擺飾。用 App 裡的「小魚乾」買（純虛擬，沒有真錢、沒有廣告、沒有抽卡），
 * 買了就永久擺在陽台上，也可以收起來。
 */
// 價目表本身就是一排數字，取成 PRICE_PLANT 這種常數只是把同一個數字搬到別處
@Suppress("MagicNumber")
enum class Decor(val storageValue: String, val price: Int) {
    PLANT("plant", 40),
    LANTERN("lantern", 50),
    CAT_BED("cat_bed", 60),
    FISH_CUSHION("fish_cushion", 70),
    SCRATCH_POST("scratch_post", 80),
    STAR_GARLAND("star_garland", 90),
    BOX_CASTLE("box_castle", 150),
    ;

    companion object {
        fun fromStorage(value: String?): Decor? = entries.firstOrNull { it.storageValue == value }
    }
}

/** 買東西的結果：成功、錢不夠、已經有了。 */
enum class BuyResult { BOUGHT, NOT_ENOUGH, ALREADY_OWNED }

/**
 * 小魚乾怎麼賺、怎麼花。規則刻意寬鬆、沒有懲罰：
 * - 第一次打開小舖送一筆試用金，馬上就能買兩三樣試試看。
 * - 加菜、摸頭都會掉一點小魚乾，但一天最多賺 [DAILY_CAP]，不會變成「每天要來點滿」的任務。
 * - 清光一碗（重置前用到見底）額外給一包，鼓勵把額度用完，這本來就是這個 App 的目的。
 */
object CatShop {
    const val TRIAL_GRANT = 300
    const val FEED_REWARD = 2
    const val PET_REWARD = 1
    const val CLEAR_REWARD = 10
    const val DAILY_CAP = 30

    /** 第一次打開小舖：送試用金（只送一次）。 */
    fun withTrialGrant(m: CatMemory): CatMemory =
        if (m.progress.trialGranted) {
            m
        } else {
            m.withProgress { it.copy(fishCoins = it.fishCoins + TRIAL_GRANT, trialGranted = true) }
        }

    /** 賺小魚乾；跨日就重新計算今天賺了多少。超過每日上限的部分直接不算，不會欠著。 */
    fun earn(m: CatMemory, amount: Int, today: LocalDate): CatMemory {
        if (amount <= 0) return m
        val p = m.progress
        val earnedToday = if (p.coinDay == today) p.coinsToday else 0
        val granted = amount.coerceAtMost(DAILY_CAP - earnedToday).coerceAtLeast(0)
        return m.withProgress {
            it.copy(fishCoins = it.fishCoins + granted, coinDay = today, coinsToday = earnedToday + granted)
        }
    }

    fun canBuy(m: CatMemory, decor: Decor): BuyResult = when {
        decor in m.progress.ownedDecor -> BuyResult.ALREADY_OWNED
        m.progress.fishCoins < decor.price -> BuyResult.NOT_ENOUGH
        else -> BuyResult.BOUGHT
    }

    /** 買下來就自動擺出來。錢不夠或已經有了就原封不動。 */
    fun buy(m: CatMemory, decor: Decor): CatMemory =
        if (canBuy(m, decor) != BuyResult.BOUGHT) {
            m
        } else {
            m.withProgress {
                it.copy(
                    fishCoins = it.fishCoins - decor.price,
                    ownedDecor = it.ownedDecor + decor,
                    hiddenDecor = it.hiddenDecor - decor,
                )
            }
        }

    /** 擺出來／收起來（只對買過的有效）。 */
    fun toggleShown(m: CatMemory, decor: Decor): CatMemory {
        if (decor !in m.progress.ownedDecor) return m
        return m.withProgress {
            it.copy(hiddenDecor = if (decor in it.hiddenDecor) it.hiddenDecor - decor else it.hiddenDecor + decor)
        }
    }

    /** 陽台上現在擺著的。 */
    fun shown(m: CatMemory): Set<Decor> = m.progress.ownedDecor - m.progress.hiddenDecor

    private fun CatMemory.withProgress(change: (CatProgress) -> CatProgress) = copy(progress = change(progress))
}
