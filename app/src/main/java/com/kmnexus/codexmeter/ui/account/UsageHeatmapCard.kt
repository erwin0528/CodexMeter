package com.kmnexus.codexmeter.ui.account

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.quota.UsageHeatmap
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme

/**
 * 12 週清碗熱力圖：一欄一週、一列一天（週一在上），顏色越深那天用得越多；
 * 那天有清光一碗（掉到 5% 以下）的格子中間加一個小點。整張固定高度。
 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun UsageHeatmapCard(cells: List<UsageHeatmap.Cell>) {
    if (cells.isEmpty() || cells.none { it.usedPercent > 0 }) return
    val colors = CodexMeterTheme.colors
    val activeDays = cells.count { it.usedPercent > 0 }
    val cleared = cells.sumOf { it.clearedBowls }
    AccountSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm)) {
            Text(
                text = stringResource(R.string.account_heatmap_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val summary = stringResource(R.string.account_heatmap_summary, activeDays, cleared)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(GRID_HEIGHT)
                    .semantics { contentDescription = summary },
            ) {
                val gap = GAP.toPx()
                val cell = minOf(
                    (size.width - gap * (UsageHeatmap.WEEKS - 1)) / UsageHeatmap.WEEKS,
                    (size.height - gap * (DAYS - 1)) / DAYS,
                )
                cells.forEachIndexed { index, day ->
                    // 第一格一定是星期一，所以第幾格 ÷ 7 就是第幾週；橫列是星期幾（上面週一、下面週日）
                    val column = index / DAYS
                    val row = day.date.dayOfWeek.value - 1
                    val topLeft = Offset(column * (cell + gap), row * (cell + gap))
                    val strength = day.usedPercent / FULL
                    val fill = if (day.usedPercent <= 0) {
                        colors.neutralAlt
                    } else {
                        colors.accent.copy(alpha = MIN_ALPHA + (1f - MIN_ALPHA) * strength)
                    }
                    drawRoundRect(fill, topLeft, Size(cell, cell), CornerRadius(cell * CORNER))
                    if (day.clearedBowls > 0) {
                        drawCircle(colors.surface, radius = cell * DOT, center = topLeft + Offset(cell / 2, cell / 2))
                    }
                }
            }
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val DAYS = 7
private const val FULL = 100f
private const val MIN_ALPHA = 0.25f
private const val CORNER = 0.25f
private const val DOT = 0.18f
private val GAP = 3.dp
private val GRID_HEIGHT = 120.dp
