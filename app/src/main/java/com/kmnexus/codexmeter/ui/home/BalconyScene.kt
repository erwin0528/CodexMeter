// 陽台場景的座標都是「舞台高度 = 64 單位」的相對位置；取成常數反而看不出東西擺在哪。
// 碗、擺飾各一個小畫圖函式，拆到別的檔只會讓「陽台長怎樣」分散在好幾個地方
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.kmnexus.codexmeter.R
import androidx.compose.ui.unit.Dp
import com.kmnexus.codexmeter.domain.cat.CatSnack
import com.kmnexus.codexmeter.domain.cat.Decor
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import kotlin.math.sin

/** 大碗在舞台上的位置（單位）：左緣、寬；碗高照素材比例算。 */
internal const val BIG_BOWL_LEFT = 26f
internal const val BIG_BOWL_WIDTH = 48f
private const val BOTTOM_Y = 62f

// 碗身、魚堆素材的寬高比（360×186、360×76，同一個比例縮的）
private const val BODY_RATIO = 186f / 360f
private const val PILE_RATIO = 76f / 360f
private const val BODY_H = BIG_BOWL_WIDTH * BODY_RATIO
private const val PILE_H = BIG_BOWL_WIDTH * PILE_RATIO
private const val RIM_Y = BOTTOM_Y - BODY_H

/** 碗的幾種樣子：照碗裡剩多少（就是主要額度剩幾成）換。 */
internal enum class BowlLook { EMPTY, SCRAPS, LOW, HALF, FULL, HEAPING }

internal fun bowlLook(fill: Float): BowlLook = when {
    !fill.isFinite() || fill <= 0.02f -> BowlLook.EMPTY
    fill < 0.15f -> BowlLook.SCRAPS
    fill < 0.4f -> BowlLook.LOW
    fill < 0.7f -> BowlLook.HALF
    fill < 0.9f -> BowlLook.FULL
    else -> BowlLook.HEAPING
}

/** 陽台用到的圖（阿蝕用 Gemini 畫的那張擺飾素材切出來的）。 */
private class BalconyImages(
    val body: ImageBitmap,
    val pile: ImageBitmap,
    val decor: Map<Decor, ImageBitmap>,
)

@Composable
private fun rememberBalconyImages(): BalconyImages = BalconyImages(
    body = ImageBitmap.imageResource(R.drawable.bowl_body),
    pile = ImageBitmap.imageResource(R.drawable.bowl_fish_pile),
    decor = Decor.entries.associateWith { ImageBitmap.imageResource(it.drawableRes()) },
)

internal fun Decor.drawableRes(): Int = when (this) {
    Decor.PLANT -> R.drawable.decor_plant
    Decor.LANTERN -> R.drawable.decor_lantern
    Decor.CAT_BED -> R.drawable.decor_cat_bed
    Decor.FISH_CUSHION -> R.drawable.decor_fish_cushion
    Decor.SCRATCH_POST -> R.drawable.decor_scratch_post
    Decor.STAR_GARLAND -> R.drawable.decor_star_garland
    Decor.BOX_CASTLE -> R.drawable.decor_box_castle
}

/**
 * 陽台：一個看得清楚裡面裝什麼的大碗、買來的擺飾，加菜時點心一顆顆掉進碗裡。
 * 不寫任何「點這裡」的字：碗夠大、裡面有東西，自然知道要點它。
 *
 * 碗的樣子跟著額度走：滿到冒尖還會閃一下 → 滿碗 → 半碗 → 剩一點 → 只剩碎屑 → 空碗（剩一根魚骨）。
 * 點心是小魚乾時用素材圖那堆魚，其他點心用畫的；不管哪種，額度越少就越往碗裡沉。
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
    val images = rememberBalconyImages()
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
            .size(unitDp * BIG_BOWL_WIDTH, unitDp * BODY_H)
            .onGloballyPositioned { hub?.bowlRect = it.boundsInRoot() },
    )
    val ink = colors.primary
    val food = snackColor(snack)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val unit = size.height / UNITS
        drawDecor(images, decor, stageUnits, unit)
        drawBigBowl(images, unit, BowlState(shownFill, locked, snack, food, ink, drop.value))
    }
}

private class BowlState(
    val fill: Float,
    val locked: Boolean,
    val snack: CatSnack,
    val food: Color,
    val ink: Color,
    val drop: Float,
)

private fun snackColor(snack: CatSnack): Color = when (snack) {
    CatSnack.KIBBLE -> Color(0xFFB7793E)
    CatSnack.DRIED_FISH -> Color(0xFF8FA9BF)
    CatSnack.CHURU -> Color(0xFFE8939A)
}

/** 在舞台上貼一張圖：給中心 x、底部 y、高度（都是單位），寬照圖的比例。 */
@Suppress("LongParameterList") // 一張圖放哪、多大
private fun DrawScope.drawSprite(image: ImageBitmap, centerX: Float, bottom: Float, height: Float, unit: Float) {
    val h = height * unit
    val w = h * image.width / image.height
    drawImage(
        image = image,
        dstOffset = IntOffset((centerX * unit - w / 2f).toInt(), (bottom * unit - h).toInt()),
        dstSize = IntSize(w.toInt(), h.toInt()),
        filterQuality = FilterQuality.High,
    )
}

// ---- 大碗 ----

