package com.kmnexus.codexmeter.ui.quota

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.quota.WeeklyPaceForecast
import kotlin.math.roundToInt

/**
 * 首頁 7 天卡的一句話週預測：「照這節奏，重置時約剩 32%」或「照這節奏，週X HH:mm 用完」。
 * 剛開始一週資料不夠（冷啟動）時回 null，由呼叫端顯示「收集中」。
 */
@Composable
fun weeklyForecastSentence(forecast: WeeklyPaceForecast?): String? {
    if (forecast == null || forecast.actualUsedPercent >= FULL_PERCENT) return null
    val runOut = forecast.runOutAt
    return when {
        runOut != null -> {
            val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            stringResource(
                R.string.home_forecast_run_out,
                java.time.format.DateTimeFormatter.ofPattern("EEE HH:mm", locale)
                    .format(runOut.atZone(java.time.ZoneId.systemDefault())),
            )
        }
        forecast.willLastToReset -> stringResource(
            R.string.home_forecast_leftover,
            (forecast.projectedLeftoverPercent ?: 0.0).roundToInt().coerceAtLeast(0),
        )
        else -> null
    }
}

private const val FULL_PERCENT = 100.0
