@file:Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭

package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.ui.LocalNow
import com.kmnexus.codexmeter.ui.quota.ResetCountdown
import com.kmnexus.codexmeter.ui.quota.windowElapsedFraction
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import kotlinx.coroutines.delay
import java.time.Instant

/** 倒數每 30 秒更新一次就夠了：卡片只顯示到「分」。 */
private const val COUNTDOWN_TICK_MILLIS = 30_000L
private const val FULL_SWEEP_DEGREES = 360f
private const val START_AT_TOP_DEGREES = -90f

/** 卡片只有半個螢幕寬，系統字放大時折行，不要用「…」把時間吃掉。 */
private const val RESET_MAX_LINES = 3
private val RingSize: Dp = 34.dp
private val RingStroke: Dp = 4.dp

/** 現在時間，每 30 秒重讀一次；截圖測試會把 LocalNow 換成固定時間，畫面就不會變。 */
@Composable
internal fun rememberTickingNow(): Instant {
    val now = LocalNow.current
    val ticking by produceState(initialValue = now(), now) {
        while (true) {
            delay(COUNTDOWN_TICK_MILLIS)
            value = now()
        }
    }
    return ticking
}

/**
 * 額度卡底下兩行：「還有 2小時13分」（倒數，比較好判斷要不要趕快用）＋「21:42 重置」。
 * 被週額度卡住時第二行沿用「週額度用完，X 才恢復」，不然會以為很快就能用。
 */
@Composable
internal fun QuotaResetLine(card: HomeQuotaCardUi, now: Instant) {
    val resetAt = card.resetAt
    if (resetAt == null) {
        ResetText(stringResource(R.string.home_reset_unavailable))
        return
    }
    ResetCountdown.between(now, resetAt)?.let { countdown ->
        Text(
            text = if (countdown == ResetCountdown.Imminent) {
                stringResource(R.string.home_countdown_imminent)
            } else {
                stringResource(R.string.home_reset_countdown, countdownText(countdown))
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = RESET_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val resId = if (card.cappedByWeekly) R.string.home_reset_weekly_capped else R.string.home_reset_at_format
    ResetText(stringResource(resId, formattedInstant(resetAt)))
}

@Composable
private fun ResetText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = RESET_MAX_LINES,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun countdownText(countdown: ResetCountdown): String = when (countdown) {
    is ResetCountdown.DaysHours -> stringResource(
        R.string.home_countdown_days_hours,
        countdown.days,
        countdown.hours,
    )
    is ResetCountdown.HoursMinutes -> stringResource(
        R.string.home_countdown_hours_minutes,
        countdown.hours,
        countdown.minutes,
    )
    is ResetCountdown.Minutes -> stringResource(R.string.home_countdown_minutes, countdown.minutes)
    ResetCountdown.Imminent -> stringResource(R.string.home_countdown_imminent)
}

/**
 * 小圓環：這個額度週期已經走了多少時間（不是用量，用量看下面的長條）。
 * 不知道視窗長度或重置時間就不畫，卡片照舊。
 */
@Composable
internal fun QuotaWindowRing(card: HomeQuotaCardUi, now: Instant, color: Color) {
    val resetAt = card.resetAt ?: return
    val fraction = windowElapsedFraction(now, resetAt, card.limitWindowSeconds) ?: return
    val track = CodexMeterTheme.colors.neutralAlt
    val description = stringResource(R.string.home_window_ring_description, (fraction * PERCENT).toInt())
    Canvas(
        modifier = Modifier
            .size(RingSize)
            .semantics { contentDescription = description },
    ) {
        val stroke = Stroke(width = RingStroke.toPx(), cap = StrokeCap.Round)
        val inset = stroke.width / 2
        val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke.width, size.height - stroke.width)
        val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
        drawArc(track, 0f, FULL_SWEEP_DEGREES, useCenter = false, topLeft = topLeft, size = arcSize, style = stroke)
        drawArc(
            color = color,
            startAngle = START_AT_TOP_DEGREES,
            sweepAngle = FULL_SWEEP_DEGREES * fraction,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
        )
    }
}

private const val PERCENT = 100
