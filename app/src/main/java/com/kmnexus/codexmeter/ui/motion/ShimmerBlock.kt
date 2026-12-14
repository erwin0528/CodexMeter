@file:Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭

package com.kmnexus.codexmeter.ui.motion

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.kmnexus.codexmeter.ui.theme.CodexMeterShapes
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme

private const val SHIMMER_DURATION_MILLIS = 1_200
private const val SHIMMER_HIGHLIGHT_ALPHA = 0.55f

/**
 * 資料還在抓的時候先佔位的灰色方塊，有一道光從左掃到右（skeleton shimmer，骨架閃光）。
 * 做法參考 valentinilk/compose-shimmer（Apache-2.0）的效果，這裡自己畫，不多加套件。
 * 系統「移除動畫」打開時只顯示靜止的灰塊。
 */
@Composable
internal fun ShimmerBlock(modifier: Modifier = Modifier) {
    val base = CodexMeterTheme.colors.neutralAlt
    val highlight = CodexMeterTheme.colors.surface.copy(alpha = SHIMMER_HIGHLIGHT_ALPHA)
    val animatorsEnabled = rememberCodexMeterAnimatorsEnabled()
    // 拿 State 物件，到畫的階段才讀值：光每一幀移動只重畫，不會讓整張卡重組
    val progress: State<Float>? = if (animatorsEnabled) {
        val transition = rememberInfiniteTransition(label = "shimmer")
        transition.animateFloat(
            initialValue = -1f,
            targetValue = 2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = SHIMMER_DURATION_MILLIS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shimmer_offset",
        )
    } else {
        null
    }
    Box(
        modifier = modifier
            .clip(CodexMeterShapes.pill)
            .drawBehind {
                drawRect(base)
                if (progress != null) {
                    val center = size.width * progress.value
                    drawRect(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, highlight, Color.Transparent),
                            startX = center - size.width / 2,
                            endX = center + size.width / 2,
                        ),
                        topLeft = Offset.Zero,
                    )
                }
            },
    )
}
