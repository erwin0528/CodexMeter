package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.quota.BurnRate
import com.kmnexus.codexmeter.ui.quota.weeklyForecastSentence
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import java.util.Locale

/**
 * 7 天卡標題下的兩行預測：週額度「照這節奏重置時剩多少」、短額度「每小時用多少、會不會浪費」。
 * 只要有那種額度，該行就一定佔 22dp（資料還沒到也顯示「收集中」），卡片高度不會跳。
 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun TrendForecastRows(trend: HomeTrendUi) {
    if (trend.hasWeeklyWindow) {
        ForecastRow(
            text = weeklyForecastSentence(trend.weeklyForecast) ?: stringResource(R.string.home_forecast_collecting),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (trend.showBurnRow) {
        ForecastRow(text = burnSentence(trend.burn), color = burnColor(trend.burn))
    }
}

@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun ForecastRow(text: String, color: Color) {
    Text(
        text = text,
        // 字級用 dp 換算、最多跟著系統放大 1.2 倍：系統字放很大時固定高度的列才不會把字切掉
        style = MaterialTheme.typography.bodySmall.copy(fontSize = cappedSp(FONT_DP), lineHeight = cappedSp(LINE_DP)),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().height(ROW_HEIGHT),
    )
}

@Composable
private fun burnSentence(burn: BurnRate.Forecast?): String {
    val perHour = String.format(Locale.ROOT, "%.1f", burn?.percentPerHour ?: 0.0)
    val projected = burn?.projectedAtReset ?: 0
    return when (burn?.verdict ?: BurnRate.Verdict.NotEnoughData) {
        BurnRate.Verdict.NotEnoughData -> stringResource(R.string.home_burn_collecting)
        BurnRate.Verdict.Idle -> stringResource(R.string.home_burn_idle, projected)
        BurnRate.Verdict.WillWaste -> stringResource(R.string.home_burn_waste, perHour, projected)
        BurnRate.Verdict.OnTrack -> stringResource(R.string.home_burn_on_track, perHour)
        BurnRate.Verdict.TooFast -> stringResource(R.string.home_burn_too_fast, perHour)
    }
}

/** 會浪費（沒在用、用太慢）用琥珀色提醒；其他照一般字色。 */
@Composable
private fun burnColor(burn: BurnRate.Forecast?): Color = when (burn?.verdict) {
    BurnRate.Verdict.WillWaste, BurnRate.Verdict.Idle -> CodexMeterTheme.colors.warning
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private val ROW_HEIGHT = 22.dp
private const val FONT_DP = 12f
private const val LINE_DP = 16f
