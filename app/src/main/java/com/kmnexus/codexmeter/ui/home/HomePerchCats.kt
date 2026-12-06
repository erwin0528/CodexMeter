package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.kmnexus.codexmeter.domain.cat.CatActivity
import com.kmnexus.codexmeter.domain.cat.CatBond
import com.kmnexus.codexmeter.domain.cat.Perch
import com.kmnexus.codexmeter.domain.cat.PerchCat
import com.kmnexus.codexmeter.domain.cat.PerchRoam
import com.kmnexus.codexmeter.domain.cat.PerchWorld
import com.kmnexus.codexmeter.domain.theme.CatEffectsLevel
import com.kmnexus.codexmeter.domain.theme.CatStyle
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 首頁的卡片「上緣」登記處：每張卡片用 [catPerch] 報上自己在畫面上的位置（根座標、像素），
 * 首頁那層貓就拿這些當平台跳上跳下。卡片離開畫面（換分頁）時自動註銷。
 */
internal class CatPerchRegistry {
    val rects = mutableStateMapOf<String, Rect>()
}

internal val LocalCatPerches = staticCompositionLocalOf<CatPerchRegistry?> { null }

/** 把這個元件的上緣登記成貓可以站的平台。左右各內縮一點，貓不會站在圓角外面。 */
internal fun Modifier.catPerch(id: String): Modifier = composed {
    val registry = LocalCatPerches.current ?: return@composed this
    DisposableEffect(registry, id) { onDispose { registry.rects.remove(id) } }
    onGloballyPositioned { registry.rects[id] = it.boundsInRoot() }
}

/**
 * 陽台卡片跟首頁那層貓之間的聯絡簿：卡片把「誰在講話、摸頭／加菜要做什麼、現在睏不睏」放進來，
 * 外面那層貓拿去用；外面的貓被點、被拎，講的話照樣出現在陽台的台詞列。
 */
internal class HomeCatHub {
    var family by mutableStateOf<CatFamilyInteractions?>(null)
    var actions by mutableStateOf<CatActions?>(null)
    var gingerSleepy by mutableStateOf(false)
    var blackSleepy by mutableStateOf(false)
    var level by mutableStateOf(CatEffectsLevel.FULL)

    /** 每加一次菜 +1：外面的貓聽到就跳回陽台吃。 */
    var feedSerial by mutableIntStateOf(0)

    /** 每換一次點心 +1：會有一隻貓過去聞聞看。 */
    var snackSerial by mutableIntStateOf(0)

    /** 陽台大碗在畫面上的位置（根座標、像素）：貓要走到碗邊吃。 */
    var bowlRect by mutableStateOf<Rect?>(null)

    /** 碗裡剩多少（0～1）：碗空了貓會過去坐著盯碗。 */
    var bowlFill by mutableStateOf(1f)

    var bond by mutableStateOf(CatBond.NEW_ROOMMATES)
}

internal val LocalHomeCatHub = staticCompositionLocalOf<HomeCatHub?> { null }

/** 陽台地板的平台 id：加菜時貓跳回這裡。 */
internal const val BALCONY_PERCH = "balcony"
internal const val FLOOR_PERCH = "floor"

/**
 * 首頁那層麻糬圓貓：在卡片上緣散步、跳上跳下、坐著、趴著、側躺、理毛、伸懶腰，半夜蜷起來睡。
 * 疊在整個首頁上，只有貓身上吃得到觸控；捲動時站在卡片上的貓會跟著卡片走。
 * 特效調低就不亂跑（落地趴好）、App 在背景就停、兩隻都睡著時 0 fps。
 */
@Suppress("FunctionNaming", "LongMethod") // Compose 元件；兩隻貓的設定寫在一起比較好對照
@Composable
internal fun HomePerchCats(floorInset: Dp, modifier: Modifier = Modifier) {
    val hub = LocalHomeCatHub.current
    val registry = LocalCatPerches.current
    if (hub == null || registry == null) return
    val family = hub.family
    val actions = hub.actions
    // 陽台卡片還沒把貓借出來（還在載入、或特效全關）就什麼都不畫
    if (family == null || actions == null || hub.level == CatEffectsLevel.HIDDEN) return
    val level = hub.level
    val density = LocalDensity.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val foreground = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    var origin by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(modifier = modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val viewBottom = (maxHeight - floorInset).value
        val maxX = (maxWidth - CAT_W).value.coerceAtLeast(0f)
        // 卡片位置換成這一層的 dp 座標；再加一條看得到的地板
        val perches by remember(registry, density) {
            derivedStateOf {
                registry.rects.map { (id, r) ->
                    val left = (r.left - origin.x) / density.density
                    val right = (r.right - origin.x) / density.density
                    val top = (r.top - origin.y) / density.density
                    Perch(id, left + PERCH_INSET, right - PERCH_INSET, top)
                }
            }
        }
        val worldOf = { mate: PerchCat?, sleeping: Boolean ->
            PerchWorld(
                perches = perches + Perch(FLOOR_PERCH, 0f, maxWidth.value, viewBottom),
                minX = 0f,
                maxX = maxX,
                topY = -WORLD_SLACK,
                floorY = viewBottom + WORLD_SLACK,
                catWidth = CAT_W.value,
                sleeping = sleeping,
                mate = mate,
                viewTop = CAT_H.value,
                viewBottom = viewBottom,
            )
        }
        val ginger = remember { mutableStateOf(PerchCat(x = maxX * GINGER_START, y = 0f)) }
        val black = remember { mutableStateOf(PerchCat(x = maxX * BLACK_START, y = 0f, facingRight = false)) }
        val blackHere = family.black != null
        val settle = !level.walks
        PerchLoop(ginger, foreground, hub.gingerSleepy || settle) { s -> worldOf(black.value.takeIf { blackHere }, s) }
        if (blackHere) PerchLoop(black, foreground, hub.blackSleepy || settle) { s -> worldOf(ginger.value, s) }

        val anyWorld = { worldOf(null, false) }
        val emotes = remember { CatEmotes() }
        // 加菜、換點心、碗空了、兩隻一起玩：交給總指揮
        val cats = HomeCats(
            ginger = ginger,
            black = black.takeIf { blackHere },
            emotes = emotes,
            perches = { perches },
            world = anyWorld,
            bowlCenterX = { hub.bowlRect?.let { (it.center.x - origin.x) / density.density } },
        )
        HomeCatDirector(cats, hub, active = foreground && level.walks)

        val look = CatLook(LocalCatStyle.current, CodexMeterTheme.colors.isDark, level)
        family.black?.let { mouth ->
            PerchingCat(black, look, black = true, mouth, StageCat.Black, actions, anyWorld)
            EmoteBubble(emotes.black, black)
        }
        PerchingCat(ginger, look, black = false, family.ginger, StageCat.Ginger, actions, anyWorld)
        EmoteBubble(emotes.ginger, ginger)
    }
}

