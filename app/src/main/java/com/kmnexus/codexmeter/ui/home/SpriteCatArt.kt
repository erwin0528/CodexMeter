package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatActivity
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 流線貓：阿蝕用 Gemini 畫的 13 格貓咪套圖（沙金貓、炭黑貓、深色模式的發光線稿貓）。
 * 每張套圖是一列 13 格、每格 160×160、底部對齊；這裡依動作挑格子，
 * 走路時「壓低 A／壓低 B」兩格交替就是步伐，閒著會眨眼、歪頭、回頭看。
 */
internal enum class SpriteSheet(val res: Int, val frames: SpriteFrames, val altPoses: Boolean = false) {
    SAND(R.drawable.cat_sheet_sand, SpriteFrame),
    BLACK(R.drawable.cat_sheet_black, SpriteFrame),
    OUTLINE_DARK(R.drawable.cat_sheet_outline_dark, SpriteFrame),
    CHUBBY_ORANGE(R.drawable.cat_chubby_orange, ChubbyFrame),
    CHUBBY_BLACK(R.drawable.cat_chubby_black, ChubbyFrame),
    // 深色線稿貓的套圖多 6 格備用姿勢（第 12～17 格），每次停下來隨機挑一組
    CHUBBY_OUTLINE_DARK(R.drawable.cat_chubby_outline_dark, ChubbyFrame, altPoses = true),
}

/** 一套貓圖怎麼依動作挑格子：每格都是 [cell]×[cell] 的正方形，排成一列。 */
internal interface SpriteFrames {
    val cell: Int

    /** 走完一輪腳步的速度倍率：1 是麻糬圓貓的小碎步，腿畫得長、一步跨得遠的套圖要調低，腳才不會抖。 */
    val strideRate: Float get() = 1f

    /** stride 是步伐相位（0～1），t 是經過秒數。回傳第幾格。 */
    fun pick(activity: CatActivity, stride: Float, t: Float, purring: Boolean): Int

    /** 有備用姿勢的套圖：把 [pick] 挑到的格子換成備用那格；沒有備用的格子原樣回傳。 */
    fun alt(index: Int): Int = index
}

/** 套圖裡每一格是什麼（照 Gemini 交接包的索引）。 */
internal object SpriteFrame : SpriteFrames {
    const val IDLE_SIT = 0
    const val HEAD_TILT = 1
    const val WINK = 2
    const val BLINK = 3
    const val HAPPY = 4
    const val HAPPY_OPEN = 5
    const val SLEEP = 6
    const val GROOM = 7
    const val LOAF = 8
    const val ALERT = 9
    const val LOOK_BACK = 10
    const val CROUCH_A = 11
    const val CROUCH_B = 12
    const val CELL = 160
    const val COUNT = 13
    override val cell: Int get() = CELL

    /** 閒著的時候偶爾換的小表情：歪頭、眨一隻眼、回頭看、開心。 */
    private val IDLE_ACCENTS = intArrayOf(HEAD_TILT, WINK, LOOK_BACK, HAPPY, HEAD_TILT, ALERT)

    /**
     * 依動作挑格子。stride 是步伐相位（0～1），t 是經過秒數（拿來排眨眼、小表情）。
     * 純計算，好測：每個動作一定落在 0～12 之間。
     */
    override fun pick(activity: CatActivity, stride: Float, t: Float, purring: Boolean): Int = when (activity) {
        CatActivity.Walk, CatActivity.Trot -> if (stride % 1f < HALF) CROUCH_A else CROUCH_B
        CatActivity.Crouch, CatActivity.Land, CatActivity.Eat -> CROUCH_A
        CatActivity.Air, CatActivity.Stretch -> CROUCH_B
        CatActivity.Sleep -> SLEEP
        CatActivity.Groom -> GROOM
        CatActivity.Loaf, CatActivity.Lie -> LOAF
        CatActivity.Dragged -> HEAD_TILT
        CatActivity.Stand -> ALERT
        CatActivity.Sit -> if (purring) HAPPY else idle(t)
    }

    // 每 4.3 秒眨一次眼（閉 0.18 秒）；每 7 秒的開頭 1.4 秒換一個小表情（輪流，不隨機，同一秒畫兩次結果一樣）
    private fun idle(t: Float): Int = when {
        !t.isFinite() || t < 0f -> IDLE_SIT
        t % BLINK_PERIOD > BLINK_PERIOD - BLINK_SECONDS -> BLINK
        t % ACCENT_PERIOD < ACCENT_SECONDS -> IDLE_ACCENTS[floor(t / ACCENT_PERIOD).toInt().mod(IDLE_ACCENTS.size)]
        else -> IDLE_SIT
    }

    private const val HALF = 0.5f
    private const val BLINK_PERIOD = 4.3f
    private const val BLINK_SECONDS = 0.18f
    private const val ACCENT_PERIOD = 7f
    private const val ACCENT_SECONDS = 1.4f
}

/**
 * 胖胖貓：阿蝕用 Gemini 畫的第二套貓（胖橘貓、炭黑貓、深色模式發光線稿貓），純側面。
 * 一列 12 格、每格 160×160、腳底貼齊底部（tools/cutchubby.py 從 art/gemini/chubby 產生）：
 * 0～3 是走路循環，4 貼地伸長（伸懶腰用）、5 身體拉長（起跳、空中、落地用），6 站、7 低頭吃、8 吃飽瞇眼、9 側坐、10 蜷著睡、11 被摸開心。
 */