private fun DrawScope.drawBigBowl(images: BalconyImages, unit: Float, b: BowlState) {
    val cx = BIG_BOWL_LEFT + BIG_BOWL_WIDTH / 2f
    val look = bowlLook(b.fill)
    // 剛加菜：碗被點心砸到，輕輕往下沉一下再彈回來
    val bounce = if (b.drop < 1f) sin(b.drop * Math.PI.toFloat()) * 1.2f else 0f
    if (look != BowlLook.EMPTY) {
        // 額度越少，那堆點心越往碗裡沉（碗身畫在上面，沉下去的部分自然被擋住）
        val sink = (1f - b.fill.coerceIn(0f, 1f)) * (PILE_H + 1f)
        val pileBottom = RIM_Y + 2.5f + sink + bounce
        if (b.snack == CatSnack.DRIED_FISH) {
            drawSprite(images.pile, cx, pileBottom, PILE_H, unit)
        } else {
            scale(unit, unit, pivot = Offset.Zero) {
                PILE_SPOTS.forEach { (dx, dy) ->
                    drawSnack(b.snack, Offset(cx + dx, pileBottom - 2f + dy), b.food, b.ink)
                }
            }
        }
    }
    drawSprite(images.body, cx, BOTTOM_Y + bounce, BODY_H, unit)
    scale(unit, unit, pivot = Offset.Zero) {
        when (look) {
            BowlLook.EMPTY -> drawFishBone(Offset(cx + 2f, RIM_Y + 2.2f + bounce), b.ink)
            BowlLook.SCRAPS -> {
                drawCircle(b.food, 0.9f, Offset(cx - 6f, RIM_Y + 2.4f))
                drawCircle(b.food, 0.8f, Offset(cx + 5f, RIM_Y + 2.6f))
                drawCircle(b.food, 0.7f, Offset(cx + 1f, RIM_Y + 2.2f))
            }
            BowlLook.HEAPING -> {
                // 滿到冒尖：上面閃兩下
                drawGlint(Offset(cx - 9f, RIM_Y - PILE_H - 1f))
                drawGlint(Offset(cx + 11f, RIM_Y - PILE_H + 2f))
            }
            else -> Unit
        }
        if (b.locked) {
            // 額度鎖住（要重新登入）：碗上蓋一個透明蓋子
            drawArc(
                b.ink.copy(alpha = 0.55f), 180f, 180f, false,
                Offset(BIG_BOWL_LEFT - 1f, RIM_Y - 12f), Size(BIG_BOWL_WIDTH + 2f, 24f), style = Stroke(1.4f),
            )
        }
        if (b.drop < 1f) drawFallingFood(b.snack, b.food, b.ink, cx, b.drop)
    }
}

/** 空碗：碗口露出一根魚骨頭，很明顯「吃光了」。 */
private fun DrawScope.drawFishBone(c: Offset, ink: Color) {
    val stroke = Stroke(0.7f, cap = StrokeCap.Round)
    val bone = ink.copy(alpha = 0.7f)
    drawLine(bone, Offset(c.x - 6f, c.y), Offset(c.x + 5f, c.y), stroke.width, StrokeCap.Round)
    for (i in 0..3) {
        val x = c.x - 3.5f + i * 2.4f
        drawLine(bone, Offset(x, c.y - 1.6f), Offset(x + 0.6f, c.y + 1.6f), stroke.width * 0.8f, StrokeCap.Round)
    }
    drawCircle(bone, 1.5f, Offset(c.x + 6.2f, c.y), style = stroke)
    val tail = Path().apply {
        moveTo(c.x - 6f, c.y)
        lineTo(c.x - 8.5f, c.y - 1.8f)
        lineTo(c.x - 8.5f, c.y + 1.8f)
        close()
    }
    drawPath(tail, bone, style = stroke)
}

private fun DrawScope.drawGlint(c: Offset) {
    val glow = Color(0xFFFFD27A)
    drawLine(glow, Offset(c.x - 2f, c.y), Offset(c.x + 2f, c.y), 0.7f, StrokeCap.Round)
    drawLine(glow, Offset(c.x, c.y - 2f), Offset(c.x, c.y + 2f), 0.7f, StrokeCap.Round)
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

// ---- 擺飾（陽台小舖買的） ----

/** 每件擺飾有固定的位置，彼此不重疊；買了就出現，收起來就消失。 */
private fun DrawScope.drawDecor(images: BalconyImages, decor: Set<Decor>, stageUnits: Float, unit: Float) {
    fun put(d: Decor, centerX: Float, bottom: Float, height: Float) {
        if (d in decor) images.decor[d]?.let { drawSprite(it, centerX, bottom, height, unit) }
    }
    images.decor[Decor.STAR_GARLAND]?.takeIf { Decor.STAR_GARLAND in decor }?.let { g ->
        val width = stageUnits - 8f
        drawSprite(g, stageUnits / 2f, 1f + width * g.height / g.width, width * g.height / g.width, unit)
    }
    put(Decor.LANTERN, stageUnits - 12f, 27f, 26f)
    put(Decor.PLANT, 10f, BOTTOM_Y, 30f)
    put(Decor.FISH_CUSHION, BIG_BOWL_LEFT + BIG_BOWL_WIDTH + 13f, BOTTOM_Y, 9f)
    put(Decor.BOX_CASTLE, stageUnits * 0.55f, BOTTOM_Y, 30f)
    put(Decor.SCRATCH_POST, stageUnits * 0.72f, BOTTOM_Y, 34f)
    put(Decor.CAT_BED, stageUnits - 26f, BOTTOM_Y, 15f)
}

/** 畫的點心（飼料、肉泥）堆成小山的每一顆位置（相對碗口中心，越後面越上面）。 */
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
