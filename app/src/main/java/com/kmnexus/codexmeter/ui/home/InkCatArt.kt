// 水墨貓的筆畫都是畫布寬高的比例座標；取成常數只會變成 TAIL_CTRL_2_X，反而看不出筆是怎麼走的。
// 檔名叫 InkCatArt 跟 RoundCatArt 成對，裡面第一個型別剛好是色票
@file:Suppress("MagicNumber", "MatchingDeclarationName")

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
import com.kmnexus.codexmeter.domain.cat.CatActivity
import kotlin.math.PI
import kotlin.math.sin

/**
 * 水墨貓的顏色：墨線、身上那層淡彩、眼睛。
 * 橘貓是赭石色的淡彩配焦墨線；黑貓是濃墨一團，眼睛是一點玉綠。
 */
internal data class InkPalette(
    val ink: Color,
    val wash: Color,
    val eye: Color,
    val paper: Color,
    /** 胸前那抹留白：橘貓有，黑貓沒有（濃墨一團才好看）。 */
    val chestBlaze: Boolean = true,
) {
    companion object {
        val Ginger = InkPalette(
            ink = Color(0xFF3B2A1E),
            wash = Color(0xFFD08A4E).copy(alpha = 0.78f),
            eye = Color(0xFF3B2A1E),
            paper = Color(0xFFF7F1E6),
        )

        /** 深色模式下濃墨會吃進背景，所以墨線改成淡淡的月白色。 */
        fun black(dark: Boolean) = InkPalette(
            ink = if (dark) Color(0xFFCBD2DC) else Color(0xFF15171C),
            wash = Color(0xFF23262E).copy(alpha = 0.92f),
            eye = Color(0xFF7FCFA6),
            paper = Color(0xFFF7F1E6),
            chestBlaze = false,
        )
    }
}

/**
 * 第三種畫風：水墨貓。用毛筆的感覺畫：一筆勾出坐姿的輪廓、身上一層淡彩、尾巴是一條由粗到細的長筆畫，
 * 眼睛只點兩筆。動作跟麻糬圓貓共用同一套「壓扁／拉長」，所以在卡片上跑跳趴睡都一樣。
 */
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件；每個參數都是畫一隻貓必要的即時狀態
@Composable
internal fun InkCat(
    palette: InkPalette,
    activity: () -> CatActivity,
    facingRight: () -> Boolean,
    speed: () -> Float,
    purring: () -> Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val clock = remember { RoundCatClock() }
    val frame = remember { mutableLongStateOf(0L) }
    val currentSpeed by rememberUpdatedState(speed)
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            clock.advance(((now - last) / NANOS_F).coerceIn(0f, MAX_DT_F), currentSpeed())
            last = now
            frame.longValue = now
        }
    }
    Canvas(modifier = modifier) {
        frame.longValue // 讀一下，讓每幀重畫
        drawInkCat(palette, activity(), purring(), facingRight(), clock.breath, clock.stride)
    }
}

@Suppress("LongParameterList") // 一隻貓這一幀需要的全部狀態
internal fun DrawScope.drawInkCat(
    p: InkPalette,
    activity: CatActivity,
    purring: Boolean,
    facingRight: Boolean,
    breath: Float,
    stride: Float,
) {
    val w = size.width
    val h = size.height
    val (sx, sy) = squash(activity, breath)
    val brush = (w * 0.05f).coerceIn(2f, 6f)
    scale(if (facingRight) sx else -sx, sy, Offset(w * 0.5f, h * 0.92f)) {
        if (activity == CatActivity.Sleep) {
            drawInkSleeping(p, brush)
            return@scale
        }
        val wag = if (purring || activity == CatActivity.Groom) 0.10f else 0.05f
        drawInkTail(p, brush, sin(breath * 2f * PI.toFloat()) * w * wag)
        drawInkBody(p, brush)
        drawInkPaws(p, brush, activity, stride)
        drawInkHead(p, brush, closed = purring || activity in INK_SQUINT)
    }
}

private val INK_SQUINT = setOf(
    CatActivity.Groom,
    CatActivity.Lie,
    CatActivity.Loaf,
    CatActivity.Stretch,
    CatActivity.Eat,
)

