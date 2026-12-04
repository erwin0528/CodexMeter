// 這個檔案全是貓的頭、腳、尾巴在 64×44 畫布上的相對座標；取成常數反而看不出畫在哪。
// 一個部位一個小畫圖函式，拆到別的檔反而要跳著看才知道整隻貓怎麼組起來
@file:Suppress("MagicNumber", "TooManyFunctions")

package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.kmnexus.codexmeter.domain.cat.CatActivity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** 畫布大小（單位）：64 寬、44 高，貓面向右、腳踩在 y = 42。 */
private const val CANVAS_W = 64f
private const val CANVAS_H = 44f

/**
 * 側面的 2D 貓：四隻腳照步伐交替、尾巴像水一樣一節一節擺、會呼吸、會眨眼，
 * 換姿勢時骨架慢慢內插過去（坐下、趴下、伸懶腰都是「流」過去的）。
 *
 * 全部用參數讀取（lambda），位置每幀變也只會重畫、不會重組。
 * animate = false（特效關掉、睡著）時完全不跑每幀計算，直接畫目標姿勢（0 fps）。
 */
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件；每個參數都是畫一隻貓必要的即時狀態
@Composable
internal fun SideCat(
    coat: CatCoat,
    activity: () -> CatActivity,
    facingRight: () -> Boolean,
    speed: () -> Float,
    falling: () -> Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val rig = remember { SideCatRig() }
    val frame = remember { mutableLongStateOf(0L) }
    val currentActivity by rememberUpdatedState(activity)
    val currentSpeed by rememberUpdatedState(speed)
    val currentFalling by rememberUpdatedState(falling)
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / NANOS).coerceIn(0f, MAX_DT)
            last = now
            rig.advance(dt, SidePose.of(currentActivity(), currentFalling()), currentSpeed())
            frame.longValue = now
        }
    }
    Canvas(modifier = modifier) {
        frame.longValue // 讀一下，讓每幀重畫
        if (!animate) rig.snap(SidePose.of(activity(), falling()))
        val unit = minOf(size.width / CANVAS_W, size.height / CANVAS_H)
        val left = (size.width - CANVAS_W * unit) / 2f
        val top = size.height - CANVAS_H * unit
        translate(left, top) {
            scale(unit, unit, pivot = Offset.Zero) {
                val flip = if (facingRight()) 1f else -1f
                scale(flip, 1f, pivot = Offset(CANVAS_W / 2f, CANVAS_H / 2f)) {
                    drawSideCat(rig.pose, coat, rig.time, rig.phase)
                }
            }
        }
    }
}

/** 一隻貓的動畫狀態：目前（內插中的）姿勢、經過時間、步伐相位。不是 Compose state，只在畫的時候讀。 */
internal class SideCatRig {
    var pose: SidePose = SidePose.of(CatActivity.Stand, falling = false)
        private set
    var time: Float = 0f
        private set
    var phase: Float = 0f
        private set

    fun advance(dt: Float, target: SidePose, speedDp: Float) {
        time += dt
        // 指數趨近：不管幀率多少，大約 0.2 秒走完九成，換姿勢很順
        pose = pose.lerp(target, 1f - exp(-dt * BLEND_RATE))
        // 步伐跟實際移動距離綁在一起：走多快腳就換多快，不會「滑步」
        val stride = if (pose.gait > 1.2f) TROT_STRIDE_DP else WALK_STRIDE_DP
        phase = (phase + abs(speedDp) * dt / stride * TWO_PI) % TWO_PI
    }

    fun snap(target: SidePose) {
        pose = target
    }
}

internal fun DrawScope.drawSideCat(pose: SidePose, coat: CatCoat, t: Float, phase: Float) {
    val breathe = 1f + pose.breath * 0.035f * sin(t * 2.4f)
    // 走路時身體跟著步伐上下輕晃
    val bob = -pose.gait * 0.7f * abs(sin(phase))
    val p = pose.copy(
        hip = pose.hip + Offset(0f, bob),
        shoulder = pose.shoulder + Offset(0f, bob),
        head = pose.head + Offset(0f, bob * 0.6f),
        hipR = pose.hipR * breathe,
        chestR = pose.chestR * breathe,
        waistR = pose.waistR * breathe,
    )
    val farFur = lerp(coat.fur, coat.outline, 0.22f)
    // 遠側的腳先畫（被身體擋住一部分），近側的最後畫
    drawLeg(p, coat, farFur, front = false, near = false, phase = phase + PI.toFloat())
    drawLeg(p, coat, farFur, front = true, near = false, phase = phase + PI.toFloat() * 1.5f)
    drawTail(p, coat, t)
    drawTorso(p, coat)
    drawLeg(p, coat, coat.fur, front = false, near = true, phase = phase)
    drawLeg(p, coat, coat.fur, front = true, near = true, phase = phase + PI.toFloat() * 0.5f)
    drawSideHead(p, coat, t)
}

