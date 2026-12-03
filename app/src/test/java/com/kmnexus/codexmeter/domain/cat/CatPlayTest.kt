package com.kmnexus.codexmeter.domain.cat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CatPlayTest {
    private val bounds = RoamBounds(0f, 300f, 0f, 600f)

    @Test
    fun `first shake is always accepted then cooldown applies`() {
        assertTrue(CatPlay.cooldownOver(null, 0L, CatPlay.SHAKE_COOLDOWN_MS))
        assertFalse(CatPlay.cooldownOver(1_000L, 10_000L, CatPlay.SHAKE_COOLDOWN_MS))
        assertTrue(CatPlay.cooldownOver(1_000L, 16_000L, CatPlay.SHAKE_COOLDOWN_MS))
        // 時鐘倒退不會永遠卡住
        assertTrue(CatPlay.cooldownOver(50_000L, 1_000L, CatPlay.SHAKE_COOLDOWN_MS))
    }

    @Test
    fun `shake needs a real jolt and ignores garbage readings`() {
        assertFalse(CatPlay.isShake(0f, 9.81f, 0f))
        assertFalse(CatPlay.isShake(5f, 12f, 3f))
        assertTrue(CatPlay.isShake(20f, 18f, 9f))
        assertFalse(CatPlay.isShake(Float.NaN, 100f, 0f))
    }

    @Test
    fun `sync purr window is one and a half seconds either way`() {
        assertTrue(CatPlay.isSyncPurr(10_000L, 11_500L))
        assertTrue(CatPlay.isSyncPurr(11_500L, 10_000L))
        assertFalse(CatPlay.isSyncPurr(10_000L, 11_501L))
        assertFalse(CatPlay.isSyncPurr(null, 11_000L))
    }

    @Test
    fun `tag only between friends`() {
        assertFalse(CatPlay.canPlayTag(CatBond.NEW_ROOMMATES))
        assertTrue(CatPlay.canPlayTag(CatBond.BUDDIES))
        assertTrue(CatPlay.canPlayTag(CatBond.BEST_FRIENDS))
    }

    @Test
    fun `yarn ball stays finite and in bounds and comes to rest`() {
        repeat(300) { trial ->
            val rnd = Random(trial)
            var s = YarnBall.flick(
                YarnState(rnd.nextFloat() * 300f, rnd.nextFloat() * 600f),
                (rnd.nextFloat() - 0.5f) * 1e6f,
                if (trial % 7 == 0) Float.NaN else (rnd.nextFloat() - 0.5f) * 4_000f,
            )
            repeat(2_000) {
                val dt = if (rnd.nextInt(30) == 0) Float.NaN else rnd.nextFloat() * 0.05f
                s = YarnBall.step(s, dt, bounds)
                assertTrue(s.x in 0f..300f && s.y in 0f..600f)
                assertTrue(s.vx.isFinite() && s.vy.isFinite())
            }
            assertTrue("never settled: $s", YarnBall.resting(s, bounds))
        }
    }

    @Test
    fun `chase only works on the floor`() {
        val floor = RoamState(x = 100f, y = 600f, motion = RoamMotion.Idle)
        val chasing = FreeRoam.chase(floor, 250f, bounds)
        assertEquals(RoamMotion.Sprint, chasing.motion)
        assertTrue(chasing.vx > 0f && chasing.facingRight)
        val onWall = RoamState(x = 0f, y = 300f, motion = RoamMotion.ClimbLeft)
        assertEquals(onWall, FreeRoam.chase(onWall, 250f, bounds))
        assertEquals(floor, FreeRoam.chase(floor, Float.NaN, bounds))
    }
}
