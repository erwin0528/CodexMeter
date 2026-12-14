package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.RoamBounds
import com.kmnexus.codexmeter.domain.cat.ToyKind
import com.kmnexus.codexmeter.domain.cat.YarnBall
import com.kmnexus.codexmeter.domain.cat.YarnState
import com.kmnexus.codexmeter.domain.cat.step
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import kotlin.math.roundToInt

/** 地上的一個玩具：種類、位置、最後一次被甩出去的時間（貓追玩具要看）。 */
internal class PlayToy(val kind: ToyKind, val state: MutableState<YarnState>) {
    var flickedAt: Long? by mutableStateOf(null)
}

/** 地上的玩具（毛線球、小魚、羽毛）：拖得動、甩得出去；停下來就不再每幀計算。 */
@Suppress("FunctionNaming") // Compose 元件
@Composable
internal fun BoxScope.Toy(toy: PlayToy, bounds: RoamBounds) {
    val state = toy.state
    val density = LocalDensity.current
    val resting by remember(state, bounds) { derivedStateOf { YarnBall.resting(state.value, bounds) } }
    val held = remember { mutableStateOf(false) }
    LaunchedEffect(resting, held.value, bounds.maxX, bounds.floorY) {
        if (resting || held.value) return@LaunchedEffect
        var last = withFrameNanos { it }
        var t = 0f
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last) / NANOS_PER_SECOND_F
            t += dt
            state.value = toy.kind.step(state.value, dt, t, bounds)
            last = now
            if (YarnBall.resting(state.value, bounds)) break
        }
    }
    val colors = CodexMeterTheme.colors
    val desc = stringResource(toy.kind.descRes())
    val fish = if (toy.kind == ToyKind.FISH) ImageBitmap.imageResource(R.drawable.decor_fish_cushion) else null
    Box(
        modifier = Modifier
            .offset { with(density) { IntOffset(state.value.x.dp.roundToPx(), state.value.y.dp.roundToPx()) } }
            .size(YARN_HIT)
            .semantics { contentDescription = desc }
            .toyDrag(toy, bounds, held),
    ) {
        Canvas(modifier = Modifier.size(YARN_HIT)) {
            when (toy.kind) {
                ToyKind.YARN -> drawYarn(colors.accent, colors.surface, YARN_RADIUS.toPx())
                ToyKind.FISH -> fish?.let { drawFishToy(it) }
                ToyKind.FEATHER -> drawFeather(colors.warning, colors.primary, state.value.vx)
            }
        }
    }
}

/** 拖玩具、放手時依手指速度甩出去（座標都換成 dp，跟物理引擎一致）。 */
private fun Modifier.toyDrag(toy: PlayToy, bounds: RoamBounds, held: MutableState<Boolean>): Modifier =
    pointerInput(bounds.maxX, bounds.floorY) {
        val state = toy.state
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
                    (s.x + drag.x / density).coerceIn(bounds.minX, bounds.maxX),
                    (s.y + drag.y / density).coerceIn(bounds.topY, bounds.floorY),
                )
            },
            onDragEnd = {
                val v = tracker.calculateVelocity()
                state.value = YarnBall.flick(state.value, v.x / density, v.y / density)
                held.value = false
                toy.flickedAt = System.currentTimeMillis()
            },
            onDragCancel = { held.value = false },
        )
    }

private fun ToyKind.descRes(): Int = when (this) {
    ToyKind.YARN -> R.string.cat_roam_yarn_desc
    ToyKind.FISH -> R.string.cat_roam_fish_desc
    ToyKind.FEATHER -> R.string.cat_roam_feather_desc
}

/** 貓撲到玩具時講的話。 */
internal fun ToyKind.chaseLine(): Int = when (this) {
    ToyKind.YARN -> R.string.home_cat_yarn
    ToyKind.FISH -> R.string.home_cat_fish_toy
    ToyKind.FEATHER -> R.string.home_cat_feather
}

/** 小魚玩具：用陽台那條小魚抱枕的圖，縮小貼齊格子底部。 */
private fun DrawScope.drawFishToy(image: ImageBitmap) {
    val w = size.width * FISH_WIDTH
    val h = w * image.height / image.width
    drawImage(
        image = image,
        dstOffset = IntOffset(((size.width - w) / 2).roundToInt(), (size.height - h).roundToInt()),
        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
        filterQuality = FilterQuality.High,
    )
}

/** 羽毛：一根羽軸加一片葉形羽片，飄的時候順著橫向速度微微傾斜。 */
private fun DrawScope.drawFeather(vane: Color, quill: Color, vx: Float) {
    val tilt = FEATHER_TILT + (vx / FEATHER_TILT_SPEED).coerceIn(-1f, 1f) * FEATHER_TILT_SWING
    rotate(tilt, Offset(size.width / 2, size.height / 2)) {
        val len = size.height * FEATHER_LENGTH
        val top = (size.height - len) / 2
        val cx = size.width / 2
        val path = Path().apply {
            moveTo(cx, top)
            quadraticTo(cx + len * FEATHER_WIDTH, top + len * FEATHER_BULGE, cx, top + len * FEATHER_VANE_END)
            quadraticTo(cx - len * FEATHER_WIDTH, top + len * FEATHER_BULGE, cx, top)
            close()
        }
        drawPath(path, vane)
        drawLine(quill, Offset(cx, top), Offset(cx, top + len), size.width * FEATHER_QUILL)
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

private val YARN_RADIUS: Dp = 9.dp
private const val YARN_LINE = 0.18f
private const val ARC_START_1 = 200f
private const val ARC_START_2 = 110f
private const val ARC_SWEEP = 140f
private const val YARN_FLAT = 1.2f
private const val TAIL_FROM = 0.7f
private const val TAIL_TO = 1.6f
private const val FISH_WIDTH = 0.95f
private const val FEATHER_LENGTH = 0.9f
private const val FEATHER_WIDTH = 0.22f
private const val FEATHER_VANE_END = 0.82f
private const val FEATHER_BULGE = 0.45f
private const val FEATHER_QUILL = 0.05f
private const val FEATHER_TILT = 30f
private const val FEATHER_TILT_SWING = 25f
private const val FEATHER_TILT_SPEED = 60f
private const val NANOS_PER_SECOND_F = 1_000_000_000f
