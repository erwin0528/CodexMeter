package com.kmnexus.codexmeter.ui.home

import kotlin.math.abs
import com.kmnexus.codexmeter.domain.theme.CatStyle
import com.kmnexus.codexmeter.domain.cat.CatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.CatPlay
import com.kmnexus.codexmeter.domain.cat.CatSnack
import com.kmnexus.codexmeter.domain.cat.FreeRoam
import com.kmnexus.codexmeter.domain.cat.RoamBounds
import com.kmnexus.codexmeter.domain.cat.RoamMotion
import com.kmnexus.codexmeter.domain.cat.RoamState
import com.kmnexus.codexmeter.domain.cat.ToyKind
import com.kmnexus.codexmeter.domain.cat.YarnState
import com.kmnexus.codexmeter.domain.cat.bond
import com.kmnexus.codexmeter.domain.theme.CatEffectsLevel
import com.kmnexus.codexmeter.ui.motion.rememberCodexMeterAnimatorsEnabled
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import java.time.LocalDateTime
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 「帳號」「設定」分頁上，兩隻貓在整個畫面裡亂跑：地板散步、跳、爬牆、走天花板，也能用手指拎起來甩。
 * 這一層疊在內容上面、不佔版面；只有貓身上吃得到觸控（點＝摸頭順便跳一下、長按＝呼嚕、拖＝拎起來），
 * 其他地方照樣點得到下面的按鈕。
 * 規則跟首頁陽台一樣：特效調低就不亂跑（只會掉回地上坐好）、App 在背景就停、深夜睡覺時整層 0 fps。
 */
// Compose 元件；兩隻貓、毛線球、搖手機都接在這裡，拆開只會多傳一堆共用的 state
@Suppress("FunctionNaming", "LongMethod", "CyclomaticComplexMethod")
@Composable
internal fun RoamingCats(modifier: Modifier = Modifier) {
    val level = LocalCatEffects.current.respecting(rememberCodexMeterAnimatorsEnabled())
    val store = LocalCatMemoryStore.current
    val memory by store.memory.collectAsState(initial = CatMemory())
    if (level == CatEffectsLevel.HIDDEN || !memory.roamOtherTabs) return
    val ginger = rememberMascotInteraction(effectsAllowAnimation = level.interactionAnimations)
    val blackResident = rememberMascotInteraction(effectsAllowAnimation = level.interactionAnimations)
    val family = CatFamilyInteractions(ginger, blackResident, blackHome = memory.blackHome)
    val scope = rememberCoroutineScope()
    val actions = rememberCatActions(family, store, memory, HomeMascotState(HomeMascotMood.Relaxed), scope)
    val now = LocalDateTime.now()
    val gingerSleepy = HomeMascotChatter.isLateNight(now)
    val blackSleepy = now.hour in ROAM_BLACK_SLEEP_HOURS
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val foreground = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // 座標單位直接用 dp，跟物理引擎的速度常數對得上
        val bounds = RoamBounds(0f, (maxWidth - CAT_SIZE).value, 0f, (maxHeight - CAT_SIZE).value)
        val yarnBounds = RoamBounds(0f, (maxWidth - YARN_HIT).value, 0f, (maxHeight - YARN_HIT).value)
        val gingerState = remember { mutableStateOf(RoamState(x = bounds.minX, y = bounds.floorY)) }
        val blackState = remember { mutableStateOf(RoamState(x = bounds.maxX, y = bounds.floorY, facingRight = false)) }
        // 地上三樣玩具：小魚在左、毛線球在中間、羽毛在右
        val toys = remember {
            fun at(kind: ToyKind, fraction: Float) =
                PlayToy(kind, mutableStateOf(YarnState(x = yarnBounds.maxX * fraction, y = yarnBounds.floorY)))
            listOf(at(ToyKind.FISH, FISH_AT), at(ToyKind.YARN, YARN_AT), at(ToyKind.FEATHER, FEATHER_AT))
        }
        val rainSerial = remember { mutableIntStateOf(0) }
        val purrs = remember { SyncPurrTracker() }
        val tucked = remember { mutableStateMapOf<StageCat, Boolean>() }
        val black = family.black
        val cats = RoamCats(gingerState, ginger, blackState, black, !gingerSleepy, !blackSleepy)
        // 最佳拍檔半夜會擠在一起睡；不然各睡各的角落
        val blackRest = if (memory.bond.sleepsTogether && gingerSleepy) bounds.minX + SLEEP_GAP else bounds.maxX
        val world = RoamWorld(bounds, foreground, level.walks)
        val playing = foreground && level.walks
        if (!gingerSleepy) tucked.remove(StageCat.Ginger)
        if (!blackSleepy) tucked.remove(StageCat.Black)

        RoamLoop(gingerState, world, sleeping = gingerSleepy, restX = bounds.minX) {
            blackState.value.takeIf { black != null }
        }
        if (black != null) RoamLoop(blackState, world, sleeping = blackSleepy, restX = blackRest) { gingerState.value }
        PlayDirector(cats, toys, bounds, yarnBounds, playing, CatPlay.canPlayTag(memory.bond))
        ShakeListener(enabled = playing) {
            rainSerial.intValue += 1
            cats.awake().forEach { (state, _) -> state.value = FreeRoam.hop(state.value, Random.Default) }
            ginger.say(HomeMascotReaction.Treat, HomeMascotLine(R.string.home_cat_treat_rain))
            if (black != null) {
                scope.launch {
                    delay(DUET_GAP_MILLIS)
                    black.say(HomeMascotReaction.Talk, HomeMascotLine(R.string.home_cat_treat_rain_2))
                }
            }
        }
        TreatRain(rainSerial.intValue)
        toys.forEach { Toy(it, yarnBounds) }

        val handlers = RoamHandlers(
            onTap = { cat, sleepy ->
                val mouth = if (cat == StageCat.Black) black ?: ginger else ginger
                if (sleepy) {
                    // 睡著的貓點了不會醒：幫牠蓋被子
                    tucked[cat] = true
                    mouth.say(HomeMascotReaction.Pet, HomeMascotLine(R.string.home_cat_tucked))
                } else {
                    actions.pet(cat)
                    val state = if (cat == StageCat.Black) blackState else gingerState
                    state.value = FreeRoam.hop(state.value, Random.Default)
                }
            },
            onLongPress = { cat ->
                actions.purr(cat)
                if (black != null && purrs.purred(cat, System.currentTimeMillis())) {
                    scope.launch {
                        delay(DUET_GAP_MILLIS)
                        ginger.say(HomeMascotReaction.Purr, HomeMascotLine(R.string.home_cat_sync_purr))
                        black.say(HomeMascotReaction.Purr, HomeMascotLine(R.string.home_cat_sync_purr))
                    }
                }
            },
        )
        if (black != null) {
            RoamingCat(
                interaction = black,
                coat = CatCoat.night(CodexMeterTheme.colors.isDark),
                state = blackState,
                bounds = bounds,
                sleepy = blackSleepy,
                tucked = tucked[StageCat.Black] == true,
                idleAnimations = level.idleAnimations,
                cat = StageCat.Black,
                handlers = handlers,
            )
        }
        RoamingCat(
            interaction = ginger,
            coat = CatCoat.Ginger,
            state = gingerState,
            bounds = bounds,
            sleepy = gingerSleepy,
            tucked = tucked[StageCat.Ginger] == true,
            idleAnimations = level.idleAnimations,
            cat = StageCat.Ginger,
            handlers = handlers,
        )
    }
}

