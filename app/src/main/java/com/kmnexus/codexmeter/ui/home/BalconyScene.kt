// 陽台場景的座標都是「舞台高度 = 64 單位」的相對位置；取成常數反而看不出東西擺在哪。
// 每件擺飾一個小畫圖函式，拆到別的檔只會讓「陽台長怎樣」分散在好幾個地方
@file:Suppress("MagicNumber", "TooManyFunctions")

package com.kmnexus.codexmeter.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import com.kmnexus.codexmeter.domain.cat.CatSnack
import com.kmnexus.codexmeter.domain.cat.Decor
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import kotlin.math.sin

/** 大碗在舞台上的位置（單位）：左緣、寬、碗口高度、碗底。 */
internal const val BIG_BOWL_LEFT = 26f
internal const val BIG_BOWL_WIDTH = 48f
private const val RIM_Y = 40f
private const val BOTTOM_Y = 62f

/**
 * 麻糬圓貓模式的陽台：一個看得清楚裡面裝什麼的大碗、買來的擺飾，加菜時飼料一顆顆掉進碗裡。
 * 不寫任何「點這裡」的字：碗夠大、裡面有東西，自然知道要點它。
 *
 * @param fill 碗裡剩多少（0～1，就是主要額度剩幾成）。
 * @param feedSerial 每加一次菜 +1，用來觸發「掉進碗」的動畫。
 */
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件；場景需要的狀態都在參數上
@Composable
internal fun BoxScope.BalconyScene(
    fill: Float,
    locked: Boolean,
    snack: CatSnack,
    feedSerial: Int,
    decor: Set<Decor>,
    stageUnits: Float,
    unitDp: Dp,
    animate: Boolean,
) {
    val colors = CodexMeterTheme.colors
    val shownFill by animateFloatAsState(fill.coerceIn(0f, 1f), tween(FILL_MILLIS), label = "big-bowl-fill")
    val drop = remember { Animatable(1f) }
    LaunchedEffect(feedSerial) {
        if (feedSerial == 0 || !animate) return@LaunchedEffect
        drop.snapTo(0f)
        drop.animateTo(1f, tween(DROP_MILLIS, easing = FastOutSlowInEasing))
    }
    val hub = LocalHomeCatHub.current
    // 告訴外面那層貓碗在哪（吃飯時要走到碗邊）；這個 Box 本身不吃觸控
    Box(
        modifier = Modifier
            .offset(x = unitDp * BIG_BOWL_LEFT, y = unitDp * RIM_Y)
            .size(unitDp * BIG_BOWL_WIDTH, unitDp * (BOTTOM_Y - RIM_Y))
            .onGloballyPositioned { hub?.bowlRect = it.boundsInRoot() },
    )
    val ink = colors.primary
    val accent = colors.accent
    val food = snackColor(snack)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val unit = size.height / UNITS
        scale(unit, unit, pivot = Offset.Zero) {
            drawDecor(decor, stageUnits, ink, accent)
            drawBigBowl(shownFill, locked, snack, food, ink, accent, drop.value)
        }
    }
}

private fun snackColor(snack: CatSnack): Color = when (snack) {
    CatSnack.KIBBLE -> Color(0xFFB7793E)
    CatSnack.DRIED_FISH -> Color(0xFF8FA9BF)
    CatSnack.CHURU -> Color(0xFFE8939A)
}

// ---- 大碗 ----

