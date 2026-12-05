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
internal enum class SpriteSheet(val res: Int) {
    SAND(R.drawable.cat_sheet_sand),
    BLACK(R.drawable.cat_sheet_black),
    OUTLINE_DARK(R.drawable.cat_sheet_outline_dark),
}

/** 套圖裡每一格是什麼（照 Gemini 交接包的索引）。 */
internal object SpriteFrame {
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

    /** 閒著的時候偶爾換的小表情：歪頭、眨一隻眼、回頭看、開心。 */
    private val IDLE_ACCENTS = intArrayOf(HEAD_TILT, WINK, LOOK_BACK, HAPPY, HEAD_TILT, ALERT)

    /**
     * 依動作挑格子。stride 是步伐相位（0～1），t 是經過秒數（拿來排眨眼、小表情）。
     * 純計算，好測：每個動作一定落在 0～12 之間。
     */
    fun pick(activity: CatActivity, stride: Float, t: Float, purring: Boolean): Int = when (activity) {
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
    val currentSpeed by rememberUpdatedState(speed)
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / NANOS).coerceIn(0f, MAX_DT)
            clock.advance(dt, currentSpeed())
            time[0] += dt
            last = now
            frame.longValue = now
        }
    }
    Canvas(modifier = modifier) {
        frame.longValue // 讀一下，讓每幀重畫
        val act = activity()
        val index = SpriteFrame.pick(act, clock.stride, time[0], purring())
        val (sx, sy) = squash(act, clock.breath)
        val side = minOf(size.width, size.height)
        val left = ((size.width - side) / 2f).roundToInt()
        val top = (size.height - side).roundToInt()
        val flip = if (facingRight()) 1f else -1f
        // 以腳底中心為支點：蹲低變扁、跳起來拉長，腳不離地
        scale(sx * flip, sy, Offset(size.width / 2f, size.height)) {
            drawImage(
                image = image,
                srcOffset = IntOffset(index * SpriteFrame.CELL, 0),
                srcSize = IntSize(SpriteFrame.CELL, SpriteFrame.CELL),
                dstOffset = IntOffset(left, top),
                dstSize = IntSize(side.roundToInt(), side.roundToInt()),
                filterQuality = FilterQuality.High,
            )
        }
    }
}

private const val NANOS = 1_000_000_000f
private const val MAX_DT = 0.05f
