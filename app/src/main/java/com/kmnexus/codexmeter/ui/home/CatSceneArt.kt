// 這個檔案全是紀念品、季節點綴在畫布上的座標與顏色，抽成常數反而看不出畫在哪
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
import androidx.compose.ui.graphics.drawscope.translate
import com.kmnexus.codexmeter.domain.cat.Keepsake
import com.kmnexus.codexmeter.domain.cat.Season

/** 紀念品的主色；沒解鎖時整個換成灰色剪影。 */
internal fun Keepsake.tint(): Color = when (this) {
    Keepsake.GOLD_RIM -> Color(0xFFE5B53A)
    Keepsake.BOX -> Color(0xFFC9A26B)
    Keepsake.FISH_CAN -> Color(0xFF8FB3C8)
    Keepsake.YARN -> Color(0xFFE57A9A)
    Keepsake.CUSHION -> Color(0xFF8FB3E0)
    Keepsake.MOON -> Color(0xFFF5E6B8)
    Keepsake.HELMET -> Color(0xFFF2C94C)
    Keepsake.BADGE -> Color(0xFF7BC47F)
}

/**
 * 畫一件紀念品，佔 18×18 畫布單位，origin 是左上角。純線條＋淡色填，跟額度貓同一種畫風。
 */
@Suppress("LongMethod", "CyclomaticComplexMethod") // 八種小圖各自幾筆，放在同一個 when 最好對照
internal fun DrawScope.drawKeepsake(keepsake: Keepsake, origin: Offset, fill: Color, ink: Color) {
    val line = Stroke(width = 1.2f, cap = StrokeCap.Round)
    translate(origin.x, origin.y) {
        when (keepsake) {
            Keepsake.GOLD_RIM -> {
                val bowl = Path().apply {
                    moveTo(1f, 9f)
                    lineTo(17f, 9f)
                    cubicTo(16.4f, 14f, 13f, 16f, 9f, 16f)
                    cubicTo(5f, 16f, 1.6f, 14f, 1f, 9f)
                    close()
                }
                drawPath(bowl, fill.copy(alpha = 0.35f))
                drawPath(bowl, ink, style = line)
                drawLine(fill, Offset(0.5f, 9f), Offset(17.5f, 9f), strokeWidth = 2.2f, cap = StrokeCap.Round)
            }
            Keepsake.BOX -> {
                drawRect(fill.copy(alpha = 0.5f), Offset(2f, 7f), Size(14f, 10f))
                drawRect(ink, Offset(2f, 7f), Size(14f, 10f), style = line)
                drawLine(ink, Offset(2f, 7f), Offset(0f, 4f), strokeWidth = 1.2f, cap = StrokeCap.Round)
                drawLine(ink, Offset(16f, 7f), Offset(18f, 4f), strokeWidth = 1.2f, cap = StrokeCap.Round)
                drawLine(ink, Offset(6f, 11f), Offset(12f, 11f), strokeWidth = 1f, cap = StrokeCap.Round)
            }
            Keepsake.FISH_CAN -> {
                drawRect(fill.copy(alpha = 0.5f), Offset(3f, 6f), Size(12f, 11f))
                drawOval(ink, Offset(3f, 4f), Size(12f, 4f), style = line)
                drawLine(ink, Offset(3f, 6f), Offset(3f, 16f), strokeWidth = 1.2f)
                drawLine(ink, Offset(15f, 6f), Offset(15f, 16f), strokeWidth = 1.2f)
                drawArc(ink, 0f, 180f, false, Offset(3f, 14f), Size(12f, 4f), style = line)
                drawOval(ink, Offset(5.5f, 10f), Size(5f, 3f), style = Stroke(0.9f))
                drawLine(ink, Offset(10.5f, 11.5f), Offset(12.5f, 10.2f), strokeWidth = 0.9f)
                drawLine(ink, Offset(10.5f, 11.5f), Offset(12.5f, 12.8f), strokeWidth = 0.9f)
            }
            Keepsake.YARN -> {
                drawCircle(fill.copy(alpha = 0.55f), radius = 6.5f, center = Offset(8f, 10f))
                drawCircle(ink, radius = 6.5f, center = Offset(8f, 10f), style = line)
                drawArc(ink, 200f, 120f, false, Offset(3f, 5f), Size(10f, 10f), style = Stroke(0.9f))
                drawArc(ink, 20f, 120f, false, Offset(3f, 5f), Size(10f, 10f), style = Stroke(0.9f))
                val thread = Path().apply {
                    moveTo(14f, 13f)
                    cubicTo(16f, 15f, 15f, 17f, 18f, 17f)
                }
                drawPath(thread, ink, style = Stroke(0.9f, cap = StrokeCap.Round))
            }
            Keepsake.CUSHION -> {
                drawRoundRect(fill.copy(alpha = 0.55f), Offset(1f, 9f), Size(16f, 7f), cornerRadius = cushionCorner)
                drawRoundRect(ink, Offset(1f, 9f), Size(16f, 7f), cornerRadius = cushionCorner, style = line)
                drawCircle(ink, radius = 0.8f, center = Offset(6f, 12.5f))
                drawCircle(ink, radius = 0.8f, center = Offset(12f, 12.5f))
            }
            Keepsake.MOON -> {
                val full = Path().apply { addOval(Rect(Offset(3f, 3f), Size(12f, 12f))) }
                val bite = Path().apply { addOval(Rect(Offset(6.5f, 1f), Size(12f, 12f))) }
                val crescent = Path.combine(PathOperation.Difference, full, bite)
                drawPath(crescent, fill)
                drawPath(crescent, ink, style = Stroke(0.9f))
                drawCircle(fill, radius = 1f, center = Offset(15f, 14f))
            }
            Keepsake.HELMET -> {
                val dome = Path().apply {
                    moveTo(3f, 13f)
                    cubicTo(3f, 6f, 15f, 6f, 15f, 13f)
                    close()
                }
                drawPath(dome, fill)
                drawPath(dome, ink, style = line)
                drawLine(ink, Offset(1f, 13.5f), Offset(17f, 13.5f), strokeWidth = 1.6f, cap = StrokeCap.Round)
                drawLine(ink, Offset(9f, 7.5f), Offset(9f, 13f), strokeWidth = 0.9f)
            }
            Keepsake.BADGE -> {
                drawLine(fill, Offset(7f, 11f), Offset(5f, 17f), strokeWidth = 2f, cap = StrokeCap.Round)
                drawLine(fill, Offset(11f, 11f), Offset(13f, 17f), strokeWidth = 2f, cap = StrokeCap.Round)
                drawCircle(fill, radius = 5f, center = Offset(9f, 8f))
                drawCircle(ink, radius = 5f, center = Offset(9f, 8f), style = line)
                drawCircle(ink, radius = 2f, center = Offset(9f, 8f), style = Stroke(0.9f))
            }
        }
    }
}

