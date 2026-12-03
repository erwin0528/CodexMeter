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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatPlay
import com.kmnexus.codexmeter.domain.cat.FreeRoam
import com.kmnexus.codexmeter.domain.cat.RoamBounds
import com.kmnexus.codexmeter.domain.cat.RoamState
import com.kmnexus.codexmeter.domain.cat.YarnBall
import com.kmnexus.codexmeter.domain.cat.YarnState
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

/** 地上的毛線球：拖得動、甩得出去；停下來就不再每幀計算。 */
@Suppress("FunctionNaming") // Compose 元件
@Composable
internal fun BoxScope.Yarn(state: MutableState<YarnState>, bounds: RoamBounds, onFlicked: () -> Unit) {
    val density = LocalDensity.current
    val resting by remember(state, bounds) { derivedStateOf { YarnBall.resting(state.value, bounds) } }
    val held = remember { mutableStateOf(false) }
    LaunchedEffect(resting, held.value, bounds.maxX, bounds.floorY) {
        if (resting || held.value) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            state.value = YarnBall.step(state.value, (now - last) / NANOS_PER_SECOND_F, bounds)
            last = now
            if (YarnBall.resting(state.value, bounds)) break
        }
    }
    val colors = CodexMeterTheme.colors
    val desc = stringResource(R.string.cat_roam_yarn_desc)
    Box(
        modifier = Modifier
            .offset { with(density) { IntOffset(state.value.x.dp.roundToPx(), state.value.y.dp.roundToPx()) } }
            .size(YARN_HIT)
            .semantics { contentDescription = desc }
            .pointerInput(bounds.maxX, bounds.floorY) {
                val tracker = VelocityTracker()
                detectDragGestures(
                    onDragStart = {
                        tracker.resetTracking()
                        held.value = true
                    },
                    onDrag = { change, drag ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val s = state.value
                        state.value = YarnState(
                            (s.x + drag.x / density.density).coerceIn(bounds.minX, bounds.maxX),
                            (s.y + drag.y / density.density).coerceIn(bounds.topY, bounds.floorY),
                        )
                    },
                    onDragEnd = {
                        val v = tracker.calculateVelocity()
                        state.value = YarnBall.flick(state.value, v.x / density.density, v.y / density.density)
                        held.value = false
                        onFlicked()
                    },
                    onDragCancel = { held.value = false },
                )
            },
    ) {
        Canvas(modifier = Modifier.size(YARN_HIT)) {
            drawYarn(colors.accent, colors.surface, YARN_RADIUS.toPx())
        }
    }
}

/** 畫毛線球：一顆圓、兩條纏線、一小截線頭（讓它看起來是毛線球而不是一顆球）。 */
private fun DrawScope.drawYarn(ball: Color, thread: Color, r: Float) {
    val c = Offset(size.width / 2, size.height - r)
    drawCircle(ball, r, c)
    val stroke = Stroke(width = r * YARN_LINE)
    val flat = r * YARN_FLAT
    drawArc(thread, ARC_START_1, ARC_SWEEP, false, Offset(c.x - r, c.y - flat / 2), Size(r * 2, flat), style = stroke)
    drawArc(thread, ARC_START_2, ARC_SWEEP, false, Offset(c.x - flat / 2, c.y - r), Size(flat, r * 2), style = stroke)
    val tailStart = Offset(c.x + r * TAIL_FROM, c.y + r * TAIL_FROM)
    drawLine(ball, tailStart, Offset(c.x + r * TAIL_TO, c.y + r), stroke.width)
}

/**
 * 小遊戲的總指揮：毛線球被甩出去後 6 秒內，醒著、在地上的貓會衝過去撲（0.6 秒冷卻）；
 * 平常偶爾玩一輪鬼抓人（要先當上好朋友）。全部只在 App 在前景、特效允許貓亂跑時才跑。
 */
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件（只放副作用）；需要的環境都在參數上
@Composable
internal fun PlayDirector(
    cats: RoamCats,
    yarn: MutableState<YarnState>,
    yarnFlickedAt: () -> Long?,
    bounds: RoamBounds,
    yarnBounds: RoamBounds,
    active: Boolean,
    tagAllowed: Boolean,
) {
    val current by rememberUpdatedState(cats)
    val flickedAt by rememberUpdatedState(yarnFlickedAt)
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
            val flick = flickedAt()
            if (flick != null && now - flick < CHASE_WINDOW_MS) {
                current.awake().forEach { (state, mouth) ->
                    val pounce = CatPlay.cooldownOver(pounced[mouth], now, CatPlay.POUNCE_COOLDOWN_MS)
                    if (chaseYarn(state, yarn, YarnField(bounds, yarnBounds), pounce, random)) {
                        pounced[mouth] = now
                        if (spokeForFlick != flick) {
                            spokeForFlick = flick
                            mouth.say(HomeMascotReaction.Talk, HomeMascotLine(R.string.home_cat_yarn))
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

/** 一隻貓追毛線球一下：夠近、冷卻好了就撲（球被踢飛，回傳 true）；不夠近就衝過去。 */
private fun chaseYarn(
    state: MutableState<RoamState>,
    yarn: MutableState<YarnState>,
    field: YarnField,
    canPounce: Boolean,
    random: Random,
): Boolean {
    val ball = yarn.value
    // 球跟貓大小不同：都換成「中心點」再比距離
    val ballCatX = ball.x - (field.cat.maxX - field.yarn.maxX) / 2
    val dx = ballCatX - state.value.x
    val near = abs(dx) < POUNCE_DISTANCE && ball.y >= field.yarn.floorY - POUNCE_HEIGHT
    if (!near) state.value = FreeRoam.chase(state.value, ballCatX, field.cat)
    if (!near || !canPounce) return false
    state.value = FreeRoam.hop(state.value.copy(facingRight = dx > 0f), random)
    val kick = (if (dx > 0f) 1f else -1f) * KICK_SPEED * (KICK_MIN + random.nextFloat())
    yarn.value = YarnBall.flick(ball, kick, -KICK_LIFT)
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
private val YARN_RADIUS: Dp = 9.dp
private const val YARN_LINE = 0.18f
private const val ARC_START_1 = 200f
private const val ARC_START_2 = 110f
private const val ARC_SWEEP = 140f
private const val YARN_FLAT = 1.2f
private const val TAIL_FROM = 0.7f
private const val TAIL_TO = 1.6f
private const val NANOS_PER_SECOND_F = 1_000_000_000f
private const val DIRECTOR_TICK_MS = 120L
private const val CHASE_WINDOW_MS = 6_000L
private const val POUNCE_DISTANCE = 26f
private const val POUNCE_HEIGHT = 30f
private const val KICK_SPEED = 380f
private const val KICK_MIN = 0.6f
private const val KICK_LIFT = 260f
private const val TAG_MIN_GAP_MS = 45_000L
private const val TAG_MAX_GAP_MS = 80_000L
private const val TAG_ROUND_MS = 1_400L
private const val BLANKET_ALPHA = 0.55f
private const val BLANKET_TOP = 0.55f
private const val BLANKET_CORNER = 0.25f