// ---- 身體 ----

private fun torsoPath(p: SidePose): Path {
    val hipBlob = Path().apply { addOval(Rect(p.hip, p.hipR)) }
    val chest = Path().apply { addOval(Rect(p.shoulder, p.chestR)) }
    val waist = capsule(p.hip, p.shoulder, p.waistR)
    // 脖子：肩膀到頭之間的一段，讓頭不是飄在身體上
    val neck = capsule(p.shoulder, p.head + Offset(-1.5f, 2.5f), 4.6f)
    return union(union(union(hipBlob, chest), waist), neck)
}

private fun DrawScope.drawTorso(p: SidePose, coat: CatCoat) {
    val torso = torsoPath(p)
    drawPath(torso, coat.fur)
    clipPath(torso) {
        // 肚子的淺色毛：沿著背脊下方一條橢圓
        val mid = (p.hip + p.shoulder) / 2f
        val len = hypot(p.shoulder.x - p.hip.x, p.shoulder.y - p.hip.y)
        drawOval(coat.belly, Offset(mid.x - len * 0.55f, mid.y + p.waistR * 0.35f), Size(len * 1.15f, p.waistR * 1.6f))
        coat.stripe?.let { stripe -> drawStripes(p, stripe) }
    }
    drawPath(torso, coat.outline, style = Stroke(width = 1.3f, join = StrokeJoin.Round))
    coat.moon?.let { moon ->
        val c = p.shoulder + Offset(p.chestR * 0.5f, p.chestR * 0.2f)
        drawCircle(moon, 1.8f, c)
        drawCircle(coat.fur, 1.5f, c + Offset(0.9f, -0.5f))
    }
}

/** 虎斑：背上幾道往下收的紋，沿著背脊分布。 */
private fun DrawScope.drawStripes(p: SidePose, stripe: Color) {
    val stroke = Stroke(width = 1.7f, cap = StrokeCap.Round)
    for (i in 0..3) {
        val f = 0.08f + i * 0.24f
        val spine = p.hip + (p.shoulder - p.hip) * f
        val r = p.waistR + (if (i == 0) p.hipR - p.waistR else 0f) * 0.6f
        val path = Path().apply {
            moveTo(spine.x + 0.5f, spine.y - r - 1f)
            quadraticTo(spine.x - 1.2f, spine.y - r * 0.55f, spine.x - 0.4f, spine.y - r * 0.1f)
        }
        drawPath(path, stripe, style = stroke)
    }
}

// ---- 腳 ----

@Suppress("LongParameterList") // 一隻腳需要的資訊都在這
private fun DrawScope.drawLeg(p: SidePose, coat: CatCoat, fur: Color, front: Boolean, near: Boolean, phase: Float) {
    if (p.legShow < 0.05f) return
    val shift = if (near) Offset.Zero else Offset(2.4f, -0.6f)
    val root = if (front) p.shoulder + Offset(0.8f, p.chestR * 0.45f) else p.hip + Offset(1.2f, p.hipR * 0.4f)
    val attach = root + shift
    val grooming = front && near
    val foot = footPosition(p, attach, front, grooming, phase)
    val mid = (attach + foot) / 2f
    // 前腳手肘往後彎一點、後腳腳踝往後折：側面看才像貓腿，不是兩根棍子；
    // 舉起來理毛的前腳：手肘往前頂，腳掌彎回嘴邊
    val bend = when {
        grooming && p.pawRaise > 0.5f -> Offset(4f, 2.5f)
        front -> Offset(-1.2f, 0f)
        else -> Offset(-3.2f, 0.4f)
    }
    val leg = Path().apply {
        moveTo(attach.x, attach.y)
        quadraticTo(mid.x + bend.x, mid.y + bend.y, foot.x, foot.y)
    }
    drawPath(leg, coat.outline, style = Stroke(width = 5.8f, cap = StrokeCap.Round))
    drawPath(leg, fur, style = Stroke(width = 4f, cap = StrokeCap.Round))
    // 大腿根部粗一點：側面看貓腿是上粗下細
    drawCircle(fur, 2.6f, attach + (foot - attach) * 0.18f)
    val paw = Rect(Offset(foot.x - 2.3f, foot.y - 1.5f), Size(4.6f, 2.8f))
    drawOval(fur, paw.topLeft, paw.size)
    drawOval(coat.outline, paw.topLeft, paw.size, style = Stroke(width = 0.7f))
}