/** 陽台上擺紀念品的位置：碗的右邊、地板上，畫在貓的後面。 */
internal fun DrawScope.drawKeepsakeOnTerrace(keepsake: Keepsake, ink: Color) =
    drawKeepsake(keepsake, Offset(66f, 45f), keepsake.tint(), ink.copy(alpha = 0.6f))

private val cushionCorner = androidx.compose.ui.geometry.CornerRadius(3f, 3f)

/**
 * 陽台上方極淡的季節點綴（alpha 0.25），right 是舞台右邊界。冬天是碗上方兩條暖氣。
 */
internal fun DrawScope.drawSeason(season: Season, right: Float, ink: Color) {
    val color = ink.copy(alpha = SEASON_ALPHA)
    val line = Stroke(width = 1.2f, cap = StrokeCap.Round)
    when (season) {
        Season.Spring -> {
            // 一片花瓣
            val petal = Path().apply {
                moveTo(right - 14f, 6f)
                cubicTo(right - 10f, 2f, right - 5f, 4f, right - 6f, 9f)
                cubicTo(right - 9f, 10f, right - 13f, 9f, right - 14f, 6f)
                close()
            }
            drawPath(petal, color, style = line)
        }
        Season.Summer -> {
            // 一杯冰茶
            val cup = Path().apply {
                moveTo(right - 16f, 4f)
                lineTo(right - 6f, 4f)
                lineTo(right - 7.5f, 18f)
                lineTo(right - 14.5f, 18f)
                close()
            }
            drawPath(cup, color, style = line)
            drawLine(color, Offset(right - 9f, 1f), Offset(right - 10.5f, 10f), 1.1f, StrokeCap.Round)
            drawRect(color, Offset(right - 13.5f, 9f), Size(3f, 3f), style = Stroke(0.9f))
        }
        Season.Autumn -> {
            // 一片楓葉（簡化成五尖）
            val leaf = Path().apply {
                moveTo(right - 10f, 2f)
                lineTo(right - 8f, 7f)
                lineTo(right - 3f, 6f)
                lineTo(right - 6f, 10f)
                lineTo(right - 4f, 14f)
                lineTo(right - 10f, 12f)
                lineTo(right - 16f, 14f)
                lineTo(right - 14f, 10f)
                lineTo(right - 17f, 6f)
                lineTo(right - 12f, 7f)
                close()
            }
            drawPath(leaf, color, style = line)
            drawLine(color, Offset(right - 10f, 12f), Offset(right - 10f, 17f), 1.1f, StrokeCap.Round)
        }
        Season.Winter -> {
            // 碗上方兩條暖氣
            listOf(45f, 52f).forEach { x ->
                val steam = Path().apply {
                    moveTo(x, 44f)
                    cubicTo(x - 2f, 41f, x + 2f, 39f, x, 36f)
                }
                drawPath(steam, color, style = line)
            }
        }
    }
}

