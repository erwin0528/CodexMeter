package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.domain.cat.CatActivity
import com.kmnexus.codexmeter.domain.cat.CatGoal
import com.kmnexus.codexmeter.domain.cat.PairMove
import com.kmnexus.codexmeter.domain.cat.PairPlay
import com.kmnexus.codexmeter.domain.cat.Perch
import com.kmnexus.codexmeter.domain.cat.PerchCat
import com.kmnexus.codexmeter.domain.cat.PerchRoam
import com.kmnexus.codexmeter.domain.cat.PerchWorld
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 貓頭上冒出來的小符號：不用字，一看就懂牠現在的心情。 */
internal enum class Emote(val glyph: String) {
    HEART("♥"),
    BANG("!"),
    NOTE("♪"),
    ZZZ("z"),
    QUESTION("?"),
    SPARKLE("✦"),
}

/** 兩隻貓各自頭上現在冒什麼（null＝沒有）。一個符號冒 1.8 秒就消失。 */
internal class CatEmotes {
    var ginger by mutableStateOf<Emote?>(null)
    var black by mutableStateOf<Emote?>(null)
    private var gingerSerial = 0
    private var blackSerial = 0

    suspend fun show(cat: StageCat, emote: Emote) {
        if (cat == StageCat.Ginger) {
            val serial = ++gingerSerial
            ginger = emote
            delay(EMOTE_MILLIS)
            if (serial == gingerSerial) ginger = null
        } else {
            val serial = ++blackSerial
            black = emote
            delay(EMOTE_MILLIS)
            if (serial == blackSerial) black = null
        }
    }
}

/** 兩隻同時冒（例如一起冒愛心）。 */
private suspend fun CatEmotes.both(ginger: Emote, black: Emote) = kotlinx.coroutines.coroutineScope {
    launch { show(StageCat.Ginger, ginger) }
    launch { show(StageCat.Black, black) }
}

