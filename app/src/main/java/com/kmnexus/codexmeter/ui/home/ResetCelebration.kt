@file:Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭

package com.kmnexus.codexmeter.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.kmnexus.codexmeter.ui.motion.rememberCodexMeterAnimatorsEnabled
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import nl.dionsegijn.konfetti.compose.KonfettiView
import nl.dionsegijn.konfetti.core.Party
import nl.dionsegijn.konfetti.core.Position
import nl.dionsegijn.konfetti.core.emitter.Emitter

/** 低於這個 % 才算「快見底」；重置後回到 [REFILLED_PERCENT] 以上才放彩紙。 */
private const val LOW_PERCENT = 30
private const val REFILLED_PERCENT = 95
private const val BURST_MILLIS = 120L
private const val BURST_PARTICLES = 40
private const val SHOW_MILLIS = 2_500L
private const val PARTY_SPEED = 18f
private const val PARTY_MAX_SPEED = 32f
private const val PARTY_TOP = 0.2

/**
 * 額度剛重置（從快見底跳回滿格）就慶祝一下。
 * 只看同一張卡在畫面上「前一次 → 這一次」的變化；剛打開 App 沒有前一次，不會亂放。
 */
fun shouldCelebrateReset(previousPercent: Int?, currentPercent: Int?): Boolean =
    previousPercent != null && currentPercent != null &&
        previousPercent <= LOW_PERCENT && currentPercent >= REFILLED_PERCENT

/**
 * 疊在額度卡上的彩紙（Konfetti，ISC 授權）。顏色用主題色，不另外加花俏顏色。
 * 系統「移除動畫」打開時不放。
 */
@Composable
internal fun ResetCelebration(percent: Int?, modifier: Modifier = Modifier) {
    val animatorsEnabled = rememberCodexMeterAnimatorsEnabled()
    var previous by remember { mutableStateOf<Int?>(null) }
    var celebrating by remember { mutableStateOf(false) }
    LaunchedEffect(percent) {
        if (animatorsEnabled && shouldCelebrateReset(previous, percent)) celebrating = true
        previous = percent
    }
    LaunchedEffect(celebrating) {
        if (celebrating) {
            delay(SHOW_MILLIS)
            celebrating = false
        }
    }
    if (!celebrating) return
    val colors = CodexMeterTheme.colors
    val party = remember(colors) {
        Party(
            speed = PARTY_SPEED,
            maxSpeed = PARTY_MAX_SPEED,
            colors = listOf(colors.accent, colors.success, colors.primary, colors.warning).map { it.toArgb() },
            position = Position.Relative(x = 0.5, y = PARTY_TOP),
            emitter = Emitter(duration = BURST_MILLIS, TimeUnit.MILLISECONDS).max(BURST_PARTICLES),
        )
    }
    KonfettiView(modifier = modifier, parties = listOf(party))
}
