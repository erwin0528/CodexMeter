package com.kmnexus.codexmeter.ui.motion

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme

@Composable
internal fun rememberCodexMeterAnimatorsEnabled(): Boolean =
    remember { ValueAnimator.areAnimatorsEnabled() }

@Composable
internal fun CodexMeterPageCascade(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val animatorsEnabled = rememberCodexMeterAnimatorsEnabled()
    val initialOffsetPx = with(LocalDensity.current) {
        CodexMeterMotion.pageCascadeInitialOffsetDp(animatorsEnabled).dp.toPx()
    }
    val translationY = remember { Animatable(initialOffsetPx) }

    LaunchedEffect(animatorsEnabled, initialOffsetPx) {
        if (animatorsEnabled) {
            translationY.snapTo(initialOffsetPx)
            translationY.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = CodexMeterMotion.PageCascadeDurationMillis,
                    easing = FastOutSlowInEasing,
                ),
            )
        } else {
            translationY.snapTo(0f)
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            this.translationY = translationY.value
        },
    ) {
        content()
    }
}

@Composable
internal fun AnimatedQuotaPercent(
    percent: Int?,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val animatorsEnabled = rememberCodexMeterAnimatorsEnabled()
    var targetPercent by remember {
        mutableStateOf(CodexMeterMotion.initialPercentTarget(percent, animatorsEnabled))
    }
    LaunchedEffect(percent, animatorsEnabled) {
        targetPercent = percent ?: 0
    }
    val displayedPercent by if (animatorsEnabled) {
        animateIntAsState(
            targetValue = targetPercent,
            animationSpec = tween(
                durationMillis = CodexMeterMotion.PercentDurationMillis,
                easing = FastOutSlowInEasing,
            ),
            label = "quota_percent",
        )
    } else {
        rememberUpdatedState(targetPercent)
    }

    Text(
        text = percent?.let {
            stringResource(R.string.home_quota_percent_format, displayedPercent)
        } ?: stringResource(R.string.home_quota_percent_unavailable),
        modifier = modifier,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Clip,
    )
}

@Composable
internal fun MotionQuotaRail(
    percent: Int?,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = CodexMeterTheme.colors.neutralAlt,
) {
    val animatorsEnabled = rememberCodexMeterAnimatorsEnabled()
    var previousPercent by remember { mutableStateOf<Int?>(null) }
    var targetFraction by remember {
        mutableStateOf(CodexMeterMotion.initialProgressTarget(percent, animatorsEnabled))
    }
    LaunchedEffect(percent, animatorsEnabled) {
        if (animatorsEnabled && previousPercent == null && percent != null) {
            targetFraction = 0f
            withFrameNanos { }
        }
        targetFraction = CodexMeterMotion.progressFraction(percent)
        previousPercent = percent
    }
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (animatorsEnabled) {
            tween(
                durationMillis = CodexMeterMotion.ProgressRailDurationMillis,
                easing = FastOutSlowInEasing,
            )
        } else {
            snap()
        },
        label = "quota_progress",
    )

    // 波浪用量條（Material 3 Expressive 的波浪進度條造型；目前穩定版 material3 還沒公開那個元件，所以自己畫）。
    // 波浪是靜止的，不一直流動，省電也不跟首頁那群貓搶效能。
    WavyRail(
        fraction = { animatedFraction },
        color = color,
        trackColor = trackColor,
        modifier = modifier.fillMaxWidth(),
    )
}

private val WavyRailHeight = 10.dp
private val WavyRailStroke = 4.dp
private val WavyRailWavelength = 24.dp
private val WavyRailAmplitude = 2.dp
private val WavyRailGap = 4.dp
private const val WAVE_STEPS_PER_WAVELENGTH = 12
private const val TWO_PI = (2 * Math.PI).toFloat()

/**
 * 進度那一段畫成小波浪，剩下的軌道是直線；中間留一點空隙。
 * 進度在繪製階段才讀（[fraction] 是 lambda），動畫時只重畫、不重組。
 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun WavyRail(
    fraction: () -> Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.Canvas(modifier = modifier.height(WavyRailHeight)) {
        val stroke = WavyRailStroke.toPx()
        val centerY = size.height / 2
        val progressEnd = size.width * fraction().coerceIn(0f, 1f)
        val trackStart = (progressEnd + WavyRailGap.toPx()).coerceAtMost(size.width)
        if (trackStart < size.width) {
            drawLine(
                color = trackColor,
                start = androidx.compose.ui.geometry.Offset(trackStart, centerY),
                end = androidx.compose.ui.geometry.Offset(size.width, centerY),
                strokeWidth = stroke,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
        if (progressEnd <= 0f) return@Canvas
        val wavelength = WavyRailWavelength.toPx()
        val amplitude = WavyRailAmplitude.toPx()
        val step = wavelength / WAVE_STEPS_PER_WAVELENGTH
        val path = androidx.compose.ui.graphics.Path()
        var x = 0f
        path.moveTo(x, centerY)
        while (x < progressEnd) {
            x = (x + step).coerceAtMost(progressEnd)
            path.lineTo(x, centerY + amplitude * kotlin.math.sin(TWO_PI * x / wavelength))
        }
        drawPath(
            path = path,
            color = color,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = stroke,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}
