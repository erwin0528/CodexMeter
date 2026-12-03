package com.kmnexus.codexmeter.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 貓的位置與走路。位置用 Animatable，只在畫布繪製時讀取，不會讓整個首頁重組。
 * 只有「可以走」（特效全開、不是深夜、App 在前景）時才跑散步迴圈；
 * App 退到背景（不是 RESUMED）迴圈立刻停，回來再重新開始，不留任何計時器。
 */
@Stable
internal class CatWalker(private val scope: CoroutineScope) {
    private val position = Animatable(0f)
    var facingLeft by mutableStateOf(false)
        private set

    val x: Float get() = position.value

    /** 正在走去的地方（沒在走就等於現在位置）；另一隻貓排路線時要避開。 */
    var targetX: Float = 0f
        private set

    /** 現在最遠能走到哪（避免跟另一隻貓疊在一起）；舞台會在每次重組時更新。 */
    var limit: () -> Float = { Float.MAX_VALUE }

    /** 現在是不是正在走路。 */
    val moving: Boolean get() = position.isRunning

    /** 被叫回碗邊（例如加菜）：小跑步回家。 */
    fun goHome() = walkTo(0f)

    fun walkTo(target: Float) {
        val bounded = minOf(target, limit()).coerceAtLeast(0f)
        scope.launch { move(bounded, CatWalkPlanner.walkMillis(position.value, bounded) / RUN_SPEEDUP) }
    }

    suspend fun move(target: Float, millis: Long) {
        if (target == position.value) return
        targetX = target
        facingLeft = target < position.value
        try {
            position.animateTo(target, tween(millis.toInt(), easing = LinearEasing))
        } catch (interrupted: CancellationException) {
            // 被別的移動（例如點碗叫回家）打斷：停在當下位置就好，不算錯誤。
            // 外層協程真的被取消時要照常往上丟，散步迴圈才會停。
            scope.coroutineContext[kotlinx.coroutines.Job]?.takeIf { !it.isActive }?.let { throw interrupted }
        } finally {
            targetX = position.value
        }
    }

    /** 不能走的時候要待的位置（平常是家＝0；最佳拍檔半夜會靠到另一隻旁邊睡）。 */
    var restX: Float = 0f

    suspend fun snapHome() {
        position.snapTo(restX)
        targetX = restX
    }

    private companion object {
        const val RUN_SPEEDUP = 2
    }
}

@Composable
internal fun rememberCatWalker(canWalk: Boolean, maxX: Float, restX: Float = 0f): CatWalker {
    val scope = rememberCoroutineScope()
    val walker = remember { CatWalker(scope) }
    walker.restX = restX.coerceIn(0f, maxX.coerceAtLeast(0f))
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = canWalk && lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && maxX > 0f
    LaunchedEffect(active, maxX, walker.restX) {
        if (!active) {
            // 不能走（深夜、特效調低）時回到碗邊坐好；只是退到背景就停在原地
            if (!canWalk) walker.snapHome()
            return@LaunchedEffect
        }
        val random = Random.Default
        while (true) {
            val step = CatWalkPlanner.next(random, walker.x, minOf(maxX, walker.limit()))
            delay(step.idleMillis)
            // 發呆的這段時間另一隻貓可能走過來了：出發前再確認一次不會撞上
            walker.move(minOf(step.targetX, walker.limit()).coerceAtLeast(0f), step.walkMillis)
        }
    }
    return walker
}

/** 舞台上各種手勢要做的事；哪隻貓被碰到，由 hitTest 決定後傳進來。 */
@Suppress("LongParameterList") // 純粹是一包手勢回呼，每個手勢一個欄位最好對照
internal class StageHandlers(
    val onPet: (StageCat) -> Unit,
    val onFeed: () -> Unit,
    val onPurr: (StageCat) -> Unit,
    val onSwitchSnack: () -> Unit,
    val onCallTo: (Float) -> Unit,
    val onPeek: () -> Unit,
    val chinOf: (StageCat) -> MascotInteraction,
    val onChinRelease: (StageCat) -> Unit,
)

/**
 * 舞台手勢：
 * 點貓＝摸頭、雙擊貓＝加菜、長按貓＝呼嚕、點碗＝加菜、長按碗＝換點心、
 * 點空地＝叫橘貓走過去、點右邊探頭的耳朵＝收編黑貓、左右滑＝嚕下巴（從哪隻貓身上開始滑就嚕哪隻）。
 */
internal fun Modifier.catStageGestures(
    key: Any,
    hitTest: PointerInputScope.(Float) -> StageTarget,
    handlers: StageHandlers,
): Modifier = this
    .pointerInput(key) {
        detectTapGestures(
            onTap = { offset ->
                when (val target = hitTest(offset.x)) {
                    StageTarget.Cat -> handlers.onPet(StageCat.Ginger)
                    StageTarget.BlackCat -> handlers.onPet(StageCat.Black)
                    StageTarget.Bowl -> handlers.onFeed()
                    StageTarget.Peek -> handlers.onPeek()
                    is StageTarget.Floor -> handlers.onCallTo(target.unitX)
                }
            },
            onDoubleTap = { offset ->
                val target = hitTest(offset.x)
                if (target == StageTarget.Cat || target == StageTarget.BlackCat) handlers.onFeed()
            },
            onLongPress = { offset ->
                when (hitTest(offset.x)) {
                    StageTarget.Cat -> handlers.onPurr(StageCat.Ginger)
                    StageTarget.BlackCat -> handlers.onPurr(StageCat.Black)
                    StageTarget.Bowl -> handlers.onSwitchSnack()
                    else -> Unit
                }
            },
        )
    }
    .pointerInput(key) {
        var dragged = StageCat.Ginger
        detectHorizontalDragGestures(
            onDragStart = { offset ->
                dragged = if (hitTest(offset.x) == StageTarget.BlackCat) StageCat.Black else StageCat.Ginger
            },
            onDragEnd = { handlers.onChinRelease(dragged) },
            onDragCancel = { handlers.onChinRelease(dragged) },
        ) { change, dragAmount ->
            change.consume()
            handlers.chinOf(dragged).chinDrag(dragAmount / size.width * CHIN_DRAG_SENSITIVITY)
        }
    }

// 舞台比原本的貓圖寬很多，靈敏度放大才會跟原本手感差不多
private const val CHIN_DRAG_SENSITIVITY = 8f
