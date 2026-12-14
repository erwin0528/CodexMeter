package com.kmnexus.codexmeter.ui.home

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatPlay
import com.kmnexus.codexmeter.domain.cat.FreeRoam
import com.kmnexus.codexmeter.domain.cat.RoamBounds
import com.kmnexus.codexmeter.domain.cat.RoamState
import com.kmnexus.codexmeter.domain.cat.ToyKind
import com.kmnexus.codexmeter.domain.cat.YarnBall
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 兩隻貓在帳號／設定頁的位置與嘴巴，小遊戲要用。黑貓不在家時 black 是 null。 */
internal class RoamCats(
    val gingerState: MutableState<RoamState>,
    val ginger: MascotInteraction,
    val blackState: MutableState<RoamState>,
    val black: MascotInteraction?,
    private val gingerAwake: Boolean,
    private val blackAwake: Boolean,
) {
    /** 醒著的貓（睡著的不會被叫去追毛線球）。 */
    fun awake(): List<Pair<MutableState<RoamState>, MascotInteraction>> = listOfNotNull(
        (gingerState to ginger).takeIf { gingerAwake },
        black?.takeIf { blackAwake }?.let { blackState to it },
    )

    val bothAwake: Boolean get() = gingerAwake && blackAwake && black != null
}

/** 一起呼嚕：記住兩隻各自最後一次被長按的時間，前後 1.5 秒內就一起講。 */
internal class SyncPurrTracker {
    private var gingerAt: Long? = null
    private var blackAt: Long? = null

    /** 回傳 true 表示這次長按跟另一隻湊成同步呼嚕。 */
    fun purred(cat: StageCat, nowMs: Long): Boolean {
        val other = if (cat == StageCat.Ginger) blackAt else gingerAt
        if (cat == StageCat.Ginger) gingerAt = nowMs else blackAt = nowMs
        val sync = CatPlay.isSyncPurr(other, nowMs)
        // 湊成一次就清掉，第三下不會又算一次
        if (sync) {
            gingerAt = null
            blackAt = null
        }
        return sync
    }
}

/**
 * 搖手機：只在 App 在前景、特效允許貓亂跑時聽加速度計（不需要任何權限）。
 * 第一次搖一定有反應，之後 15 秒冷卻；離開這頁或退到背景就取消監聽，不耗電。
 */
@Suppress("FunctionNaming") // Compose 元件（只放副作用）
@Composable
internal fun ShakeListener(enabled: Boolean, onShake: () -> Unit) {
    val context = LocalContext.current
    val currentOnShake by rememberUpdatedState(onShake)
    DisposableEffect(enabled) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (!enabled || manager == null || sensor == null) return@DisposableEffect onDispose {}
        var lastShakeMs: Long? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val v = event.values
                if (v.size < AXES || !CatPlay.isShake(v[0], v[1], v[2])) return
                val now = System.currentTimeMillis()
                if (!CatPlay.cooldownOver(lastShakeMs, now, CatPlay.SHAKE_COOLDOWN_MS)) return
                lastShakeMs = now
                currentOnShake()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager.unregisterListener(listener) }
    }
}

/** 零食雨：一把乾乾從天花板灑下來，掉到地板就消失。只是畫面效果，不算進餵食紀錄。 */
@Suppress("FunctionNaming") // Compose 元件
@Composable
internal fun TreatRain(serial: Int) {
    if (serial == 0) return
    val progress = remember(serial) { Animatable(0f) }
    val drops = remember(serial) {
        val rnd = Random(serial)
        List(DROP_COUNT) { Drop(rnd.nextFloat(), rnd.nextFloat() * DROP_STAGGER, rnd.nextFloat() * DROP_SPIN) }
    }
    LaunchedEffect(serial) { progress.animateTo(1f, tween(RAIN_MILLIS, easing = LinearEasing)) }
    if (progress.value >= 1f) return
    val color = CodexMeterTheme.colors.warning
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val kibble = KIBBLE_SIZE.toPx()
        drops.forEach { drop ->
            val t = ((progress.value - drop.delay) / (1f - DROP_STAGGER)).coerceIn(0f, 1f)
            if (t <= 0f || t >= 1f) return@forEach
            // 加速往下掉（t²），看起來像被重力拉
            val y = t * t * (h - kibble)
            val x = drop.x * (w - kibble) + kotlin.math.sin(t * drop.spin) * kibble
            drawRoundRect(color, Offset(x, y), Size(kibble, kibble * KIBBLE_RATIO), CornerRadius(kibble / 2))
        }
    }
}