@Suppress("LongParameterList") // 碗的外觀、內容、動畫進度
private fun DrawScope.drawBigBowl(
    fill: Float,
    locked: Boolean,
    snack: CatSnack,
    food: Color,
    ink: Color,
    accent: Color,
    drop: Float,
) {
    val left = BIG_BOWL_LEFT
    val right = BIG_BOWL_LEFT + BIG_BOWL_WIDTH
    val cx = (left + right) / 2f
    // 剛加菜：碗被飼料砸到，輕輕往下沉一下再彈回來
    val bounce = if (drop < 1f) sin(drop * Math.PI.toFloat()) * 1.2f else 0f
    val body = Path().apply {
        moveTo(left, RIM_Y + bounce)
        lineTo(right, RIM_Y + bounce)
        cubicTo(right - 2f, BOTTOM_Y - 4f, right - 10f, BOTTOM_Y, cx, BOTTOM_Y)
        cubicTo(left + 10f, BOTTOM_Y, left + 2f, BOTTOM_Y - 4f, left, RIM_Y + bounce)
        close()
    }
    // 碗裡的東西：一顆顆排成一座小山，剩越多堆越高；點心的形狀看得出是什麼
    val pieces = (fill * PILE_SPOTS.size).toInt().coerceIn(0, PILE_SPOTS.size)
    PILE_SPOTS.take(pieces).forEach { (dx, dy) ->
        drawSnack(snack, Offset(cx + dx, RIM_Y + bounce + dy), food, ink)
    }
    drawPath(body, Color.White.copy(alpha = 0.92f))
    clipPath(body) {
        // 碗身上一條彩色腰帶＋一個貓掌印，讓它一眼就是「貓碗」
        drawRect(accent.copy(alpha = 0.55f), Offset(left, RIM_Y + 6f + bounce), Size(BIG_BOWL_WIDTH, 3.2f))
        drawPawPrint(Offset(cx, RIM_Y + 14f + bounce), accent.copy(alpha = 0.75f))
    }
    drawPath(body, ink, style = Stroke(1.6f))
    drawLine(ink, Offset(left - 1f, RIM_Y + bounce), Offset(right + 1f, RIM_Y + bounce), 2f, StrokeCap.Round)
    if (pieces == 0 && !locked) {
        // 空碗：碗底剩一點碎屑
        drawCircle(food.copy(alpha = 0.6f), 0.8f, Offset(cx - 5f, RIM_Y + 3f))
        drawCircle(food.copy(alpha = 0.6f), 0.7f, Offset(cx + 4f, RIM_Y + 3.5f))
    }
    if (locked) {
        // 額度鎖住（要重新登入）：碗上蓋一個透明蓋子
        drawArc(
            ink.copy(alpha = 0.55f),
            180f,
            180f,
            false,
            Offset(left - 1f, RIM_Y - 12f),
            Size(BIG_BOWL_WIDTH + 2f, 24f),
            style = Stroke(1.4f),
        )
    }
    if (drop < 1f) drawFallingFood(snack, food, ink, cx, drop)
}

/** 加菜：五顆點心從上面依序掉進碗裡。 */
private fun DrawScope.drawFallingFood(snack: CatSnack, food: Color, ink: Color, cx: Float, drop: Float) {
    FALL_SPOTS.forEachIndexed { i, dx ->
        val t = ((drop - i * FALL_STAGGER) / (1f - FALL_STAGGER * (FALL_SPOTS.size - 1))).coerceIn(0f, 1f)
        if (t <= 0f || t >= 1f) return@forEachIndexed
        val y = 2f + (RIM_Y - 4f) * t * t
        drawSnack(snack, Offset(cx + dx, y), food, ink)
    }
}

/** 點心放大 1.7 倍畫，碗裡的東西才看得清楚。 */
private fun DrawScope.drawSnack(snack: CatSnack, at: Offset, food: Color, ink: Color) {
    scale(SNACK_SCALE, SNACK_SCALE, pivot = at) { drawSnackShape(snack, at, food, ink) }
}

private fun DrawScope.drawPawPrint(c: Offset, color: Color) {
    drawOval(color, Offset(c.x - 2.6f, c.y - 1.2f), Size(5.2f, 4.2f))
    listOf(-3.2f to -3.4f, -1.1f to -4.6f, 1.1f to -4.6f, 3.2f to -3.4f).forEach { (dx, dy) ->
        drawCircle(color, 0.95f, Offset(c.x + dx, c.y + dy))
    }
}

// ---- 擺飾（陽台小舖買的） ----

