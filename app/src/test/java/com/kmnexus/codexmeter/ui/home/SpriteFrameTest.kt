package com.kmnexus.codexmeter.ui.home

import com.kmnexus.codexmeter.domain.cat.CatActivity
import com.kmnexus.codexmeter.domain.theme.CatStyle
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun `chubby cat maps every activity to one of its 12 frames`() {
        val rnd = Random(5)
        val weird = floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -5.3f, 0f, 1e9f)
        repeat(20_000) {
            val t = if (rnd.nextInt(10) == 0) weird[rnd.nextInt(weird.size)] else rnd.nextFloat() * 1_000f
            val stride = if (rnd.nextInt(10) == 0) weird[rnd.nextInt(weird.size)] else rnd.nextFloat() * 3f
            val frame = ChubbyFrame.pick(CatActivity.entries.random(rnd), stride, t, rnd.nextBoolean())
            assertTrue("frame $frame", frame in 0 until ChubbyFrame.COUNT)
        }
    }

    @Test
    fun `chubby walk goes through the four walk frames in order`() {
        val frames = (0 until 8).map { ChubbyFrame.pick(CatActivity.Walk, it / 8f + 0.01f, 0f, false) }
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3), frames)
        // 負的相位也要轉得回 0～3
        assertEquals(3, ChubbyFrame.pick(CatActivity.Walk, -0.05f, 0f, false))
    }

    @Test
    fun `chubby walk never uses the low crouch and leap frames`() {
        val jumpOnly = setOf(ChubbyFrame.CROUCH, ChubbyFrame.LEAP)
        val walking = (0 until 100).map { ChubbyFrame.pick(CatActivity.Walk, it / 100f, 0f, false) }.toSet()
        assertTrue("walk used $walking", walking.none { it in jumpOnly })
    }

    @Test
    fun `chubby jump keeps one frame from take off to landing`() {
        // 整隻貼地的 CROUCH 只要混進跳躍，看起來就像被壓扁
        listOf(CatActivity.Crouch, CatActivity.Air, CatActivity.Land).forEach {
            assertEquals(ChubbyFrame.LEAP, ChubbyFrame.pick(it, 0f, 0f, false))
        }
        assertEquals(ChubbyFrame.CROUCH, ChubbyFrame.pick(CatActivity.Stretch, 0f, 0f, false))
    }

    @Test
    fun `chubby cat poses`() {
        assertEquals(ChubbyFrame.SLEEP, ChubbyFrame.pick(CatActivity.Sleep, 0f, 0f, false))
        assertEquals(ChubbyFrame.EAT, ChubbyFrame.pick(CatActivity.Eat, 0f, 0f, false))
        assertEquals(ChubbyFrame.STAND, ChubbyFrame.pick(CatActivity.Stand, 0f, 0f, false))
        assertEquals(ChubbyFrame.SIT, ChubbyFrame.pick(CatActivity.Sit, 0f, 1f, false))
        assertEquals(ChubbyFrame.HAPPY, ChubbyFrame.pick(CatActivity.Sit, 0f, 5.5f, false))
        assertEquals(ChubbyFrame.TAP, ChubbyFrame.pick(CatActivity.Sit, 0f, 1f, true))
    }

    @Test
    fun `each sprite style picks its own sheet and dark black cat glows`() {
        assertEquals(SpriteSheet.CHUBBY_ORANGE, spriteSheetFor(CatStyle.CHUBBY, black = false, dark = true))
        assertEquals(SpriteSheet.CHUBBY_BLACK, spriteSheetFor(CatStyle.CHUBBY, black = true, dark = false))
        assertEquals(SpriteSheet.CHUBBY_OUTLINE_DARK, spriteSheetFor(CatStyle.CHUBBY, black = true, dark = true))
        assertEquals(SpriteSheet.OUTLINE_DARK, spriteSheetFor(CatStyle.SLEEK, black = true, dark = true))
        assertEquals(null, spriteSheetFor(CatStyle.ROUND, black = false, dark = false))
        assertEquals(CatStyle.CHUBBY, CatStyle.fromStorage("chubby"))
    }

    @Test
    fun `alt poses only replace still poses of the chubby sheet`() {
        assertEquals(12, ChubbyFrame.alt(ChubbyFrame.STAND))
        assertEquals(ChubbyFrame.COUNT_WITH_ALT - 1, ChubbyFrame.alt(ChubbyFrame.TAP))
        // 走路格沒有備用版
        (0 until ChubbyFrame.WALK_FRAMES).forEach { assertEquals(it, ChubbyFrame.alt(it)) }
        (0 until ChubbyFrame.COUNT).forEach { assertTrue(ChubbyFrame.alt(it) in 0 until ChubbyFrame.COUNT_WITH_ALT) }
        // 流線貓沒有備用姿勢
        (0 until SpriteFrame.COUNT).forEach { assertEquals(it, SpriteFrame.alt(it)) }
        assertTrue(SpriteSheet.CHUBBY_OUTLINE_DARK.altPoses)
        assertFalse(SpriteSheet.CHUBBY_ORANGE.altPoses)
    }

    @Test
    fun `pose change fades the old frame out`() {
        val blend = PoseBlend(Random(1))
        assertNull(blend.show(ChubbyFrame.SIT, CatActivity.Sit, 0f))
        assertEquals(ChubbyFrame.SIT to 1f, blend.show(ChubbyFrame.HAPPY, CatActivity.Sit, 1f))
        val mid = blend.show(ChubbyFrame.HAPPY, CatActivity.Sit, 1.07f)
        assertEquals(ChubbyFrame.SIT, mid?.first)
        assertEquals(0.5f, mid!!.second, 0.01f)
        assertNull(blend.show(ChubbyFrame.HAPPY, CatActivity.Sit, 1.2f))
    }

    @Test
    fun `walk frames swap instantly and nothing fades with animations off`() {
        val walking = PoseBlend(Random(1))
        walking.show(0, CatActivity.Walk, 0f)
        assertNull(walking.show(1, CatActivity.Walk, 0.1f))
        val still = PoseBlend(Random(1))
        still.show(ChubbyFrame.SIT, CatActivity.Sit, 0f, animated = false)
        assertNull(still.show(ChubbyFrame.HAPPY, CatActivity.Sit, 0f, animated = false))
    }

    @Test
    fun `stopping after a walk sometimes picks the alt set`() {
        val blend = PoseBlend(Random(7))
        val seen = mutableSetOf<Boolean>()
        repeat(40) {
            blend.update(CatActivity.Walk, hasAlt = true)
            blend.update(CatActivity.Sit, hasAlt = true)
            seen += blend.useAlt
        }
        assertEquals(setOf(true, false), seen)
        blend.update(CatActivity.Sit, hasAlt = false)
        assertFalse(blend.useAlt)
    }
}