/** 貓頭上的小泡泡。位置只在排版階段讀，貓跑來跑去不會讓畫面重組。 */
@Suppress("FunctionNaming") // Compose 元件
@Composable
internal fun BoxScope.EmoteBubble(emote: Emote?, state: MutableState<PerchCat>) {
    if (emote == null) return
    val density = LocalDensity.current
    val colors = CodexMeterTheme.colors
    Text(
        text = emote.glyph,
        style = TextStyle(fontSize = with(density) { 13.dp.toSp() }, fontWeight = FontWeight.Bold),
        color = if (emote == Emote.HEART) colors.danger else colors.accent,
        modifier = Modifier
            // 跟貓一樣用圖層位移：泡泡跟著貓跑時不會讓整個首頁每幀重畫
            .graphicsLayer {
                val s = state.value
                val x = s.x + CAT_W.value * BUBBLE_X
                val y = s.y - CAT_H.value - BUBBLE_LIFT
                translationX = (x * density.density).roundToInt().toFloat()
                translationY = (y * density.density).roundToInt().toFloat()
            }
            .background(colors.surface.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/** 小遊戲總指揮需要的東西：兩隻貓、平台、碗在哪、目前的感情與睏不睏。 */
internal class HomeCats(
    val ginger: MutableState<PerchCat>,
    val black: MutableState<PerchCat>?,
    val emotes: CatEmotes,
    val perches: () -> List<Perch>,
    val world: () -> PerchWorld,
    /** 碗的中心 x（這一層的 dp）；碗還沒排好版就是 null。 */
    val bowlCenterX: () -> Float?,
)

/**
 * 首頁小遊戲總指揮：
 * - 加菜：兩隻跳回陽台，走到碗邊低頭吃（最佳拍檔一起吃，不然一隻先吃、另一隻坐旁邊等）。
 * - 換點心：有一隻會過去聞聞看。
 * - 碗空了：偶爾有一隻過去坐著盯碗。
 * - 平常每 25～45 秒，兩隻醒著就玩一個雙貓互動（能玩哪些看感情）。
 */
// Compose 元件（只放副作用）；每種情境一段，拆開反而難對照
@Suppress("FunctionNaming", "LongMethod", "CyclomaticComplexMethod")
@Composable
internal fun HomeCatDirector(cats: HomeCats, hub: HomeCatHub, active: Boolean) {
    val current by rememberUpdatedState(cats)
    LaunchedEffect(hub.feedSerial) {
        if (hub.feedSerial == 0) return@LaunchedEffect
        current.dinnerTime(hub, this)
    }
    LaunchedEffect(hub.snackSerial) {
        if (hub.snackSerial == 0) return@LaunchedEffect
        val c = current
        val bowl = c.bowlCenterX() ?: return@LaunchedEffect
        val sniffer = c.awakeCats(hub).randomOrNull() ?: return@LaunchedEffect
        sniffer.first.callToBalcony(
            c,
            CatGoal(bowl - CAT_W.value * EAT_LEFT, CatActivity.Stand, SNIFF_SECONDS, faceX = bowl + 1f),
        )
        delay(ARRIVE_GRACE)
        c.emotes.show(sniffer.second, Emote.BANG)
    }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        val random = Random.Default
        var last: PairMove? = null
        while (true) {
            delay(random.nextLong(PAIR_MIN_MS, PAIR_MAX_MS))
            val c = current
            val awake = c.awakeCats(hub)
            when {
                // 碗快空了：有一隻過去坐著盯碗（討飯）
                hub.bowlFill < HUNGRY_FILL && awake.isNotEmpty() && random.nextFloat() < BEG_CHANCE -> {
                    val bowl = c.bowlCenterX() ?: continue
                    val (beggar, who) = awake[random.nextInt(awake.size)]
                    beggar.callToBalcony(
                        c,
                        CatGoal(bowl - CAT_W.value * EAT_LEFT, CatActivity.Sit, BEG_SECONDS, faceX = bowl + 1f),
                    )
                    delay(ARRIVE_GRACE)
                    c.emotes.show(who, Emote.QUESTION)
                }
                awake.size == 2 -> {
                    val move = PairPlay.pick(hub.bond, random, last)
                    last = move
                    launch { c.playPair(move, random) }
                }
            }
        }
    }
}

private fun HomeCats.awakeCats(hub: HomeCatHub): List<Pair<MutableState<PerchCat>, StageCat>> = listOfNotNull(
    (ginger to StageCat.Ginger).takeIf { !hub.gingerSleepy && ginger.value.perchId != null },
    black?.takeIf { !hub.blackSleepy && it.value.perchId != null }?.let { it to StageCat.Black },
)

private fun MutableState<PerchCat>.callToBalcony(cats: HomeCats, goal: CatGoal) {
    val balcony = cats.perches().firstOrNull { it.id == BALCONY_PERCH } ?: return
    value = PerchRoam.callTo(value, balcony, cats.world(), goal)
}

/** 加菜：吃飯時間。 */
private suspend fun HomeCats.dinnerTime(hub: HomeCatHub, scope: kotlinx.coroutines.CoroutineScope) {
    val bowl = bowlCenterX() ?: return
    val leftSpot = bowl - CAT_W.value * EAT_LEFT
    val rightSpot = bowl - CAT_W.value * EAT_RIGHT
    if (!hub.gingerSleepy) ginger.callToBalcony(
        this,
        CatGoal(leftSpot, CatActivity.Eat, EAT_SECONDS, faceX = bowl + 1f),
    )
    val blackCat = black?.takeIf { !hub.blackSleepy }
    if (blackCat != null) {
        if (PairPlay.sharesBowl(hub.bond)) {
            blackCat.callToBalcony(this, CatGoal(rightSpot, CatActivity.Eat, EAT_SECONDS, faceX = bowl - 1f))
        } else {
            // 還不夠熟：黑貓坐在旁邊等，橘貓吃完才換牠
            blackCat.callToBalcony(
                this,
                CatGoal(rightSpot + CAT_W.value * WAIT_GAP, CatActivity.Sit, EAT_SECONDS, faceX = bowl),
            )
            scope.launch {
                delay(TURN_MILLIS)
                blackCat.value = PerchRoam.meet(
                    blackCat.value,
                    CatGoal(rightSpot, CatActivity.Eat, EAT_SECONDS, faceX = bowl - 1f),
                )
            }
        }
    }
    delay(ARRIVE_GRACE * 2)
    emotes.show(StageCat.Ginger, Emote.NOTE)
}

/** 演一齣雙貓互動。兩隻不在同一個平台時，黑貓先跳過去找橘貓。 */
@Suppress("CyclomaticComplexMethod", "LongMethod") // 一個互動一段劇本
private suspend fun HomeCats.playPair(move: PairMove, random: Random) {
    val b = black ?: return
    val a = ginger
    val perch = perches().firstOrNull { it.id == a.value.perchId } ?: return
    val w = world().catWidth
    fun beside(gap: Float) = PairPlay.besideX(a.value.x, perch, w, gap)
    fun bring(goal: CatGoal) {
        b.value = if (b.value.perchId == perch.id) PerchRoam.meet(b.value, goal) else PerchRoam.callTo(
            b.value,
            perch,
            world(),
            goal,
        )
    }
    fun hold(state: MutableState<PerchCat>, activity: CatActivity, seconds: Float, faceX: Float?) {
        state.value = PerchRoam.meet(state.value, CatGoal(state.value.x, activity, seconds, faceX))
    }
    when (move) {
        PairMove.SIT_TOGETHER -> {
            val x = beside(SIT_GAP)
            bring(CatGoal(x, CatActivity.Sit, LONG_SECONDS, faceX = x + if (a.value.facingRight) 1f else -1f))
            hold(a, CatActivity.Sit, LONG_SECONDS, null)
            delay(ARRIVE_GRACE * 2)
            emotes.show(StageCat.Black, Emote.NOTE)
        }
        PairMove.NOSE_BOOP -> {
            val x = beside(BOOP_GAP)
            bring(CatGoal(x, CatActivity.Stand, SHORT_SECONDS, faceX = a.value.x))
            hold(a, CatActivity.Stand, SHORT_SECONDS, x)
            delay(ARRIVE_GRACE * 2)
            emotes.both(Emote.BANG, Emote.HEART)
        }
        PairMove.CHASE -> {
            // 黑貓逃到平台另一頭，橘貓追過去
            val far = if (b.value.x > (perch.left + perch.right) / 2f) perch.left else perch.right - w
            bring(CatGoal(far, CatActivity.Stand, SHORT_SECONDS, faceX = a.value.x))
            emotes.show(StageCat.Black, Emote.BANG)
            a.value = PerchRoam.meet(
                a.value,
                CatGoal(PairPlay.besideX(far, perch, w), CatActivity.Crouch, CROUCH_SECONDS, faceX = far),
            )
            emotes.show(StageCat.Ginger, Emote.NOTE)
        }
        PairMove.POUNCE_PLAY -> {
            val x = beside(POUNCE_GAP)
            bring(CatGoal(x, CatActivity.Stand, SHORT_SECONDS, faceX = a.value.x))
            hold(a, CatActivity.Stand, SHORT_SECONDS, x)
            delay(ARRIVE_GRACE * 2)
            a.value = PerchRoam.pounce(a.value, b.value.x)
            delay(POUNCE_REACT)
            b.value = PerchRoam.hop(b.value)
            emotes.show(StageCat.Black, Emote.BANG)
        }
        PairMove.GROOM_OTHER -> {
            val x = beside(GROOM_GAP)
            bring(CatGoal(x, CatActivity.Groom, LONG_SECONDS, faceX = a.value.x))
            hold(a, CatActivity.Loaf, LONG_SECONDS, x)
            delay(ARRIVE_GRACE * 2)
            emotes.show(StageCat.Ginger, Emote.HEART)
        }
        PairMove.NUZZLE -> {
            val x = beside(NUZZLE_GAP)
            bring(CatGoal(x, CatActivity.Loaf, LONG_SECONDS, faceX = a.value.x))
            hold(a, CatActivity.Loaf, LONG_SECONDS, x)
            delay(ARRIVE_GRACE * 2)
            emotes.both(Emote.HEART, Emote.HEART)
        }
        PairMove.CUDDLE_NAP -> {
            val x = beside(NUZZLE_GAP)
            val sameWay = x + if (a.value.facingRight) 1f else -1f
            bring(CatGoal(x, CatActivity.Lie, NAP_SECONDS, faceX = sameWay))
            hold(a, CatActivity.Lie, NAP_SECONDS, null)
            delay(ARRIVE_GRACE * 2)
            emotes.both(Emote.ZZZ, Emote.ZZZ)
        }
    }
    if (abs(random.nextFloat()) < SPARKLE_CHANCE) emotes.show(StageCat.Ginger, Emote.SPARKLE)
}

private const val EMOTE_MILLIS = 1_800L
private const val BUBBLE_X = 0.55f
private const val BUBBLE_LIFT = 16f
private const val EAT_LEFT = 0.95f
private const val EAT_RIGHT = 0.05f
private const val WAIT_GAP = 0.9f
private const val EAT_SECONDS = 4f
private const val TURN_MILLIS = 6_500L
private const val SNIFF_SECONDS = 2.5f
private const val BEG_SECONDS = 6f
private const val HUNGRY_FILL = 0.15f
private const val BEG_CHANCE = 0.35f
private const val ARRIVE_GRACE = 1_200L
private const val PAIR_MIN_MS = 25_000L
private const val PAIR_MAX_MS = 45_000L
private const val SIT_GAP = 1.0f
private const val BOOP_GAP = 0.75f
private const val POUNCE_GAP = 1.6f
private const val GROOM_GAP = 0.8f
private const val NUZZLE_GAP = 0.7f
private const val SHORT_SECONDS = 2.5f
private const val LONG_SECONDS = 6f
private const val NAP_SECONDS = 12f
private const val CROUCH_SECONDS = 0.5f
private const val POUNCE_REACT = 350L
private const val SPARKLE_CHANCE = 0.2f
