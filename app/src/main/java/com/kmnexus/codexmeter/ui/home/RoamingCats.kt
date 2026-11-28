package com.kmnexus.codexmeter.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.theme.CatEffectsLevel
import com.kmnexus.codexmeter.ui.motion.rememberCodexMeterAnimatorsEnabled
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import java.time.LocalDateTime
import kotlin.math.roundToInt

/**
 * 「帳號」「設定」分頁上，兩隻貓站在底部分頁列上緣散步。
 * 這一層疊在畫面上，不佔版面；只有貓身上吃得到點擊（點＝摸頭、長按＝呼嚕），其他地方照樣點得到下面的東西。
 * 規則跟首頁陽台一樣：特效等級決定會不會走、App 在背景就停、深夜睡覺不走、兩隻互相讓路。
 */
@Suppress("FunctionNaming", "LongMethod") // Compose 元件；兩隻貓＋泡泡的擺放寫在一起比較好對照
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

    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(LAYER_HEIGHT)) {
        // 這一層的「單位」直接用 dp：走路速度、最小間距跟陽台的畫布單位差不多大
        val maxX = (maxWidth - CAT_SIZE).value.coerceAtLeast(0f)
        val walker = rememberCatWalker(canWalk = level.walks && !gingerSleepy, maxX = maxX)
        val black = family.black
        val blackWalker = rememberCatWalker(canWalk = black != null && level.walks && !blackSleepy, maxX = maxX)
        SideEffect { bindSpacing(walker, blackWalker, blackHome = black != null, maxX = maxX) }

        if (black != null) {
            RoamingCat(
                interaction = black,
                coat = CatCoat.night(CodexMeterTheme.colors.isDark),
                x = { maxX - blackWalker.x },
                facingLeft = !blackWalker.facingLeft,
                sleepy = blackSleepy,
                idleAnimations = level.idleAnimations,
                onTap = { actions.pet(StageCat.Black) },
                onLongPress = { actions.purr(StageCat.Black) },
                maxX = maxX,
            )
        }
        RoamingCat(
            interaction = ginger,
            coat = CatCoat.Ginger,
            x = { walker.x },
            facingLeft = walker.facingLeft,
            sleepy = gingerSleepy,
            idleAnimations = level.idleAnimations,
            onTap = { actions.pet(StageCat.Ginger) },
            onLongPress = { actions.purr(StageCat.Ginger) },
            maxX = maxX,
        )
    }
}

/** 一隻在分頁列上走的貓，頭上有講話時才冒的小泡泡。位置只在排版階段讀，走路不會讓整個畫面重組。 */
@Suppress("FunctionNaming", "LongParameterList") // Compose 元件；同一隻貓的狀態放在一起比較好讀
@Composable
private fun BoxScope.RoamingCat(
    interaction: MascotInteraction,
    coat: CatCoat,
    x: () -> Float,
    facingLeft: Boolean,
    sleepy: Boolean,
    idleAnimations: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    maxX: Float,
) {
    val density = LocalDensity.current
    val line = interaction.line?.let { reactionText(it) }
    Box(
        modifier = Modifier
            .offset { IntOffset(with(density) { x().dp.roundToPx() }, 0) }
            .size(CAT_SIZE)
            .align(Alignment.BottomStart)
            .semantics { contentDescription = line ?: "" }
            .pointerInput(interaction) {
                detectTapGestures(onTap = { onTap() }, onLongPress = { onLongPress() })
            },
    ) {
        QuotaCat(
            mood = HomeMascotMood.Waiting,
            interaction = interaction,
            sleepy = sleepy,
            idleAnimations = idleAnimations,
            walkX = { 0f },
            facingLeft = facingLeft,
            snack = com.kmnexus.codexmeter.domain.cat.CatSnack.KIBBLE,
            modifier = Modifier.size(CAT_SIZE),
            coat = coat,
            showBowl = false,
        )
    }
    if (line != null) {
        // 泡泡貼著貓頭上方，靠邊時往內縮，不會跑出畫面
        val bubbleX = (x() - BUBBLE_LEAD.value).coerceIn(0f, (maxX - BUBBLE_LEAD.value).coerceAtLeast(0f))
        Text(
            text = line,
            style = MaterialTheme.typography.labelMedium,
            color = CodexMeterTheme.colors.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .offset { IntOffset(with(density) { bubbleX.dp.roundToPx() }, 0) }
                .align(Alignment.TopStart)
                .widthIn(max = BUBBLE_MAX_WIDTH)
                .background(CodexMeterTheme.colors.surface.copy(alpha = BUBBLE_ALPHA), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

private val CAT_SIZE: Dp = 52.dp
private val LAYER_HEIGHT: Dp = 80.dp
private val BUBBLE_LEAD: Dp = 20.dp
private val BUBBLE_MAX_WIDTH: Dp = 220.dp
private const val BUBBLE_ALPHA = 0.92f
private const val ROAM_BLACK_SLEEP_FROM = 1
private const val ROAM_BLACK_SLEEP_UNTIL = 5
private val ROAM_BLACK_SLEEP_HOURS = ROAM_BLACK_SLEEP_FROM..ROAM_BLACK_SLEEP_UNTIL
