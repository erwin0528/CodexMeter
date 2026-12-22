package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.domain.cat.CatActivity
import kotlin.math.floor

/** 每張套圖一格的邊長（像素）。 */
private const val SHEET_CELL = 160

/**
 * 胖胖貓：阿蝕用 Gemini 畫的第二套貓（胖橘貓、炭黑貓、深色模式發光線稿貓），純側面。
 * 一列 19 格、每格 160×160、腳底貼齊底部（tools/cutchubby.py 產生）：
 * 0～3 走路循環，4 貼地伸懶腰、5 目前沒用到、6 站、7 低頭吃、8 站著瞇眼笑、9 側坐、10 蜷著睡、
 * 11 被摸開心（目前沒用到：橘貓畫成站的、黑貓畫成坐的，拿來換表情身體會跳）；
 * 12～18 是 Muse 補畫的蓄力、騰空、落地、母雞蹲、趴平、理毛、被拎起來。
 */
internal object ChubbyFrame : SpriteFrames {
    const val WALK_FIRST = 0
    const val WALK_FRAMES = 4
    const val STRETCH = 4
    const val STAND = 6
    const val EAT = 7
    const val HAPPY = 8
    const val SIT = 9
    const val SLEEP = 10
    const val TAP = 11
    const val CROUCH = 12
    const val AIR = 13
    const val LAND = 14
    const val LOAF = 15
    const val LIE = 16
    const val GROOM = 17
    const val HELD = 18
    const val COUNT = 19

    /** 有備用姿勢的套圖總格數：原本 19 格＋站、吃、吃飽、坐、睡、被摸的備用版。 */
    const val COUNT_WITH_ALT = 25
    private const val ALT_SHIFT = COUNT - STAND
    override val cell: Int get() = SHEET_CELL

    // 一輪跨兩步、共約 44dp，跟圖上腳張開的寬度對得起來
    override val strideRate: Float get() = STRIDE_RATE

    // 只有 Gemini 那六個停下來的姿勢有備用版，走路、跳躍換了腳步會亂
    override fun alt(index: Int): Int = if (index in STAND..TAP) index + ALT_SHIFT else index

    private val poses = mapOf(
        CatActivity.Stretch to STRETCH,
        CatActivity.Sit to SIT,
        CatActivity.Eat to EAT,
        CatActivity.Sleep to SLEEP,
        CatActivity.Crouch to CROUCH,
        CatActivity.Air to AIR,
        CatActivity.Land to LAND,
        CatActivity.Loaf to LOAF,
        CatActivity.Lie to LIE,
        CatActivity.Groom to GROOM,
        CatActivity.Dragged to HELD,
    )

    override fun pick(activity: CatActivity, stride: Float, t: Float, purring: Boolean): Int = when {
        // 一個步伐相位（0～1）走完四格：步伐跟著實際移動距離，走多快腳就換多快
        activity.isWalking() -> WALK_FIRST + walkFrame(stride, WALK_FRAMES)
        activity == CatActivity.Stand -> stand(t, purring)
        else -> poses[activity] ?: SIT
    }

    // 瞇眼笑那張畫的是站姿，只能從站著換過去；坐著、趴著換成它，整隻貓會突然站起來。
    // 站著被摸就笑，平常每 6 秒笑一下（0.9 秒）
    private fun stand(t: Float, purring: Boolean): Int {
        val smiling = t.isFinite() && t >= 0f && t % SMILE_PERIOD > SMILE_PERIOD - SMILE_SECONDS
        return if (purring || smiling) HAPPY else STAND
    }

    private const val STRIDE_RATE = 0.5f
    private const val SMILE_PERIOD = 6f
    private const val SMILE_SECONDS = 0.9f
}

/**
 * 緬因貓：Muse 畫的長毛虎斑（棕虎斑；「黑貓」用程式換成銀虎斑）。
 * 一列 19 格、每格 160×160、腳底貼齊底部（tools/cutmainecoon.py 產生）：
 * 0～7 走路循環，8 站、9 低頭吃、10 被摸、11 側坐、12 蜷著睡、13 蓄力、14 騰空、15 落地、16 母雞蹲、17 側躺、18 理毛。
 */
internal object MaineCoonFrame : SpriteFrames {
    const val WALK_FRAMES = 8
    const val STAND = 8
    const val EAT = 9
    const val PET = 10
    const val SIT = 11
    const val SLEEP = 12
    const val CROUCH = 13
    const val AIR = 14
    const val LAND = 15
    const val LOAF = 16
    const val LIE = 17
    const val GROOM = 18
    const val COUNT = 19
    override val cell: Int get() = SHEET_CELL

    // 照圖上腳往後踩的距離，一輪約 17dp 才完全不滑；小跑會快到腳糊掉，折衷成約 28dp
    override val strideRate: Float get() = STRIDE_RATE

    private val poses = mapOf(
        CatActivity.Stand to STAND,
        CatActivity.Eat to EAT,
        CatActivity.Sit to SIT,
        CatActivity.Sleep to SLEEP,
        CatActivity.Crouch to CROUCH,
        // 沒有專門的伸懶腰：落地那格後腳懸空，撐著 1.6 秒會像倒立，補圖之前先站著
        CatActivity.Stretch to STAND,
        CatActivity.Air to AIR,
        CatActivity.Land to LAND,
        // 沒有專門的被拎起來：四腳離地的只有騰空那格
        CatActivity.Dragged to AIR,
        CatActivity.Loaf to LOAF,
        CatActivity.Lie to LIE,
        CatActivity.Groom to GROOM,
    )

    override fun pick(activity: CatActivity, stride: Float, t: Float, purring: Boolean): Int = when {
        activity.isWalking() -> walkFrame(stride, WALK_FRAMES)
        // 被摸那張畫的是站姿，坐著、趴著換過去會突然站起來
        purring && activity == CatActivity.Stand -> PET
        else -> poses[activity] ?: STAND
    }

    private const val STRIDE_RATE = 0.8f
}

private fun CatActivity.isWalking(): Boolean = this == CatActivity.Walk || this == CatActivity.Trot

/** 步伐相位換成第幾格走路圖；負數也轉得回來，壞掉的數字停在第一格。 */
private fun walkFrame(stride: Float, count: Int): Int {
    if (!stride.isFinite()) return 0
    val phase = stride - floor(stride)
    return (phase * count).toInt().coerceIn(0, count - 1)
}