private fun footPosition(p: SidePose, attach: Offset, front: Boolean, grooming: Boolean, phase: Float): Offset {
    var foot = attach + (if (front) p.frontFoot else p.rearFoot) * p.legShow
    // 步伐：腳往前送的那半圈抬起來，往後蹬的那半圈貼地
    if (p.gait > 0.01f) foot += Offset(p.gait * 3.6f * sin(phase), -p.gait * 2.4f * max(0f, cos(phase)))
    // 理毛：近側前腳舉到嘴邊
    if (grooming && p.pawRaise > 0.01f) foot += (p.head + Offset(3.5f, 5.5f) - foot) * p.pawRaise
    return foot
}

// ---- 尾巴 ----

/** 尾巴分十節，每節多彎一點、再加上一個往尾端傳過去的波，看起來像在甩、在飄。 */
private fun DrawScope.drawTail(p: SidePose, coat: CatCoat, t: Float) {
    val segments = 10
    val segment = 2.3f
    var point = p.hip + Offset(-p.hipR * 0.78f, -p.hipR * 0.2f)
    val path = Path().apply { moveTo(point.x, point.y) }
    for (i in 1..segments) {
        val f = i / segments.toFloat()
        val wave = p.tailSway * sin(t * 1.7f - i * 0.5f) * f
        val angle = Math.toRadians((p.tailBase + p.tailCurl * f + wave).toDouble())
        // 0 度＝水平往後（-x），角度往上轉（y 往上是負的）
        point += Offset((-cos(angle) * segment).toFloat(), (-sin(angle) * segment).toFloat())
        path.lineTo(point.x, point.y)
    }
    drawPath(path, coat.outline, style = Stroke(width = 4.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, coat.fur, style = Stroke(width = 2.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    coat.stripe?.let { drawCircle(it, 1.3f, point) }
}

// ---- 頭 ----

private fun DrawScope.drawSideHead(p: SidePose, coat: CatCoat, t: Float) {
    val h = p.head
    rotate(p.headTilt, pivot = h) {
        val back = p.earsBack
        val farFur = lerp(coat.fur, coat.outline, 0.22f)
        // 遠側耳朵（比較暗、被頭擋住一半）
        val farTip = Offset(-4.6f - back * 4f, -12.6f + back * 3.5f)
        drawEar(h, Offset(-5.4f, -5f), Offset(-0.4f, -7.4f), farTip, farFur, coat)
        val headShape = union(
            Path().apply { addOval(Rect(h, 8.8f)) },
            Path().apply { addOval(Rect(Offset(h.x + 2.4f, h.y + 0.4f), Size(7.6f, 5.6f))) },
        )
        drawPath(headShape, coat.fur)
        drawPath(headShape, coat.outline, style = Stroke(width = 1.3f, join = StrokeJoin.Round))
        // 近側耳朵＋粉紅內耳
        val tip = Offset(3.2f - back * 4.5f, -13.4f + back * 4f)
        drawEar(h, Offset(-0.2f, -7.2f), Offset(6f, -5.2f), tip, coat.fur, coat)
        drawPath(triangle(h + Offset(1.4f, -7f), h + Offset(4.9f, -5.8f), h + tip * 0.85f), coat.innerEar)
        coat.stripe?.let { stripe ->
            drawLine(stripe, h + Offset(-2.5f, -7.6f), h + Offset(-1.8f, -4.6f), 1.3f, StrokeCap.Round)
            drawLine(stripe, h + Offset(0.2f, -8.1f), h + Offset(0.4f, -5f), 1.3f, StrokeCap.Round)
        }
        drawFace(h, coat, p.eyesOpen * blink(t))
    }
}

@Suppress("LongParameterList") // 三個頂點＋顏色
private fun DrawScope.drawEar(h: Offset, a: Offset, b: Offset, tip: Offset, fur: Color, coat: CatCoat) {
    val ear = triangle(h + a, h + b, h + tip)
    drawPath(ear, fur)
    drawPath(ear, coat.outline, style = Stroke(width = 1.2f, join = StrokeJoin.Round))
}

private fun DrawScope.drawFace(h: Offset, coat: CatCoat, open: Float) {
    drawOval(coat.blush, Offset(h.x + 1.2f, h.y + 2.6f), Size(3.6f, 2f))
    drawEye(h + Offset(3.6f, -1.2f), 2.5f, open, coat)
    drawEye(h + Offset(8.1f, -1.6f), 1.7f, open, coat)
    // 鼻子在嘴筒最前面
    drawPath(triangle(h + Offset(9.6f, 1.2f), h + Offset(11.2f, 1.1f), h + Offset(10.5f, 2.4f)), coat.nose)
    val mouth = Path().apply {
        moveTo(h.x + 10.4f, h.y + 2.5f)
        quadraticTo(h.x + 9.8f, h.y + 4.1f, h.x + 8.7f, h.y + 3.6f)
    }
    drawPath(mouth, coat.outline, style = Stroke(width = 0.7f, cap = StrokeCap.Round))
    val whisker = coat.outline.copy(alpha = 0.45f)
    drawLine(whisker, h + Offset(8.5f, 2.6f), h + Offset(15.5f, 1.4f), 0.45f)
    drawLine(whisker, h + Offset(8.5f, 3.2f), h + Offset(15f, 4.4f), 0.45f)
}

private fun DrawScope.drawEye(c: Offset, w: Float, open: Float, coat: CatCoat) {
    if (open < 0.18f) {
        // 閉眼：一條往下彎的弧線（睡覺、瞇眼）
        val arc = Path().apply {
            moveTo(c.x - w / 2f, c.y)
            quadraticTo(c.x, c.y + 1.2f, c.x + w / 2f, c.y)
        }
        drawPath(arc, coat.outline, style = Stroke(width = 0.9f, cap = StrokeCap.Round))
        return
    }
    val height = 3f * open
    drawOval(coat.eye, Offset(c.x - w / 2f, c.y - height / 2f), Size(w, height))
    coat.pupil?.let { drawOval(it, Offset(c.x - w * 0.14f, c.y - height * 0.42f), Size(w * 0.28f, height * 0.84f)) }
    drawCircle(Color.White.copy(alpha = 0.85f), w * 0.16f, c + Offset(w * 0.18f, -height * 0.2f))
}

/** 每 4.3 秒眨一次眼，閉 0.12 秒。 */
private fun blink(t: Float): Float = if (t % 4.3f > 4.18f) 0.1f else 1f

// ---- 小工具 ----

/** 兩點之間一條粗細固定的膠囊（兩端的圓由旁邊的圓形補上）。 */
private fun capsule(a: Offset, b: Offset, r: Float): Path {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = hypot(dx, dy).coerceAtLeast(0.001f)
    val n = Offset(-dy / len * r, dx / len * r)
    val body = Path().apply {
        moveTo(a.x + n.x, a.y + n.y)
        lineTo(b.x + n.x, b.y + n.y)
        lineTo(b.x - n.x, b.y - n.y)
        lineTo(a.x - n.x, a.y - n.y)
        close()
    }
    // 用聯集組起來，不要直接塞在同一條 Path：繞行方向相反時會變成挖洞
    return union(union(body, Path().apply { addOval(Rect(a, r)) }), Path().apply { addOval(Rect(b, r)) })
}

private fun triangle(a: Offset, b: Offset, c: Offset) = Path().apply {
    moveTo(a.x, a.y)
    lineTo(b.x, b.y)
    lineTo(c.x, c.y)
    close()
}

private fun union(a: Path, b: Path): Path = Path().apply { op(a, b, PathOperation.Union) }

private const val NANOS = 1_000_000_000f
private const val MAX_DT = 0.05f
private const val BLEND_RATE = 11f
private const val WALK_STRIDE_DP = 26f
private const val TROT_STRIDE_DP = 34f
private const val TWO_PI = (2 * PI).toFloat()