/** 每件擺飾有固定的位置，彼此不重疊；買了就出現，收起來就消失。 */
private fun DrawScope.drawDecor(decor: Set<Decor>, stageUnits: Float, ink: Color, accent: Color) {
    val line = Stroke(1.2f, cap = StrokeCap.Round)
    if (Decor.STAR_GARLAND in decor) drawGarland(stageUnits, ink, accent, line)
    if (Decor.PLANT in decor) drawPlant(Offset(10f, 62f), ink, line)
    if (Decor.FISH_CUSHION in decor) drawFishCushion(
        Offset(BIG_BOWL_LEFT + BIG_BOWL_WIDTH + 14f, 60f),
        ink,
        accent,
        line,
    )
    if (Decor.BOX_CASTLE in decor) drawBoxCastle(Offset(stageUnits * 0.55f, 62f), ink, line)
    if (Decor.SCRATCH_POST in decor) drawScratchPost(Offset(stageUnits * 0.72f, 62f), ink, accent, line)
    if (Decor.CAT_BED in decor) drawCatBed(Offset(stageUnits - 30f, 62f), ink, accent, line)
    if (Decor.LANTERN in decor) drawLantern(Offset(stageUnits - 10f, 4f), ink, line)
}

/** 小舖清單用的小圖：在 40×40 單位的格子裡畫一件擺飾。 */
internal fun DrawScope.drawDecorIcon(decor: Decor, ink: Color, accent: Color) {
    val line = Stroke(1.2f, cap = StrokeCap.Round)
    when (decor) {
        Decor.PLANT -> drawPlant(Offset(20f, 36f), ink, line)
        Decor.LANTERN -> drawLantern(Offset(20f, 6f), ink, line)
        Decor.CAT_BED -> drawCatBed(Offset(20f, 30f), ink, accent, line)
        Decor.FISH_CUSHION -> drawFishCushion(Offset(18f, 24f), ink, accent, line)
        Decor.SCRATCH_POST -> drawScratchPost(Offset(20f, 37f), ink, accent, line)
        Decor.STAR_GARLAND -> drawGarland(40f, ink, accent, line)
        Decor.BOX_CASTLE -> drawBoxCastle(Offset(20f, 34f), ink, line)
    }
}

private fun DrawScope.drawPlant(base: Offset, ink: Color, line: Stroke) {
    val pot = Path().apply {
        moveTo(base.x - 6f, base.y - 10f)
        lineTo(base.x + 6f, base.y - 10f)
        lineTo(base.x + 4.5f, base.y)
        lineTo(base.x - 4.5f, base.y)
        close()
    }
    drawPath(pot, Color(0xFFD9895B).copy(alpha = 0.85f))
    drawPath(pot, ink, style = line)
    val leaf = Color(0xFF6FB27C)
    listOf(-4f to -24f, 0f to -28f, 4f to -23f, -2f to -19f, 3f to -18f).forEach { (dx, dy) ->
        drawLine(leaf, Offset(base.x, base.y - 10f), Offset(base.x + dx, base.y + dy), 2.2f, StrokeCap.Round)
    }
}

private fun DrawScope.drawFishCushion(c: Offset, ink: Color, accent: Color, line: Stroke) {
    drawOval(accent.copy(alpha = 0.45f), Offset(c.x - 9f, c.y - 5f), Size(16f, 9f))
    drawOval(ink, Offset(c.x - 9f, c.y - 5f), Size(16f, 9f), style = line)
    val tail = Path().apply {
        moveTo(c.x + 6f, c.y - 0.5f)
        lineTo(c.x + 11f, c.y - 4.5f)
        lineTo(c.x + 11f, c.y + 3.5f)
        close()
    }
    drawPath(tail, accent.copy(alpha = 0.45f))
    drawPath(tail, ink, style = line)
    drawCircle(ink, 0.9f, Offset(c.x - 5f, c.y - 1.5f))
}

private fun DrawScope.drawBoxCastle(base: Offset, ink: Color, line: Stroke) {
    val cardboard = Color(0xFFD7B27A)
    drawRect(cardboard, Offset(base.x - 11f, base.y - 18f), Size(22f, 18f))
    drawRect(ink, Offset(base.x - 11f, base.y - 18f), Size(22f, 18f), style = line)
    // 城垛
    for (i in 0..2) drawRect(cardboard, Offset(base.x - 11f + i * 8f, base.y - 22f), Size(6f, 4f))
    for (i in 0..2) drawRect(ink, Offset(base.x - 11f + i * 8f, base.y - 22f), Size(6f, 4f), style = line)
    // 拱門
    drawArc(Color.Black.copy(alpha = 0.35f), 180f, 180f, true, Offset(base.x - 4f, base.y - 9f), Size(8f, 8f))
    drawRect(Color.Black.copy(alpha = 0.35f), Offset(base.x - 4f, base.y - 5f), Size(8f, 5f))
}

