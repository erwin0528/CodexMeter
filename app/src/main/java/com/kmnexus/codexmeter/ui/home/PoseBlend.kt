package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.domain.cat.CatActivity
import kotlin.random.Random

/**
 * 換姿勢的淡入淡出，加上「這次停下來用哪一組姿勢」。只在畫的時候讀寫，不是 Compose 狀態，不會引起重組。
 * - 走路、跳躍這種快速換格的動作之間直接切（淡化會糊成一團）；其他換格（走→坐、坐→瞇眼笑）用 [FADE_SECONDS] 交叉淡化。
 * - 每次從動態（走、跑、跳）停下來，擲一次硬幣決定這段時間用原本姿勢還是備用姿勢。
 */
internal class PoseBlend(private val random: Random = Random.Default) {
    var useAlt = false
        private set
    private var lastActivity: CatActivity? = null
    private var shown = -1
    private var from = -1
    private var since = 0f

    fun update(activity: CatActivity, hasAlt: Boolean) {
        val was = lastActivity
        useAlt = when {
            !hasAlt -> false
            was != null && was.isQuick() && !activity.isQuick() -> random.nextBoolean()
            else -> useAlt
        }
        lastActivity = activity
    }

    /** 這幀要顯示 [index]。回傳還在淡出的舊格子和它的不透明度；不用淡化就回傳 null。 */
    fun show(index: Int, activity: CatActivity, t: Float, animated: Boolean = true): Pair<Int, Float>? {
        if (index != shown) {
            // 前一幀和這一幀都是快速動作（走路換腳、起跳落地）：直接切
            val quickSwap = activity.isQuick() && previousWasQuick
            // 動畫關掉時時間不會走，淡化會卡住：直接切
            from = if (shown >= 0 && !quickSwap && animated) shown else -1
            shown = index
            since = t
        }
        previousWasQuick = activity.isQuick()
        val left = if (from >= 0 && t.isFinite()) 1f - (t - since) / FADE_SECONDS else 0f
        if (left <= 0f || left > 1f) from = -1
        return if (from >= 0) from to left else null
    }

    private var previousWasQuick = false

    private fun CatActivity.isQuick(): Boolean = this in QUICK

    private companion object {
        const val FADE_SECONDS = 0.14f
        val QUICK = setOf(
            CatActivity.Walk, CatActivity.Trot, CatActivity.Crouch,
            CatActivity.Air, CatActivity.Land, CatActivity.Stretch,
        )
    }
}
