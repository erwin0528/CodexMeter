package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.cat.CatBond
import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.bond
import com.kmnexus.codexmeter.domain.cat.CatSnack
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.widget.overview.QuotaPace
import java.time.LocalDateTime
import kotlin.random.Random

/** 陽台上的兩隻貓。 */
enum class StageCat { Ginger, Black }

/** 黑貓在幫你顧的那碗：不是你現在在看的帳號、但最可能浪費的那個。 */
data class MascotWatch(val accountName: String, val remainingPercent: Int)

object BlackCatWatch {
    /** 剩這麼多以上才值得黑貓開口。 */
    const val MIN_REMAINING_PERCENT = com.kmnexus.codexmeter.domain.cat.CatHeadChooser.WATCH_MIN_PERCENT

    /**
     * 從「其他帳號」裡挑一碗：用得比節奏慢（偏少用）、而且還剩一半以上，剩最多的那個。
     * 不綁死哪隻貓對哪個帳號，帳號增減也不會壞。
     */
    fun pick(choices: List<HomeAccountChoiceUi>, currentId: LocalAccountId?): MascotWatch? =
        choices.asSequence()
            .filter { it.localAccountId != currentId && it.pace == QuotaPace.UnderUsing }
            .mapNotNull { choice ->
                choice.remainingPercent?.takeIf { it >= MIN_REMAINING_PERCENT }?.let { choice.displayName to it }
            }
            .maxByOrNull { it.second }
            ?.let { (name, percent) -> MascotWatch(name, percent) }
}

/** 自己碎念的安排：一隻貓講一句，或兩隻貓一搭一唱。 */
sealed interface ChatterPlan {
    data class Solo(val cat: StageCat, val line: CatLine) : ChatterPlan
    data class Duet(val id: String, val first: HomeMascotLine, val second: HomeMascotLine) : ChatterPlan
}

/**
 * 黑貓的台詞：冷靜、傲嬌、偷偷幫你顧碗。全部本機、不連網。
 * 名字參數可以是字串，也可以是一句台詞（預設名依語言顯示）。
 */
object BlackCatLines {
    private val idleLines = listOf(
        CatLine("black_idle_1", HomeMascotLine(R.string.home_cat_black_idle_1)),
        CatLine("black_idle_2", HomeMascotLine(R.string.home_cat_black_idle_2)),
    )

    private val duets = listOf(
        Triple("duet_1", R.string.home_cat_duet_1a, R.string.home_cat_duet_1b),
        Triple("duet_2", R.string.home_cat_duet_2a, R.string.home_cat_duet_2b),
        Triple("duet_3", R.string.home_cat_duet_3a, R.string.home_cat_duet_3b),
    )

    // 關係變好才解鎖的一搭一唱
    private val buddyDuet = Triple("duet_4", R.string.home_cat_duet_4a, R.string.home_cat_duet_4b)
    private val bestDuet = Triple("duet_5", R.string.home_cat_duet_5a, R.string.home_cat_duet_5b)

    private fun duetsFor(bond: CatBond) = when (bond) {
        CatBond.NEW_ROOMMATES -> duets
        CatBond.BUDDIES -> duets + buddyDuet
        CatBond.BEST_FRIENDS -> duets + buddyDuet + bestDuet
    }

    private val NAMED_DUETS = setOf(R.string.home_cat_duet_2a, R.string.home_cat_duet_4a)

    // 黑貓是夜貓子：23 點後到凌晨 1 點特別有精神
    private const val NIGHT_OWL_FROM = 23
    private const val NIGHT_OWL_UNTIL = 1

    // 碎念分配：有碗要顧先顧碗，再來一搭一唱，其次黑貓自言自語，剩下給橘貓
    private const val WATCH_CHANCE = 0.3f
    private const val DUET_CHANCE = 0.55f
    private const val BLACK_SOLO_CHANCE = 0.75f

    fun petLine(count: Int): HomeMascotLine = HomeMascotLine(
        if (count % 2 == 1) R.string.home_cat_black_pet_1 else R.string.home_cat_black_pet_2,
    )

    val purrLine: HomeMascotLine get() = HomeMascotLine(R.string.home_cat_black_purr)

    fun feedLine(snack: CatSnack): HomeMascotLine = HomeMascotLine(
        when (snack) {
            CatSnack.KIBBLE -> R.string.home_cat_black_feed_kibble
            CatSnack.DRIED_FISH -> R.string.home_cat_black_feed_fish
            CatSnack.CHURU -> R.string.home_cat_black_feed_churu
        },
    )

    fun watchLine(watch: MascotWatch): CatLine = CatLine(
        "black_watch",
        HomeMascotLine(R.string.home_cat_black_watch, listOf(watch.accountName, watch.remainingPercent)),
    )

    fun helloLine(name: Any): HomeMascotLine = HomeMascotLine(R.string.home_cat_black_hello, listOf(name))

    /** 被冷落的那隻吃醋。 */
    fun jealousLine(jealous: StageCat): HomeMascotLine = HomeMascotLine(
        if (jealous == StageCat.Black) R.string.home_cat_jealous_black else R.string.home_cat_jealous_ginger,
    )

    fun isNightOwlHour(now: LocalDateTime): Boolean = now.hour >= NIGHT_OWL_FROM || now.hour < NIGHT_OWL_UNTIL

    /**
     * 這一輪誰講話。roll 是 0～1 的骰子，抽出來方便測試。
     * 黑貓不在陽台時永遠是橘貓自己講；講過的台詞（含一搭一唱）最近 8 次內不重複。
     */
    @Suppress("LongParameterList") // 情境（記憶、心情、時間、顧碗、黑貓在不在）都要看，包成物件只是多一層
    fun plan(
        memory: CatMemory,
        mood: HomeMascotMood,
        now: LocalDateTime,
        watch: MascotWatch?,
        blackName: Any,
        random: Random,
    ): ChatterPlan {
        val ginger = ChatterPlan.Solo(StageCat.Ginger, CatDialogue.pickIdle(memory, mood, now, random))
        if (!memory.blackHome) return ginger
        val roll = random.nextFloat()
        val freshDuets = duetsFor(memory.bond).filterNot { it.first in memory.recentLineIds }
        return when {
            watch != null && roll < WATCH_CHANCE -> ChatterPlan.Solo(StageCat.Black, watchLine(watch))
            roll < DUET_CHANCE && freshDuets.isNotEmpty() -> freshDuets.random(random).let { (id, a, b) ->
                // 第二、四組台詞會叫黑貓的名字
                val args = if (a in NAMED_DUETS) listOf(blackName) else emptyList()
                val first = HomeMascotLine(a, args)
                ChatterPlan.Duet(id, first, HomeMascotLine(b))
            }
            roll < BLACK_SOLO_CHANCE -> ChatterPlan.Solo(StageCat.Black, pickBlackIdle(memory, now, random))
            else -> ginger
        }
    }

    private fun pickBlackIdle(memory: CatMemory, now: LocalDateTime, random: Random): CatLine {
        val all = buildList {
            addAll(idleLines)
            if (isNightOwlHour(now)) add(CatLine("black_night", HomeMascotLine(R.string.home_cat_black_night)))
        }
        return all.filterNot { it.id in memory.recentLineIds }.ifEmpty { all }.random(random)
    }
}

/** 名字沒取就用預設名（依語言）；取了就用使用者的。 */
fun CatMemory.blackNameArg(): Any =
    blackName.ifBlank { null } ?: HomeMascotLine(R.string.home_cat_black_default_name)