internal object ChubbyFrame : SpriteFrames {
    const val WALK_FIRST = 0
    const val WALK_FRAMES = 4
    const val STAND = 6
    const val EAT = 7
    const val HAPPY = 8
    const val SIT = 9
    const val SLEEP = 10
    const val TAP = 11
    const val CELL = 160
    const val COUNT = 12

    /** 有備用姿勢的套圖總格數：原本 12 格＋站、吃、吃飽、坐、睡、被摸的備用版。 */
    const val COUNT_WITH_ALT = 18
    private const val ALT_SHIFT = COUNT_WITH_ALT - COUNT
    override val cell: Int get() = CELL

    // 一輪跨兩步、共約 44dp，跟圖上腳張開的寬度對得起來
    override val strideRate: Float get() = STRIDE_RATE

    // 走路和跳躍的格子沒有備用版（換了腳步會亂），只換停下來的姿勢
    override fun alt(index: Int): Int = if (index in STAND..TAP) index + ALT_SHIFT else index

    // 壓低身體、尾巴甩平的兩格：混在走路裡會上下彈，走路不用。
    // 跳躍從頭到尾都用 LEAP：CROUCH 整隻貼地，起跳落地各閃一下看起來像被壓扁，只留給伸懶腰
    const val CROUCH = 4
    const val LEAP = 5

    override fun pick(activity: CatActivity, stride: Float, t: Float, purring: Boolean): Int = when (activity) {
        // 一個步伐相位（0～1）走完四格：步伐跟著實際移動距離，走多快腳就換多快
        CatActivity.Walk, CatActivity.Trot -> WALK_FIRST + walkFrame(stride)
        CatActivity.Crouch, CatActivity.Air, CatActivity.Land -> LEAP
        CatActivity.Stretch -> CROUCH
        CatActivity.Eat -> EAT
        CatActivity.Sleep -> SLEEP
        CatActivity.Groom -> HAPPY
        CatActivity.Dragged -> TAP
        CatActivity.Stand -> STAND
        CatActivity.Sit, CatActivity.Loaf, CatActivity.Lie -> if (purring) TAP else idle(t)
    }

    private fun walkFrame(stride: Float): Int {
        if (!stride.isFinite()) return 0
        val phase = stride - floor(stride) // 0～1，負數也轉得回來
        return (phase * WALK_FRAMES).toInt().coerceIn(0, WALK_FRAMES - 1)
    }

    // 坐著每 6 秒瞇眼笑一下（0.9 秒），其他時間乖乖坐好
    private fun idle(t: Float): Int = when {
        !t.isFinite() || t < 0f -> SIT
        t % SMILE_PERIOD > SMILE_PERIOD - SMILE_SECONDS -> HAPPY
        else -> SIT
    }

    private const val STRIDE_RATE = 0.5f
    private const val SMILE_PERIOD = 6f
    private const val SMILE_SECONDS = 0.9f
}

@Suppress("FunctionNaming", "LongParameterList") // Compose 元件；每個參數都是畫一隻貓必要的即時狀態
@Composable
internal fun SpriteCat(
    sheet: SpriteSheet,
    activity: () -> CatActivity,
    facingRight: () -> Boolean,
    speed: () -> Float,
    purring: () -> Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val image = ImageBitmap.imageResource(sheet.res)
    val clock = remember { RoundCatClock() }
    val time = remember { floatArrayOf(0f) }
    val frame = remember { mutableLongStateOf(0L) }
    val pose = remember { PoseBlend() }
    val ease = remember { SquashEase() }
    val currentActivity by rememberUpdatedState(activity)
    val currentSpeed by rememberUpdatedState(speed)
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / NANOS).coerceIn(0f, MAX_DT)
            clock.advance(dt, currentSpeed() * sheet.frames.strideRate)
            time[0] += dt
            ease.advance(spriteSquash(currentActivity(), clock.breath), dt)
            last = now
            frame.longValue = now
        }
    }
    Canvas(modifier = modifier) {
        frame.longValue // 讀一下，讓每幀重畫
        val act = activity()
        val frames = sheet.frames
        pose.update(act, sheet.altPoses)
        val picked = frames.pick(act, clock.stride, time[0], purring())
        val index = if (pose.useAlt) frames.alt(picked) else picked
        val fading = pose.show(index, act, time[0], animated = animate)
        val (sx, sy) = ease.current
        val side = minOf(size.width, size.height)
        val left = ((size.width - side) / 2f).roundToInt()
        val top = (size.height - side).roundToInt()
        val flip = if (facingRight()) 1f else -1f
        // 以腳底中心為支點：蹲低變扁、跳起來拉長，腳不離地
        val dst = IntSize(side.roundToInt(), side.roundToInt())
        scale(sx * flip, sy, Offset(size.width / 2f, size.height)) {
            fun cell(i: Int, alpha: Float) = drawImage(
                image = image,
                srcOffset = IntOffset(i * frames.cell, 0),
                srcSize = IntSize(frames.cell, frames.cell),
                dstOffset = IntOffset(left, top),
                dstSize = dst,
                alpha = alpha,
                filterQuality = FilterQuality.High,
            )
            cell(index, 1f)
            // 換姿勢時舊的那格疊在上面慢慢淡掉：身體一直是實的，不會閃一下變透明
            if (fading != null) cell(fading.first, fading.second)
        }
    }
}

private const val NANOS = 1_000_000_000f
private const val MAX_DT = 0.05f
