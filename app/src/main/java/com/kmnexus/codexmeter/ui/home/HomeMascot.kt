package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import com.kmnexus.codexmeter.domain.cat.CatShop
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.CatBond
import com.kmnexus.codexmeter.domain.cat.Season
import com.kmnexus.codexmeter.domain.cat.bond
import com.kmnexus.codexmeter.domain.cat.visitedAt
import com.kmnexus.codexmeter.domain.cat.CatSnack
import kotlin.math.sin
import kotlin.math.abs
import com.kmnexus.codexmeter.domain.theme.CatEffectsLevel
import com.kmnexus.codexmeter.domain.theme.CatStyle
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.ui.components.LiquidGlassSurfaceRole
import com.kmnexus.codexmeter.ui.components.QmLiquidGlassSurface
import com.kmnexus.codexmeter.ui.motion.rememberCodexMeterAnimatorsEnabled
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import com.kmnexus.codexmeter.widget.overview.QuotaPace
import com.kmnexus.codexmeter.widget.overview.QuotaPaceCalculator
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

/**
 * 額度貓：額度＝碗裡的飼料，目標是重置前吃光光。
 * 心情直接沿用小工具的用量節奏（QuotaPaceCalculator），兩邊才不會一個說快去用、一個說剛好。
 */
enum class HomeMascotMood(
    @get:StringRes val lineResId: Int,
    /** 碗裡飼料的高度（0～1），純畫面用。 */
    val bowlFill: Float,
) {
    Hungry(R.string.home_mascot_hungry, 0.95f),
    Relaxed(R.string.home_mascot_relaxed, 0.55f),
    Stuffed(R.string.home_mascot_stuffed, 0.2f),
    AteAll(R.string.home_mascot_ate_all, 0f),
    Locked(R.string.home_mascot_locked, 0.6f),
    Waiting(R.string.home_mascot_waiting, 0.4f),

    /** 有數字但太舊了：不拿舊數字判斷餓不餓，只請你更新。 */
    Outdated(R.string.home_mascot_outdated, OUTDATED_BOWL_FILL),
}

private const val OUTDATED_BOWL_FILL = 0.4f

data class HomeMascotState(
    val mood: HomeMascotMood,
    val refillAt: Instant? = null,
    /** 點碗時要報的數字：主要視窗剩幾 %、什麼時候重置。 */
    val remainingPercent: Int? = null,
    val resetAt: Instant? = null,
)

object HomeMascotMoodResolver {
    /** stale 用畫面上「幾小時前更新」的同一個判斷；要重新登入比資料舊更優先。 */
    fun resolve(
        status: HomeContentStatus,
        stale: Boolean,
        cards: List<HomeQuotaCardUi>,
        now: Instant,
    ): HomeMascotState {
        val outdated = stale && status != HomeContentStatus.AuthRequired
        return resolve(if (outdated) HomeContentStatus.Expired else status, cards, now)
    }

    fun resolve(status: HomeContentStatus, cards: List<HomeQuotaCardUi>, now: Instant): HomeMascotState {
        if (status == HomeContentStatus.AuthRequired) return HomeMascotState(HomeMascotMood.Locked)
        if (status == HomeContentStatus.Expired) return HomeMascotState(HomeMascotMood.Outdated)
        val percentCards = cards.filter { it.percent != null }
        val card = percentCards.firstOrNull { it.isPrimary } ?: percentCards.firstOrNull()
            ?: return HomeMascotState(HomeMascotMood.Waiting)
        val remaining = card.percent ?: return HomeMascotState(HomeMascotMood.Waiting)
        if (remaining <= 0 || card.status == HomeQuotaStatus.Exhausted) {
            return HomeMascotState(
                HomeMascotMood.AteAll,
                refillAt = card.resetAt,
                remainingPercent = 0,
                resetAt = card.resetAt,
            )
        }
        val timeLeft = card.timeLeftFraction(now)
            // 沒重置時間又是滿的＝還沒開始計時（Gemini 沒用之前就這樣），碗是滿的
            ?: return HomeMascotState(
                if (remaining >= 100) HomeMascotMood.Hungry else HomeMascotMood.Waiting,
                remainingPercent = remaining,
            )
        val mood = when (QuotaPaceCalculator.pace(remaining, timeLeft)) {
            QuotaPace.UnderUsing -> HomeMascotMood.Hungry
            QuotaPace.OverUsing -> HomeMascotMood.Stuffed
            QuotaPace.Depleted -> HomeMascotMood.AteAll
            QuotaPace.OnTrack, QuotaPace.Unknown -> HomeMascotMood.Relaxed
        }
        return HomeMascotState(
            mood,
            refillAt = card.resetAt.takeIf { mood == HomeMascotMood.AteAll },
            remainingPercent = remaining,
            resetAt = card.resetAt,
        )
    }

    private fun HomeQuotaCardUi.timeLeftFraction(now: Instant): Float? {
        val reset = resetAt ?: return null
        val windowSeconds = limitWindowSeconds?.takeIf { it > 0 } ?: return null
        return (Duration.between(now, reset).seconds.toFloat() / windowSeconds).coerceIn(0f, 1f)
    }
}

