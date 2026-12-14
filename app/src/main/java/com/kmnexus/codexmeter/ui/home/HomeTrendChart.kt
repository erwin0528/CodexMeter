@file:Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭

package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import java.time.format.DateTimeFormatter

private val ChartHeight: Dp = 160.dp
private val ColumnThickness: Dp = 10.dp
private val ColumnCorner: Dp = 4.dp
private const val AXIS_LABEL_SP = 10

/**
 * 趨勢詳情最上面的每小時用量長條圖（Vico，Apache-2.0）。
 * 只吃已經按小時加總好的 [HomeTrendHour]，不管是哪一家 AI 的資料都一樣畫。
 * 用量最高的那一小時用強調色，其他用主色。
 */
@Composable
internal fun HomeTrendHourChart(hours: List<HomeTrendHour>, peak: HomeTrendHour?) {
    if (hours.isEmpty()) return
    val colors = CodexMeterTheme.colors
    val normal = rememberLineComponent(
        fill = Fill(colors.primary),
        thickness = ColumnThickness,
        shape = RoundedCornerShape(topStart = ColumnCorner, topEnd = ColumnCorner),
    )
    val highlight = rememberLineComponent(
        fill = Fill(colors.accent),
        thickness = ColumnThickness,
        shape = RoundedCornerShape(topStart = ColumnCorner, topEnd = ColumnCorner),
    )
    val peakIndex = peak?.let { hours.indexOf(it) } ?: -1
    val model = remember(hours) {
        CartesianChartModel(
            ColumnCartesianLayerModel.build {
                series(x = hours.indices.toList(), y = hours.map { it.value })
            },
        )
    }
    val labelStyle = TextStyle(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = AXIS_LABEL_SP.sp,
    )
    val hourFormat = remember { DateTimeFormatter.ofPattern("HH") }
    val bottomFormatter = remember(hours) {
        CartesianValueFormatter { _, value, _ ->
            hours.getOrNull(value.toInt())?.hourStart?.format(hourFormat).orEmpty()
        }
    }
    val chart = rememberCartesianChart(
        rememberColumnCartesianLayer(
            columnProvider = remember(normal, highlight, peakIndex) {
                PeakColumnProvider(normal, highlight, peakIndex)
            },
        ),
        startAxis = VerticalAxis.rememberStart(
            label = rememberAxisLabelComponent(style = labelStyle),
            guideline = rememberAxisGuidelineComponent(fill = Fill(colors.neutralAlt)),
        ),
        bottomAxis = HorizontalAxis.rememberBottom(
            label = rememberAxisLabelComponent(style = labelStyle),
            valueFormatter = bottomFormatter,
            guideline = null,
        ),
    )
    CartesianChartHost(
        chart = chart,
        model = model,
        modifier = Modifier
            .fillMaxWidth()
            .height(ChartHeight),
    )
}

/** 最高那一小時用強調色，其他柱子用一般色。 */
private class PeakColumnProvider(
    private val normal: LineComponent,
    private val highlight: LineComponent,
    private val peakIndex: Int,
) : ColumnCartesianLayer.ColumnProvider {
    override fun getColumn(entry: ColumnCartesianLayerModel.Entry, extraStore: ExtraStore): LineComponent =
        if (entry.x.toInt() == peakIndex) highlight else normal

    override fun getWidestSeriesColumn(seriesKey: Any, seriesIndex: Int, extraStore: ExtraStore): LineComponent =
        normal
}
