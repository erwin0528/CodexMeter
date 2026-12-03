package com.kmnexus.codexmeter.domain.cat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FreeRoamTest {
    private val bounds = RoamBounds(minX = 0f, maxX = 300f, topY = 0f, floorY = 600f)

    private fun RoamState.assertSane(b: RoamBounds) {
        listOf(x, y, vx, vy, timer).forEach { assertTrue("non-finite: $this", it.isFinite()) }
        assertTrue("x out: $this", x in b.minX..b.maxX)
        assertTrue("y out: $this", y in b.topY..b.floorY)
    }

    @Test
    fun `random dt including NaN and infinity never escapes bounds`() {
        val weird = floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -1f, 0f, 10f)
        repeat(200) { trial ->
            val rnd = Random(trial)
            var s = RoamState(x = rnd.nextFloat() * 300f, y = 600f)
            repeat(2_000) {
                val dt = if (rnd.nextInt(20) == 0) weird[rnd.nextInt(weird.size)] else rnd.nextFloat() * 0.06f
                s = FreeRoam.step(s, dt, bounds, rnd, otherX = rnd.nextFloat() * 300f, minGap = 40f)
                s.assertSane(bounds)
            }
        }
    }

    @Test
    fun `bad bounds and garbage state are repaired`() {
        val broken = RoamBounds(minX = 50f, maxX = 10f, topY = 100f, floorY = 20f)
        val garbage = RoamState(x = Float.NaN, y = Float.POSITIVE_INFINITY, vx = Float.NaN)
        val s = FreeRoam.step(garbage, 0.016f, broken, Random(1))
        s.assertSane(broken)
    }

    @Test
    fun `ceiling walk does not fall at dt zero`() {
        val start = RoamState(x = 0f, y = 0f, vx = 55f, motion = RoamMotion.Ceiling, timer = 3f)
        val after = FreeRoam.step(start, 0f, bounds, Random(2))
        assertEquals(RoamMotion.Ceiling, after.motion)
        assertEquals(0f, after.y)
    }

    @Test
    fun `cat entering ceiling from the left wall walks away instead of dropping`() {
        val start = RoamState(x = 0f, y = 0f, vx = 55f, motion = RoamMotion.Ceiling, timer = 3f)
        val after = FreeRoam.step(start, 0.016f, bounds, Random(3))
        assertEquals(RoamMotion.Ceiling, after.motion)
        assertTrue(after.x > 0f)
    }

    @Test
    fun `sleep converges to the floor from anywhere`() {
        repeat(100) { trial ->
            val rnd = Random(trial)
            var s = RoamState(
                x = rnd.nextFloat() * 300f,
                y = rnd.nextFloat() * 600f,
                motion = RoamMotion.entries.filter { it != RoamMotion.Dragged }.random(rnd),
            )
            repeat(400) { s = FreeRoam.step(s, 0.016f, bounds, rnd, sleeping = true, restX = 120f) }
            assertEquals(RoamMotion.Sleep, s.motion)
            assertEquals(600f, s.y)
            assertEquals(120f, s.x)
        }
    }

    @Test
    fun `dragged cat stays where the finger put it until released`() {
        val held = FreeRoam.dragTo(RoamState(), 999f, -50f, bounds)
        assertEquals(300f, held.x)
        assertEquals(0f, held.y)
        assertEquals(held, FreeRoam.step(held, 0.016f, bounds, Random(4)))
        val thrown = FreeRoam.release(held, Float.NaN, 5_000f)
        assertEquals(RoamMotion.Air, thrown.motion)
        assertEquals(0f, thrown.vx)
        assertTrue(thrown.vy.isFinite())
    }

    @Test
    fun `cats eventually leave the floor and climb walls`() {
        val rnd = Random(7)
        var s = RoamState(x = 150f, y = 600f)
        val seen = mutableSetOf<RoamMotion>()
        repeat(60_000) {
            s = FreeRoam.step(s, 0.016f, bounds, rnd)
            seen += s.motion
        }
        assertTrue("never climbed: $seen", RoamMotion.ClimbLeft in seen || RoamMotion.ClimbRight in seen)
        assertTrue("never on ceiling: $seen", RoamMotion.Ceiling in seen)
        assertTrue("never jumped: $seen", RoamMotion.Air in seen)
    }
}
