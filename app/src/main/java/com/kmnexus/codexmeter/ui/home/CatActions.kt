package com.kmnexus.codexmeter.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.CatMemoryStore
import com.kmnexus.codexmeter.domain.cat.CatShop
import com.kmnexus.codexmeter.domain.cat.CatName
import com.kmnexus.codexmeter.domain.cat.CatSnack
import com.kmnexus.codexmeter.domain.cat.groomed
import com.kmnexus.codexmeter.domain.cat.sharedMealIfTogether
import com.kmnexus.codexmeter.domain.cat.playedWithBlackAt
import java.time.LocalDateTime
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 陽台上的貓：橘貓一定在；黑貓收編了、而且沒出去散步才在。
 * blackResident 一直都建立著，收編當下就能馬上自我介紹，不用等畫面重組。
 */
internal class CatFamilyInteractions(
    val ginger: MascotInteraction,
    val blackResident: MascotInteraction,
    blackHome: Boolean,
) {
    val black: MascotInteraction? = blackResident.takeIf { blackHome }

    fun of(cat: StageCat): MascotInteraction = if (cat == StageCat.Black) black ?: ginger else ginger

    /** 最後開口的那隻（台詞列顯示牠的話）；都沒在講話就是 null。 */
    val speaking: Pair<StageCat, MascotInteraction>?
        get() = listOfNotNull(StageCat.Ginger to ginger, black?.let { StageCat.Black to it })
            .filter { it.second.line != null }
            .maxByOrNull { it.second.serial }
}

/** 舞台上會改到記憶的互動：餵食、摸頭、呼嚕、換點心、收編黑貓。 */
@Suppress("LongParameterList") // 一包互動回呼，每種互動一個欄位最好對照
internal class CatActions(
    val snack: CatSnack,
    val feed: () -> Unit,
    val pet: (StageCat) -> Unit,
    val purr: (StageCat) -> Unit,
    val switchSnack: () -> Unit,
    val adopt: (String) -> Unit,
    /** 兩隻貓自己互蹭了一次（記進養成進度）。 */
    val groomed: () -> Unit,
)

// 每個動作都只有幾行，攤開放在一起比拆成很多小函式好對照
@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
internal fun rememberCatActions(
    family: CatFamilyInteractions,
    store: CatMemoryStore,
    memory: CatMemory,
    state: HomeMascotState,
    scope: CoroutineScope,
): CatActions {
    // 最近幾次餵食的時間，用來判斷「1 分鐘內連餵 3 次就吃到打嗝」
    val feedTimes = remember { mutableStateListOf<Long>() }
    // 連續摸同一隻幾下：摸到 3 下，另一隻會吃醋
    val petStreak = remember { mutableStateListOf<StageCat>() }
    val current by rememberUpdatedState(memory)
    val mood by rememberUpdatedState(state.mood)
    val currentFamily by rememberUpdatedState(family)
    return CatActions(
        snack = memory.snack,
        feed = {
            val now = System.currentTimeMillis()
            feedTimes += now
            while (feedTimes.size > FEED_HISTORY) feedTimes.removeAt(0)
            val line = CatDialogue.feedLine(current.snack, CatDialogue.isFull(feedTimes, now))
            currentFamily.ginger.treat { line.line }
            // 兩隻貓搶碗：黑貓晚一拍跑到碗邊、往碗擠一下，順便評論點心
            currentFamily.black?.let { black ->
                scope.launch {
                    delay(DUET_GAP_MILLIS)
                    black.squeeze(BlackCatLines.feedLine(current.snack))
                }
            }
            // 第 5 次餵、還沒教過：提示一次「長按碗可以換點心」
            val teachSnack = !current.progress.snackHintShown && current.totalFeedCount + 1 >= SNACK_HINT_AT_FEEDS
            if (teachSnack) {
                scope.launch {
                    // 黑貓在的話牠先評論點心，提示排在牠後面
                    delay(if (currentFamily.black != null) DUET_GAP_MILLIS * 2 else DUET_GAP_MILLIS)
                    currentFamily.ginger.say(HomeMascotReaction.Talk, HomeMascotLine(R.string.home_cat_snack_hint))
                }
            }
            scope.launch {
                store.update { memory ->
                    // 加菜順便掉一點小魚乾（陽台小舖用，每天有上限）
                    val paid = CatShop.earn(memory.fed(), CatShop.FEED_REWARD, java.time.LocalDate.now())
                    paid.sharedMealIfTogether().spoke(line.id).let {
                        if (teachSnack) it.copy(progress = it.progress.copy(snackHintShown = true)) else it
                    }
                }
            }
        },
        pet = { cat ->
            val interaction = currentFamily.of(cat)
            interaction.pet { count ->
                if (cat == StageCat.Black) BlackCatLines.petLine(count) else HomeMascotChatter.petLine(mood, count)
            }
            if (petStreak.lastOrNull() != cat) petStreak.clear()
            petStreak += cat
            val other = if (cat == StageCat.Ginger) currentFamily.black else currentFamily.ginger
            if (petStreak.size == JEALOUS_AFTER_PETS && other != null) {
                val jealous = if (cat == StageCat.Ginger) StageCat.Black else StageCat.Ginger
                scope.launch {
                    delay(DUET_GAP_MILLIS)
                    other.say(HomeMascotReaction.Talk, BlackCatLines.jealousLine(jealous))
                }
            }
            scope.launch {
                store.update {
                    CatShop.earn(it.petted(), CatShop.PET_REWARD, java.time.LocalDate.now()).nightPlayIf(cat)
                }
            }
        },
        purr = { cat ->
            val line = if (cat == StageCat.Black) BlackCatLines.purrLine else HomeMascotLine(R.string.home_mascot_purr)
            currentFamily.of(cat).purr(line)
            if (cat == StageCat.Black) scope.launch { store.update { it.nightPlayIf(cat) } }
        },
        switchSnack = {
            val next = current.snack.next()
            val name = HomeMascotLine(CatDialogue.snackNameRes(next))
            currentFamily.ginger.say(
                HomeMascotReaction.Talk,
                HomeMascotLine(R.string.home_cat_snack_switched, listOf(name)),
            )
            scope.launch { store.update { it.switchedSnack() } }
        },
        adopt = { name ->
            scope.launch {
                store.update { it.adoptedBlack(name) }
                // 新家第一句：自我介紹
                val hello = BlackCatLines.helloLine(CatName.sanitize(name).ifBlank { null } ?: current.blackNameArg())
                currentFamily.blackResident.say(HomeMascotReaction.Talk, hello)
            }
        },
        groomed = { scope.launch { store.update { it.groomed() } } },
    )
}

