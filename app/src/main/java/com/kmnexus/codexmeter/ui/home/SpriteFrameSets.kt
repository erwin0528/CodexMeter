package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.domain.cat.CatActivity
import kotlin.math.floor

/** 每張套圖一格的邊長（像素）。 */
private const val SHEET_CELL = 160

/**
 * 走路圖上踩地的腳每格往後退 10.5 像素，八格一輪共 84 像素：首頁貓 48dp 約 25dp、
 * 其他分頁 52dp 約 27dp。取中間值，兩邊著地時各只差約半個 dp，看不出滑步。
 * 改 tools/walkcycle.py 的 STEP 時這裡要跟著改。
 */
private const val DRAWN_STRIDE_RATE = 0.84f

/**
 * 胖胖貓：阿蝕用 Gemini 畫的第二套貓（胖橘貓、炭黑貓、深色模式發光線稿貓），純側面。
 * 一列 25 格、每格 160×160、腳底貼齊底部（tools/cutchubby.py 產生）：
 * 0～7 走路循環（腿是程式畫的，見 tools/walkcycle.py），8 伸懶腰，
 * 9 站、10 低頭吃、11 站著瞇眼笑、12 側坐、13 蜷著睡、
 * 14 被摸開心（目前沒用到：橘貓畫成站的、黑貓畫成坐的，拿來換表情身體會跳）；
 * 15～21 是 Muse 補畫的蓄力、騰空、落地、母雞蹲、趴平、理毛、被拎起來；
 * 22～24 是側坐、母雞蹲、趴平的瞇眼笑臉，跟原本那格只差眼睛（tools/squint.py）。
 */
internal object ChubbyFrame : SpriteFrames {
    const val WALK_FRAMES = 8
    const val STRETCH = 8
    const val STAND = 9
    const val EAT = 10
    const val HAPPY = 11
    const val SIT = 12
    const val SLEEP = 13
    const val TAP = 14
    const val CROUCH = 15
    const val AIR = 16
    const val LAND = 17
    const val LOAF = 18
    const val LIE = 19
    const val GROOM = 20
    const val HELD = 21
    const val HAPPY_SIT = 22
    const val HAPPY_LOAF = 23
    const val HAPPY_LIE = 24
    const val COUNT = 25

    /** 有備用姿勢的套圖總格數：原本 25 格＋站、吃、吃飽、坐、睡、被摸的備用版，最後是備用坐姿的笑臉。 */
    const val COUNT_WITH_ALT = 32
    private const val ALT_SHIFT = COUNT - STAND
    override val cell: Int get() = SHEET_CELL

    override val strideRate: Float get() = DRAWN_STRIDE_RATE

    // 只有 Gemini 那六個停下來的姿勢有備用版，走路、跳躍換了腳步會亂
    override fun alt(index: Int): Int = when (index) {
        in STAND..TAP -> index + ALT_SHIFT
        HAPPY_SIT -> COUNT_WITH_ALT - 1
        else -> index
    }

    // 笑臉一定要跟原本那格同一個身形，不然被摸時整隻貓會突然換姿勢
    private val smiles = mapOf(
        CatActivity.Stand to HAPPY,
        CatActivity.Sit to HAPPY_SIT,
        CatActivity.Loaf to HAPPY_LOAF,
        CatActivity.Lie to HAPPY_LIE,
    )

    private val poses = mapOf(
        CatActivity.Stand to STAND,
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
        // 一個步伐相位（0～1）走完八格：步伐跟著實際移動距離，走多快腳就換多快
        activity.isWalking() -> walkFrame(stride, WALK_FRAMES)
        purring || smilesNow(activity, t) -> smiles[activity] ?: still(activity)
        else -> still(activity)
    }

    private fun still(activity: CatActivity): Int = poses[activity] ?: SIT

    // 站著、坐著平常每 6 秒笑一下（0.9 秒）；趴著的時候安靜一點，被摸才笑
    private fun smilesNow(activity: CatActivity, t: Float): Boolean =
        (activity == CatActivity.Stand || activity == CatActivity.Sit) &&
            t.isFinite() && t >= 0f && t % SMILE_PERIOD > SMILE_PERIOD - SMILE_SECONDS

    private const val SMILE_PERIOD = 6f
    private const val SMILE_SECONDS = 0.9f
}

/**
 * 緬因貓：Muse 畫的長毛虎斑（棕虎斑；「黑貓」用程式換成銀虎斑）。
 * 一列 24 格、每格 160×160、腳底貼齊底部（tools/cutmainecoon.py 產生）：
 * 0～7 走路循環（腿是程式畫的，見 tools/walkcycle.py），8 站、9 低頭吃、10 被摸、11 側坐、12 蜷著睡、
 * 13 蓄力、14 騰空、15 落地、16 母雞蹲、17 側躺、18 理毛、19 伸懶腰、20 被拎起來；
 * 21～23 是側坐、母雞蹲、側躺的瞇眼笑臉，跟原本那格只差眼睛（tools/squint.py）。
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
    const val STRETCH = 19
    const val HELD = 20
    const val HAPPY_SIT = 21
    const val HAPPY_LOAF = 22
    const val HAPPY_LIE = 23
    const val COUNT = 24
    override val cell: Int get() = SHEET_CELL

    override val strideRate: Float get() = DRAWN_STRIDE_RATE

    private val smiles = mapOf(
        CatActivity.Stand to PET,
        CatActivity.Sit to HAPPY_SIT,
        CatActivity.Loaf to HAPPY_LOAF,
        CatActivity.Lie to HAPPY_LIE,
    )

    private val poses = mapOf(
        CatActivity.Stand to STAND,
        CatActivity.Eat to EAT,
        CatActivity.Sit to SIT,
        CatActivity.Sleep to SLEEP,
        CatActivity.Crouch to CROUCH,
        CatActivity.Stretch to STRETCH,
        CatActivity.Air to AIR,
        CatActivity.Land to LAND,
        CatActivity.Dragged to HELD,
        CatActivity.Loaf to LOAF,
        CatActivity.Lie to LIE,
        CatActivity.Groom to GROOM,
    )

    override fun pick(activity: CatActivity, stride: Float, t: Float, purring: Boolean): Int = when {
        activity.isWalking() -> walkFrame(stride, WALK_FRAMES)
        else -> smiles[activity].takeIf { purring } ?: poses[activity] ?: STAND
    }
}

private fun CatActivity.isWalking(): Boolean = this == CatActivity.Walk || this == CatActivity.Trot

/** 步伐相位換成第幾格走路圖；負數也轉得回來，壞掉的數字停在第一格。 */
private fun walkFrame(stride: Float, count: Int): Int {
    if (!stride.isFinite()) return 0
    val phase = stride - floor(stride)
    return (phase * count).toInt().coerceIn(0, count - 1)
}
