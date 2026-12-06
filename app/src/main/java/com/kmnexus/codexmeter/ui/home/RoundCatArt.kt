// 造型照 Gemini v0.9.0 規格書的「麻糬圓貓」（RoundCatRenderer）：全部是畫布寬高的比例座標，
// 取成常數只會變成 EAR_L_X_1 這種名字，反而看不出畫在哪
@file:Suppress("MagicNumber")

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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ScaleFactor
import com.kmnexus.codexmeter.domain.cat.CatActivity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** 麻糬圓貓的毛色（照 Gemini 規格的色票）。 */
internal data class RoundCatPalette(
    val body: Color,
    val belly: Color,
    val outline: Color,
    val eye: Color,
    val cheek: Color,
    val mark: Color,
    val isBlack: Boolean,
) {
    companion object {
        /** 奶油橘虎斑：額頭三條紋、白肚子。 */
        val Orange = RoundCatPalette(
            body = Color(0xFFF6B97A),
            belly = Color(0xFFFFF4E4),
            outline = Color(0xFF5A3E2B),
            eye = Color(0xFF3A261A),
            cheek = Color(0x66F28B9C),
            mark = Color(0xFFD98744),
            isBlack = false,
        )

        /** 星夜黑貓：琥珀金眼、胸口月牙；深色模式用月光灰描邊，淺色模式用墨色描邊。 */
        fun black(dark: Boolean) = RoundCatPalette(
            body = Color(0xFF1A2030),
            belly = Color(0xFF1A2030),
            outline = if (dark) Color(0xB8CBD5E1) else Color(0xFF111622),
            eye = Color(0xFFFBBF24),
            cheek = Color(0x33FBBF24),
            mark = Color(0xFFE2E8F0),
            isBlack = true,
        )
    }
}

/**
 * 每隻貓一份的路徑快取：所有 Path 先建好、每幀 rewind() 重用，畫的時候不再 new 任何物件
 * （Gemini 規格的零配置做法；兩隻貓 120Hz 一起跑也不會一直觸發記憶體回收造成掉幀）。
 */
internal class RoundCatPathCache {
    val body = Path()
    val tail = Path()
    val earL = Path()
    val earR = Path()
    val head = Path()
    val accent = Path()
    val eyeArc = Path()
    var strokeWidth = -1f
        private set
    var outline = Stroke(1f)
        private set
    var tailOuter = Stroke(1f)
        private set
    var tailInner = Stroke(1f)
        private set
    var mouth = Stroke(1f)
        private set

    /** 線寬跟著貓的大小走；大小沒變就沿用上次的 Stroke，不重建。 */
    fun ensureStrokes(w: Float) {
        val sw = (w * 0.042f).coerceIn(2f, 5f)
        if (sw == strokeWidth) return
        strokeWidth = sw
        outline = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        tailOuter = Stroke(sw * 3.3f, cap = StrokeCap.Round)
        tailInner = Stroke(sw * 2.1f, cap = StrokeCap.Round)
        mouth = Stroke(sw * 0.75f, cap = StrokeCap.Round)
    }
}

/**
 * 麻糬圓貓。動作靠「壓扁、拉長」表現（蹲低變扁、跳起來變長、落地再壓一下），
 * 走路時兩隻圓腳一前一後交替，閒著會呼吸、會甩尾巴；睡覺縮成一顆麻糬。
 *
 * animate = false（特效關掉、睡著）時完全不跑每幀計算，直接畫靜止的一張（0 fps）。
 */
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件；每個參數都是畫一隻貓必要的即時狀態
@Composable
internal fun RoundCat(
    palette: RoundCatPalette,
    activity: () -> CatActivity,
    facingRight: () -> Boolean,
    speed: () -> Float,
    purring: () -> Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val cache = remember { RoundCatPathCache() }
    val clock = remember { RoundCatClock() }
    val frame = remember { mutableLongStateOf(0L) }
    val currentSpeed by rememberUpdatedState(speed)
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            clock.advance(((now - last) / NANOS).coerceIn(0f, MAX_DT), currentSpeed())
            last = now
            frame.longValue = now
        }
    }
    Canvas(modifier = modifier) {
        frame.longValue // 讀一下，讓每幀重畫
        drawRoundCat(cache, palette, activity(), purring(), facingRight(), clock.breath, clock.stride)
    }
}