/** 尾巴：從屁股甩出去的一條 S 形長筆畫，越到尾端越細（分三段畫，筆一段比一段細）。 */
private fun DrawScope.drawInkTail(p: InkPalette, brush: Float, swing: Float) {
    val w = size.width
    val h = size.height
    val points = listOf(
        Offset(w * 0.24f, h * 0.86f),
        Offset(w * 0.06f, h * 0.80f),
        Offset(w * 0.04f + swing * 0.5f, h * 0.58f),
        Offset(w * 0.14f + swing, h * 0.44f),
    )
    val widths = listOf(brush * 1.5f, brush * 1.05f, brush * 0.55f)
    for (i in 0 until points.size - 1) {
        val a = points[i]
        val b = points[i + 1]
        val mid = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
        val seg = Path().apply {
            moveTo(a.x, a.y)
            quadraticTo(mid.x - w * 0.02f, mid.y, b.x, b.y)
        }
        drawPath(seg, p.ink, style = Stroke(widths[i], cap = StrokeCap.Round))
    }
}

/** 坐姿身體：一個上窄下寬的水滴，淡彩打底、外面一圈墨線（右下故意斷筆，像毛筆收尾）。 */
private fun DrawScope.drawInkBody(p: InkPalette, brush: Float) {
    val w = size.width
    val h = size.height
    val body = Path().apply {
        moveTo(w * 0.42f, h * 0.44f)
        cubicTo(w * 0.18f, h * 0.56f, w * 0.14f, h * 0.92f, w * 0.40f, h * 0.92f)
        lineTo(w * 0.66f, h * 0.92f)
        cubicTo(w * 0.86f, h * 0.90f, w * 0.80f, h * 0.56f, w * 0.62f, h * 0.44f)
        close()
    }
    drawPath(body, p.wash)
    val outline = Path().apply {
        moveTo(w * 0.42f, h * 0.44f)
        cubicTo(w * 0.18f, h * 0.56f, w * 0.14f, h * 0.92f, w * 0.40f, h * 0.92f)
        moveTo(w * 0.62f, h * 0.44f)
        cubicTo(w * 0.80f, h * 0.56f, w * 0.84f, h * 0.80f, w * 0.78f, h * 0.88f)
    }
    drawPath(outline, p.ink, style = Stroke(brush, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // 胸前一抹留白（紙的顏色），像筆鋒掃過留下的空白
    if (p.chestBlaze) drawOval(p.paper.copy(alpha = 0.55f), Offset(w * 0.47f, h * 0.56f), Size(w * 0.14f, h * 0.20f))
}

/** 兩隻前腳：兩筆短短的豎線，走路時一前一後；理毛時舉起一隻。 */
private fun DrawScope.drawInkPaws(p: InkPalette, brush: Float, activity: CatActivity, stride: Float) {
    val w = size.width
    val h = size.height
    val wave = sin(stride * 2f * PI.toFloat())
    val step = when (activity) {
        CatActivity.Trot -> wave * w * 0.10f
        CatActivity.Walk -> wave * w * 0.06f
        else -> 0f
    }
    val stroke = Stroke(brush * 0.9f, cap = StrokeCap.Round)
    val lift = if (activity == CatActivity.Air) h * 0.07f else 0f
    drawLine(
        p.ink,
        Offset(w * 0.47f - step, h * 0.70f),
        Offset(w * 0.46f - step, h * 0.92f - lift),
        stroke.width,
        StrokeCap.Round,
    )
    val frontEnd = if (activity == CatActivity.Groom) Offset(w * 0.60f, h * 0.48f) else Offset(
        w * 0.60f + step,
        h * 0.92f - lift,
    )
    drawLine(p.ink, Offset(w * 0.59f + step, h * 0.70f), frontEnd, stroke.width, StrokeCap.Round)
}

/** 頭：圓中帶尖的耳朵（筆尖往上一挑），眼睛兩筆、鼻子一點、三根鬍鬚。 */
private fun DrawScope.drawInkHead(p: InkPalette, brush: Float, closed: Boolean) {
    val w = size.width
    val h = size.height
    val cx = w * 0.53f
    val cy = h * 0.32f
    val ears = Path().apply {
        moveTo(cx - w * 0.17f, cy - h * 0.02f)
        lineTo(cx - w * 0.15f, cy - h * 0.24f)
        lineTo(cx - w * 0.04f, cy - h * 0.13f)
        moveTo(cx + w * 0.04f, cy - h * 0.13f)
        lineTo(cx + w * 0.16f, cy - h * 0.24f)
        lineTo(cx + w * 0.18f, cy - h * 0.02f)
    }
    drawOval(p.wash, Offset(cx - w * 0.19f, cy - h * 0.15f), Size(w * 0.38f, h * 0.30f))
    drawPath(ears, p.wash)
    drawPath(ears, p.ink, style = Stroke(brush * 0.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawArc(
        p.ink,
        20f,
        140f,
        false,
        Offset(cx - w * 0.19f, cy - h * 0.15f),
        Size(w * 0.38f, h * 0.30f),
        style = Stroke(brush * 0.8f, cap = StrokeCap.Round),
    )
    drawInkEyes(p, brush, cx, cy, closed)
    drawCircle(p.ink, brush * 0.4f, Offset(cx, cy + h * 0.06f))
    val whisker = p.ink.copy(alpha = 0.55f)
    listOf(-0.015f, 0.01f).forEach { dy ->
        drawLine(
            whisker,
            Offset(cx + w * 0.06f, cy + h * (0.07f + dy)),
            Offset(cx + w * 0.24f, cy + h * (0.05f + dy * 2f)),
            brush * 0.22f,
        )
        drawLine(
            whisker,
            Offset(cx - w * 0.06f, cy + h * (0.07f + dy)),
            Offset(cx - w * 0.24f, cy + h * (0.05f + dy * 2f)),
            brush * 0.22f,
        )
    }
}

/** 眼睛：閉眼是兩筆彎弧；睜眼是紙色杏仁眼＋墨色（或玉綠）眼珠。 */
private fun DrawScope.drawInkEyes(p: InkPalette, brush: Float, cx: Float, cy: Float, closed: Boolean) {
    val w = size.width
    val h = size.height
    val eyeY = cy - h * 0.01f
    if (closed) {
        drawArc(
            p.ink,
            200f,
            140f,
            false,
            Offset(cx - w * 0.11f, eyeY - h * 0.02f),
            Size(w * 0.07f, h * 0.05f),
            style = Stroke(brush * 0.45f, cap = StrokeCap.Round),
        )
        drawArc(
            p.ink,
            200f,
            140f,
            false,
            Offset(cx + w * 0.04f, eyeY - h * 0.02f),
            Size(w * 0.07f, h * 0.05f),
            style = Stroke(brush * 0.45f, cap = StrokeCap.Round),
        )
    } else {
        // 杏仁眼：紙色眼白＋墨色（或玉綠）眼珠
        listOf(cx - w * 0.075f, cx + w * 0.075f).forEach { ex ->
            drawOval(p.paper, Offset(ex - w * 0.04f, eyeY - h * 0.022f), Size(w * 0.08f, h * 0.044f))
            drawOval(p.eye, Offset(ex - w * 0.012f, eyeY - h * 0.02f), Size(w * 0.024f, h * 0.04f))
        }
    }
}

/** 睡覺：一團墨暈開的圓，尾巴圍一圈，閉眼一筆。 */
private fun DrawScope.drawInkSleeping(p: InkPalette, brush: Float) {
    val w = size.width
    val h = size.height
    drawOval(p.wash, Offset(w * 0.14f, h * 0.58f), Size(w * 0.72f, h * 0.34f))
    drawArc(
        p.ink,
        160f,
        220f,
        false,
        Offset(w * 0.14f, h * 0.58f),
        Size(w * 0.72f, h * 0.34f),
        style = Stroke(brush, cap = StrokeCap.Round),
    )
    drawArc(
        p.ink,
        10f,
        150f,
        false,
        Offset(w * 0.18f, h * 0.72f),
        Size(w * 0.60f, h * 0.22f),
        style = Stroke(brush * 0.7f, cap = StrokeCap.Round),
    )
    drawArc(
        p.ink,
        20f,
        140f,
        false,
        Offset(w * 0.56f, h * 0.68f),
        Size(w * 0.10f, h * 0.05f),
        style = Stroke(brush * 0.45f, cap = StrokeCap.Round),
    )
}

private const val NANOS_F = 1_000_000_000f
private const val MAX_DT_F = 0.05f