/** 深夜（23～5 點）跟黑貓玩，算進「夜班小月亮」紀念品。 */
private fun CatMemory.nightPlayIf(cat: StageCat): CatMemory =
    if (cat == StageCat.Black) playedWithBlackAt(LocalDateTime.now()) else this

/**
 * 兩隻貓的默契：走到挨在一起、又都沒在講話時，偶爾互蹭一下（橘貓先、黑貓回嘴），
 * 偶爾橘貓會說「借過一下」。只在兩隻都醒著、特效全開、App 在前景時才跑。
 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun CatPairBehavior(
    family: CatFamilyInteractions,
    walkers: Pair<CatWalker, CatWalker>,
    blackScreenX: () -> Float,
    enabled: Boolean,
    onGroomed: () -> Unit,
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = enabled && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val currentFamily by rememberUpdatedState(family)
    val currentGroomed by rememberUpdatedState(onGroomed)
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        val random = Random.Default
        val (ginger, black) = walkers
        while (true) {
            delay(random.nextLong(MIN_PAIR_CHECK_MILLIS, MAX_PAIR_CHECK_MILLIS))
            val cats = currentFamily
            val blackCat = cats.black
            val idle = !ginger.moving && !black.moving && cats.speaking == null
            val together = idle && CatSpacing.closeEnough(ginger.x, blackScreenX())
            val roll = random.nextFloat()
            when {
                blackCat == null || !together -> Unit
                roll < GROOM_CHANCE -> {
                    cats.ginger.groom(HomeMascotLine(R.string.home_cat_groom_1))
                    delay(DUET_GAP_MILLIS)
                    blackCat.groom(HomeMascotLine(R.string.home_cat_groom_2))
                    currentGroomed()
                }
                roll < GROOM_CHANCE + BUMP_CHANCE ->
                    cats.ginger.say(HomeMascotReaction.Talk, HomeMascotLine(R.string.home_cat_bump_avoid))
            }
        }
    }
}

/**
 * 貓自己碎念：沒人理牠們的時候，每 25～40 秒輕輕講一句，最近講過的 8 句內不重複。
 * 黑貓在的話，有時換黑貓講、有時兩隻一搭一唱；黑貓也會提醒「另一碗快浪費」。
 * 只在 App 前景時才計時，退到背景就停，不額外耗電。
 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun CatIdleChatter(
    family: CatFamilyInteractions,
    store: CatMemoryStore,
    mood: HomeMascotMood,
    watch: MascotWatch?,
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val currentMood by rememberUpdatedState(mood)
    val currentWatch by rememberUpdatedState(watch)
    val currentFamily by rememberUpdatedState(family)
    LaunchedEffect(active, store) {
        if (!active) return@LaunchedEffect
        val random = Random.Default
        while (true) {
            delay(random.nextLong(MIN_CHATTER_MILLIS, MAX_CHATTER_MILLIS))
            val cats = currentFamily
            if (cats.speaking != null) continue
            var plan: ChatterPlan? = null
            store.update { memory ->
                val picked = BlackCatLines.plan(
                    memory = memory,
                    mood = currentMood,
                    now = LocalDateTime.now(),
                    watch = currentWatch,
                    blackName = memory.blackNameArg(),
                    random = random,
                )
                plan = picked
                memory.spoke(
                    when (picked) {
                        is ChatterPlan.Solo -> picked.line.id
                        is ChatterPlan.Duet -> picked.id
                    },
                )
            }
            when (val picked = plan) {
                is ChatterPlan.Solo -> cats.of(picked.cat).say(HomeMascotReaction.Talk, picked.line.line)
                is ChatterPlan.Duet -> {
                    cats.ginger.say(HomeMascotReaction.Talk, picked.first)
                    delay(DUET_GAP_MILLIS)
                    cats.black?.say(HomeMascotReaction.Talk, picked.second)
                }
                null -> Unit
            }
        }
    }
}

private const val FEED_HISTORY = 5
private const val SNACK_HINT_AT_FEEDS = 5
private const val MIN_PAIR_CHECK_MILLIS = 6_000L
private const val MAX_PAIR_CHECK_MILLIS = 10_000L
private const val GROOM_CHANCE = 0.15f
private const val BUMP_CHANCE = 0.1f
private const val JEALOUS_AFTER_PETS = 3
internal const val DUET_GAP_MILLIS = 2_000L
private const val MIN_CHATTER_MILLIS = 25_000L
private const val MAX_CHATTER_MILLIS = 40_000L