/**
 * 額度貓卡片。bowl 是「現在看的是哪個帳號的碗」，用來偵測切帳號與刷新前後的變化；
 * now 由外面傳入方便測試，預設用手機目前時間判斷時段。
 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
internal fun HomeMascotCard(
    state: HomeMascotState,
    modifier: Modifier = Modifier,
    bowl: MascotBowlSnapshot? = null,
    now: LocalDateTime = LocalDateTime.now(),
    watch: MascotWatch? = null,
    /** 資料超過 2 小時沒更新、或被限流：開場會先講這件事。 */
    stale: Boolean = false,
    rateLimited: Boolean = false,
) {
    val level = LocalCatEffects.current.respecting(rememberCodexMeterAnimatorsEnabled())
    if (level == CatEffectsLevel.HIDDEN) return
    val ginger = rememberMascotInteraction(effectsAllowAnimation = level.interactionAnimations)
    val blackResident = rememberMascotInteraction(effectsAllowAnimation = level.interactionAnimations)
    val memoryStore = LocalCatMemoryStore.current
    val memory by memoryStore.memory.collectAsState(initial = CatMemory())
    val family = CatFamilyInteractions(ginger, blackResident, blackHome = memory.blackHome)
    val scope = rememberCoroutineScope()
    // 今天第一次看到貓：記一天（同一天開很多次只算一次）
    LaunchedEffect(memoryStore) { memoryStore.update { it.visitedAt(now) } }
    CatIdleChatter(family, memoryStore, state.mood, watch)
    val moodLine = if (state.mood == HomeMascotMood.AteAll && state.refillAt != null) {
        stringResource(R.string.home_mascot_ate_all_refill, formattedInstant(state.refillAt))
    } else {
        stringResource(state.mood.lineResId)
    }
    val bowlLine = HomeMascotChatter.bowlLine(state, state.resetAt?.let { formattedInstant(it) })
    MascotAutoTalk(family, memoryStore, bowl, CatOpeningContext(java.time.Instant.now(), now, stale, rateLimited))
    val speaking = family.speaking
    val line = speaking?.second?.line?.let { reactionText(it) } ?: moodLine
    val speakerDot = speakerDotColor(family, speaking?.first, CodexMeterTheme.colors.isDark)
    val actions = rememberCatActions(family, memoryStore, memory, state, scope)
    // 麻糬圓貓模式：貓不待在陽台，跑到外面整個首頁去；陽台只留碗和台詞列，透過聯絡簿把嘴巴和動作借出去
    val lateNight = HomeMascotChatter.isLateNight(now)
    val hub = rememberHubSync(HubSnapshot(family, actions, level, lateNight, now, memory.bond, state.mood.bowlFill))
    var adopting by rememberSaveable { mutableStateOf(false) }
    QmLiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        role = LiquidGlassSurfaceRole.Card,
        cornerRadius = 28.dp,
        contentPadding = PaddingValues(horizontal = CodexMeterSpacing.lg, vertical = CodexMeterSpacing.sm),
    ) {
        // 整張卡片高度固定：台詞列、舞台、提示列都鎖高度，台詞長短不會把下面的額度卡推來推去
        Column(modifier = Modifier.fillMaxWidth()) {
            MascotLineRow(line = line, dot = speakerDot) { scope.reportBowls(family, bowlLine, watch) }
            CatStage(
                state = state,
                family = family,
                memory = memory,
                stage = CatStageMode(level = level, sleepy = lateNight, now = now, catsAway = hub != null),
                line = line,
                actions = actions,
                onPeek = { adopting = true },
                onFed = { hub?.let { it.feedSerial += 1 } },
            )
        }
    }
    if (adopting) {
        AdoptBlackCatDialog(
            onAdopt = { name ->
                adopting = false
                actions.adopt(name)
            },
            onDismiss = { adopting = false },
        )
    }
}

/** 把 dp 大小換成 sp，系統字體放大最多只跟到 [MAX_FONT_SCALE] 倍，固定高度的列才不會被撐爆。 */
@Composable
internal fun cappedSp(sizeDp: Float): androidx.compose.ui.unit.TextUnit {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scale = density.fontScale.coerceAtMost(MAX_FONT_SCALE)
    return with(density) { (sizeDp * scale).dp.toSp() }
}

/** 兩隻貓互相讓路：各自最遠只能走到「對方現在或正要去的位置」再隔一段距離。 */
internal fun bindSpacing(ginger: CatWalker, black: CatWalker, blackHome: Boolean, maxX: Float) {
    ginger.limit = {
        if (blackHome) {
            CatSpacing.gingerLimit(maxX, maxX - black.x, maxX - black.targetX)
        } else {
            maxX
        }
    }
    black.limit = { CatSpacing.blackLimit(maxX, ginger.x, ginger.targetX) }
}

/** 半夜點睡著的黑貓：迷糊地報一下眼前這碗剩多少，再趴回去睡。不知道剩多少就不講（回 false）。 */
private fun MascotInteraction.reportGroggily(remaining: Int?): Boolean {
    remaining ?: return false
    say(HomeMascotReaction.Talk, HomeMascotLine(R.string.home_cat_midnight_groggy, listOf(remaining)))
    return true
}

/** 點台詞報碗況：橘貓報眼前這碗，黑貓在的話接著報「另一碗」。 */
private fun CoroutineScope.reportBowls(family: CatFamilyInteractions, bowlLine: HomeMascotLine, watch: MascotWatch?) {
    family.ginger.say(HomeMascotReaction.Bowl, bowlLine)
    val black = family.black ?: return
    if (watch == null) return
    launch {
        delay(DUET_GAP_MILLIS)
        black.say(HomeMascotReaction.Talk, BlackCatLines.watchLine(watch).line)
    }
}

