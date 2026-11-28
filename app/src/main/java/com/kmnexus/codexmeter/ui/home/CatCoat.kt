// 這個檔案全是貓臉、貓肚子在 64×64 畫布上的座標，抽成常數反而看不出畫在哪
@file:Suppress("MagicNumber")

package com.kmnexus.codexmeter.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath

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