/** 兩個相位：呼吸／甩尾照時間走（約 2 秒一輪），步伐照實際移動距離走（走多快腳就換多快）。 */
internal class RoundCatClock {
    var breath = 0f
        private set
    var stride = 0f
        private set

    fun advance(dt: Float, speedDp: Float) {
        breath = (breath + dt * BREATH_HZ) % 1f
        stride = (stride + abs(speedDp) * dt / STRIDE_DP) % 1f
    }
}

/**
 * 每種動作的壓扁、拉長比例（寬、高）。閒著的動作再疊上呼吸起伏。
 * 回傳 ScaleFactor（兩個 Float 包成一個 Long 的值類別）而不是 Pair：每幀呼叫也不會產生新物件給垃圾回收。
 */
internal fun squash(activity: CatActivity, breath: Float): ScaleFactor = when (activity) {
    CatActivity.Crouch -> ScaleFactor(1.14f, 0.85f)
    CatActivity.Air -> ScaleFactor(0.89f, 1.14f)
    CatActivity.Land -> ScaleFactor(1.16f, 0.83f)
    CatActivity.Trot -> ScaleFactor(1.10f, 0.91f)
    CatActivity.Dragged -> ScaleFactor(0.91f, 1.11f)
    CatActivity.Stretch -> ScaleFactor(1.15f, 0.88f)
    CatActivity.Lie -> ScaleFactor(1.12f, 0.86f)
    CatActivity.Loaf -> ScaleFactor(1.06f, 0.92f)
    // 吃飯：低頭一下一下地啃（比呼吸快四倍的小起伏）
    CatActivity.Eat -> {
        val bite = sin(breath * 8f * PI.toFloat()) * 0.04f
        ScaleFactor(1.06f + bite, 0.9f - bite)
    }
    else -> {
        val br = sin(breath * 2f * PI.toFloat()) * 0.028f
        ScaleFactor(1f - br, 1f + br)
    }
}

@Suppress("LongParameterList") // 一隻貓這一幀需要的全部狀態
internal fun DrawScope.drawRoundCat(
    cache: RoundCatPathCache,
    p: RoundCatPalette,
    activity: CatActivity,
    purring: Boolean,
    facingRight: Boolean,
    breath: Float,
    stride: Float,
) {
    val w = size.width
    val h = size.height
    cache.ensureStrokes(w)
    val (sx, sy) = squash(activity, breath)
    // 以腳底中心為支點壓扁拉長：貓是「坐著被壓扁」，腳不會離開地面
    scale(if (facingRight) sx else -sx, sy, Offset(w * 0.5f, h * 0.90f)) {
        if (activity == CatActivity.Sleep) {
            drawSleepingMochi(cache, p)
        } else {
            val wag = if (purring || activity == CatActivity.Groom) 0.12f else 0.06f
            val swing = sin(breath * 2f * PI.toFloat()) * w * wag
            drawRoundTail(cache, p, swing)
            drawRoundBody(cache, p)
            drawRoundPaws(cache, p, activity, stride)
            drawRoundHead(cache, p)
            // 呼嚕、理毛、趴著、伸懶腰時瞇眼
            val squint = purring || activity in SQUINT
            drawRoundFace(cache, p, squint)
        }
    }
}

private val SQUINT = setOf(CatActivity.Groom, CatActivity.Lie, CatActivity.Loaf, CatActivity.Stretch, CatActivity.Eat)

/** 睡覺：整隻縮成一顆麻糬，只剩一條彎彎的閉眼。 */
private fun DrawScope.drawSleepingMochi(cache: RoundCatPathCache, p: RoundCatPalette) {
    val w = size.width
    val h = size.height
    cache.body.apply {
        rewind()
        moveTo(w * 0.14f, h * 0.85f)
        cubicTo(w * 0.12f, h * 0.42f, w * 0.88f, h * 0.42f, w * 0.86f, h * 0.85f)
        cubicTo(w * 0.70f, h * 0.92f, w * 0.30f, h * 0.92f, w * 0.14f, h * 0.85f)
        close()
    }
    drawPath(cache.body, p.body)
    drawPath(cache.body, p.outline, style = cache.outline)
    cache.eyeArc.apply {
        rewind()
        moveTo(w * 0.61f, h * 0.68f)
        cubicTo(w * 0.65f, h * 0.73f, w * 0.71f, h * 0.73f, w * 0.75f, h * 0.68f)
    }
    drawPath(cache.eyeArc, p.eye, style = cache.outline)
}