/** 兩隻貓都在時，台詞前面加小圓點標出是誰在講；只有橘貓時不加。 */
private fun speakerDotColor(family: CatFamilyInteractions, speaker: StageCat?, dark: Boolean): Color? = when {
    family.black == null -> null
    speaker == StageCat.Black -> CatCoat.night(dark).eye
    else -> CatCoat.Ginger.fur
}

@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun AdoptBlackCatDialog(onAdopt: (String) -> Unit, onDismiss: () -> Unit) {
    CatNameDialog(
        title = stringResource(R.string.cat_adopt_title),
        message = stringResource(R.string.cat_adopt_message),
        initialName = stringResource(R.string.home_cat_black_default_name),
        confirmLabel = stringResource(R.string.cat_adopt_confirm),
        dismissLabel = stringResource(R.string.cat_adopt_later),
        onConfirm = onAdopt,
        onDismiss = onDismiss,
    )
}

/** 舞台用的環境：特效等級、橘貓想不想睡、現在幾點（黑貓夜貓子作息用）。 */
/** catsAway：麻糬圓貓模式，貓跑到外面整個首頁去了，陽台上不畫貓、點陽台也點不到貓。 */
private class CatStageMode(
    val level: CatEffectsLevel,
    val sleepy: Boolean,
    val now: LocalDateTime,
    val catsAway: Boolean = false,
)

/** 單行台詞列：固定 28dp 高、只准一行，太長就用「…」收尾；整列可點，報碗況。 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun MascotLineRow(line: String, dot: Color?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(LINE_ROW_HEIGHT)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Canvas(modifier = Modifier.size(SPEAKER_DOT_SIZE)) { drawCircle(dot) }
            Spacer(modifier = Modifier.width(CodexMeterSpacing.xs))
        }
        // 不能用 softWrap = false：那樣文字會用無限寬排版，「…」不會出現，字直接衝出卡片邊框。
        // 字級用 dp 換算並限制放大倍率，系統字體調很大時也塞得進 28dp 這一行。
        Text(
            text = line,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = cappedSp(LINE_TEXT_DP),
                lineHeight = cappedSp(LINE_TEXT_DP * LINE_HEIGHT_RATIO),
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            ),
            color = CodexMeterTheme.colors.primary,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 貓的舞台：碗固定在左邊，橘貓從碗邊出發散步；黑貓收編後住在右邊，鏡像地往左散步。
 * 黑貓還沒收編時，右下角只探出一對耳朵，點了就跳出收編視窗。
 */
