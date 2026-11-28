package com.kmnexus.codexmeter.ui.home

/**
 * 兩隻貓不要疊在一起的簡單規則（一維，不做物理碰撞）：
 * 橘貓從左邊碗旁出發、黑貓住右邊，兩隻之間永遠保留 [MIN_GAP] 的距離。
 * 排路線時看對方「現在的位置」和「正要走去的地方」取比較近的那個，所以後出發的那隻會提早停下來，
 * 兩隻不會互相穿過去，也不會卡在一起來回抖。座標是畫布單位，黑貓用鏡像座標（0＝住在最右邊）。
 */
object CatSpacing {
    /** 約 38dp：兩隻貓身體不重疊、看起來還是挨在一起。 */
    const val MIN_GAP = 30f

    /** 這麼近（在 MIN_GAP 之外再多這些）算「靠在一起」，可能會互蹭。 */
    const val GROOM_RANGE = 12f

    /** 橘貓最遠能走到哪（畫面座標）。黑貓不在就是整個舞台。 */
    fun gingerLimit(maxX: Float, blackScreenX: Float?, blackScreenTarget: Float?): Float {
        if (blackScreenX == null) return maxX
        val nearest = minOf(blackScreenX, blackScreenTarget ?: blackScreenX)
        return (nearest - MIN_GAP).coerceIn(0f, maxX)
    }

    /** 黑貓最遠能走到哪（鏡像座標）：不能比橘貓「現在或目標」再靠近。 */
    fun blackLimit(maxX: Float, gingerX: Float, gingerTarget: Float): Float =
        (maxX - (maxOf(gingerX, gingerTarget) + MIN_GAP)).coerceIn(0f, maxX)

    /** 兩隻是不是挨得夠近、可以互蹭。 */
    fun closeEnough(gingerX: Float, blackScreenX: Float): Boolean =
        blackScreenX - gingerX <= MIN_GAP + GROOM_RANGE
}