/** 每幀推一步。睡著或特效調低時，蜷好、趴好就結束迴圈（0 fps），被拎起來才重開。 */
@Suppress("FunctionNaming") // Compose 元件（只放副作用）
@Composable
private fun PerchLoop(
    state: MutableState<PerchCat>,
    foreground: Boolean,
    sleeping: Boolean,
    world: (Boolean) -> PerchWorld,
) {
    val currentWorld by rememberUpdatedState(world)
    // 只盯「是不是已經在平台上蜷好了」，位置每幀變不會讓這裡重組
    val settled by remember(state) {
        derivedStateOf { state.value.perchId != null && state.value.activity == CatActivity.Sleep }
    }
    val dragged by remember(state) { derivedStateOf { state.value.activity == CatActivity.Dragged } }
    val needsLoop = foreground && !(sleeping && settled)
    LaunchedEffect(needsLoop, sleeping, dragged) {
        if (!needsLoop) return@LaunchedEffect
        val random = Random.Default
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val next = PerchRoam.step(state.value, (now - last) / NANOS_PER_SECOND, currentWorld(sleeping), random)
            last = now
            state.value = next
            if (sleeping && next.perchId != null && next.activity == CatActivity.Sleep) break
        }
    }
}

@Suppress("FunctionNaming", "LongParameterList", "LongMethod") // Compose 元件；同一隻貓的狀態與手勢放在一起比較好讀
@Composable
private fun BoxScope.PerchingCat(
    state: MutableState<PerchCat>,
    look: CatLook,
    black: Boolean,
    mouth: MascotInteraction,
    cat: StageCat,
    actions: CatActions,
    world: () -> PerchWorld,
) {
    val density = LocalDensity.current
    val asleep by remember(state) { derivedStateOf { state.value.activity == CatActivity.Sleep } }
    Box(
        modifier = Modifier
            // 用 graphicsLayer 位移，不用 offset：每幀移動只改這隻貓自己圖層的位置，
            // 不會讓整個首頁重新錄一次繪圖指令（offset 會讓上一層圖層整個重畫，卡片多時容易掉幀）。
            // 點擊、拖曳的判定一樣跟著圖層走。
            .graphicsLayer {
                val s = state.value
                translationX = (s.x * density.density).roundToInt().toFloat()
                translationY = ((s.y - CAT_H.value) * density.density).roundToInt().toFloat()
            }
            .size(CAT_W, CAT_H)
            .pointerInput(cat) {
                detectTapGestures(
                    onTap = {
                        actions.pet(cat)
                        state.value = PerchRoam.hop(state.value)
                    },
                    onLongPress = { actions.purr(cat) },
                )
            }
            .pointerInput(cat) {
                val tracker = VelocityTracker()
                detectDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onDrag = { change, drag ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val s = state.value
                        val d = drag / density.density
                        state.value = PerchRoam.dragTo(s, s.x + d.x, s.y + d.y, world())
                    },
                    onDragEnd = {
                        val v = tracker.calculateVelocity()
                        state.value = PerchRoam.release(state.value, v.x / density.density, v.y / density.density)
                    },
                    onDragCancel = { state.value = PerchRoam.release(state.value, 0f, 0f) },
                )
            },
    ) {
        StyledCat(
            style = look.style,
            black = black,
            dark = look.dark,
            activity = { state.value.activity },
            facingRight = { state.value.facingRight },
            speed = { abs(state.value.vx) },
            purring = { mouth.reaction == HomeMascotReaction.Purr },
            animate = look.level.idleAnimations && !asleep,
            modifier = Modifier.size(CAT_W, CAT_H),
        )
    }
}

/** 畫風、深淺色、特效等級：兩隻貓共用。 */
private class CatLook(val style: CatStyle, val dark: Boolean, val level: CatEffectsLevel)

// 麻糬圓貓、流線貓都是方的：寬高一樣
internal val CAT_W: Dp = 48.dp
internal val CAT_H: Dp = 48.dp
private const val PERCH_INSET = 10f
private const val WORLD_SLACK = 4_000f
private const val GINGER_START = 0.2f
private const val BLACK_START = 0.75f
private const val NANOS_PER_SECOND = 1_000_000_000f