// Compose 元件慣例用大寫開頭；舞台要同時拿狀態、兩隻貓、記憶與動作（分支多是「有沒有黑貓」的判斷），拆開反而更難讀
@Suppress("FunctionNaming", "LongParameterList", "LongMethod", "CyclomaticComplexMethod")
@Composable
private fun CatStage(
    state: HomeMascotState,
    family: CatFamilyInteractions,
    memory: CatMemory,
    stage: CatStageMode,
    line: String,
    actions: CatActions,
    onPeek: () -> Unit,
    onFed: () -> Unit = {},
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(STAGE_HEIGHT)) {
        val unitDp = STAGE_HEIGHT / CANVAS_UNITS
        val stageUnits = maxWidth / unitDp
        val maxX = (stageUnits - CAT_FOOTPRINT_UNITS).coerceAtLeast(0f)
        val away = stage.catsAway
        val hub = LocalHomeCatHub.current.takeIf { away }
        val walker = rememberCatWalker(canWalk = !away && stage.level.walks && !stage.sleepy, maxX = maxX)
        val black = family.black
        // 黑貓是夜貓子，凌晨 1～6 點才睡
        val blackSleepy = stage.now.hour in BLACK_SLEEP_HOURS
        // 黑貓的散步座標是鏡像的：0 代表待在最右邊的家
        val bond = memory.bond
        // 最佳拍檔：兩隻都睡著時，黑貓靠到橘貓旁邊睡（鏡像座標，離橘貓的家剛好一個間距）
        val sleepTogether = bond.sleepsTogether && stage.sleepy && blackSleepy
        val blackWalker = rememberCatWalker(
            canWalk = !away && black != null && stage.level.walks && !blackSleepy,
            maxX = maxX,
            restX = if (sleepTogether) maxX - CatSpacing.MIN_GAP else 0f,
        )
        val blackX = { maxX - blackWalker.x }
        SideEffect { bindSpacing(walker, blackWalker, blackHome = black != null, maxX = maxX) }
        CatPairBehavior(
            family = family,
            walkers = walker to blackWalker,
            blackScreenX = blackX,
            enabled = !away && black != null && bond.allowsGrooming && stage.level.walks &&
                !stage.sleepy && !blackSleepy,
            onGroomed = actions.groomed,
        )
        val dark = CodexMeterTheme.colors.isDark
        val handlers = StageHandlers(
            onPet = { cat ->
                val groggy = if (cat == StageCat.Black && blackSleepy) black else null
                if (groggy == null || !groggy.reportGroggily(state.remainingPercent)) actions.pet(cat)
            },
            onFeed = {
                actions.feed()
                onFed()
                walker.goHome()
                // 黑貓也跑來碗的右邊一起吃
                if (black != null) blackWalker.walkTo((maxX - BLACK_AT_BOWL_UNITS).coerceIn(0f, maxX))
            },
            onPurr = actions.purr,
            onSwitchSnack = {
                actions.switchSnack()
                hub?.let { it.snackSerial += 1 }
            },
            onCallTo = { unitX -> walker.walkTo((unitX - CAT_CENTER_UNITS).coerceIn(0f, maxX)) },
            onPeek = onPeek,
            chinOf = family::of,
            onChinRelease = { cat -> family.of(cat).chinRelease(HomeMascotChatter::chinLine) },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = line }
                .catStageGestures(
                    key = black != null,
                    hitTest = { offsetPx ->
                        val unitX = offsetPx / (size.height / CANVAS_UNITS)
                        // 大碗比原本的碗大：整個碗身都點得到
                        if (away && unitX in BIG_BOWL_HIT) {
                            StageTarget.Bowl
                        } else {
                            stageTarget(
                                unitX = unitX,
                                // 貓不在陽台上：把牠們的位置丟到很遠，點陽台只會點到碗或空地
                                catX = if (away) AWAY_X else walker.x,
                                blackX = if (black != null && !away) blackX() else null,
                                peekFrom = if (!memory.blackAdopted) stageUnits - PEEK_HIT_UNITS else null,
                            )
                        }
                    },
                    handlers = handlers,
                ),
        ) {
            // 最底層：擺上陽台的紀念品、極淡的季節點綴（只有特效全開才畫季節）
            val keepsake = memory.progress.displayedKeepsake
            val season = if (stage.level == CatEffectsLevel.FULL) Season.of(stage.now.month) else null
            if (keepsake != null || season != null) {
                val ink = CodexMeterTheme.colors.primary
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val unit = size.height / CANVAS_UNITS
                    scale(unit, unit, pivot = Offset.Zero) {
                        keepsake?.let { drawKeepsakeOnTerrace(it, ink) }
                        season?.let { drawSeason(it, stageUnits, ink) }
                    }
                }
            }
            if (!memory.blackAdopted) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val unit = size.height / CANVAS_UNITS
                    scale(unit, unit, pivot = Offset.Zero) { drawPeekingEars(stageUnits, CatCoat.night(dark)) }
                }
            }
            // 麻糬圓貓／胖胖貓的陽台：大碗、擺飾；陽台地板登記成平台，加菜時外面的貓跳回來吃
            if (away) {
                BalconyScene(
                    fill = state.mood.bowlFill,
                    locked = state.mood == HomeMascotMood.Locked,
                    snack = actions.snack,
                    feedSerial = hub?.feedSerial ?: 0,
                    decor = CatShop.shown(memory),
                    stageUnits = stageUnits,
                    unitDp = unitDp,
                    animate = stage.level.idleAnimations,
                )
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).catPerch(BALCONY_PERCH))
            }
            if (black != null && !away) {
                QuotaCat(
                    mood = HomeMascotMood.Waiting,
                    interaction = black,
                    sleepy = blackSleepy,
                    idleAnimations = stage.level.idleAnimations,
                    walkX = blackX,
                    // 鏡像座標：黑貓的「往回走」在畫面上是往右
                    // 剛同居：黑貓在家沒在走時背對橘貓（面向右邊）
                    facingLeft = if (bond == CatBond.NEW_ROOMMATES && !blackWalker.moving && blackWalker.x < 1f) {
                        false
                    } else {
                        !blackWalker.facingLeft
                    },
                    snack = actions.snack,
                    modifier = Modifier.fillMaxSize(),
                    coat = CatCoat.night(dark),
                    showBowl = false,
                )
            }
            if (!away) {
                QuotaCat(
                    mood = state.mood,
                    interaction = family.ginger,
                    sleepy = stage.sleepy,
                    idleAnimations = stage.level.idleAnimations,
                    walkX = { walker.x },
                    facingLeft = walker.facingLeft,
                    snack = actions.snack,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** 自己開口的時機：第一次出現時打招呼；之後碗變了（切帳號、刷新）就講一句。 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun MascotAutoTalk(
    family: CatFamilyInteractions,
    store: com.kmnexus.codexmeter.domain.cat.CatMemoryStore,
    bowl: MascotBowlSnapshot?,
    opening: CatOpeningContext,
) {
    val interaction = family.ginger
    var greeted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (greeted) return@LaunchedEffect
        greeted = true
        // 有事件（壓線清光、桌面偷餵、資料太舊…）先講事件，沒有才照時段打招呼
        var plan: CatOpeningPlan? = null
        store.update { memory ->
            CatOpening.plan(memory, opening)?.also { plan = it }?.consume?.invoke(memory) ?: memory
        }
        val lines = plan?.lines
        if (lines.isNullOrEmpty()) {
            HomeMascotChatter.greetingLine(opening.local)?.let { interaction.say(HomeMascotReaction.Talk, it) }
            return@LaunchedEffect
        }
        lines.forEachIndexed { index, (cat, line) ->
            if (index > 0) delay(DUET_GAP_MILLIS)
            family.of(cat).say(HomeMascotReaction.Talk, line)
        }
    }
    var lastBowl by remember { mutableStateOf<MascotBowlSnapshot?>(null) }
    LaunchedEffect(bowl) {
        if (bowl == null) return@LaunchedEffect
        HomeMascotChatter.changeLine(lastBowl, bowl)?.let { interaction.say(HomeMascotReaction.Talk, it) }
        lastBowl = bowl
    }
}

/** 動畫參數：關掉系統動畫時全部停在中間值。 */
private class CatMotion(val tail: State<Float>, val blink: State<Float>, val bob: State<Float>)

@Composable
private fun rememberCatMotion(enabled: Boolean): CatMotion {
    // 系統關掉動畫時根本不建立無限動畫，免得背景一直重算浪費電
    if (!enabled) return remember { stillCatMotion() }
    val transition = rememberInfiniteTransition(label = "quota-cat")
    val tail = transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse),
        label = "tail",
    )
    // 大部分時間睜眼，每 4 秒眨一下
    val blink = transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 4000
                1f at 3700
                0.1f at 3820
                1f at 3950
            },
        ),
        label = "blink",
    )
    // 餓的時候拍碗、吃太快時氣泡脹縮，共用同一個節拍（3 秒一次，不急躁）
    val bob = transition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 3000
                0f at 0
                1f at 250
                0f at 500
                1f at 750
                0f at 1000
            },
        ),
        label = "bob",
    )
    return remember(tail, blink, bob) { CatMotion(tail, blink, bob) }
}