/** 蓬鬆尾巴：先畫粗的描邊色、再畫細一點的毛色，尾巴尖照呼吸相位左右甩。 */
private fun DrawScope.drawRoundTail(cache: RoundCatPathCache, p: RoundCatPalette, swing: Float) {
    val w = size.width
    val h = size.height
    cache.tail.apply {
        rewind()
        moveTo(w * 0.21f, h * 0.78f)
        cubicTo(w * 0.03f, h * 0.72f, w * 0.03f + swing, h * 0.46f, w * 0.15f + swing, h * 0.36f)
    }
    drawPath(cache.tail, p.outline, style = cache.tailOuter)
    drawPath(cache.tail, p.body, style = cache.tailInner)
}

/** 圓潤梨形身體：橘貓有白肚子，黑貓胸口有月牙。 */
private fun DrawScope.drawRoundBody(cache: RoundCatPathCache, p: RoundCatPalette) {
    val w = size.width
    val h = size.height
    cache.body.apply {
        rewind()
        moveTo(w * 0.25f, h * 0.49f)
        cubicTo(w * 0.10f, h * 0.58f, w * 0.12f, h * 0.90f, w * 0.38f, h * 0.90f)
        cubicTo(w * 0.54f, h * 0.92f, w * 0.70f, h * 0.90f, w * 0.78f, h * 0.83f)
        cubicTo(w * 0.87f, h * 0.73f, w * 0.84f, h * 0.50f, w * 0.69f, h * 0.46f)
        close()
    }
    drawPath(cache.body, p.body)
    if (p.isBlack) {
        cache.accent.apply {
            rewind()
            moveTo(w * 0.63f, h * 0.60f)
            cubicTo(w * 0.57f, h * 0.64f, w * 0.58f, h * 0.72f, w * 0.65f, h * 0.73f)
            cubicTo(w * 0.61f, h * 0.70f, w * 0.61f, h * 0.63f, w * 0.63f, h * 0.60f)
            close()
        }
        drawPath(cache.accent, p.mark)
    } else {
        drawOval(p.belly, Offset(w * 0.45f, h * 0.56f), Size(w * 0.33f, h * 0.30f))
    }
    drawPath(cache.body, p.outline, style = cache.outline)
}

/** 兩隻圓圓短腳：走路、小跑時一前一後交替；被拎著時晃來晃去；跳起來時收起來。 */
private fun DrawScope.drawRoundPaws(
    cache: RoundCatPathCache,
    p: RoundCatPalette,
    activity: CatActivity,
    stride: Float,
) {
    val w = size.width
    val h = size.height
    val wave = sin(stride * 2f * PI.toFloat())
    val step = when (activity) {
        CatActivity.Trot -> wave * w * 0.13f
        CatActivity.Walk -> wave * w * 0.08f
        CatActivity.Dragged -> wave * w * 0.06f
        else -> 0f
    }
    val y = h * 0.83f + if (activity == CatActivity.Air) -h * 0.07f else 0f
    val paw = Size(w * 0.14f, h * 0.11f)
    // 理毛：前腳舉到嘴邊
    val frontY = if (activity == CatActivity.Groom) h * 0.50f else y
    drawOval(p.belly, Offset(w * 0.25f - step, y), paw)
    drawOval(p.outline, Offset(w * 0.25f - step, y), paw, style = cache.outline)
    drawOval(p.belly, Offset(w * 0.62f + step, frontY), paw)
    drawOval(p.outline, Offset(w * 0.62f + step, frontY), paw, style = cache.outline)
}

