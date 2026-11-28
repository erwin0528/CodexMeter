// 這個檔案全是貓臉、貓肚子在 64×64 畫布上的座標，抽成常數反而看不出畫在哪
@file:Suppress("MagicNumber")

package com.kmnexus.codexmeter.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import com.kmnexus.codexmeter.domain.cat.CatSnack

/**
 * 貓的毛色。顏色固定，不跟著淺色／深色主題變（貓不會因為你開深色模式就換毛色），
 * 輪廓用深咖啡，在深色背景上靠毛色本身撐出對比。
 */
data class CatCoat(
    val fur: Color,
    val belly: Color,
    val stripe: Color?,
    val innerEar: Color,
    val blush: Color,
    val nose: Color,
    val outline: Color,
    val eye: Color,
    /** 眼睛裡的瞳孔；橘貓眼睛本身就是深色，不用另外畫。 */
    val pupil: Color? = null,
    /** 胸口的小月牙（黑貓專屬記號）。 */
    val moon: Color? = null,
) {
    companion object {
        /** 額度貓：原創的奶油橘虎斑。 */
        val Ginger = CatCoat(
            fur = Color(0xFFF2B66D),
            belly = Color(0xFFFFF1DC),
            stripe = Color(0xFFD98A3D),
            innerEar = Color(0xFFF4A6A6),
            blush = Color(0x80F7A1A1),
            nose = Color(0xFFE07A86),
            outline = Color(0xFF5A3A22),
            eye = Color(0xFF3B2A1E),
        )

        /**
         * 星夜輪廓黑貓：深炭藍實心＋琥珀金圓眼＋胸口小月牙。
         * 深色模式用月光銀灰描邊，免得黑貓融進深色背景；淺色模式用更深的墨色描邊。
         */
        fun night(dark: Boolean) = CatCoat(
            fur = if (dark) Color(0xFF141824) else Color(0xFF1E2433),
            belly = if (dark) Color(0xFF1C2232) else Color(0xFF283044),
            stripe = null,
            innerEar = Color(0xFF6B5A7A),
            blush = Color(0x59F7A1A1),
            nose = Color(0xFFC98BA0),
            outline = if (dark) Color(0xA6CBD5E1) else Color(0xFF0B0E17),
            eye = Color(0xFFFBBF24),
            pupil = Color(0xFF1A1206),
            moon = Color(0xFFF5E6B8),
        )
    }
}