private fun stillCatMotion(): CatMotion {
    val still = object : State<Float> { override val value = 0f }
    val open = object : State<Float> { override val value = 1f }
    return CatMotion(still, open, still)
}

/** 原創線條貓，坐在飼料碗左邊。座標以 64×64 為底再縮放。 */
// 繪製參數都是同一隻貓的狀態，拆成物件反而難讀；畫的分支是各種心情與互動
@Suppress("FunctionNaming", "LongParameterList", "CyclomaticComplexMethod")
@Composable
internal fun QuotaCat(
    mood: HomeMascotMood,
    interaction: MascotInteraction,
    sleepy: Boolean,
    idleAnimations: Boolean,
    walkX: () -> Float,
    facingLeft: Boolean,
    snack: CatSnack,
    modifier: Modifier = Modifier,
    coat: CatCoat = CatCoat.Ginger,
    /** 第二隻貓不畫碗、不做碗邊的心情動作。 */
    showBowl: Boolean = true,
) {
    val colors = CodexMeterTheme.colors
    val ink = colors.primary
    val targetFoodColor = when (mood) {
        HomeMascotMood.Hungry -> colors.accent
        HomeMascotMood.Relaxed -> colors.success
        HomeMascotMood.Stuffed -> colors.warning
        HomeMascotMood.AteAll -> colors.danger
        HomeMascotMood.Locked, HomeMascotMood.Waiting, HomeMascotMood.Outdated -> colors.secondary
    }
    // 切帳號或刷新時，碗裡的飼料高度和顏色慢慢流過去，不要一下跳
    val foodColor by animateColorAsState(targetFoodColor, label = "food-color")
    val bowlFill by animateFloatAsState(mood.bowlFill, label = "bowl-fill")
    // 睡著時完全不跑動畫（0fps），只剩靜止的畫面
    val motion = rememberCatMotion(rememberCodexMeterAnimatorsEnabled() && idleAnimations && !sleepy)

    Canvas(modifier = modifier) {
        val unit = size.minDimension / 64f
        scale(unit, unit, pivot = Offset.Zero) {
            val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round)
            val reaction = interaction.reaction
            val purring = reaction == HomeMascotReaction.Purr
            val idleAsleep = sleepy && reaction == HomeMascotReaction.None
            // 走路位置只在畫的階段讀，不會讓整個畫面重組；走路時身體跟著步伐上下晃
            // 搶碗時往面向的方向擠一下
            val x = walkX() + interaction.lean * LEAN_UNITS * if (facingLeft) -1f else 1f
            val walkBob = abs(sin(x * WALK_BOB_FREQUENCY)) * WALK_BOB_HEIGHT
            translate(left = x) {
                // 往左走就把貓左右翻過來
                scale(if (facingLeft) -1f else 1f, 1f, pivot = Offset(CAT_CENTER_UNITS, 0f)) {
                    translate(top = -HOP_HEIGHT * interaction.hop - walkBob) {
                        drawTail(coat, swing = motion.tail.value * if (purring) PURR_TAIL_SWING else 1f)
                        drawBody(coat, stroke)
                        drawHead(
                            mood,
                            coat,
                            stroke,
                            blink = if (idleAsleep) 0f else motion.blink.value,
                            // 呼嚕、嚕下巴時瞇眼
                            squint = purring || reaction == HomeMascotReaction.Chin,
                            extraTilt = interaction.tilt * CHIN_TILT_DEGREES,
                        )
                    }
                }
                drawReactionOverlay(reaction, interaction.effect, ink, colors.danger)
                if (idleAsleep) drawSleepyZ(ink, drift = (motion.tail.value + 1f) / 2f)
            }
            if (showBowl) {
                drawBowl(mood, bowlFill, ink, foodColor, stroke)
                drawSnackBadge(snack, foodColor, ink)
                if (reaction == HomeMascotReaction.Treat) {
                    drawTreat(foodColor, ink, fall = interaction.effect, snack = snack)
                }
                // 拍碗、冒泡、星星這些心情動作都是坐在碗邊才做的；貓走開時先不畫
                if (x < AT_HOME_UNITS) drawMoodDecoration(mood, motion, ink, coat, foodColor)
            }
        }
    }
}

