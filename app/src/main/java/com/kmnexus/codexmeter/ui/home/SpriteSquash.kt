// 都是「寬、高各放大幾倍」的手感數字，取成常數反而看不出在調什麼
@file:Suppress("MagicNumber")

package com.kmnexus.codexmeter.ui.home

import androidx.compose.ui.layout.ScaleFactor
import com.kmnexus.codexmeter.domain.cat.CatActivity
import com.kmnexus.codexmeter.domain.theme.CatStyle
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sin

/**
 * 套圖貓的壓扁、拉長比例（寬、高）。
 * 麻糬圓貓整隻只有一種身形，趴低、起跳全靠 [squash] 大力壓扁拉長；
 * 套圖本身已經把趴低、伸展畫出來了，再照那組數字壓會變成「壓兩次」，所以這裡只給一點點彈性。
 */
internal fun spriteSquash(activity: CatActivity, breath: Float): ScaleFactor = when (activity) {
    CatActivity.Crouch -> ScaleFactor(1.03f, 0.96f)
    CatActivity.Air -> ScaleFactor(0.97f, 1.05f)
    CatActivity.Land -> ScaleFactor(1.04f, 0.95f)
    CatActivity.Dragged -> ScaleFactor(0.97f, 1.05f)
    // 走路、小跑的起伏畫在圖裡了
    CatActivity.Walk, CatActivity.Trot -> ScaleFactor(1f, 1f)
    CatActivity.Eat -> {
        val bite = sin(breath * 8f * PI.toFloat()) * 0.025f
        ScaleFactor(1f + bite, 1f - bite)
    }
    else -> {
        val br = sin(breath * 2f * PI.toFloat()) * 0.02f
        ScaleFactor(1f - br, 1f + br)
    }
}

/**
 * 分頁上亂跑的貓，外層圖層的直向比例。
 * 套圖貓的蹲低、落地已經畫在圖裡，外層不再壓一次，只保留走天花板的上下翻。
 */
internal fun CatStyle.outerScaleY(poseScaleY: Float): Float = when (this) {
    CatStyle.CHUBBY, CatStyle.MAINE_COON -> sign(poseScaleY)
    CatStyle.ROUND, CatStyle.CLASSIC -> poseScaleY
}

/** 讓比例慢慢滑到目標，不會一幀就跳過去；約 0.1 秒到位，蹲、跳、落地連起來才順。 */
internal class SquashEase {
    private var x = 1f
    private var y = 1f

    val current: ScaleFactor get() = ScaleFactor(x, y)

    fun advance(target: ScaleFactor, dt: Float) {
        if (!dt.isFinite() || dt <= 0f) return
        val k = 1f - exp(-dt / EASE_SECONDS)
        x += (target.scaleX - x) * k
        y += (target.scaleY - y) * k
    }

    private companion object {
        const val EASE_SECONDS = 0.045f
    }
}