private data class Drop(val x: Float, val delay: Float, val spin: Float)

/**
 * 小遊戲的總指揮：玩具（毛線球、小魚、羽毛）被甩出去後 6 秒內，醒著、在地上的貓會衝過去撲（0.6 秒冷卻）；
 * 平常偶爾玩一輪鬼抓人（要先當上好朋友）。全部只在 App 在前景、特效允許貓亂跑時才跑。
 */
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件（只放副作用）；需要的環境都在參數上
@Composable
internal fun PlayDirector(
    cats: RoamCats,
    toys: List<PlayToy>,
    bounds: RoamBounds,
    yarnBounds: RoamBounds,
    active: Boolean,
    tagAllowed: Boolean,
) {
    val current by rememberUpdatedState(cats)
    val currentToys by rememberUpdatedState(toys)
    val scope = rememberCoroutineScope()
    LaunchedEffect(active, bounds.maxX, bounds.floorY) {
        if (!active) return@LaunchedEffect
        val random = Random.Default
        val pounced = mutableMapOf<MascotInteraction, Long>()
        var spokeForFlick: Long? = null
        var nextTagAt = System.currentTimeMillis() + random.nextLong(TAG_MIN_GAP_MS, TAG_MAX_GAP_MS)
        while (true) {
            delay(DIRECTOR_TICK_MS)
            val now = System.currentTimeMillis()
            // 最近被甩出去的那個玩具最好玩：貓只追它
            val toy = currentToys.filter { it.flickedAt != null }.maxByOrNull { it.flickedAt ?: 0L }
            val flick = toy?.flickedAt
            if (toy != null && flick != null && now - flick < CHASE_WINDOW_MS) {
                current.awake().forEach { (state, mouth) ->
                    val pounce = CatPlay.cooldownOver(pounced[mouth], now, CatPlay.POUNCE_COOLDOWN_MS)
                    if (chaseToy(state, toy, YarnField(bounds, yarnBounds), pounce, random)) {
                        pounced[mouth] = now
                        if (spokeForFlick != flick) {
                            spokeForFlick = flick
                            mouth.say(HomeMascotReaction.Talk, HomeMascotLine(toy.kind.chaseLine()))
                        }
                    }
                }
            } else if (tagAllowed && current.bothAwake && now >= nextTagAt) {
                nextTagAt = now + random.nextLong(TAG_MIN_GAP_MS, TAG_MAX_GAP_MS)
                scope.launch { playTag(current, bounds) }
            }
        }
    }
}

/** 貓與毛線球的座標範圍（大小不同，所以各有一組）。 */
private class YarnField(val cat: RoamBounds, val yarn: RoamBounds)

/**
 * 一隻貓追玩具一下：夠近、冷卻好了就撲（玩具被踢飛，回傳 true）；不夠近就衝過去。
 * 羽毛在半空也算夠近（貓會跳起來撲），撲到只會往上輕輕彈一下。
 */