/** 點貓、長按貓要做的事（哪隻貓、是不是睡著由貓自己帶進來）。 */
private class RoamHandlers(val onTap: (StageCat, Boolean) -> Unit, val onLongPress: (StageCat) -> Unit)

/** 一隻貓跑物理需要知道的環境。 */
private class RoamWorld(val bounds: RoamBounds, val foreground: Boolean, val walks: Boolean)

/**
 * 每幀推一步物理。App 在背景就不跑；睡著或特效調低時，貓落地趴好就結束迴圈（0 fps），
 * 直到被拎起來或狀態改變才重開。
 */
@Suppress("FunctionNaming") // Compose 元件（只放副作用）
@Composable
private fun RoamLoop(
    state: MutableState<RoamState>,
    world: RoamWorld,
    sleeping: Boolean,
    restX: Float,
    other: () -> RoamState?,
) {
    val currentOther by rememberUpdatedState(other)
    val settle = sleeping || !world.walks
    // 用 derivedStateOf 只盯「是不是趴好了／是不是被拎著」，位置每幀變不會讓這裡重組
    val settled by remember(state, restX) {
        derivedStateOf { state.value.motion == RoamMotion.Sleep && state.value.x == restX }
    }
    val dragged by remember(state) { derivedStateOf { state.value.motion == RoamMotion.Dragged } }
    // 已經趴好了就不用起迴圈；被拎起來、放手後會因為狀態改變而重新啟動
    val needsLoop = world.foreground && !(settle && settled)
    LaunchedEffect(needsLoop, settle, restX, world.bounds.maxX, world.bounds.floorY, dragged) {
        if (!needsLoop) return@LaunchedEffect
        val random = Random.Default
        var last = withFrameNanos { it }
        while (true) {
            val nowNanos = withFrameNanos { it }
            val dt = (nowNanos - last) / NANOS_PER_SECOND
            last = nowNanos
            val mate = currentOther()
            val floor = world.bounds.floorY - FLOOR_SNAP
            val sameFloor = mate != null && mate.y >= floor && state.value.y >= floor
            val next = FreeRoam.step(
                state.value,
                dt,
                world.bounds,
                random,
                otherX = mate?.x?.takeIf { sameFloor },
                minGap = CAT_SIZE.value * MIN_GAP_CATS,
                sleeping = settle,
                restX = restX,
            )
            state.value = next
            if (settle && next.motion == RoamMotion.Sleep) break
        }
    }
}

