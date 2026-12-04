package com.kmnexus.codexmeter.domain.cat

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerchRoamTest {
    private val cards = listOf(
        Perch("mascot", 16f, 344f, 40f),
        Perch("balcony", 24f, 336f, 180f),
        Perch("quota_a", 16f, 172f, 250f),
        Perch("quota_b", 188f, 344f, 250f),
        Perch("trend", 16f, 344f, 450f),
    )

    private fun world(perches: List<Perch> = cards, sleeping: Boolean = false, mate: PerchCat? = null) =
        PerchWorld(
            perches, minX = 0f, maxX = 304f, topY = 0f, floorY = 700f, catWidth = 56f, sleeping = sleeping, mate = mate,
        )

    private fun PerchCat.assertSane(w: PerchWorld) {
        listOf(x, y, vx, vy, timer).forEach { assertTrue("non-finite $this", it.isFinite()) }
        assertTrue("x out $this", x in w.minX..w.maxX)
        assertTrue("y out $this", y in w.topY..w.floorY)
    }

    @Test
    fun `random dt and scrolling perches never break the cat`() {
        val weird = floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, -3f, 0f, 9f)
        repeat(150) { trial ->
            val rnd = Random(trial)
            var cat = PerchCat(x = rnd.nextFloat() * 300f, y = rnd.nextFloat() * 700f)
            var scroll = 0f
            repeat(3_000) { step ->
                // 模擬使用者上下捲動：所有卡片一起移動，有時整張卡片消失
                if (step % 200 == 0) scroll = rnd.nextFloat() * 300f - 150f
                val perches = cards.filter { rnd.nextInt(50) != 0 }.map { it.copy(y = it.y + scroll) }
                val w = world(perches, sleeping = step > 2_500)
                val dt = if (rnd.nextInt(25) == 0) weird[rnd.nextInt(weird.size)] else rnd.nextFloat() * 0.05f
                cat = PerchRoam.step(cat, dt, w, rnd)
                cat.assertSane(w)
            }
        }
    }

    @Test
    fun `a falling cat always ends up standing somewhere`() {
        repeat(200) { trial ->
            val rnd = Random(trial)
            var cat = PerchCat(x = rnd.nextFloat() * 300f, y = 0f)
            // 一路掉，直到第一次站上某個地方為止（之後牠會自己再跳走，那不算）
            var steps = 0
            while (cat.perchId == null && steps < 400) {
                cat = PerchRoam.step(cat, 0.016f, world(), rnd)
                steps++
            }
            assertNotNull("still falling: $cat", cat.perchId)
        }
    }

    @Test
    fun `jumps land on the perch the cat aimed for`() {
        var landedOnTarget = 0
        var jumps = 0
        repeat(300) { trial ->
            val rnd = Random(trial)
            val w = world()
            val from = cards[rnd.nextInt(cards.size)]
            var cat = PerchCat(perchId = from.id, x = from.left + 10f, y = from.y, activity = CatActivity.Stand)
            val target = PerchRoam.pickJumpTarget(cat, from, w, rnd, preferAhead = false) ?: return@repeat
            jumps++
            cat = PerchRoam.callTo(cat, target, w)
            repeat(200) { if (cat.activity != CatActivity.Land) cat = PerchRoam.step(cat, 0.016f, w, rnd) }
            if (cat.perchId == target.id) landedOnTarget++
        }
        assertTrue("no jumps tested", jumps > 50)
        assertTrue("only $landedOnTarget/$jumps landed", landedOnTarget >= jumps * 0.9)
    }

    @Test
    fun `perched cat follows its card when the page scrolls`() {
        val cat = PerchCat(perchId = "trend", x = 100f, y = 450f, activity = CatActivity.Lie, timer = 5f)
        val scrolled = cards.map { it.copy(y = it.y - 120f) }
        val next = PerchRoam.step(cat, 0.016f, world(scrolled), Random(1))
        assertEquals("trend", next.perchId)
        assertEquals(330f, next.y)
    }

    @Test
    fun `cat whose card disappears falls instead of floating`() {
        val cat = PerchCat(perchId = "quota_a", x = 30f, y = 250f, activity = CatActivity.Sit, timer = 5f)
        val next = PerchRoam.step(cat, 0.016f, world(cards.filter { it.id != "quota_a" }), Random(2))
        assertEquals(null, next.perchId)
        assertEquals(CatActivity.Air, next.activity)
    }

    @Test
    fun `sleepy cats curl up and stay put`() {
        val rnd = Random(3)
        var cat = PerchCat(perchId = "trend", x = 100f, y = 450f, activity = CatActivity.Walk, vx = 40f, timer = 3f)
        repeat(300) { cat = PerchRoam.step(cat, 0.016f, world(sleeping = true), rnd) }
        assertEquals(CatActivity.Sleep, cat.activity)
        val still = PerchRoam.step(cat, 0.016f, world(sleeping = true), rnd)
        assertEquals(cat.x, still.x)
    }

    @Test
    fun `narrow perch centres the cat`() {
        val narrow = Perch("tiny", 100f, 130f, 300f)
        val cat = PerchCat(perchId = "tiny", x = 0f, y = 300f, activity = CatActivity.Sit, timer = 5f)
        val next = PerchRoam.step(cat, 0.016f, world(listOf(narrow)), Random(4))
        assertEquals(87f, next.x)
    }

    @Test
    fun `cats do all the lazy things over time`() {
        val rnd = Random(9)
        var cat = PerchCat(perchId = "trend", x = 100f, y = 450f, activity = CatActivity.Stand)
        val seen = mutableSetOf<CatActivity>()
        repeat(80_000) {
            cat = PerchRoam.step(cat, 0.016f, world(), rnd)
            seen += cat.activity
        }
        val wanted = setOf(CatActivity.Walk, CatActivity.Sit, CatActivity.Loaf, CatActivity.Lie, CatActivity.Groom,
            CatActivity.Stretch, CatActivity.Crouch, CatActivity.Air, CatActivity.Land)
        assertTrue("missing ${wanted - seen}", seen.containsAll(wanted))
    }
}
