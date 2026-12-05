package com.kmnexus.codexmeter.domain.cat

import kotlin.random.Random

/**
 * 兩隻貓之間的互動。感情越好能玩的越多：剛同居只會並排坐、碰鼻子；
 * 默契搭檔會追來追去、撲著玩、幫對方理毛；最佳拍檔會互蹭、靠在一起打盹。
 * （吃飯的時候要不要一起吃，看 [sharesBowl]。）
 */
enum class PairMove(val minBond: CatBond) {
    SIT_TOGETHER(CatBond.NEW_ROOMMATES),
    NOSE_BOOP(CatBond.NEW_ROOMMATES),
    CHASE(CatBond.BUDDIES),
    POUNCE_PLAY(CatBond.BUDDIES),
    GROOM_OTHER(CatBond.BUDDIES),
    NUZZLE(CatBond.BEST_FRIENDS),
    CUDDLE_NAP(CatBond.BEST_FRIENDS),
}

object PairPlay {
    /** 現在的感情能玩哪些。 */
    fun available(bond: CatBond): List<PairMove> = PairMove.entries.filter { bond.ordinal >= it.minBond.ordinal }

    /** 隨機挑一個，盡量不要跟上一次一樣。 */
    fun pick(bond: CatBond, random: Random, last: PairMove?): PairMove {
        val options = available(bond)
        val fresh = options.filter { it != last }.ifEmpty { options }
        return fresh[random.nextInt(fresh.size)]
    }

    /** 最佳拍檔會頭靠頭一起吃同一碗；其他時候一隻先吃、另一隻坐旁邊等。 */
    fun sharesBowl(bond: CatBond): Boolean = bond == CatBond.BEST_FRIENDS

    /**
     * 在 anchor 旁邊找一個位置給另一隻貓（貓的左邊界座標）：哪一邊比較有空間就去哪一邊，
     * 間隔是 gap 個貓身寬（1 = 剛好碰在一起）。平台太窄放不下就盡量靠過去。
     */
    fun besideX(anchorX: Float, perch: Perch, catWidth: Float, gap: Float = TOUCHING): Float {
        val lo = perch.left
        val hi = (perch.right - catWidth).coerceAtLeast(lo)
        val offset = catWidth * gap
        val right = anchorX + offset
        val left = anchorX - offset
        val roomRight = hi - right
        val roomLeft = left - lo
        return (if (roomRight >= roomLeft) right else left).coerceIn(lo, hi)
    }

    private const val TOUCHING = 0.85f
}