private fun chaseToy(
    state: MutableState<RoamState>,
    toy: PlayToy,
    field: YarnField,
    canPounce: Boolean,
    random: Random,
): Boolean {
    val yarn = toy.state
    val ball = yarn.value
    // 球跟貓大小不同：都換成「中心點」再比距離
    val ballCatX = ball.x - (field.cat.maxX - field.yarn.maxX) / 2
    val dx = ballCatX - state.value.x
    val reach = if (toy.kind == ToyKind.FEATHER) FEATHER_REACH else POUNCE_HEIGHT
    val near = abs(dx) < POUNCE_DISTANCE && ball.y >= field.yarn.floorY - reach
    if (!near) state.value = FreeRoam.chase(state.value, ballCatX, field.cat)
    if (!near || !canPounce) return false
    state.value = FreeRoam.hop(state.value.copy(facingRight = dx > 0f), random)
    val side = if (dx > 0f) 1f else -1f
    yarn.value = if (toy.kind == ToyKind.FEATHER) {
        YarnBall.flick(ball, side * FEATHER_KICK * random.nextFloat(), -FEATHER_LIFT)
    } else {
        YarnBall.flick(ball, side * KICK_SPEED * (KICK_MIN + random.nextFloat()), -KICK_LIFT)
    }
    return true
}

/** 鬼抓人一輪：橘貓追、黑貓往另一邊跑；1.4 秒後看追到沒。 */
private suspend fun playTag(cats: RoamCats, bounds: RoamBounds) {
    val black = cats.black ?: return
    val g = cats.gingerState.value
    val b = cats.blackState.value
    val awayX = if (b.x > g.x) bounds.maxX else bounds.minX
    val chased = FreeRoam.chase(g, b.x, bounds)
    val fled = FreeRoam.chase(b, awayX, bounds)
    // 有一隻不在地上（在牆上、天花板、被拎著）就不玩
    if (chased == g || fled == b) return
    cats.gingerState.value = chased
    cats.blackState.value = fled
    delay(TAG_ROUND_MS)
    val caught = abs(cats.gingerState.value.x - cats.blackState.value.x) < POUNCE_DISTANCE * 2
    if (caught) {
        cats.ginger.say(HomeMascotReaction.Talk, HomeMascotLine(R.string.home_cat_tag_it))
    } else {
        black.say(HomeMascotReaction.Talk, HomeMascotLine(R.string.home_cat_tag_run))
    }
}

/** 睡著被蓋被子：一塊半透明的布蓋住貓的下半身。 */
@Suppress("FunctionNaming") // Compose 元件
@Composable
internal fun Blanket(modifier: Modifier = Modifier) {
    val color = CodexMeterTheme.colors.accent.copy(alpha = BLANKET_ALPHA)
    Canvas(modifier = modifier) {
        val top = size.height * BLANKET_TOP
        val corner = CornerRadius(size.width * BLANKET_CORNER)
        drawRoundRect(color, Offset(0f, top), Size(size.width, size.height - top), corner)
    }
}

private const val AXES = 3
private const val DROP_COUNT = 14
private const val DROP_STAGGER = 0.45f
private const val DROP_SPIN = 9f
private const val RAIN_MILLIS = 1_800
private const val KIBBLE_RATIO = 0.75f
private val KIBBLE_SIZE: Dp = 7.dp
internal val YARN_HIT: Dp = 30.dp
private const val DIRECTOR_TICK_MS = 120L
private const val CHASE_WINDOW_MS = 6_000L
private const val POUNCE_DISTANCE = 26f
private const val POUNCE_HEIGHT = 30f
private const val KICK_SPEED = 380f
private const val KICK_MIN = 0.6f
private const val KICK_LIFT = 260f
private const val FEATHER_REACH = 90f
private const val FEATHER_KICK = 60f
private const val FEATHER_LIFT = 320f
private const val TAG_MIN_GAP_MS = 45_000L
private const val TAG_MAX_GAP_MS = 80_000L
private const val TAG_ROUND_MS = 1_400L
private const val BLANKET_ALPHA = 0.55f
private const val BLANKET_TOP = 0.55f
private const val BLANKET_CORNER = 0.25f