/** 一隻在畫面上亂跑的貓。位置只在排版／繪製階段讀，跑來跑去不會讓整個分頁重組。 */
@Suppress("FunctionNaming", "LongParameterList", "LongMethod") // Compose 元件；同一隻貓的狀態與手勢放在一起比較好讀
@Composable
private fun BoxScope.RoamingCat(
    interaction: MascotInteraction,
    coat: CatCoat,
    state: MutableState<RoamState>,
    bounds: RoamBounds,
    sleepy: Boolean,
    tucked: Boolean,
    idleAnimations: Boolean,
    cat: StageCat,
    handlers: RoamHandlers,
) {
    val density = LocalDensity.current
    val line = interaction.line?.let { reactionText(it) }
    // 姿勢（轉向、壓扁）很少變，用 derivedStateOf 才不會每幀重組
    val pose by remember(state) { derivedStateOf { RoamPose.of(state.value) } }
    val asleep by remember(state) { derivedStateOf { state.value.motion == RoamMotion.Sleep } }
    val style = LocalCatStyle.current
    Box(
        modifier = Modifier
            .size(CAT_SIZE)
            // 位移也放進圖層（不用 offset）：每幀移動只改圖層位置，整個分頁不用重新錄繪圖指令
            .graphicsLayer {
                translationX = with(density) { state.value.x.dp.roundToPx().toFloat() }
                translationY = with(density) { state.value.y.dp.roundToPx().toFloat() }
                rotationZ = pose.rotation
                scaleY = style.outerScaleY(pose.scaleY)
            }
            .semantics { contentDescription = line ?: "" }
            .pointerInput(interaction, sleepy) {
                detectTapGestures(
                    onTap = { handlers.onTap(cat, sleepy && asleep) },
                    onLongPress = { handlers.onLongPress(cat) },
                )
            }
            .pointerInput(bounds.maxX, bounds.floorY) {
                val tracker = VelocityTracker()
                detectDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onDrag = { change, drag ->
                        tracker.addPosition(change.uptimeMillis, change.position)
                        val current = state.value
                        // 拖曳量是 px，換成 dp 再加；貓整隻轉了方向也不影響，因為只看手指在畫面上的位移
                        state.value = FreeRoam.dragTo(
                            current,
                            current.x + drag.x / density.density,
                            current.y + drag.y / density.density,
                            bounds,
                        )
                    },
                    onDragEnd = {
                        val v = tracker.calculateVelocity()
                        state.value = FreeRoam.release(state.value, v.x / density.density, v.y / density.density)
                    },
                    onDragCancel = { state.value = FreeRoam.release(state.value, 0f, 0f) },
                )
            },
    ) {
        if (style != CatStyle.CLASSIC) {
            StyledCat(
                style = style,
                black = coat.moon != null,
                dark = CodexMeterTheme.colors.isDark,
                activity = { state.value.sideActivity(sleepy) },
                facingRight = { !pose.facingLeft },
                // 爬牆時走的是 y 方向，步伐照垂直速度算
                speed = { maxOf(abs(state.value.vx), abs(state.value.vy)) },
                purring = { interaction.reaction == HomeMascotReaction.Purr },
                animate = idleAnimations && !(sleepy && asleep),
                modifier = Modifier.size(CAT_SIZE),
            )
        } else {
            QuotaCat(
                mood = HomeMascotMood.Waiting,
                interaction = interaction,
                sleepy = sleepy && asleep,
                idleAnimations = idleAnimations,
                walkX = { 0f },
                facingLeft = pose.facingLeft,
                snack = CatSnack.KIBBLE,
                modifier = Modifier.size(CAT_SIZE),
                coat = coat,
                showBowl = false,
            )
        }
        if (tucked && asleep) Blanket(Modifier.size(CAT_SIZE))
    }
    // 傳 state 進去、在圖層階段才讀位置：講話時貓繼續跑，也不會讓這隻貓每幀重組
    if (line != null) RoamBubble(line, state, bounds)
}