private const val SEASON_ALPHA = 0.25f

internal fun Keepsake.nameRes(): Int = when (this) {
    Keepsake.GOLD_RIM -> com.kmnexus.codexmeter.R.string.keepsake_gold_rim
    Keepsake.BOX -> com.kmnexus.codexmeter.R.string.keepsake_box
    Keepsake.FISH_CAN -> com.kmnexus.codexmeter.R.string.keepsake_fish_can
    Keepsake.YARN -> com.kmnexus.codexmeter.R.string.keepsake_yarn
    Keepsake.CUSHION -> com.kmnexus.codexmeter.R.string.keepsake_cushion
    Keepsake.MOON -> com.kmnexus.codexmeter.R.string.keepsake_moon
    Keepsake.HELMET -> com.kmnexus.codexmeter.R.string.keepsake_helmet
    Keepsake.BADGE -> com.kmnexus.codexmeter.R.string.keepsake_badge
}

/** 怎麼拿到（沒解鎖時顯示）。 */
internal fun Keepsake.howRes(): Int = when (this) {
    Keepsake.GOLD_RIM -> com.kmnexus.codexmeter.R.string.keepsake_gold_rim_how
    Keepsake.BOX -> com.kmnexus.codexmeter.R.string.keepsake_box_how
    Keepsake.FISH_CAN -> com.kmnexus.codexmeter.R.string.keepsake_fish_can_how
    Keepsake.YARN -> com.kmnexus.codexmeter.R.string.keepsake_yarn_how
    Keepsake.CUSHION -> com.kmnexus.codexmeter.R.string.keepsake_cushion_how
    Keepsake.MOON -> com.kmnexus.codexmeter.R.string.keepsake_moon_how
    Keepsake.HELMET -> com.kmnexus.codexmeter.R.string.keepsake_helmet_how
    Keepsake.BADGE -> com.kmnexus.codexmeter.R.string.keepsake_badge_how
}