private fun DrawScope.drawTail(coat: CatCoat, swing: Float) {
    rotate(degrees = swing * 12f, pivot = Offset(26f, 56f)) {
        val tail = Path().apply {
            moveTo(26f, 56f)
            cubicTo(36f, 58f, 38f, 48f, 33f, 44f)
        }
        drawCoatTail(tail, coat)
    }
}

private fun DrawScope.drawBody(coat: CatCoat, stroke: Stroke) {
    val body = Path().apply {
        moveTo(9f, 58f)
        cubicTo(7f, 46f, 11f, 34f, 17f, 33f)
        lineTo(23f, 33f)
        cubicTo(29f, 34f, 32f, 46f, 30f, 58f)
        close()
    }
    drawPath(body, coat.fur)
    drawBellyPatch(body, coat)
    drawPath(body, coat.outline, style = stroke)
}

private fun DrawScope.drawHead(
    mood: HomeMascotMood,
    coat: CatCoat,
    stroke: Stroke,
    blink: Float,
    squint: Boolean = false,
    extraTilt: Float = 0f,
) {
    // 登入失效時歪頭；嚕下巴時跟著手指再歪
    val tilt = (if (mood == HomeMascotMood.Locked) -12f else 0f) + extraTilt
    rotate(degrees = tilt, pivot = Offset(20f, 24f)) {
        val head = Path().apply {
            moveTo(10f, 30f)
            cubicTo(8f, 24f, 9f, 18f, 11f, 14f) // 左耳外側
            lineTo(15f, 18f)
            cubicTo(18f, 17f, 22f, 17f, 25f, 18f)
            lineTo(29f, 14f) // 右耳尖
            cubicTo(31f, 18f, 32f, 24f, 30f, 30f)
            cubicTo(27f, 34f, 13f, 34f, 10f, 30f)
            close()
        }
        val ink = coat.outline
        drawPath(head, coat.fur)
        drawFaceDetails(head, coat)
        drawPath(head, ink, style = stroke)
        val happy = squint || mood == HomeMascotMood.Relaxed || mood == HomeMascotMood.AteAll
        if (happy) {
            // 瞇眼：向上彎的弧線
            drawArc(coat.eye, 180f, 180f, false, Offset(14f, 23f), Size(4f, 3f), style = stroke)
            drawArc(coat.eye, 180f, 180f, false, Offset(22f, 23f), Size(4f, 3f), style = stroke)
        } else {
            // blink 0 = 睡著閉眼（只剩一條線）
            val eyeHeight = 3f * blink.coerceIn(0.1f, 1f)
            drawOval(coat.eye, Offset(15f, 25.5f - eyeHeight / 2), Size(2.4f, eyeHeight))
            drawOval(coat.eye, Offset(22.6f, 25.5f - eyeHeight / 2), Size(2.4f, eyeHeight))
            drawPupils(coat, eyeHeight)
        }
        // 小鼻子
        drawCircle(coat.nose, radius = 0.9f, center = Offset(20f, 28.5f))
    }
    if (mood == HomeMascotMood.Locked) drawQuestionMark(coat.outline, stroke)
}

private fun DrawScope.drawBowl(mood: HomeMascotMood, fill: Float, ink: Color, food: Color, stroke: Stroke) {
    val bowl = Path().apply {
        moveTo(36f, 50f)
        lineTo(62f, 50f)
        cubicTo(61f, 57f, 57f, 60f, 49f, 60f)
        cubicTo(41f, 60f, 37f, 57f, 36f, 50f)
        close()
    }
    if (fill > 0f) {
        // 飼料從碗口往上堆，最高堆出碗口 4 單位
        val top = 50f - 4f * fill
        val pile = Path().apply {
            moveTo(38f, 50f)
            cubicTo(41f, top, 57f, top, 60f, 50f)
            close()
        }
        drawPath(pile, food.copy(alpha = 0.85f))
    }
    clipPath(bowl) { drawRect(food.copy(alpha = 0.18f), Offset(36f, 50f), Size(26f, 10f)) }
    drawPath(bowl, ink, style = stroke)
    if (mood == HomeMascotMood.Locked) {
        // 透明蓋子
        drawArc(ink.copy(alpha = 0.6f), 180f, 180f, false, Offset(35f, 41f), Size(28f, 16f), style = stroke)
    }
}

private fun DrawScope.drawPaw(outline: Color, fill: Color, stroke: Stroke, reach: Float) {
    val center = Offset(31f + 4f * reach, 50f - 2f * reach)
    drawCircle(fill, radius = 2.6f, center = center)
    drawCircle(outline, radius = 2.6f, center = center, style = stroke)
}

private fun DrawScope.drawBubble(ink: Color, grow: Float) {
    drawCircle(ink.copy(alpha = 0.5f), radius = 2.5f + 1.2f * grow, center = Offset(36f, 12f), style = Stroke(1.2f))
    drawCircle(ink.copy(alpha = 0.4f), radius = 1.2f, center = Offset(32f, 18f), style = Stroke(1.2f))
}

