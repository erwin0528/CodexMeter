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
import kotlin.math.roundToInt

/** 用套圖畫的貓：每張套圖是一列、每格 160×160、底部對齊，依動作挑格子。 */
internal enum class SpriteSheet(val res: Int, val frames: SpriteFrames, val altPoses: Boolean = false) {
    CHUBBY_ORANGE(R.drawable.cat_chubby_orange, ChubbyFrame),
    CHUBBY_BLACK(R.drawable.cat_chubby_black, ChubbyFrame),
    // 深色線稿貓的套圖多 6 格備用姿勢（第 19～24 格），每次停下來隨機挑一組
    CHUBBY_OUTLINE_DARK(R.drawable.cat_chubby_outline_dark, ChubbyFrame, altPoses = true),
    MAINE_COON_BROWN(R.drawable.cat_mainecoon_brown, MaineCoonFrame),
    MAINE_COON_SILVER(R.drawable.cat_mainecoon_silver, MaineCoonFrame),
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
