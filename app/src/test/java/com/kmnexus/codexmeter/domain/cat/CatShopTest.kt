package com.kmnexus.codexmeter.domain.cat

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatShopTest {
    private val day = LocalDate.of(2026, 12, 5)

    @Test
    fun `trial grant is given exactly once`() {
        val once = CatShop.withTrialGrant(CatMemory())
        assertEquals(CatShop.TRIAL_GRANT, once.progress.fishCoins)
        assertEquals(once, CatShop.withTrialGrant(once))
    }

    @Test
    fun `daily earnings are capped and reset the next day`() {
        var m = CatMemory()
        repeat(100) { m = CatShop.earn(m, CatShop.FEED_REWARD, day) }
        assertEquals(CatShop.DAILY_CAP, m.progress.fishCoins)
        m = CatShop.earn(m, CatShop.FEED_REWARD, day.plusDays(1))
        assertEquals(CatShop.DAILY_CAP + CatShop.FEED_REWARD, m.progress.fishCoins)
        assertEquals(CatShop.FEED_REWARD, m.progress.coinsToday)
    }

    @Test
    fun `negative or zero rewards change nothing`() {
        val m = CatMemory()
        assertEquals(m, CatShop.earn(m, 0, day))
        assertEquals(m, CatShop.earn(m, -50, day))
    }

    @Test
    fun `buying spends coins once and shows the decor`() {
        val rich = CatShop.withTrialGrant(CatMemory())
        val bought = CatShop.buy(rich, Decor.CAT_BED)
        assertEquals(CatShop.TRIAL_GRANT - Decor.CAT_BED.price, bought.progress.fishCoins)
        assertTrue(Decor.CAT_BED in CatShop.shown(bought))
        assertEquals(BuyResult.ALREADY_OWNED, CatShop.canBuy(bought, Decor.CAT_BED))
        assertEquals(bought, CatShop.buy(bought, Decor.CAT_BED))
    }

    @Test
    fun `cannot go into debt`() {
        val poor = CatMemory()
        assertEquals(BuyResult.NOT_ENOUGH, CatShop.canBuy(poor, Decor.PLANT))
        assertEquals(poor, CatShop.buy(poor, Decor.PLANT))
        var m = CatShop.withTrialGrant(CatMemory())
        Decor.entries.forEach { m = CatShop.buy(m, it) }
        assertTrue(m.progress.fishCoins >= 0)
    }

    @Test
    fun `hide and show only works for owned decor`() {
        val m = CatShop.buy(CatShop.withTrialGrant(CatMemory()), Decor.PLANT)
        val hidden = CatShop.toggleShown(m, Decor.PLANT)
        assertFalse(Decor.PLANT in CatShop.shown(hidden))
        assertTrue(Decor.PLANT in CatShop.shown(CatShop.toggleShown(hidden, Decor.PLANT)))
        assertEquals(m, CatShop.toggleShown(m, Decor.BOX_CASTLE))
    }

    @Test
    fun `pair moves unlock with the bond`() {
        assertEquals(listOf(PairMove.SIT_TOGETHER, PairMove.NOSE_BOOP), PairPlay.available(CatBond.NEW_ROOMMATES))
        assertEquals(PairMove.entries.size, PairPlay.available(CatBond.BEST_FRIENDS).size)
        val rnd = kotlin.random.Random(1)
        repeat(200) {
            val move = PairPlay.pick(CatBond.BUDDIES, rnd, PairMove.CHASE)
            assertTrue(move != PairMove.CHASE && move.minBond.ordinal <= CatBond.BUDDIES.ordinal)
        }
    }

    @Test
    fun `beside position stays on the perch`() {
        val perch = Perch("p", 0f, 300f, 100f)
        assertEquals(41f, PairPlay.besideX(0f, perch, 48f), 0.5f)
        assertEquals(211f, PairPlay.besideX(252f, perch, 48f), 0.5f)
        val tiny = Perch("t", 10f, 40f, 100f)
        assertEquals(10f, PairPlay.besideX(10f, tiny, 48f), 0.01f)
    }
}
