package com.kmnexus.codexmeter.domain.cat

import com.kmnexus.codexmeter.ui.home.BlackCatLines
import com.kmnexus.codexmeter.ui.home.ChatterPlan
import com.kmnexus.codexmeter.ui.home.HomeMascotMood
import java.time.LocalDateTime
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatBondTest {
    @Test
    fun `bond grows with shared meals and never skips thresholds`() {
        assertEquals(CatBond.NEW_ROOMMATES, CatBond.fromSharedMeals(0))
        assertEquals(CatBond.NEW_ROOMMATES, CatBond.fromSharedMeals(4))
        assertEquals(CatBond.BUDDIES, CatBond.fromSharedMeals(5))
        assertEquals(CatBond.BUDDIES, CatBond.fromSharedMeals(19))
        assertEquals(CatBond.BEST_FRIENDS, CatBond.fromSharedMeals(20))
        assertFalse(CatBond.NEW_ROOMMATES.allowsGrooming)
        assertTrue(CatBond.BEST_FRIENDS.sleepsTogether)
    }

    @Test
    fun `a meal counts as shared only while the black cat is home`() {
        assertEquals(0, CatMemory().sharedMealIfTogether().progress.sharedMeals)
        val home = CatMemory().adoptedBlack("墨點")
        assertEquals(1, home.sharedMealIfTogether().progress.sharedMeals)
        assertEquals(0, home.blackAway(true).sharedMealIfTogether().progress.sharedMeals)
    }

    @Test
    fun `closer bonds unlock more duets`() {
        fun duetIds(meals: Int): Set<String> {
            val memory = CatMemory().adoptedBlack("墨點").copy(progress = CatProgress(sharedMeals = meals))
            val now = LocalDateTime.of(2026, 12, 3, 15, 0)
            return (0 until 400).mapNotNull {
                val plan = BlackCatLines.plan(memory, HomeMascotMood.Relaxed, now, null, "墨點", Random(it))
                (plan as? ChatterPlan.Duet)?.id
            }.toSet()
        }
        assertEquals(setOf("duet_1", "duet_2", "duet_3"), duetIds(0))
        assertTrue("duet_4" in duetIds(5) && "duet_5" !in duetIds(5))
        assertTrue("duet_5" in duetIds(20))
    }
}