/** 講話泡泡：貓在上半部就放貓下面、在下半部就放上面；左右靠邊時往內縮，不會跑出畫面。 */
@Suppress("FunctionNaming") // Compose 元件
@Composable
private fun BoxScope.RoamBubble(line: String, state: State<RoamState>, bounds: RoamBounds) {
    val density = LocalDensity.current
    Text(
        text = line,
        style = MaterialTheme.typography.labelMedium,
        color = CodexMeterTheme.colors.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .graphicsLayer {
                val s = state.value
                val bubbleRight = (bounds.maxX - BUBBLE_LEAD.value).coerceAtLeast(bounds.minX)
                val bubbleX = (s.x - BUBBLE_LEAD.value).coerceIn(bounds.minX, bubbleRight)
                val below = s.y < bounds.topY + bounds.height / 2
                val above = (s.y - BUBBLE_HEIGHT.value).coerceAtLeast(bounds.topY)
                val bubbleY = if (below) s.y + CAT_SIZE.value else above
                translationX = with(density) { bubbleX.dp.roundToPx().toFloat() }
                translationY = with(density) { bubbleY.dp.roundToPx().toFloat() }
            }
            .align(Alignment.TopStart)
            .widthIn(max = BUBBLE_MAX_WIDTH)
            .background(CodexMeterTheme.colors.surface.copy(alpha = BUBBLE_ALPHA), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** 全畫面物理的狀態換成麻糬圓貓的動作：閒著就坐、爬牆和走天花板就是在走路、睡不著的「趴好」是母雞蹲。 */
internal fun RoamState.sideActivity(sleepy: Boolean): CatActivity = when (motion) {
    RoamMotion.Idle -> CatActivity.Sit
    RoamMotion.Walk, RoamMotion.ClimbLeft, RoamMotion.ClimbRight, RoamMotion.Ceiling -> CatActivity.Walk
    RoamMotion.Sprint -> CatActivity.Trot
    RoamMotion.JumpPrep -> CatActivity.Crouch
    RoamMotion.Air -> CatActivity.Air
    RoamMotion.Land -> CatActivity.Land
    RoamMotion.PeekLeft, RoamMotion.PeekRight -> CatActivity.Stand
    RoamMotion.Dragged -> CatActivity.Dragged
    RoamMotion.Sleep -> if (sleepy) CatActivity.Sleep else CatActivity.Loaf
}

/**
 * 貓在牆上、天花板時怎麼轉。貓圖本身腳朝下、預設面向右：
 * 左牆轉 90°（腳貼左牆，原本的「左」變成「上」），右牆轉 -90°（原本的「右」變成「上」），
 * 天花板上下翻（不用 180° 旋轉，免得左右也跟著反）。
 */
internal data class RoamPose(val rotation: Float, val scaleY: Float, val facingLeft: Boolean) {
    companion object {
        fun of(s: RoamState): RoamPose = when (s.motion) {
            RoamMotion.ClimbLeft, RoamMotion.PeekLeft -> RoamPose(WALL_TURN, 1f, facingLeft = s.vy <= 0f)
            RoamMotion.ClimbRight, RoamMotion.PeekRight -> RoamPose(-WALL_TURN, 1f, facingLeft = s.vy > 0f)
            RoamMotion.Ceiling -> RoamPose(0f, -1f, facingLeft = !s.facingRight)
            RoamMotion.JumpPrep -> RoamPose(0f, CROUCH, facingLeft = !s.facingRight)
            RoamMotion.Land -> RoamPose(0f, LAND_SQUASH, facingLeft = !s.facingRight)
            else -> RoamPose(0f, 1f, facingLeft = !s.facingRight)
        }

        private const val WALL_TURN = 90f
        private const val CROUCH = 0.86f
        private const val LAND_SQUASH = 0.92f
    }
}

private val CAT_SIZE: Dp = 52.dp
private val BUBBLE_LEAD: Dp = 20.dp
private val BUBBLE_HEIGHT: Dp = 26.dp
private val BUBBLE_MAX_WIDTH: Dp = 220.dp
private const val BUBBLE_ALPHA = 0.92f
private const val SLEEP_GAP = 44f
private const val FISH_AT = 0.25f
private const val YARN_AT = 0.5f
private const val FEATHER_AT = 0.75f
private const val MIN_GAP_CATS = 0.9f
private const val FLOOR_SNAP = 2f
private const val NANOS_PER_SECOND = 1_000_000_000f
private const val ROAM_BLACK_SLEEP_FROM = 1
private const val ROAM_BLACK_SLEEP_UNTIL = 5
private val ROAM_BLACK_SLEEP_HOURS = ROAM_BLACK_SLEEP_FROM..ROAM_BLACK_SLEEP_UNTIL