private fun DrawScope.drawSparkles(color: Color, twinkle: Float) {
    val alpha = 0.45f + 0.35f * ((twinkle + 1f) / 2f)
    listOf(Offset(38f, 14f), Offset(46f, 22f), Offset(54f, 12f)).forEach { c ->
        drawLine(color.copy(alpha = alpha), Offset(c.x - 2f, c.y), Offset(c.x + 2f, c.y), 1.4f, StrokeCap.Round)
        drawLine(color.copy(alpha = alpha), Offset(c.x, c.y - 2f), Offset(c.x, c.y + 2f), 1.4f, StrokeCap.Round)
    }
}

private fun DrawScope.drawQuestionMark(ink: Color, stroke: Stroke) {
    drawArc(ink, 180f, 250f, false, Offset(33f, 8f), Size(6f, 6f), style = stroke)
    drawLine(ink, Offset(36.5f, 14f), Offset(36f, 16f), 1.8f, StrokeCap.Round)
    drawCircle(ink, radius = 0.9f, center = Offset(36f, 19f))
}

/** 摸頭的小愛心：從頭頂往上飄並淡出。rise 0→1。 */
private fun DrawScope.drawHeart(color: Color, rise: Float) {
    if (rise <= 0f || rise >= 1f) return
    val y = 12f - 10f * rise
    val heart = Path().apply {
        moveTo(33f, y + 3f)
        cubicTo(29f, y, 30f, y - 3f, 33f, y - 1.2f)
        cubicTo(36f, y - 3f, 37f, y, 33f, y + 3f)
        close()
    }
    drawPath(heart, color.copy(alpha = 1f - rise))
}

/** 呼嚕的聲波：嘴巴旁邊往外擴的兩道弧線。spread 0→1。 */
private fun DrawScope.drawPurrWaves(ink: Color, spread: Float) {
    if (spread <= 0f || spread >= 1f) return
    val alpha = PURR_WAVE_ALPHA * (1f - spread)
    listOf(0f, PURR_WAVE_LAG).forEach { lag ->
        val r = 3f + PURR_WAVE_GROWTH * ((spread + lag) % 1f)
        drawArc(
            ink.copy(alpha = alpha),
            startAngle = -40f,
            sweepAngle = 80f,
            useCenter = false,
            topLeft = Offset(30f - r, 26f - r),
            size = Size(2 * r, 2 * r),
            style = Stroke(1.2f, cap = StrokeCap.Round),
        )
    }
}

private const val PURR_WAVE_ALPHA = 0.6f
private const val PURR_WAVE_LAG = 0.5f
private const val PURR_WAVE_GROWTH = 6f

/**
 * 台詞最多帶兩個參數（剩餘 %、補貨時間），分開呼叫避免展開陣列。
 * 參數本身也可以是一句台詞（例如點心名稱），會先翻成文字再塞進去。
 */
@Composable
internal fun reactionText(line: HomeMascotLine): String {
    val args = line.args.map { arg -> if (arg is HomeMascotLine) reactionText(arg) else arg }
    return when (args.size) {
        0 -> stringResource(line.resId)
        1 -> stringResource(line.resId, args[0])
        else -> stringResource(line.resId, args[0], args[1])
    }
}

private const val HOP_HEIGHT = 5f
private const val PURR_TAIL_SWING = 1.8f
private const val CHIN_TILT_DEGREES = 10f
private const val TREAT_START_X = 58f
private const val TREAT_START_Y = 30f
private const val TREAT_END_X = 49f
private const val TREAT_END_Y = 47f
private const val TREAT_ARC = 8f

private val pawStroke = Stroke(width = 1.8f, cap = StrokeCap.Round)

/** 各心情的小動作：餓了拍碗、吃太快冒泡泡、吃光光閃星星。 */
private fun DrawScope.drawMoodDecoration(
    mood: HomeMascotMood,
    motion: CatMotion,
    ink: Color,
    coat: CatCoat,
    food: Color,
) {
    when (mood) {
        HomeMascotMood.Hungry -> drawPaw(coat.outline, coat.fur, pawStroke, reach = motion.bob.value)
        HomeMascotMood.Stuffed -> drawBubble(ink, grow = motion.bob.value)
        HomeMascotMood.AteAll -> drawSparkles(food, twinkle = motion.tail.value)
        else -> Unit
    }
}

/** 互動時疊在貓身上的效果：摸頭飄愛心、呼嚕冒聲波。 */
private fun DrawScope.drawReactionOverlay(
    reaction: HomeMascotReaction,
    progress: Float,
    ink: Color,
    heart: Color,
) {
    when (reaction) {
        HomeMascotReaction.Pet -> drawHeart(heart, rise = progress)
        HomeMascotReaction.Purr -> drawPurrWaves(ink, spread = progress)
        else -> Unit
    }
}

/** 深夜閒著時頭上飄的 zZz，drift 0→1 慢慢往上。座標是畫布上的位置，不抽常數。 */
@Suppress("MagicNumber")
private fun DrawScope.drawSleepyZ(ink: Color, drift: Float) {
    val color = ink.copy(alpha = 0.5f)
    listOf(Triple(31f, 14f, 2.4f), Triple(36f, 9f, 3.2f)).forEach { (x, y0, w) ->
        val y = y0 - 2f * drift
        val z = Path().apply {
            moveTo(x, y)
            lineTo(x + w, y)
            lineTo(x, y + w)
            lineTo(x + w, y + w)
        }
        drawPath(z, color, style = Stroke(1.1f, cap = StrokeCap.Round))
    }
}