private fun DrawScope.drawScratchPost(base: Offset, ink: Color, accent: Color, line: Stroke) {
    drawRect(Color(0xFFCFAE84), Offset(base.x - 3f, base.y - 30f), Size(6f, 28f))
    for (i in 0..5) drawLine(
        ink.copy(alpha = 0.4f),
        Offset(base.x - 3f, base.y - 28f + i * 4.5f),
        Offset(base.x + 3f, base.y - 26f + i * 4.5f),
        0.8f,
    )
    drawRect(ink, Offset(base.x - 3f, base.y - 30f), Size(6f, 28f), style = line)
    drawRoundRect(accent.copy(alpha = 0.5f), Offset(base.x - 9f, base.y - 33f), Size(18f, 4f), CornerRadius(2f))
    drawRoundRect(accent.copy(alpha = 0.5f), Offset(base.x - 10f, base.y - 2.5f), Size(20f, 2.5f), CornerRadius(1.2f))
}

private fun DrawScope.drawCatBed(base: Offset, ink: Color, accent: Color, line: Stroke) {
    drawOval(accent.copy(alpha = 0.35f), Offset(base.x - 16f, base.y - 10f), Size(32f, 10f))
    drawOval(ink, Offset(base.x - 16f, base.y - 10f), Size(32f, 10f), style = line)
    drawOval(Color.White.copy(alpha = 0.7f), Offset(base.x - 11f, base.y - 8f), Size(22f, 5f))
}

private fun DrawScope.drawLantern(top: Offset, ink: Color, line: Stroke) {
    drawLine(ink.copy(alpha = 0.6f), top, Offset(top.x, top.y + 6f), 0.8f)
    drawCircle(Color(0xFFFFD27A).copy(alpha = 0.35f), 9f, Offset(top.x, top.y + 13f))
    drawRoundRect(Color(0xFFFFE2A3), Offset(top.x - 4f, top.y + 6f), Size(8f, 12f), CornerRadius(3f))
    drawRoundRect(ink, Offset(top.x - 4f, top.y + 6f), Size(8f, 12f), CornerRadius(3f), style = line)
}

private fun DrawScope.drawGarland(stageUnits: Float, ink: Color, accent: Color, line: Stroke) {
    val sag = Path().apply {
        moveTo(4f, 3f)
        quadraticTo(stageUnits / 2f, 12f, stageUnits - 4f, 3f)
    }
    drawPath(sag, ink.copy(alpha = 0.45f), style = Stroke(0.7f))
    val count = 7
    for (i in 1..count) {
        val f = i / (count + 1f)
        val x = 4f + (stageUnits - 8f) * f
        // 拋物線上的高度（跟上面那條線一致）
        val y = 3f + 18f * f * (1f - f)
        drawStar(Offset(x, y + 3f), if (i % 2 == 0) accent else Color(0xFFFFD27A), ink, line)
    }
}

private fun DrawScope.drawStar(c: Offset, fill: Color, ink: Color, line: Stroke) {
    val star = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) 2.6f else 1.1f
        val a = Math.toRadians((i * 36.0) - 90.0)
        val p = Offset(c.x + (r * kotlin.math.cos(a)).toFloat(), c.y + (r * kotlin.math.sin(a)).toFloat())
        if (i == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y)
    }
    star.close()
    drawPath(star, fill)
    drawPath(star, ink.copy(alpha = 0.5f), style = Stroke(line.width * 0.5f))
}

/** 碗裡那座小山的每一顆位置（相對碗口中心，越後面越上面）。 */
private val PILE_SPOTS = listOf(
    -12f to -1.5f, -4f to -1.5f, 4f to -1.5f, 12f to -1.5f,
    -8f to -5f, 0f to -5f, 8f to -5f,
    -4f to -8.5f, 4f to -8.5f,
    0f to -11.5f,
)
private val FALL_SPOTS = listOf(-6f, 3f, -1f, 7f, -3f)
private const val FALL_STAGGER = 0.12f
private const val SNACK_SCALE = 1.7f
private const val UNITS = 64f
private const val FILL_MILLIS = 600
private const val DROP_MILLIS = 1_100
