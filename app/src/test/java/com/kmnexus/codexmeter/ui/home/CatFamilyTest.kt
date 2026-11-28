package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.domain.cat.CatMemory
import com.kmnexus.codexmeter.domain.cat.CatName
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.widget.overview.QuotaPace
import java.time.LocalDateTime
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatFamilyTest {
    private val afternoon = LocalDateTime.of(2026, 11, 28, 15, 0)

    private fun choice(id: String, percent: Int?, pace: QuotaPace) = HomeAccountChoiceUi(
        localAccountId = LocalAccountId(id),
        providerId = ProviderId("gemini"),
        displayName = "帳號$id",
        avatarInitial = "帳",
        avatarColorKey = id,
        remainingPercent = percent,
        pace = pace,
    )

    @Test
    fun `black cat watches the most under-used other account`() {
        val choices = listOf(
            choice("a", 90, QuotaPace.UnderUsing),
            choice("b", 70, QuotaPace.UnderUsing),
            choice("c", 95, QuotaPace.OnTrack),
            choice("d", 40, QuotaPace.UnderUsing),
        )
        // 自己正在看的 a 不算；c 節奏正常不算；d 剩不到一半不算
        assertEquals(MascotWatch("帳號b", 70), BlackCatWatch.pick(choices, LocalAccountId("a")))
        assertNull(BlackCatWatch.pick(choices.take(1), LocalAccountId("a")))
    }

    @Test
    fun `adopting, renaming and sending the black cat out`() {
        val adopted = CatMemory().adoptedBlack("  小黑\n ")
        assertTrue(adopted.blackHome)
        assertEquals("小黑", adopted.blackName)
        val away = adopted.blackAway(true)
        assertFalse(away.blackHome)
        assertEquals("小黑", away.blackName)
        // 重新收編會叫回陽台
        assertTrue(away.adoptedBlack("小黑").blackHome)
        assertEquals("橘橘", CatMemory().renamedGinger("橘橘").gingerName)
    }

    @Test
    fun `cat names are trimmed to six characters`() {
        assertEquals("一二三四五六", CatName.sanitize("一二三四五六七八"))
        assertEquals("🐱🐱🐱🐱🐱🐱", CatName.sanitize("🐱🐱🐱🐱🐱🐱🐱"))
        assertEquals("", CatName.sanitize("   "))
    }

    @Test
    fun `without the black cat only the ginger cat talks`() {
        repeat(30) {
            val plan = BlackCatLines.plan(CatMemory(), HomeMascotMood.Relaxed, afternoon, null, "墨點", Random(it))
            assertTrue(plan is ChatterPlan.Solo && plan.cat == StageCat.Ginger)
        }
    }

    @Test
    fun `with the black cat both cats get turns and duets do not repeat`() {
        val memory = CatMemory().adoptedBlack("墨點")
        val watch = MascotWatch("思考用Ai", 80)
        val plans = (0 until 200).map {
            BlackCatLines.plan(memory, HomeMascotMood.Relaxed, afternoon, watch, "墨點", Random(it))
        }
        assertTrue(plans.any { it is ChatterPlan.Duet })
        assertTrue(plans.any { it is ChatterPlan.Solo && it.line.id == "black_watch" })
        assertTrue(plans.any { it is ChatterPlan.Solo && it.cat == StageCat.Ginger })
        val spokeAllDuets = memory.spoke("duet_1").spoke("duet_2").spoke("duet_3")
        repeat(50) {
            val plan = BlackCatLines.plan(spokeAllDuets, HomeMascotMood.Relaxed, afternoon, null, "x", Random(it))
            assertFalse(plan is ChatterPlan.Duet)
        }
    }

    @Test
    fun `stage hit test knows both cats and the peeking ears`() {
        assertEquals(StageTarget.BlackCat, stageTarget(unitX = 120f, catX = 0f, blackX = 100f))
        assertEquals(StageTarget.Cat, stageTarget(unitX = 20f, catX = 0f, blackX = 0f))
        assertEquals(StageTarget.Peek, stageTarget(unitX = 190f, catX = 0f, peekFrom = 180f))
        assertEquals(StageTarget.Floor(150f), stageTarget(unitX = 150f, catX = 0f, peekFrom = 180f))
    }
}