/** 雙擊加菜：一顆飼料從右上拋物線掉進碗，掉完冒兩顆小星。fall 0→1。座標是畫布上的位置，不抽常數。 */
@Suppress("MagicNumber")
private fun DrawScope.drawTreat(food: Color, ink: Color, fall: Float, snack: CatSnack = CatSnack.KIBBLE) {
    if (fall <= 0f || fall >= 1f) return
    val x = TREAT_START_X + (TREAT_END_X - TREAT_START_X) * fall
    val y = TREAT_START_Y + (TREAT_END_Y - TREAT_START_Y) * fall - TREAT_ARC * fall * (1f - fall) * 4f
    drawSnackShape(snack, Offset(x, y), food, ink)
    if (fall > 0.8f) {
        val a = (fall - 0.8f) / 0.2f
        listOf(Offset(43f, 42f), Offset(55f, 41f)).forEach { c ->
            drawLine(food.copy(alpha = a), Offset(c.x - 1.5f, c.y), Offset(c.x + 1.5f, c.y), 1.2f, StrokeCap.Round)
            drawLine(food.copy(alpha = a), Offset(c.x, c.y - 1.5f), Offset(c.x, c.y + 1.5f), 1.2f, StrokeCap.Round)
        }
    }
}

/** 點在舞台哪裡：貓身上、碗、或空地（附上點的位置，單位是畫布單位）。 */
internal sealed interface StageTarget {
    data object Cat : StageTarget
    data object BlackCat : StageTarget
    data object Bowl : StageTarget
    data object Peek : StageTarget
    data class Floor(val unitX: Float) : StageTarget
}

/**
 * 碗固定在畫布 34～64 單位；貓身體大約在自己位置往右 4～38 單位。
 * 優先順序：橘貓 > 黑貓 > 碗 > 右下角探頭的耳朵 > 空地。blackX、peekFrom 為 null 代表沒有那個東西。
 */
internal fun stageTarget(unitX: Float, catX: Float, blackX: Float? = null, peekFrom: Float? = null): StageTarget =
    when {
        unitX in (catX + CAT_HIT_LEFT)..(catX + CAT_HIT_RIGHT) -> StageTarget.Cat
        blackX != null && unitX in (blackX + CAT_HIT_LEFT)..(blackX + CAT_HIT_RIGHT) -> StageTarget.BlackCat
        unitX in BOWL_HIT_LEFT..BOWL_HIT_RIGHT -> StageTarget.Bowl
        peekFrom != null && unitX >= peekFrom -> StageTarget.Peek
        else -> StageTarget.Floor(unitX)
    }

private val LINE_ROW_HEIGHT = 28.dp
private val SPEAKER_DOT_SIZE = 8.dp
private const val LINE_TEXT_DP = 13f
private const val LINE_HEIGHT_RATIO = 1.25f
private const val MAX_FONT_SCALE = 1.2f
private const val BLACK_SLEEP_FROM = 1
private const val BLACK_SLEEP_UNTIL = 5
private val BLACK_SLEEP_HOURS = BLACK_SLEEP_FROM..BLACK_SLEEP_UNTIL
private const val BLACK_AT_BOWL_UNITS = 56f
private const val LEAN_UNITS = 3f

private const val PEEK_HIT_UNITS = 20f
private val STAGE_HEIGHT = 82.dp
private const val CANVAS_UNITS = 64f
private const val CAT_FOOTPRINT_UNITS = 40f
private const val CAT_CENTER_UNITS = 20f
private const val CAT_HIT_LEFT = 2f
private const val CAT_HIT_RIGHT = 38f
private const val BOWL_HIT_LEFT = 34f
private const val BOWL_HIT_RIGHT = 64f
private const val AT_HOME_UNITS = 2f
private const val WALK_BOB_FREQUENCY = 0.6f
private const val WALK_BOB_HEIGHT = 1.5f

/** 麻糬圓貓模式時，把陽台的嘴巴、動作、睏不睏同步到聯絡簿；Q 版模式回 null（貓留在陽台）。 */
@Composable
private fun rememberHubSync(snap: HubSnapshot): HomeCatHub? {
    val hub = LocalHomeCatHub.current.takeIf { LocalCatStyle.current != CatStyle.CLASSIC }
    SideEffect {
        hub?.family = snap.family
        hub?.actions = snap.actions
        hub?.gingerSleepy = snap.lateNight
        hub?.blackSleepy = snap.now.hour in BLACK_SLEEP_HOURS
        hub?.level = snap.level
        hub?.bond = snap.bond
        hub?.bowlFill = snap.bowlFill
    }
    return hub
}

/** 陽台要同步給外面那層貓的東西，包成一包傳。 */
@Suppress("LongParameterList") // 純資料包：每一欄都是外面那層貓要知道的一件事
private class HubSnapshot(
    val family: CatFamilyInteractions,
    val actions: CatActions,
    val level: CatEffectsLevel,
    val lateNight: Boolean,
    val now: LocalDateTime,
    val bond: CatBond,
    val bowlFill: Float,
)

/** 貓不在陽台時的假座標：遠到點不到、畫在畫布外面看不到。 */
private const val AWAY_X = -10_000f

/** 大碗可以點的範圍（單位），左右各多 2 單位手指容錯。 */
private val BIG_BOWL_HIT = (BIG_BOWL_LEFT - 2f)..(BIG_BOWL_LEFT + BIG_BOWL_WIDTH + 2f)