/** 尾巴：先畫粗的輪廓色，再畫細一點的毛色，看起來就是有描邊的實心尾巴。 */
internal fun DrawScope.drawCoatTail(tail: Path, coat: CatCoat) {
    drawPath(tail, coat.outline, style = Stroke(width = 4.4f, cap = StrokeCap.Round))
    drawPath(tail, coat.fur, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
}

/** 肚子的淺色毛，只畫在身體裡面。 */
internal fun DrawScope.drawBellyPatch(body: Path, coat: CatCoat) {
    clipPath(body) {
        drawOval(coat.belly, Offset(14.5f, 39f), Size(10f, 20f))
    }
    coat.moon?.let { moon ->
        // 月牙：一個圓挖掉往右上偏的另一個圓
        val crescent = Path().apply {
            addOval(Rect(Offset(17.6f, 37.4f), Size(4.6f, 4.6f)))
        }
        val bite = Path().apply {
            addOval(Rect(Offset(19f, 36.4f), Size(4.4f, 4.4f)))
        }
        drawPath(Path.combine(PathOperation.Difference, crescent, bite), moon)
    }
}

/** 黑貓琥珀色眼睛裡的直瞳孔；橘貓沒有就不畫。eyeHeight 跟著眨眼變。 */
internal fun DrawScope.drawPupils(coat: CatCoat, eyeHeight: Float) {
    val pupil = coat.pupil ?: return
    val pupilHeight = eyeHeight * 0.7f
    drawOval(pupil, Offset(15.8f, 25.5f - pupilHeight / 2), Size(0.8f, pupilHeight))
    drawOval(pupil, Offset(23.4f, 25.5f - pupilHeight / 2), Size(0.8f, pupilHeight))
}

/** 還沒收編的黑貓：從陽台右下角探出頭頂、兩隻耳朵跟琥珀色眼睛。right 是舞台右邊界（畫布單位）。 */
internal fun DrawScope.drawPeekingEars(right: Float, coat: CatCoat) {
    val cx = right - 10f
    val head = Path().apply {
        moveTo(cx - 8f, 64f)
        cubicTo(cx - 8f, 57f, cx - 6f, 54f, cx - 6f, 54f)
        lineTo(cx - 6.5f, 48f)
        lineTo(cx - 2.5f, 52.5f)
        cubicTo(cx - 1f, 52.2f, cx + 1f, 52.2f, cx + 2.5f, 52.5f)
        lineTo(cx + 6.5f, 48f)
        lineTo(cx + 6f, 54f)
        cubicTo(cx + 6f, 54f, cx + 8f, 57f, cx + 8f, 64f)
        close()
    }
    drawPath(head, coat.fur)
    drawPath(head, coat.outline, style = Stroke(width = 1.6f))
    listOf(cx - 3f, cx + 3f).forEach { x ->
        drawOval(coat.eye, Offset(x - 1.3f, 57.2f), Size(2.6f, 2.8f))
        coat.pupil?.let { drawOval(it, Offset(x - 0.4f, 57.6f), Size(0.8f, 2f)) }
    }
}

/** 臉上的細節：耳朵內側、額頭三條紋、嘴邊白毛、腮紅。畫在眼睛跟鼻子之前。 */
internal fun DrawScope.drawFaceDetails(head: Path, coat: CatCoat) {
    listOf(
        Triple(Offset(11.6f, 16.5f), Offset(14f, 18.6f), Offset(11.4f, 22f)),
        Triple(Offset(28.4f, 16.5f), Offset(26f, 18.6f), Offset(28.6f, 22f)),
    ).forEach { (tip, inner, base) ->
        val ear = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(inner.x, inner.y)
            lineTo(base.x, base.y)
            close()
        }
        drawPath(ear, coat.innerEar)
    }
    clipPath(head) {
        coat.stripe?.let { stripe ->
            listOf(
                Offset(20f, 18f) to Offset(20f, 21.5f),
                Offset(17f, 18.4f) to Offset(17.6f, 21f),
                Offset(23f, 18.4f) to Offset(22.4f, 21f),
            ).forEach { (from, to) -> drawLine(stripe, from, to, strokeWidth = 1.3f, cap = StrokeCap.Round) }
        }
        drawOval(coat.belly, Offset(16.4f, 27f), Size(7.2f, 5f))
    }
    drawOval(coat.blush, Offset(11.6f, 27.4f), Size(3.6f, 2f))
    drawOval(coat.blush, Offset(24.8f, 27.4f), Size(3.6f, 2f))
}

/** 三種點心的小圖：飼料＝圓粒、小魚乾＝小魚、肉泥＝水滴。掉進碗的動畫跟碗邊的小徽章共用。 */
internal fun DrawScope.drawSnackShape(snack: CatSnack, center: Offset, food: Color, ink: Color) {
    val (x, y) = center
    when (snack) {
        // 小魚乾：橢圓魚身＋三角尾巴
        CatSnack.DRIED_FISH -> {
            drawOval(food, Offset(x - 2.4f, y - 1.2f), Size(4f, 2.4f))
            drawPath(
                Path().apply {
                    moveTo(x + 1.4f, y)
                    lineTo(x + 3.2f, y - 1.3f)
                    lineTo(x + 3.2f, y + 1.3f)
                    close()
                },
                food,
            )
            drawOval(ink, Offset(x - 2.4f, y - 1.2f), Size(4f, 2.4f), style = Stroke(0.8f))
        }
        // 肉泥：水滴形
        CatSnack.CHURU -> {
            val drop = Path().apply {
                moveTo(x, y - 2.6f)
                cubicTo(x + 2.2f, y, x + 1.8f, y + 2f, x, y + 2f)
                cubicTo(x - 1.8f, y + 2f, x - 2.2f, y, x, y - 2.6f)
                close()
            }
            drawPath(drop, food)
            drawPath(drop, ink, style = Stroke(0.8f))
        }
        CatSnack.KIBBLE -> {
            drawCircle(food, radius = 1.8f, center = Offset(x, y))
            drawCircle(ink, radius = 1.8f, center = Offset(x, y), style = Stroke(1f))
        }
    }
}

/** 碗左下角的小徽章：一看就知道現在是哪種點心（長按碗可以換）。 */
internal fun DrawScope.drawSnackBadge(snack: CatSnack, food: Color, ink: Color) {
    scale(0.75f, 0.75f, pivot = Offset(41f, 56.5f)) {
        drawSnackShape(snack, Offset(41f, 56.5f), food, ink.copy(alpha = 0.7f))
    }
}