/** 圓耳與麻糬圓臉；橘貓額頭三條虎斑。 */
private fun DrawScope.drawRoundHead(cache: RoundCatPathCache, p: RoundCatPalette) {
    val w = size.width
    val h = size.height
    cache.earL.apply {
        rewind()
        moveTo(w * 0.33f, h * 0.30f)
        cubicTo(w * 0.26f, h * 0.11f, w * 0.35f, h * 0.07f, w * 0.48f, h * 0.21f)
        close()
    }
    cache.earR.apply {
        rewind()
        moveTo(w * 0.61f, h * 0.21f)
        cubicTo(w * 0.74f, h * 0.07f, w * 0.82f, h * 0.11f, w * 0.77f, h * 0.30f)
        close()
    }
    drawPath(cache.earL, p.body)
    drawPath(cache.earL, p.outline, style = cache.outline)
    drawPath(cache.earR, p.body)
    drawPath(cache.earR, p.outline, style = cache.outline)
    cache.head.apply {
        rewind()
        moveTo(w * 0.55f, h * 0.18f)
        cubicTo(w * 0.85f, h * 0.18f, w * 0.90f, h * 0.43f, w * 0.79f, h * 0.54f)
        cubicTo(w * 0.68f, h * 0.61f, w * 0.41f, h * 0.61f, w * 0.31f, h * 0.54f)
        cubicTo(w * 0.20f, h * 0.43f, w * 0.25f, h * 0.18f, w * 0.55f, h * 0.18f)
        close()
    }
    drawPath(cache.head, p.body)
    if (!p.isBlack) {
        val sw = cache.strokeWidth * 0.9f
        drawLine(p.mark, Offset(w * 0.49f, h * 0.20f), Offset(w * 0.49f, h * 0.26f), sw, StrokeCap.Round)
        drawLine(p.mark, Offset(w * 0.55f, h * 0.20f), Offset(w * 0.55f, h * 0.285f), sw, StrokeCap.Round)
        drawLine(p.mark, Offset(w * 0.61f, h * 0.20f), Offset(w * 0.61f, h * 0.26f), sw, StrokeCap.Round)
    }
    drawPath(cache.head, p.outline, style = cache.outline)
}

/** 眼睛、腮紅、ω 嘴。瞇眼時兩隻眼睛變成彎彎的弧線。 */
private fun DrawScope.drawRoundFace(cache: RoundCatPathCache, p: RoundCatPalette, squint: Boolean) {
    val w = size.width
    val h = size.height
    val ey = h * 0.38f
    if (squint) {
        cache.eyeArc.apply {
            rewind()
            moveTo(w * 0.412f, ey + h * 0.01f)
            cubicTo(w * 0.44f, ey - h * 0.048f, w * 0.48f, ey - h * 0.048f, w * 0.508f, ey + h * 0.01f)
            moveTo(w * 0.642f, ey + h * 0.01f)
            cubicTo(w * 0.67f, ey - h * 0.048f, w * 0.71f, ey - h * 0.048f, w * 0.738f, ey + h * 0.01f)
        }
        drawPath(cache.eyeArc, p.eye, style = cache.outline)
    } else {
        val r = w * 0.052f
        drawCircle(p.eye, r, Offset(w * 0.46f, ey))
        drawCircle(p.eye, r, Offset(w * 0.69f, ey))
        drawCircle(Color.White, r * 0.35f, Offset(w * 0.46f - r * 0.28f, ey - r * 0.28f))
        drawCircle(Color.White, r * 0.35f, Offset(w * 0.69f - r * 0.28f, ey - r * 0.28f))
    }
    drawOval(p.cheek, Offset(w * 0.34f, h * 0.43f), Size(w * 0.10f, h * 0.048f))
    drawOval(p.cheek, Offset(w * 0.70f, h * 0.43f), Size(w * 0.10f, h * 0.048f))
    cache.accent.apply {
        rewind()
        moveTo(w * 0.53f, h * 0.455f)
        cubicTo(w * 0.55f, h * 0.49f, w * 0.58f, h * 0.49f, w * 0.585f, h * 0.455f)
        cubicTo(w * 0.59f, h * 0.49f, w * 0.62f, h * 0.49f, w * 0.64f, h * 0.455f)
    }
    drawPath(cache.accent, p.outline, style = cache.mouth)
}

private const val NANOS = 1_000_000_000f
private const val MAX_DT = 0.05f
private const val BREATH_HZ = 0.5f
private const val STRIDE_DP = 22f
