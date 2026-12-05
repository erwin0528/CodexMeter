package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.domain.cat.CatActivity
import com.kmnexus.codexmeter.domain.theme.CatStyle
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpriteFrameTest {
    @Test
    fun `every activity at any time maps to a real frame`() {
        val rnd = Random(3)
        val weird = floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, -5f, 0f, 1e9f)
        repeat(20_000) {
            val t = if (rnd.nextInt(10) == 0) weird[rnd.nextInt(weird.size)] else rnd.nextFloat() * 1_000f
            val stride = if (rnd.nextInt(10) == 0) weird[rnd.nextInt(weird.size)] else rnd.nextFloat() * 3f
            val frame = SpriteFrame.pick(CatActivity.entries.random(rnd), stride, t, rnd.nextBoolean())
            assertTrue("frame $frame", frame in 0 until SpriteFrame.COUNT)
        }
    }

    @Test
    fun `walking alternates the two crouch frames`() {
        assertEquals(SpriteFrame.CROUCH_A, SpriteFrame.pick(CatActivity.Walk, 0.2f, 0f, false))
        assertEquals(SpriteFrame.CROUCH_B, SpriteFrame.pick(CatActivity.Walk, 0.7f, 0f, false))
        assertEquals(SpriteFrame.SLEEP, SpriteFrame.pick(CatActivity.Sleep, 0f, 0f, false))
        assertEquals(SpriteFrame.HAPPY, SpriteFrame.pick(CatActivity.Sit, 0f, 2f, true))
    }

    @Test
    fun `sitting cat blinks now and then`() {
        assertEquals(SpriteFrame.BLINK, SpriteFrame.pick(CatActivity.Sit, 0f, 4.25f, false))
        assertEquals(SpriteFrame.IDLE_SIT, SpriteFrame.pick(CatActivity.Sit, 0f, 3f, false))
    }

    @Test
    fun `bowl looks follow the quota`() {
        assertEquals(BowlLook.EMPTY, bowlLook(0f))
        assertEquals(BowlLook.EMPTY, bowlLook(Float.NaN))
        assertEquals(BowlLook.SCRAPS, bowlLook(0.1f))
        assertEquals(BowlLook.LOW, bowlLook(0.3f))
        assertEquals(BowlLook.HALF, bowlLook(0.5f))
        assertEquals(BowlLook.FULL, bowlLook(0.8f))
        assertEquals(BowlLook.HEAPING, bowlLook(0.95f))
    }

    @Test
    fun `retired ink style becomes the sleek cat`() {
        assertEquals(CatStyle.SLEEK, CatStyle.fromStorage("ink"))
        assertEquals(CatStyle.ROUND, CatStyle.fromStorage("real_2d"))
        CatStyle.entries.forEach { assertEquals(it, CatStyle.fromStorage(it.storageValue)) }
    }
}
